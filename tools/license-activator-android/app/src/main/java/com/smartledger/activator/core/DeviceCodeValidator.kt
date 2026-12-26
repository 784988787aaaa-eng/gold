package com.smartledger.activator.core

/**
 * Pure Kotlin device code validator with 100% parity to `:app`'s `DeviceIdentity.kt`
 * and `tools/license-activator/core.mjs`.
 */
object DeviceCodeValidator {
    const val ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val DEVICE_CODE_REGEX = Regex("^SLD-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$")
    private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\u2066-\\u2069\\uFEFF]")
    private val EMBEDDED_CODE_REGEX = Regex("SLD[-\\s]*[A-HJ-NP-Z2-9]{4}[-\\s]*[A-HJ-NP-Z2-9]{4}[-\\s]*[A-HJ-NP-Z2-9]{4}", RegexOption.IGNORE_CASE)

    fun normalize(raw: String): String {
        val cleaned = raw
            .replace(INVISIBLE_CHARS_REGEX, "")
            .trim()
            .replace(Regex("\\s+"), "")
            .uppercase()
        if (DEVICE_CODE_REGEX.matches(cleaned)) return cleaned

        // Also gracefully accept a pasted code extracted from a WhatsApp message
        val match = EMBEDDED_CODE_REGEX.find(raw.replace(INVISIBLE_CHARS_REGEX, ""))
        if (match != null) {
            val compact = match.value.replace(Regex("[\\s-]"), "").uppercase()
            if (compact.startsWith("SLD") && compact.length == 15) {
                val body = compact.substring(3)
                return "SLD-${body.substring(0, 4)}-${body.substring(4, 8)}-${body.substring(8, 12)}"
            }
        }
        return cleaned
    }

    fun computeCheckCharacter(elevenChars: String): Char {
        require(elevenChars.length == 11) { "يجب أن يتكون رمز الجهاز الأساسي من 11 حرفاً" }
        val modulus = ALPHABET.length // 32
        var factor = 2
        var sum = 0
        for (i in elevenChars.length - 1 downTo 0) {
            val codePoint = ALPHABET.indexOf(elevenChars[i])
            require(codePoint >= 0) { "حرف غير صالح في رمز الجهاز: ${elevenChars[i]}" }
            var addend = factor * codePoint
            factor = if (factor == 2) 1 else 2
            addend = (addend / modulus) + (addend % modulus)
            sum += addend
        }
        val remainder = sum % modulus
        val checkCodePoint = (modulus - remainder) % modulus
        return ALPHABET[checkCodePoint]
    }

    fun isValid(raw: String): Boolean {
        val normalized = normalize(raw)
        if (!DEVICE_CODE_REGEX.matches(normalized)) return false
        val body = normalized.removePrefix("SLD-").replace("-", "")
        if (body.length != 12) return false
        val expected = runCatching { computeCheckCharacter(body.substring(0, 11)) }.getOrNull() ?: return false
        return body[11] == expected
    }

    fun formatFromDigest(digest: ByteArray): String {
        require(digest.size >= 7) { "Digest must be at least 7 bytes" }
        val chars = StringBuilder(11)
        var bitBuffer = 0
        var bitsInBuffer = 0
        var byteIndex = 0
        while (chars.length < 11) {
            while (bitsInBuffer < 5) {
                val nextByte = digest[byteIndex++].toInt() and 0xFF
                bitBuffer = (bitBuffer shl 8) or nextByte
                bitsInBuffer += 8
            }
            val shift = bitsInBuffer - 5
            val index = (bitBuffer ushr shift) and 0x1F
            bitsInBuffer -= 5
            bitBuffer = bitBuffer and ((1 shl bitsInBuffer) - 1)
            chars.append(ALPHABET[index])
        }
        val eleven = chars.toString()
        val full = eleven + computeCheckCharacter(eleven)
        return "SLD-${full.substring(0, 4)}-${full.substring(4, 8)}-${full.substring(8, 12)}"
    }
}
