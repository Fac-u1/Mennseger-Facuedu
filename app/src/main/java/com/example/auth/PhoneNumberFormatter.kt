package com.example.auth

import java.security.MessageDigest
import java.security.SecureRandom

object PhoneNumberFormatter {
    private val secureRandom = SecureRandom()
    private val prefixes = charArrayOf('1', '2', '3', '4', '5', '6', '7', '8', '9')

    fun formatDigits(digits: String): String {
        val clean = digits.filter { it.isDigit() }
        if (clean.length != 9) return clean
        return "${clean.substring(0, 3)} ${clean.substring(3, 6)} ${clean.substring(6, 9)}"
    }

    fun digitsOnly(raw: String?): String =
        raw.orEmpty().filter { it.isDigit() }

    /**
     * Parses inputs like "098 222 456", "098222456", "098-222-456", "+598 98 222 456", or "98 222 456"
     * into standard Uruguayan short WhatsApp-style "09X XXX XXX" format, or returns null if invalid.
     */
    fun normalizeShortNumberOrNull(raw: String?): String? {
        var digits = digitsOnly(raw)
        if (digits.startsWith("598") && digits.length == 11) {
            digits = "0${digits.substring(3)}"
        } else if (digits.length == 8 && digits.startsWith("9")) {
            digits = "0$digits"
        }
        if (digits.length != 9 || !digits.startsWith("09") || digits[2] == '0') {
            return null
        }
        return formatDigits(digits)
    }

    fun isValidShortNumber(raw: String?): Boolean = normalizeShortNumberOrNull(raw) != null

    /**
     * Derives a stable, deterministic "09X XXX XXX" number from an arbitrary internal UID.
     */
    fun deriveShortNumber(seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(seed.trim().ifBlank { "facuedu" }.toByteArray(Charsets.UTF_8))
        val prefixDigit = prefixes[(digest[0].toInt() and 0xFF) % prefixes.size]
        val d1 = (digest[1].toInt() and 0xFF) % 10
        val d2 = (digest[2].toInt() and 0xFF) % 10
        val d3 = (digest[3].toInt() and 0xFF) % 10
        val d4 = (digest[4].toInt() and 0xFF) % 10
        val d5 = (digest[5].toInt() and 0xFF) % 10
        val d6 = (digest[6].toInt() and 0xFF) % 10
        return "09$prefixDigit $d1$d2$d3 $d4$d5$d6"
    }

    fun generateRandomShortNumber(existingFormatted: Set<String> = emptySet()): String {
        val existingDigits = existingFormatted.map { digitsOnly(it) }.toSet()
        repeat(32) {
            val thirdDigit = listOf('8', '9', '4', '2', '1', '5', '6', '7', '3')[secureRandom.nextInt(9)]
            val blockA = "%03d".format(secureRandom.nextInt(1000))
            val blockB = "%03d".format(secureRandom.nextInt(1000))
            val candidate = "09$thirdDigit $blockA $blockB"
            if (digitsOnly(candidate) !in existingDigits) {
                return candidate
            }
        }
        return "098 ${100 + secureRandom.nextInt(900)} ${100 + secureRandom.nextInt(900)}"
    }

    fun displayNumber(uid: String, explicitPhone: String?): String =
        normalizeShortNumberOrNull(explicitPhone) ?: deriveShortNumber(uid)
}
