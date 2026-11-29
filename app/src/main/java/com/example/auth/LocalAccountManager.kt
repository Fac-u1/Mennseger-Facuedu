package com.example.auth

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class LocalAccountSession(
    val uid: String,
    val displayName: String,
    val createdAtMillis: Long
)

private data class StoredLocalAccount(
    val uid: String,
    val normalizedName: String,
    val displayName: String,
    val saltBase64: String,
    val passwordHashBase64: String,
    val hashAlgo: String,
    val iterations: Int,
    val createdAtMillis: Long
)

object LocalAccountManager {
    private const val ACCOUNTS_FILE_NAME = "facuedu_accounts.json"
    private const val PREFS_NAME = "facuedu_local_auth"
    private const val KEY_ACTIVE_UID = "active_uid"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val SALT_BYTES = 16
    private const val KEY_BITS = 256

    private val lock = Any()
    private val secureRandom = SecureRandom()
    private val _activeSession = MutableStateFlow<LocalAccountSession?>(null)
    private val _savedAccountNames = MutableStateFlow<List<String>>(emptyList())

    @Volatile
    private var initialized = false

    fun activeSessionFlow(context: Context): StateFlow<LocalAccountSession?> {
        ensureInitialized(context)
        return _activeSession.asStateFlow()
    }

    fun savedAccountNamesFlow(context: Context): StateFlow<List<String>> {
        ensureInitialized(context)
        return _savedAccountNames.asStateFlow()
    }

    fun ensureInitialized(context: Context) {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            if (initialized) return
            val accounts = readAccountsLocked(appContext)
            _savedAccountNames.value = accounts.map { it.displayName }
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val activeUid = prefs.getString(KEY_ACTIVE_UID, null)
            val matched = if (!activeUid.isNullOrBlank()) {
                accounts.firstOrNull { it.uid == activeUid }
            } else {
                null
            }
            _activeSession.value = matched?.toSession()
            initialized = true
        }
    }

    fun registerAccount(
        context: Context,
        rawName: String,
        rawPassword: String
    ): Result<LocalAccountSession> = runCatching {
        val appContext = context.applicationContext ?: context
        val displayName = rawName.trim()
        require(displayName.length in 2..50) {
            "Ingresá un nombre de entre 2 y 50 caracteres."
        }
        require(rawPassword.length in 4..128) {
            "La contraseña debe tener entre 4 y 128 caracteres."
        }

        val normalized = normalizeName(displayName)
        synchronized(lock) {
            ensureInitialized(appContext)
            val accounts = readAccountsLocked(appContext).toMutableList()
            if (accounts.any { it.normalizedName == normalized }) {
                throw IllegalArgumentException(
                    "Ya existe una cuenta guardada con ese nombre. Cambiá a Iniciar sesión."
                )
            }

            val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
            val (hashBytes, algo) = hashPassword(rawPassword.toCharArray(), salt, PBKDF2_ITERATIONS)
            val now = System.currentTimeMillis()
            val uid = "acct_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            val created = StoredLocalAccount(
                uid = uid,
                normalizedName = normalized,
                displayName = displayName,
                saltBase64 = encodeBase64(salt),
                passwordHashBase64 = encodeBase64(hashBytes),
                hashAlgo = algo,
                iterations = PBKDF2_ITERATIONS,
                createdAtMillis = now
            )

            accounts.add(0, created)
            writeAccountsLocked(appContext, accounts)

            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ACTIVE_UID, created.uid)
                .apply()

            val session = created.toSession()
            _savedAccountNames.value = accounts.map { it.displayName }
            _activeSession.value = session
            session
        }
    }

    fun loginAccount(
        context: Context,
        rawName: String,
        rawPassword: String
    ): Result<LocalAccountSession> = runCatching {
        val appContext = context.applicationContext ?: context
        val displayName = rawName.trim()
        require(displayName.isNotEmpty()) { "Ingresá tu nombre de cuenta." }
        require(rawPassword.isNotEmpty()) { "Ingresá tu contraseña." }

        val normalized = normalizeName(displayName)
        synchronized(lock) {
            ensureInitialized(appContext)
            val accounts = readAccountsLocked(appContext)
            val target = accounts.firstOrNull { it.normalizedName == normalized }
                ?: throw IllegalArgumentException(
                    "No encontramos una cuenta con ese nombre. Creá una en 'Nueva cuenta'."
                )

            val salt = decodeBase64(target.saltBase64)
            val expectedHash = decodeBase64(target.passwordHashBase64)
            val (actualHash, _) = hashPassword(
                rawPassword.toCharArray(),
                salt,
                target.iterations
            )

            if (!MessageDigest.isEqual(expectedHash, actualHash)) {
                throw IllegalArgumentException("Contraseña incorrecta.")
            }

            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_ACTIVE_UID, target.uid)
                .apply()

            val session = target.toSession()
            _activeSession.value = session
            session
        }
    }

    fun logout(context: Context) {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            ensureInitialized(appContext)
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .remove(KEY_ACTIVE_UID)
                .apply()
            _activeSession.value = null
        }
    }

    fun listSavedAccountNames(context: Context): List<String> {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            ensureInitialized(appContext)
            return _savedAccountNames.value
        }
    }

    internal fun resetForTest(context: Context) {
        val appContext = context.applicationContext ?: context
        synchronized(lock) {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .apply()
            val file = File(appContext.filesDir, ACCOUNTS_FILE_NAME)
            if (file.exists()) {
                file.delete()
            }
            val accountsDir = File(appContext.filesDir, "accounts")
            if (accountsDir.exists()) {
                accountsDir.deleteRecursively()
            }
            _activeSession.value = null
            _savedAccountNames.value = emptyList()
            initialized = false
        }
    }

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase(Locale.ROOT)

    private fun StoredLocalAccount.toSession(): LocalAccountSession =
        LocalAccountSession(
            uid = uid,
            displayName = displayName,
            createdAtMillis = createdAtMillis
        )

    private fun readAccountsLocked(context: Context): List<StoredLocalAccount> {
        val file = File(context.filesDir, ACCOUNTS_FILE_NAME)
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val uid = obj.optString("uid")
                    val normalizedName = obj.optString("normalizedName")
                    val displayName = obj.optString("displayName")
                    val saltBase64 = obj.optString("saltBase64")
                    val passwordHashBase64 = obj.optString("passwordHashBase64")
                    if (uid.isBlank() || normalizedName.isBlank() || saltBase64.isBlank() || passwordHashBase64.isBlank()) {
                        continue
                    }
                    add(
                        StoredLocalAccount(
                            uid = uid,
                            normalizedName = normalizedName,
                            displayName = displayName.ifBlank { normalizedName },
                            saltBase64 = saltBase64,
                            passwordHashBase64 = passwordHashBase64,
                            hashAlgo = obj.optString("hashAlgo", "PBKDF2WithHmacSHA256"),
                            iterations = obj.optInt("iterations", PBKDF2_ITERATIONS).coerceAtLeast(10_000),
                            createdAtMillis = obj.optLong("createdAtMillis", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeAccountsLocked(context: Context, accounts: List<StoredLocalAccount>) {
        val array = JSONArray()
        accounts.forEach { account ->
            array.put(
                JSONObject().apply {
                    put("uid", account.uid)
                    put("normalizedName", account.normalizedName)
                    put("displayName", account.displayName)
                    put("saltBase64", account.saltBase64)
                    put("passwordHashBase64", account.passwordHashBase64)
                    put("hashAlgo", account.hashAlgo)
                    put("iterations", account.iterations)
                    put("createdAtMillis", account.createdAtMillis)
                }
            )
        }
        val target = File(context.filesDir, ACCOUNTS_FILE_NAME)
        val tmp = File(context.filesDir, "$ACCOUNTS_FILE_NAME.tmp")
        tmp.writeText(array.toString())
        if (!tmp.renameTo(target)) {
            target.writeText(array.toString())
            tmp.delete()
        }
    }

    private fun hashPassword(
        passwordChars: CharArray,
        salt: ByteArray,
        iterations: Int
    ): Pair<ByteArray, String> {
        val spec = PBEKeySpec(passwordChars, salt, iterations, KEY_BITS)
        return try {
            val skf = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            skf.generateSecret(spec).encoded to "PBKDF2WithHmacSHA256"
        } catch (_: Exception) {
            pbkdf2HmacSha256Fallback(passwordChars, salt, iterations, KEY_BITS / 8) to "PBKDF2WithHmacSHA256"
        } finally {
            spec.clearPassword()
            passwordChars.fill('\u0000')
        }
    }

    private fun pbkdf2HmacSha256Fallback(
        passwordChars: CharArray,
        salt: ByteArray,
        iterations: Int,
        dkLen: Int
    ): ByteArray {
        val passwordBytes = String(passwordChars).toByteArray(Charsets.UTF_8)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(passwordBytes, "HmacSHA256"))
        passwordBytes.fill(0)

        val hLen = mac.macLength
        val blocks = (dkLen + hLen - 1) / hLen
        val output = ByteArray(blocks * hLen)

        for (block in 1..blocks) {
            val blockInput = ByteArray(salt.size + 4)
            System.arraycopy(salt, 0, blockInput, 0, salt.size)
            blockInput[salt.size] = ((block ushr 24) and 0xff).toByte()
            blockInput[salt.size + 1] = ((block ushr 16) and 0xff).toByte()
            blockInput[salt.size + 2] = ((block ushr 8) and 0xff).toByte()
            blockInput[salt.size + 3] = (block and 0xff).toByte()

            var u = mac.doFinal(blockInput)
            val t = u.copyOf()
            for (i in 2..iterations) {
                u = mac.doFinal(u)
                for (j in t.indices) {
                    t[j] = (t[j].toInt() xor u[j].toInt()).toByte()
                }
            }
            System.arraycopy(t, 0, output, (block - 1) * hLen, hLen)
        }
        return output.copyOf(dkLen)
    }

    private fun encodeBase64(bytes: ByteArray): String =
        android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)

    private fun decodeBase64(encoded: String): ByteArray =
        android.util.Base64.decode(encoded, android.util.Base64.NO_WRAP)
}
