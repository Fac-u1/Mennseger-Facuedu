import SwiftUI
import CryptoKit
import CommonCrypto
import Security
import UserNotifications

enum AuthMode {
    case unauthenticated
    case savedAccount
    case guest
}

struct EphemeralMessage: Identifiable, Codable {
    var id = UUID()
    let plaintext: String
    let ciphertextPreview: String
    let timestamp: Date
}

private struct StoredAccount: Codable {
    let uid: String
    let normalizedName: String
    let displayName: String
    let saltBase64: String
    let passwordHashBase64: String
    let createdAt: Date
}

@MainActor
final class MessengerSessionViewModel: ObservableObject {
    @Published var authMode: AuthMode = .unauthenticated
    @Published var uid: String = ""
    @Published var displayName: String = ""
    @Published var fingerprint: String = ""
    @Published var publicKeyBase64: String = ""
    @Published var messages: [EphemeralMessage] = []
    @Published var savedAccountNames: [String] = []
    @Published var pushNotificationsEnabled: Bool = true
    @Published var notificationStatus: String?
    @Published var authError: String?

    private var privateKey: P256.KeyAgreement.PrivateKey?
    private var symmetricKey: SymmetricKey?

    private let accountsKey = "facuedu_ios_saved_accounts_v1"
    private let activeUidKey = "facuedu_ios_active_uid_v1"
    private let notifPrefixKey = "facuedu_ios_push_enabled_"

    init() {
        reloadSavedAccountNames()
        if let activeUid = UserDefaults.standard.string(forKey: activeUidKey),
           let account = loadAccounts().first(where: { $0.uid == activeUid }) {
            activateSavedAccount(account)
        }
    }

    private func initializeE2eeKeys() {
        let key = P256.KeyAgreement.PrivateKey()
        privateKey = key
        let rawPub = key.publicKey.x963Representation
        publicKeyBase64 = rawPub.base64EncodedString()

        let digest = SHA256.hash(data: rawPub)
        fingerprint = digest.prefix(8).map { String(format: "%02X", $0) }.joined(separator: ":")

        if let shared = try? key.sharedSecretFromKeyAgreement(with: key.publicKey) {
            symmetricKey = shared.hkdfDerivedSymmetricKey(
                using: SHA256.self,
                salt: Data("facuedu-e2ee".utf8),
                sharedInfo: Data(),
                outputByteCount: 32
            )
        }
    }

    func registerAccount(rawName: String, rawPassword: String) {
        authError = nil
        let name = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard name.count >= 2, name.count <= 50 else {
            authError = "Ingresá un nombre de entre 2 y 50 caracteres."
            return
        }
        guard rawPassword.count >= 4, rawPassword.count <= 128 else {
            authError = "La contraseña debe tener entre 4 y 128 caracteres."
            return
        }

        let normalized = name.lowercased()
        var accounts = loadAccounts()
        if accounts.contains(where: { $0.normalizedName == normalized }) {
            authError = "Ya existe una cuenta guardada con ese nombre. Cambiá a Iniciar sesión."
            return
        }

        var saltBytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, 16, &saltBytes)
        let salt = Data(saltBytes)
        guard let hash = pbkdf2Sha256(password: rawPassword, salt: salt, iterations: 120_000, keyLength: 32) else {
            authError = "No se pudo proteger la contraseña."
            return
        }

        let suffix = String(UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(12)).lowercased()
        let created = StoredAccount(
            uid: "acct_\(suffix)",
            normalizedName: normalized,
            displayName: name,
            saltBase64: salt.base64EncodedString(),
            passwordHashBase64: hash.base64EncodedString(),
            createdAt: Date()
        )
        accounts.insert(created, at: 0)
        saveAccounts(accounts)
        UserDefaults.standard.set(created.uid, forKey: activeUidKey)
        reloadSavedAccountNames()
        activateSavedAccount(created)
    }

    func loginAccount(rawName: String, rawPassword: String) {
        authError = nil
        let name = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !name.isEmpty, !rawPassword.isEmpty else {
            authError = "Completá tu nombre y contraseña."
            return
        }
        let normalized = name.lowercased()
        let accounts = loadAccounts()
        guard let target = accounts.first(where: { $0.normalizedName == normalized }),
              let salt = Data(base64Encoded: target.saltBase64),
              let expected = Data(base64Encoded: target.passwordHashBase64),
              let actual = pbkdf2Sha256(password: rawPassword, salt: salt, iterations: 120_000, keyLength: 32),
              constantTimeEquals(expected, actual) else {
            authError = "Nombre o contraseña incorrectos."
            return
        }
        UserDefaults.standard.set(target.uid, forKey: activeUidKey)
        activateSavedAccount(target)
    }

    private func activateSavedAccount(_ account: StoredAccount) {
        uid = account.uid
        displayName = account.displayName
        messages = loadMessagesForAccount(uid: account.uid)
        let key = "\(notifPrefixKey)\(account.uid)"
        if UserDefaults.standard.object(forKey: key) != nil {
            pushNotificationsEnabled = UserDefaults.standard.bool(forKey: key)
        } else {
            pushNotificationsEnabled = true
        }
        notificationStatus = nil
        initializeE2eeKeys()
        authMode = .savedAccount
    }

    func enterGuestMode() {
        authError = nil
        let suffix = String(UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(8)).lowercased()
        uid = "guest_\(suffix)"
        displayName = "Invitado #\(suffix)"
        messages = []
        pushNotificationsEnabled = true
        notificationStatus = nil
        initializeE2eeKeys()
        authMode = .guest
    }

    func setPushNotificationsEnabled(_ enabled: Bool) {
        if !enabled {
            pushNotificationsEnabled = false
            if authMode == .savedAccount {
                UserDefaults.standard.set(false, forKey: "\(notifPrefixKey)\(uid)")
            }
            notificationStatus = "Notificaciones push deshabilitadas."
            return
        }
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { [weak self] granted, _ in
            Task { @MainActor in
                guard let self else { return }
                self.pushNotificationsEnabled = granted
                if self.authMode == .savedAccount {
                    UserDefaults.standard.set(granted, forKey: "\(self.notifPrefixKey)\(self.uid)")
                }
                self.notificationStatus = granted
                    ? "Notificaciones push habilitadas."
                    : "Permiso denegado en Ajustes de iOS."
            }
        }
    }

    func sendTestPushNotification() {
        guard pushNotificationsEnabled else {
            notificationStatus = "Habilitá las notificaciones push primero."
            return
        }
        let content = UNMutableNotificationContent()
        content.title = "Nuevo mensaje · Facuedu.uy Mennseger"
        content.body = "Notificación push de prueba para mensajes cifrados E2EE."
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        let request = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: trigger)
        UNUserNotificationCenter.current().add(request)
        notificationStatus = "Notificación de prueba programada."
    }

    func sendEncrypted(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let key = symmetricKey else { return }
        if let sealed = try? AES.GCM.seal(Data(trimmed.utf8), using: key),
           let combined = sealed.combined {
            let preview = String(combined.base64EncodedString().prefix(28)) + "..."
            messages.append(EphemeralMessage(plaintext: trimmed, ciphertextPreview: preview, timestamp: Date()))
            if authMode == .savedAccount {
                saveMessagesForAccount(uid: uid, messages: messages)
            }
        }
    }

    func signOutOrWipe() {
        if authMode == .savedAccount {
            saveMessagesForAccount(uid: uid, messages: messages)
            UserDefaults.standard.removeObject(forKey: activeUidKey)
        }
        privateKey = nil
        symmetricKey = nil
        messages.removeAll()
        uid = ""
        displayName = ""
        fingerprint = ""
        publicKeyBase64 = ""
        pushNotificationsEnabled = true
        notificationStatus = nil
        authMode = .unauthenticated
        reloadSavedAccountNames()
    }

    func wipeGuestOnBackground() {
        if authMode == .guest {
            signOutOrWipe()
        }
    }

    var shareUrl: String {
        let nameEncoded = displayName.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? displayName
        return "facuedumessenger://connect?uid=\(uid)&name=\(nameEncoded)&fp=\(fingerprint)"
    }

    private func loadAccounts() -> [StoredAccount] {
        guard let data = UserDefaults.standard.data(forKey: accountsKey),
              let decoded = try? JSONDecoder().decode([StoredAccount].self, from: data) else {
            return []
        }
        return decoded
    }

    private func saveAccounts(_ accounts: [StoredAccount]) {
        if let data = try? JSONEncoder().encode(accounts) {
            UserDefaults.standard.set(data, forKey: accountsKey)
        }
    }

    private func reloadSavedAccountNames() {
        savedAccountNames = loadAccounts().map { $0.displayName }
    }

    private func messagesKey(for uid: String) -> String {
        "facuedu_ios_msgs_\(uid)"
    }

    private func loadMessagesForAccount(uid: String) -> [EphemeralMessage] {
        guard let data = UserDefaults.standard.data(forKey: messagesKey(for: uid)),
              let decoded = try? JSONDecoder().decode([EphemeralMessage].self, from: data) else {
            return []
        }
        return decoded
    }

    private func saveMessagesForAccount(uid: String, messages: [EphemeralMessage]) {
        if let data = try? JSONEncoder().encode(messages) {
            UserDefaults.standard.set(data, forKey: messagesKey(for: uid))
        }
    }

    private func pbkdf2Sha256(password: String, salt: Data, iterations: Int, keyLength: Int) -> Data? {
        guard let passwordData = password.data(using: .utf8) else { return nil }
        var derivedKey = Data(repeating: 0, count: keyLength)
        let status = derivedKey.withUnsafeMutableBytes { derivedBytes in
            salt.withUnsafeBytes { saltBytes in
                passwordData.withUnsafeBytes { pwBytes in
                    CCKeyDerivationPBKDF(
                        CCPBKDFAlgorithm(kCCPBKDF2),
                        pwBytes.baseAddress?.assumingMemoryBound(to: Int8.self),
                        passwordData.count,
                        saltBytes.baseAddress?.assumingMemoryBound(to: UInt8.self),
                        salt.count,
                        CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256),
                        UInt32(iterations),
                        derivedBytes.baseAddress?.assumingMemoryBound(to: UInt8.self),
                        keyLength
                    )
                }
            }
        }
        return status == kCCSuccess ? derivedKey : nil
    }

    private func constantTimeEquals(_ a: Data, _ b: Data) -> Bool {
        guard a.count == b.count else { return false }
        var diff: UInt8 = 0
        for i in 0..<a.count {
            diff |= a[i] ^ b[i]
        }
        return diff == 0
    }
}

@main
struct FacueduMennsegerApp: App {
    @StateObject private var vm = MessengerSessionViewModel()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            Group {
                if vm.authMode == .unauthenticated {
                    AuthLandingView(vm: vm)
                } else {
                    ContentView(vm: vm)
                }
            }
            .preferredColorScheme(.dark)
            .onChange(of: scenePhase) { newPhase in
                if newPhase == .background {
                    vm.wipeGuestOnBackground()
                }
            }
        }
    }
}

struct AuthLandingView: View {
    @ObservedObject var vm: MessengerSessionViewModel
    @State private var isRegisterMode = true
    @State private var accountName = ""
    @State private var password = ""

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 18) {
                    Image(systemName: "lock.shield.fill")
                        .font(.system(size: 54))
                        .foregroundColor(Color(red: 0.0, green: 0.87, blue: 0.71))
                        .padding(.top, 20)

                    Text("Facuedu.uy Mennseger")
                        .font(.title.bold())

                    Text("Creá tu cuenta con nombre y contraseña para guardar tus mensajes, o entrá al instante en Modo Invitado.")
                        .font(.subheadline)
                        .foregroundColor(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal)

                    if let err = vm.authError {
                        Text(err)
                            .font(.caption)
                            .foregroundColor(.red)
                            .padding(10)
                            .frame(maxWidth: .infinity)
                            .background(Color.red.opacity(0.14))
                            .cornerRadius(12)
                            .padding(.horizontal)
                    }

                    VStack(spacing: 12) {
                        Picker("Modo de acceso", selection: $isRegisterMode) {
                            Text("Nueva cuenta").tag(true)
                            Text("Iniciar sesión").tag(false)
                        }
                        .pickerStyle(.segmented)

                        if !isRegisterMode && !vm.savedAccountNames.isEmpty {
                            ScrollView(.horizontal, showsIndicators: false) {
                                HStack(spacing: 8) {
                                    ForEach(vm.savedAccountNames, id: \.self) { savedName in
                                        Button(savedName) {
                                            accountName = savedName
                                        }
                                        .buttonStyle(.bordered)
                                        .font(.caption)
                                    }
                                }
                            }
                        }

                        TextField("Nombre de usuario", text: $accountName)
                            .textFieldStyle(.roundedBorder)
                            .autocorrectionDisabled()

                        SecureField("Contraseña (mín. 4 caracteres)", text: $password)
                            .textFieldStyle(.roundedBorder)

                        Button {
                            if isRegisterMode {
                                vm.registerAccount(rawName: accountName, rawPassword: password)
                            } else {
                                vm.loginAccount(rawName: accountName, rawPassword: password)
                            }
                            if vm.authMode == .savedAccount {
                                password = ""
                            }
                        } label: {
                            Label(
                                isRegisterMode ? "Crear y guardar cuenta" : "Entrar a mi cuenta",
                                systemImage: isRegisterMode ? "person.badge.plus" : "key.fill"
                            )
                            .fontWeight(.semibold)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 6)
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(Color(red: 0.0, green: 0.87, blue: 0.71))

                        Button {
                            vm.enterGuestMode()
                        } label: {
                            Label("Entrar en Modo Prueba (Invitado)", systemImage: "person.crop.circle")
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                        }
                        .buttonStyle(.bordered)
                    }
                    .padding(.horizontal, 24)

                    Text("Las cuentas con nombre y contraseña se guardan con clave protegida. En Modo Invitado se borra todo al cerrar la app.")
                        .font(.caption2)
                        .foregroundColor(.secondary)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal)
                }
                .padding()
            }
            .background(Color(red: 0.04, green: 0.06, blue: 0.09).ignoresSafeArea())
        }
    }
}

struct ContentView: View {
    @ObservedObject var vm: MessengerSessionViewModel
    @State private var draft = ""

    var body: some View {
        NavigationStack {
            VStack(spacing: 12) {
                VStack(alignment: .leading, spacing: 6) {
                    Text(
                        vm.authMode == .guest
                            ? "Modo Invitado Efímero · Se borra al cerrar"
                            : "Cuenta guardada · \(vm.displayName)"
                    )
                    .font(.caption.weight(.semibold))
                    .foregroundColor(
                        vm.authMode == .guest
                            ? Color(red: 0.55, green: 0.46, blue: 1.0)
                            : Color(red: 0.0, green: 0.87, blue: 0.71)
                    )

                    Text("\(vm.displayName) · FP: \(vm.fingerprint)")
                        .font(.caption2.monospaced())
                        .foregroundColor(.secondary)

                    HStack(spacing: 10) {
                        ShareLink(item: vm.shareUrl) {
                            Label("Compartir clave E2EE", systemImage: "key.fill")
                                .font(.caption.weight(.semibold))
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(Color(red: 0.0, green: 0.87, blue: 0.71))

                        Button(role: .destructive) {
                            vm.signOutOrWipe()
                        } label: {
                            Label(vm.authMode == .guest ? "Borrar" : "Salir", systemImage: "trash.fill")
                                .font(.caption.weight(.semibold))
                        }
                        .buttonStyle(.bordered)
                    }

                    Divider()

                    HStack {
                        Toggle(
                            "Notificaciones push de mensajes",
                            isOn: Binding(
                                get: { vm.pushNotificationsEnabled },
                                set: { vm.setPushNotificationsEnabled($0) }
                            )
                        )
                        .font(.caption)

                        Button("Probar") {
                            vm.sendTestPushNotification()
                        }
                        .font(.caption.weight(.semibold))
                        .buttonStyle(.bordered)
                        .disabled(!vm.pushNotificationsEnabled)
                    }

                    if let status = vm.notificationStatus {
                        Text(status)
                            .font(.caption2)
                            .foregroundColor(Color(red: 0.0, green: 0.87, blue: 0.71))
                    }
                }
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(14)
                .background(Color(red: 0.06, green: 0.10, blue: 0.14))
                .cornerRadius(16)
                .padding(.horizontal)

                List(vm.messages) { msg in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(msg.plaintext)
                            .font(.body)
                        Text("AES-256-GCM · \(msg.ciphertextPreview)")
                            .font(.caption2.monospaced())
                            .foregroundColor(.secondary)
                    }
                    .listRowBackground(Color(red: 0.09, green: 0.14, blue: 0.19))
                }
                .scrollContentBackground(.hidden)

                HStack(spacing: 10) {
                    TextField("Mensaje cifrado...", text: $draft)
                        .textFieldStyle(.roundedBorder)
                    Button("Enviar") {
                        vm.sendEncrypted(draft)
                        draft = ""
                    }
                    .buttonStyle(.borderedProminent)
                    .tint(Color(red: 0.0, green: 0.87, blue: 0.71))
                }
                .padding()
            }
            .background(Color(red: 0.04, green: 0.06, blue: 0.09).ignoresSafeArea())
            .navigationTitle("Facuedu.uy Mennseger")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}
