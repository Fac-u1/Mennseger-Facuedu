import SwiftUI
import CryptoKit
import CommonCrypto
import Security
import UserNotifications

enum AppLanguage: String, Codable, CaseIterable {
    case es
    case en
}

enum SantaElenaCampus: String, Codable, CaseIterable, Identifiable {
    case montevideoMalvin = "montevideo_malvin"
    case lagomar = "lagomar"

    var id: String { rawValue }

    func label(_ lang: AppLanguage) -> String {
        switch (self, lang) {
        case (.montevideoMalvin, .es): return "Sede Montevideo (Malvín)"
        case (.montevideoMalvin, .en): return "Montevideo Campus (Malvín)"
        case (.lagomar, .es): return "Sede Lagomar (Ciudad de la Costa)"
        case (.lagomar, .en): return "Lagomar Campus (Ciudad de la Costa)"
        }
    }

    func address(_ lang: AppLanguage) -> String {
        switch (self, lang) {
        case (.montevideoMalvin, .es): return "Avda. Gral. Rivera 4212 · Inicial 4327"
        case (.montevideoMalvin, .en): return "Avda. Gral. Rivera 4212 · Early Years 4327"
        case (.lagomar, .es): return "Rambla Costanera Km 21 y 1/2"
        case (.lagomar, .en): return "Rambla Costanera Km 21.5"
        }
    }
}

struct SantaElenaTeacher: Identifiable {
    let uid: String
    let name: String
    let subjectEs: String
    let subjectEn: String
    let phoneNumber: String
    let campus: SantaElenaCampus
    let welcomeEs: String
    let welcomeEn: String

    var id: String { uid }

    func subject(_ lang: AppLanguage) -> String {
        lang == .en ? subjectEn : subjectEs
    }

    func welcome(_ studentName: String, lang: AppLanguage) -> String {
        let tmpl = lang == .en ? welcomeEn : welcomeEs
        return tmpl.replacingOccurrences(of: "{name}", with: studentName)
    }

    static let all: [SantaElenaTeacher] = [
        SantaElenaTeacher(
            uid: "teacher_mvd_valeria",
            name: "Maestra Valeria",
            subjectEs: "Lengua y Literatura",
            subjectEn: "Language & Literature",
            phoneNumber: "098 214 101",
            campus: .montevideoMalvin,
            welcomeEs: "¡Hola {name}! Soy tu Maestra Valeria de Lengua (Sede Montevideo · Malvín). Escribime si tenés dudas con lecturas o tareas.",
            welcomeEn: "Hi {name}! I'm Ms. Valeria (Montevideo · Malvín Campus). Message me with reading or homework questions."
        ),
        SantaElenaTeacher(
            uid: "teacher_mvd_sofia",
            name: "Maestra Sofía",
            subjectEs: "Matemática y Ciencias",
            subjectEn: "Math & Science",
            phoneNumber: "098 214 102",
            campus: .montevideoMalvin,
            welcomeEs: "¡Hola {name}! Soy la Maestra Sofía de Matemática y Ciencias (Sede Montevideo · Malvín). ¿En qué ejercicio te ayudo hoy?",
            welcomeEn: "Hello {name}! I'm Ms. Sofía for Math & Science (Montevideo · Malvín Campus). Which exercise can I help with today?"
        ),
        SantaElenaTeacher(
            uid: "teacher_mvd_camila",
            name: "Teacher Camila",
            subjectEs: "Inglés (English)",
            subjectEn: "English",
            phoneNumber: "098 214 103",
            campus: .montevideoMalvin,
            welcomeEs: "Hi {name}! Soy Teacher Camila de Inglés en Santa Elena Montevideo. Practiquemos cuando quieras.",
            welcomeEn: "Hi {name}! I'm Teacher Camila for English at Santa Elena Montevideo. Let's practice anytime."
        ),
        SantaElenaTeacher(
            uid: "teacher_lag_carolina",
            name: "Maestra Carolina",
            subjectEs: "Lengua y Comunicación",
            subjectEn: "Language & Communication",
            phoneNumber: "098 315 201",
            campus: .lagomar,
            welcomeEs: "¡Hola {name}! Soy tu Maestra Carolina en Sede Lagomar. Consultame por tareas o lecturas cuando necesites.",
            welcomeEn: "Hi {name}! I'm Ms. Carolina at Lagomar Campus. Ask me about assignments or readings anytime."
        ),
        SantaElenaTeacher(
            uid: "teacher_lag_mariana",
            name: "Maestra Mariana",
            subjectEs: "Matemática y Ciencias",
            subjectEn: "Math & Science",
            phoneNumber: "098 315 202",
            campus: .lagomar,
            welcomeEs: "¡Hola {name}! Soy la Maestra Mariana en Sede Lagomar. Pasame la cuenta o duda y la repasamos juntos.",
            welcomeEn: "Hi {name}! I'm Ms. Mariana at Lagomar Campus. Send me any math or science question to solve together."
        ),
        SantaElenaTeacher(
            uid: "teacher_lag_natalia",
            name: "Teacher Natalia",
            subjectEs: "Inglés (English)",
            subjectEn: "English",
            phoneNumber: "098 315 203",
            campus: .lagomar,
            welcomeEs: "Hello {name}! Soy Teacher Natalia de Inglés en Santa Elena Lagomar. Escribime en español o inglés.",
            welcomeEn: "Hello {name}! I'm Teacher Natalia for English at Santa Elena Lagomar. Write in Spanish or English anytime."
        )
    ]
}

enum AuthMode {
    case unauthenticated
    case savedAccount
    case studyAccount
    case guest
}

struct EphemeralMessage: Identifiable, Codable {
    var id = UUID()
    let senderName: String?
    let isIncoming: Bool
    let plaintext: String
    let ciphertextPreview: String
    let timestamp: Date
}

private struct StoredAccount: Codable {
    let uid: String
    let normalizedName: String
    let displayName: String
    let phoneNumber: String?
    let accountKind: String?
    let campusId: String?
    let saltBase64: String
    let passwordHashBase64: String
    let createdAt: Date
}

enum PhoneFormatter {
    static func format(_ nineDigits: String) -> String {
        let digits = nineDigits.filter { $0.isNumber }
        let clipped = String(digits.prefix(9))
        guard clipped.count == 9 else { return clipped }
        let p1 = clipped.prefix(3)
        let p2 = clipped.dropFirst(3).prefix(3)
        let p3 = clipped.dropFirst(6).prefix(3)
        return "\(p1) \(p2) \(p3)"
    }

    static func generateRandomShort() -> String {
        let third = Int.random(in: 1...9)
        let mid = Int.random(in: 100...999)
        let tail = Int.random(in: 0...999)
        return format(String(format: "09%d%03d%03d", third, mid, tail))
    }

    static func derive(from seed: String) -> String {
        let digest = SHA256.hash(data: Data(seed.utf8))
        let bytes = Array(digest)
        let third = 1 + Int(bytes[0]) % 9
        let mid = 100 + ((Int(bytes[1]) << 8 | Int(bytes[2])) % 900)
        let tail = (Int(bytes[3]) << 8 | Int(bytes[4])) % 1000
        return format(String(format: "09%d%03d%03d", third, mid, tail))
    }
}

@MainActor
final class MessengerSessionViewModel: ObservableObject {
    @Published var authMode: AuthMode = .unauthenticated
    @Published var uid: String = ""
    @Published var displayName: String = ""
    @Published var phoneNumber: String = "098 222 456"
    @Published var studyCampus: SantaElenaCampus?
    @Published var selectedTeacher: SantaElenaTeacher?
    @Published var fingerprint: String = ""
    @Published var publicKeyBase64: String = ""
    @Published var messages: [EphemeralMessage] = []
    @Published var savedAccountNames: [String] = []
    @Published var savedStudyAccounts: [(name: String, campus: SantaElenaCampus)] = []
    @Published var pushNotificationsEnabled: Bool = true
    @Published var notificationStatus: String?
    @Published var authError: String?
    @Published var language: AppLanguage = .es
    @Published var hasSelectedLanguage: Bool = false

    private var privateKey: P256.KeyAgreement.PrivateKey?
    private var symmetricKey: SymmetricKey?

    private let accountsKey = "facuedu_ios_saved_accounts_v2"
    private let activeUidKey = "facuedu_ios_active_uid_v2"
    private let notifPrefixKey = "facuedu_ios_push_enabled_"
    private let langKey = "facuedu_ios_language_v1"
    private let langChosenKey = "facuedu_ios_language_selected_v1"

    init() {
        let savedLangRaw = UserDefaults.standard.string(forKey: langKey) ?? "es"
        language = AppLanguage(rawValue: savedLangRaw) ?? .es
        hasSelectedLanguage = UserDefaults.standard.bool(forKey: langChosenKey)

        reloadSavedAccountNames()
        if let activeUid = UserDefaults.standard.string(forKey: activeUidKey),
           let account = loadAccounts().first(where: { $0.uid == activeUid }) {
            activateSavedAccount(account)
        }
    }

    func selectLanguage(_ lang: AppLanguage) {
        language = lang
        hasSelectedLanguage = true
        UserDefaults.standard.set(lang.rawValue, forKey: langKey)
        UserDefaults.standard.set(true, forKey: langChosenKey)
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
            authError = language == .en ? "Enter a name between 2 and 50 chars." : "Ingresá un nombre de entre 2 y 50 caracteres."
            return
        }
        guard rawPassword.count >= 4, rawPassword.count <= 128 else {
            authError = language == .en ? "Password must be 4-128 chars." : "La contraseña debe tener entre 4 y 128 caracteres."
            return
        }

        let normalized = name.lowercased()
        var accounts = loadAccounts()
        if accounts.contains(where: { $0.normalizedName == normalized && $0.accountKind != "santa_elena_study" }) {
            authError = language == .en ? "An account with this name already exists." : "Ya existe una cuenta guardada con ese nombre. Cambiá a Iniciar sesión."
            return
        }

        var saltBytes = [UInt8](repeating: 0, count: 16)
        _ = SecRandomCopyBytes(kSecRandomDefault, 16, &saltBytes)
        let salt = Data(saltBytes)
        guard let hash = pbkdf2Sha256(password: rawPassword, salt: salt, iterations: 120_000, keyLength: 32) else {
            authError = "Error al cifrar contraseña."
            return
        }

        let suffix = String(UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(12)).lowercased()
        let created = StoredAccount(
            uid: "acct_\(suffix)",
            normalizedName: normalized,
            displayName: name,
            phoneNumber: PhoneFormatter.generateRandomShort(),
            accountKind: "standard",
            campusId: nil,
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
            authError = language == .en ? "Enter your name and password." : "Completá tu nombre y contraseña."
            return
        }
        let normalized = name.lowercased()
        let accounts = loadAccounts()
        guard let target = accounts.first(where: { $0.normalizedName == normalized && $0.accountKind != "santa_elena_study" }),
              let salt = Data(base64Encoded: target.saltBase64),
              let expected = Data(base64Encoded: target.passwordHashBase64),
              let actual = pbkdf2Sha256(password: rawPassword, salt: salt, iterations: 120_000, keyLength: 32),
              constantTimeEquals(expected, actual) else {
            authError = language == .en ? "Invalid name or password." : "Nombre o contraseña incorrectos."
            return
        }
        UserDefaults.standard.set(target.uid, forKey: activeUidKey)
        activateSavedAccount(target)
    }

    func enterStudyAccount(rawName: String, campus: SantaElenaCampus?) {
        authError = nil
        let name = rawName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard let campus else {
            authError = language == .en
                ? "Select which Santa Elena campus you attend."
                : "Elegí en cuál local del Colegio Santa Elena estás."
            return
        }
        guard name.count >= 2, name.count <= 50 else {
            authError = language == .en
                ? "Enter your name (2-50 characters)."
                : "Ingresá tu nombre (entre 2 y 50 caracteres)."
            return
        }

        let normalized = name.lowercased()
        var accounts = loadAccounts()
        if let idx = accounts.firstIndex(where: { $0.normalizedName == normalized && $0.accountKind == "santa_elena_study" }) {
            let existing = accounts[idx]
            let updated = StoredAccount(
                uid: existing.uid,
                normalizedName: normalized,
                displayName: name,
                phoneNumber: existing.phoneNumber ?? PhoneFormatter.derive(from: existing.uid),
                accountKind: "santa_elena_study",
                campusId: campus.rawValue,
                saltBase64: "",
                passwordHashBase64: "",
                createdAt: existing.createdAt
            )
            accounts[idx] = updated
            saveAccounts(accounts)
            UserDefaults.standard.set(updated.uid, forKey: activeUidKey)
            reloadSavedAccountNames()
            activateSavedAccount(updated)
            return
        }

        let suffix = String(UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(12)).lowercased()
        let created = StoredAccount(
            uid: "study_\(suffix)",
            normalizedName: normalized,
            displayName: name,
            phoneNumber: PhoneFormatter.generateRandomShort(),
            accountKind: "santa_elena_study",
            campusId: campus.rawValue,
            saltBase64: "",
            passwordHashBase64: "",
            createdAt: Date()
        )
        accounts.insert(created, at: 0)
        saveAccounts(accounts)
        UserDefaults.standard.set(created.uid, forKey: activeUidKey)
        reloadSavedAccountNames()
        activateSavedAccount(created)
    }

    func switchCampus(_ newCampus: SantaElenaCampus) {
        guard authMode == .studyAccount else { return }
        var accounts = loadAccounts()
        if let idx = accounts.firstIndex(where: { $0.uid == uid }) {
            let cur = accounts[idx]
            accounts[idx] = StoredAccount(
                uid: cur.uid,
                normalizedName: cur.normalizedName,
                displayName: cur.displayName,
                phoneNumber: cur.phoneNumber,
                accountKind: cur.accountKind,
                campusId: newCampus.rawValue,
                saltBase64: "",
                passwordHashBase64: "",
                createdAt: cur.createdAt
            )
            saveAccounts(accounts)
        }
        studyCampus = newCampus
        let campusTeachers = SantaElenaTeacher.all.filter { $0.campus == newCampus }
        if let first = campusTeachers.first {
            selectTeacher(first)
        }
    }

    func selectTeacher(_ teacher: SantaElenaTeacher) {
        selectedTeacher = teacher
        let threadKey = "\(uid)_\(teacher.uid)"
        var loaded = loadMessagesForKey(threadKey)
        if loaded.isEmpty {
            loaded.append(
                EphemeralMessage(
                    senderName: teacher.name,
                    isIncoming: true,
                    plaintext: teacher.welcome(displayName, lang: language),
                    ciphertextPreview: "E2EE-SANTA-ELENA",
                    timestamp: Date()
                )
            )
            saveMessagesForKey(threadKey, messages: loaded)
        }
        messages = loaded
    }

    private func activateSavedAccount(_ account: StoredAccount) {
        uid = account.uid
        displayName = account.displayName
        phoneNumber = account.phoneNumber ?? PhoneFormatter.derive(from: account.uid)
        let isStudy = account.accountKind == "santa_elena_study"
        studyCampus = isStudy ? SantaElenaCampus(rawValue: account.campusId ?? "montevideo_malvin") : nil
        initializeE2eeKeys()

        let key = "\(notifPrefixKey)\(account.uid)"
        if UserDefaults.standard.object(forKey: key) != nil {
            pushNotificationsEnabled = UserDefaults.standard.bool(forKey: key)
        } else {
            pushNotificationsEnabled = true
        }
        notificationStatus = nil

        if isStudy, let campus = studyCampus {
            authMode = .studyAccount
            if let first = SantaElenaTeacher.all.first(where: { $0.campus == campus }) {
                selectTeacher(first)
            }
        } else {
            selectedTeacher = nil
            messages = loadMessagesForKey(account.uid)
            authMode = .savedAccount
        }
    }

    func enterGuestMode() {
        authError = nil
        let suffix = String(UUID().uuidString.replacingOccurrences(of: "-", with: "").prefix(8)).lowercased()
        uid = "guest_\(suffix)"
        displayName = language == .en ? "Guest #\(suffix)" : "Invitado #\(suffix)"
        phoneNumber = PhoneFormatter.generateRandomShort()
        studyCampus = nil
        selectedTeacher = nil
        messages = []
        pushNotificationsEnabled = true
        notificationStatus = nil
        initializeE2eeKeys()
        authMode = .guest
    }

    func setPushNotificationsEnabled(_ enabled: Bool) {
        if !enabled {
            pushNotificationsEnabled = false
            if authMode == .savedAccount || authMode == .studyAccount {
                UserDefaults.standard.set(false, forKey: "\(notifPrefixKey)\(uid)")
            }
            notificationStatus = language == .en ? "Push notifications disabled." : "Notificaciones push deshabilitadas."
            return
        }
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { [weak self] granted, _ in
            Task { @MainActor in
                guard let self else { return }
                self.pushNotificationsEnabled = granted
                if self.authMode == .savedAccount || self.authMode == .studyAccount {
                    UserDefaults.standard.set(granted, forKey: "\(self.notifPrefixKey)\(self.uid)")
                }
                self.notificationStatus = granted
                    ? (self.language == .en ? "Push notifications enabled." : "Notificaciones push habilitadas.")
                    : (self.language == .en ? "Permission denied in iOS Settings." : "Permiso denegado en Ajustes de iOS.")
            }
        }
    }

    func sendTestPushNotification() {
        guard pushNotificationsEnabled else {
            notificationStatus = language == .en ? "Enable push notifications first." : "Habilitá las notificaciones push primero."
            return
        }
        let content = UNMutableNotificationContent()
        content.title = "Facuedu.uy Mennseger"
        content.body = language == .en
            ? "Test E2EE encrypted push notification."
            : "Notificación push de prueba para mensajes cifrados E2EE."
        content.sound = .default
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
        let request = UNNotificationRequest(identifier: UUID().uuidString, content: content, trigger: trigger)
        UNUserNotificationCenter.current().add(request)
        notificationStatus = language == .en ? "Test notification scheduled." : "Notificación de prueba programada."
    }

    func sendEncrypted(_ text: String) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty, let key = symmetricKey else { return }
        if let sealed = try? AES.GCM.seal(Data(trimmed.utf8), using: key),
           let combined = sealed.combined {
            let preview = String(combined.base64EncodedString().prefix(28)) + "..."
            messages.append(
                EphemeralMessage(
                    senderName: displayName,
                    isIncoming: false,
                    plaintext: trimmed,
                    ciphertextPreview: preview,
                    timestamp: Date()
                )
            )
            if let teacher = selectedTeacher, authMode == .studyAccount {
                let campusName = teacher.campus.label(language)
                let reply = language == .en
                    ? "Got it, \(displayName)! As your \(teacher.subjectEn) teacher (\(campusName)), I reviewed your note: \"\(trimmed.prefix(70))\"."
                    : "¡Recibido, \(displayName)! Como tu \(teacher.name) de \(teacher.subjectEs) (\(campusName)), ya vi tu consulta: \"\(trimmed.prefix(70))\"."
                messages.append(
                    EphemeralMessage(
                        senderName: teacher.name,
                        isIncoming: true,
                        plaintext: reply,
                        ciphertextPreview: "E2EE-TEACHER",
                        timestamp: Date()
                    )
                )
                saveMessagesForKey("\(uid)_\(teacher.uid)", messages: messages)
            } else if authMode == .savedAccount {
                saveMessagesForKey(uid, messages: messages)
            }
        }
    }

    func signOutOrWipe() {
        if authMode == .savedAccount {
            saveMessagesForKey(uid, messages: messages)
            UserDefaults.standard.removeObject(forKey: activeUidKey)
        } else if authMode == .studyAccount {
            if let teacher = selectedTeacher {
                saveMessagesForKey("\(uid)_\(teacher.uid)", messages: messages)
            }
            UserDefaults.standard.removeObject(forKey: activeUidKey)
        }
        privateKey = nil
        symmetricKey = nil
        messages.removeAll()
        uid = ""
        displayName = ""
        phoneNumber = "098 222 456"
        studyCampus = nil
        selectedTeacher = nil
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
        let phoneEncoded = phoneNumber.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? phoneNumber
        return "facuedumessenger://connect?uid=\(uid)&name=\(nameEncoded)&phone=\(phoneEncoded)&fp=\(fingerprint)"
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
        let accounts = loadAccounts()
        savedAccountNames = accounts.filter { $0.accountKind != "santa_elena_study" }.map { $0.displayName }
        savedStudyAccounts = accounts
            .filter { $0.accountKind == "santa_elena_study" }
            .compactMap { acct in
                guard let campus = SantaElenaCampus(rawValue: acct.campusId ?? "") else { return nil }
                return (acct.displayName, campus)
            }
    }

    private func messagesKey(for key: String) -> String {
        "facuedu_ios_msgs_\(key)"
    }

    private func loadMessagesForKey(_ key: String) -> [EphemeralMessage] {
        guard let data = UserDefaults.standard.data(forKey: messagesKey(for: key)),
              let decoded = try? JSONDecoder().decode([EphemeralMessage].self, from: data) else {
            return []
        }
        return decoded
    }

    private func saveMessagesForKey(_ key: String, messages: [EphemeralMessage]) {
        if let data = try? JSONEncoder().encode(messages) {
            UserDefaults.standard.set(data, forKey: messagesKey(for: key))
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
            ZStack {
                if vm.authMode == .unauthenticated {
                    AuthLandingView(vm: vm)
                } else {
                    ContentView(vm: vm)
                }

                if !vm.hasSelectedLanguage {
                    FirstLaunchLanguageOverlay(vm: vm)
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

struct FirstLaunchLanguageOverlay: View {
    @ObservedObject var vm: MessengerSessionViewModel

    var body: some View {
        ZStack {
            Color.black.opacity(0.72).ignoresSafeArea()
            VStack(spacing: 16) {
                Image(systemName: "globe")
                    .font(.system(size: 44))
                    .foregroundColor(Color(red: 0.0, green: 0.87, blue: 0.71))

                Text("Elegí tu idioma / Choose your language")
                    .font(.title3.bold())
                    .multilineTextAlignment(.center)

                Text("Seleccioná español o inglés para iniciar. Podés cambiarlo en Configuración.")
                    .font(.footnote)
                    .foregroundColor(.secondary)
                    .multilineTextAlignment(.center)

                Button {
                    vm.selectLanguage(.es)
                } label: {
                    Text("Español (Uruguay)")
                        .fontWeight(.bold)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.borderedProminent)
                .tint(Color(red: 0.0, green: 0.87, blue: 0.71))

                Button {
                    vm.selectLanguage(.en)
                } label: {
                    Text("English")
                        .fontWeight(.bold)
                        .frame(maxWidth: .infinity)
                        .padding(.vertical, 8)
                }
                .buttonStyle(.bordered)
            }
            .padding(24)
            .background(Color(red: 0.07, green: 0.11, blue: 0.16))
            .cornerRadius(24)
            .padding(.horizontal, 28)
        }
    }
}

enum AuthTabMode: Int, CaseIterable {
    case register = 0
    case login = 1
    case santaElena = 2
}

struct AuthLandingView: View {
    @ObservedObject var vm: MessengerSessionViewModel
    @State private var tabMode: AuthTabMode = .register
    @State private var accountName = ""
    @State private var password = ""
    @State private var studyName = ""
    @State private var selectedCampus: SantaElenaCampus?

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(spacing: 16) {
                    HStack {
                        Spacer()
                        Picker("Idioma", selection: Binding(
                            get: { vm.language },
                            set: { vm.selectLanguage($0) }
                        )) {
                            Text("ES").tag(AppLanguage.es)
                            Text("EN").tag(AppLanguage.en)
                        }
                        .pickerStyle(.segmented)
                        .frame(width: 110)
                    }
                    .padding(.horizontal, 20)

                    Image(systemName: "cloud.fill")
                        .font(.system(size: 52))
                        .foregroundColor(Color(red: 0.15, green: 0.52, blue: 0.82))

                    Text("Facuedu.uy Mennseger")
                        .font(.title.bold())

                    Text(vm.language == .en
                         ? "E2EE encrypted chats, Santa Elena Study Edition, and short 09X XXX XXX numbers."
                         : "Chats cifrados E2EE, Versión Estudio Colegio Santa Elena y números cortos 09X XXX XXX.")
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
                        Picker("Modo", selection: $tabMode) {
                            Text(vm.language == .en ? "New" : "Nueva").tag(AuthTabMode.register)
                            Text(vm.language == .en ? "Sign in" : "Entrar").tag(AuthTabMode.login)
                            Text("Santa Elena").tag(AuthTabMode.santaElena)
                        }
                        .pickerStyle(.segmented)

                        if tabMode == .santaElena {
                            if !vm.savedStudyAccounts.isEmpty {
                                ScrollView(.horizontal, showsIndicators: false) {
                                    HStack(spacing: 8) {
                                        ForEach(vm.savedStudyAccounts, id: \.name) { item in
                                            Button("\(item.name) · \(item.campus == .lagomar ? "Lagomar" : "Malvín")") {
                                                studyName = item.name
                                                selectedCampus = item.campus
                                            }
                                            .buttonStyle(.bordered)
                                            .font(.caption)
                                        }
                                    }
                                }
                            }

                            ForEach(SantaElenaCampus.allCases) { campus in
                                Button {
                                    selectedCampus = campus
                                } label: {
                                    HStack {
                                        Image(systemName: selectedCampus == campus ? "checkmark.circle.fill" : "mappin.circle")
                                        VStack(alignment: .leading) {
                                            Text(campus.label(vm.language)).font(.subheadline.bold())
                                            Text(campus.address(vm.language)).font(.caption2).foregroundColor(.secondary)
                                        }
                                        Spacer()
                                    }
                                    .padding(10)
                                    .background(selectedCampus == campus ? Color.teal.opacity(0.2) : Color.white.opacity(0.06))
                                    .cornerRadius(12)
                                }
                                .buttonStyle(.plain)
                            }

                            TextField(vm.language == .en ? "Your full name (no password)" : "Tu nombre (sin contraseña)", text: $studyName)
                                .textFieldStyle(.roundedBorder)
                                .autocorrectionDisabled()

                            Button {
                                vm.enterStudyAccount(rawName: studyName, campus: selectedCampus)
                            } label: {
                                Label(
                                    vm.language == .en ? "Enter Study Mode" : "Entrar al estudio",
                                    systemImage: "graduationcap.fill"
                                )
                                .fontWeight(.semibold)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(Color(red: 0.0, green: 0.87, blue: 0.71))
                        } else {
                            if tabMode == .login && !vm.savedAccountNames.isEmpty {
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

                            TextField(vm.language == .en ? "Username" : "Nombre de usuario", text: $accountName)
                                .textFieldStyle(.roundedBorder)
                                .autocorrectionDisabled()

                            SecureField(vm.language == .en ? "Password (min. 4 chars)" : "Contraseña (mín. 4 caracteres)", text: $password)
                                .textFieldStyle(.roundedBorder)

                            Button {
                                if tabMode == .register {
                                    vm.registerAccount(rawName: accountName, rawPassword: password)
                                } else {
                                    vm.loginAccount(rawName: accountName, rawPassword: password)
                                }
                                if vm.authMode == .savedAccount {
                                    password = ""
                                }
                            } label: {
                                Label(
                                    tabMode == .register
                                        ? (vm.language == .en ? "Create & save account" : "Crear y guardar cuenta")
                                        : (vm.language == .en ? "Sign in" : "Entrar a mi cuenta"),
                                    systemImage: tabMode == .register ? "person.badge.plus" : "key.fill"
                                )
                                .fontWeight(.semibold)
                                .frame(maxWidth: .infinity)
                                .padding(.vertical, 6)
                            }
                            .buttonStyle(.borderedProminent)
                            .tint(Color(red: 0.0, green: 0.87, blue: 0.71))
                        }

                        Button {
                            vm.enterGuestMode()
                        } label: {
                            Label(
                                vm.language == .en ? "Enter Trial Mode (Guest)" : "Entrar en Modo Prueba (Invitado)",
                                systemImage: "person.crop.circle"
                            )
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 6)
                        }
                        .buttonStyle(.bordered)
                    }
                    .padding(.horizontal, 24)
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
                    HStack {
                        Text(
                            vm.authMode == .guest
                                ? (vm.language == .en ? "Ephemeral Guest Mode" : "Modo Invitado Efímero")
                                : vm.authMode == .studyAccount
                                    ? "Santa Elena · \(vm.studyCampus?.label(vm.language) ?? "")"
                                    : "\(vm.displayName)"
                        )
                        .font(.caption.weight(.semibold))
                        .foregroundColor(Color(red: 0.0, green: 0.87, blue: 0.71))

                        Spacer()

                        Menu(vm.language == .en ? "EN" : "ES") {
                            Button("Español") { vm.selectLanguage(.es) }
                            Button("English") { vm.selectLanguage(.en) }
                        }
                        .font(.caption.bold())
                    }

                    Text("\(vm.displayName) · Tel: \(vm.phoneNumber) · FP: \(vm.fingerprint)")
                        .font(.caption2.monospaced())
                        .foregroundColor(.secondary)

                    if vm.authMode == .studyAccount, let campus = vm.studyCampus {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(SantaElenaTeacher.all.filter { $0.campus == campus }) { teacher in
                                    Button("\(teacher.name) (\(teacher.phoneNumber))") {
                                        vm.selectTeacher(teacher)
                                    }
                                    .buttonStyle(.bordered)
                                    .font(.caption2)
                                }
                            }
                        }

                        HStack(spacing: 8) {
                            ForEach(SantaElenaCampus.allCases) { c in
                                Button(c == .lagomar ? "Lagomar" : "Montevideo") {
                                    vm.switchCampus(c)
                                }
                                .buttonStyle(.bordered)
                                .font(.caption2)
                            }
                        }
                    }

                    HStack(spacing: 10) {
                        ShareLink(item: vm.shareUrl) {
                            Label(vm.language == .en ? "Share E2EE Key" : "Compartir clave E2EE", systemImage: "key.fill")
                                .font(.caption.weight(.semibold))
                        }
                        .buttonStyle(.borderedProminent)
                        .tint(Color(red: 0.0, green: 0.87, blue: 0.71))

                        Button(role: .destructive) {
                            vm.signOutOrWipe()
                        } label: {
                            Label(
                                vm.authMode == .guest
                                    ? (vm.language == .en ? "Wipe" : "Borrar")
                                    : (vm.language == .en ? "Sign out" : "Salir"),
                                systemImage: "trash.fill"
                            )
                            .font(.caption.weight(.semibold))
                        }
                        .buttonStyle(.bordered)
                    }

                    Divider()

                    HStack {
                        Toggle(
                            vm.language == .en ? "Push notifications" : "Notificaciones push de mensajes",
                            isOn: Binding(
                                get: { vm.pushNotificationsEnabled },
                                set: { vm.setPushNotificationsEnabled($0) }
                            )
                        )
                        .font(.caption)

                        Button(vm.language == .en ? "Test" : "Probar") {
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
                        if msg.isIncoming, let sender = msg.senderName {
                            Text(sender)
                                .font(.caption.bold())
                                .foregroundColor(Color(red: 0.0, green: 0.87, blue: 0.71))
                        }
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
                    TextField(vm.language == .en ? "Encrypted message..." : "Mensaje cifrado...", text: $draft)
                        .textFieldStyle(.roundedBorder)
                    Button(vm.language == .en ? "Send" : "Enviar") {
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
