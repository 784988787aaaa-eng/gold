package com.smartledger.activator.core

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64

/**
 * Pure Kotlin/JVM SLK1 ECDSA P-256 (secp256r1) license issuer & verifier.
 *
 * Single-source-of-truth parity with:
 * - `:app` `LicenseCrypto.kt` + `LicenseRepository.kt`
 * - `tools/license-activator/core.mjs`
 *
 * Issues FULL VERSION (LIFETIME) licenses ONLY.
 */
object LicenseProtocol {
    const val SLK1_PREFIX = "SLK1"
    const val PRODUCT_SMARTLEDGER = "SMARTLEDGER"
    const val DEFAULT_KID = "LOCAL2"
    const val TYPE_LOCAL = "LOCAL"
    const val PLAN_LIFETIME = "LIFETIME"

    private val KID_REGEX = Regex("^LOCAL[A-Z0-9_-]{1,24}$")
    private val INVISIBLE_CHARS_REGEX = Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2060\\u2066-\\u2069\\uFEFF]")
    private val SLK1_EMBEDDED_REGEX = Regex("SLK1\\.[A-Za-z0-9_-]+={0,2}\\.[A-Za-z0-9_-]+={0,2}")
    private val BASE64URL_SEGMENT_REGEX = Regex("^[A-Za-z0-9_-]+={0,2}$")
    private val LICENSE_DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd").withZone(ZoneOffset.UTC)
    private val secureRandom = SecureRandom()

    // NIST P-256 (secp256r1) domain parameters for deriving ECPublicKey from PKCS#8 ECPrivateKey
    private val P256_P = BigInteger("FFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFF", 16)
    private val P256_A = BigInteger("FFFFFFFF00000001000000000000000000000000FFFFFFFFFFFFFFFFFFFFFFFC", 16)
    private val P256_N = BigInteger("FFFFFFFF00000000FFFFFFFFFFFFFFFFBCE6FAADA7179E84F3B9CAC2FC632551", 16)
    private val P256_GX = BigInteger("6B17D1F2E12C4247F8BCE6E563A440F277037D812DEB33A0F4A13945D898C296", 16)
    private val P256_GY = BigInteger("4FE342E2FE1A7F9B8EE7EB4A7C0F9E162BCE33576B315ECECBB6406837BF51F5", 16)
    private val TWO = BigInteger.valueOf(2)
    private val THREE = BigInteger.valueOf(3)

    data class GeneratedKeyPair(
        val kid: String,
        val publicKeyPem: String,
        val privateKeyPem: String,
        val privateKeyPkcs8: ByteArray,
        val publicKeySpki: ByteArray,
        val fingerprint: String,
        val createdAt: Long
    ) {
        val keyringSnippet: String
            get() = formatKeyringEntry(kid, publicKeyPem)
    }

    data class IssuedLicenseResult(
        val token: String,
        val licenseId: String,
        val kid: String,
        val deviceCode: String,
        val plan: String,
        val issuedAt: Long
    )

    data class VerificationResult(
        val valid: Boolean,
        val errorMessage: String? = null,
        val licenseId: String? = null,
        val kid: String? = null,
        val product: String? = null,
        val type: String? = null,
        val plan: String? = null,
        val deviceCode: String? = null,
        val issuedAt: Long? = null,
        val trialEndsAt: Long? = null,
        val version: Int? = null,
        val matchedKeyKid: String? = null,
        val rawPayloadJson: String? = null
    )

    fun validateKid(rawKid: String): String {
        val clean = rawKid.trim().uppercase()
        require(KID_REGEX.matches(clean) && clean != "LOCAL1") {
            "معرّف المفتاح يجب أن يبدأ بـ LOCAL مثل LOCAL2 أو LOCAL3 (ويُمنع LOCAL1 القديم)"
        }
        return clean
    }

    fun generateKeyPair(kid: String = DEFAULT_KID, nowMs: Long = System.currentTimeMillis()): GeneratedKeyPair {
        val validKid = validateKid(kid)
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        val pair = gen.generateKeyPair()
        val pubSpki = pair.public.encoded
        val privPkcs8 = pair.private.encoded
        val pubPem = encodePem("PUBLIC KEY", pubSpki)
        val privPem = encodePem("PRIVATE KEY", privPkcs8)
        return GeneratedKeyPair(
            kid = validKid,
            publicKeyPem = pubPem,
            privateKeyPem = privPem,
            privateKeyPkcs8 = privPkcs8,
            publicKeySpki = pubSpki,
            fingerprint = computeFingerprint(pubSpki),
            createdAt = nowMs
        )
    }

    fun importPrivateKeyPem(kid: String, pem: String, nowMs: Long = System.currentTimeMillis()): GeneratedKeyPair {
        val validKid = validateKid(kid)
        val clean = pem.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("---") && !it.startsWith("#") }
            .joinToString("")
        require(clean.isNotEmpty()) { "ملف المفتاح الخاص فارغ أو غير صالح" }
        val pkcs8Bytes = runCatching { Base64.getDecoder().decode(clean) }
            .getOrElse { throw IllegalArgumentException("تعذر قراءة ترميز المفتاح الخاص") }
        val privKey = runCatching {
            KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8Bytes))
        }.getOrElse { throw IllegalArgumentException("المفتاح الخاص ليس بصيغة ECDSA P-256 PKCS#8 صالحة") }
        require(privKey is ECPrivateKey && privKey.params.curve.field.fieldSize == 256) {
            "المفتاح الخاص يجب أن يكون على منحنى P-256 (secp256r1)"
        }
        val pubKey = deriveEcPublicKey(privKey)
        val pubSpki = pubKey.encoded
        return GeneratedKeyPair(
            kid = validKid,
            publicKeyPem = encodePem("PUBLIC KEY", pubSpki),
            privateKeyPem = encodePem("PRIVATE KEY", privKey.encoded),
            privateKeyPkcs8 = privKey.encoded,
            publicKeySpki = pubSpki,
            fingerprint = computeFingerprint(pubSpki),
            createdAt = nowMs
        )
    }

    fun deriveEcPublicKey(privateKey: ECPrivateKey): ECPublicKey {
        val d = privateKey.s.mod(P256_N)
        require(d > BigInteger.ZERO) { "قيمة المفتاح الخاص غير صالحة" }
        val point = scalarMultiply(ECPoint(P256_GX, P256_GY), d)
        val params = AlgorithmParameters.getInstance("EC").apply {
            init(ECGenParameterSpec("secp256r1"))
        }.getParameterSpec(ECParameterSpec::class.java)
        val spec = ECPublicKeySpec(point, params)
        return KeyFactory.getInstance("EC").generatePublic(spec) as ECPublicKey
    }

    private fun scalarMultiply(point: ECPoint, scalar: BigInteger): ECPoint {
        var result: ECPoint = ECPoint.POINT_INFINITY
        var addend: ECPoint = point
        var k = scalar
        while (k > BigInteger.ZERO) {
            if (k.testBit(0)) {
                result = ecAdd(result, addend)
            }
            addend = ecDouble(addend)
            k = k.shiftRight(1)
        }
        return result
    }

    private fun ecDouble(p: ECPoint): ECPoint {
        if (p == ECPoint.POINT_INFINITY || p.affineY == BigInteger.ZERO) return ECPoint.POINT_INFINITY
        val x = p.affineX
        val y = p.affineY
        val num = THREE.multiply(x.modPow(TWO, P256_P)).add(P256_A).mod(P256_P)
        val den = TWO.multiply(y).mod(P256_P).modInverse(P256_P)
        val slope = num.multiply(den).mod(P256_P)
        val xr = slope.modPow(TWO, P256_P).subtract(TWO.multiply(x)).mod(P256_P)
        val yr = slope.multiply(x.subtract(xr)).subtract(y).mod(P256_P)
        return ECPoint(xr, yr)
    }

    private fun ecAdd(p: ECPoint, q: ECPoint): ECPoint {
        if (p == ECPoint.POINT_INFINITY) return q
        if (q == ECPoint.POINT_INFINITY) return p
        val x1 = p.affineX
        val y1 = p.affineY
        val x2 = q.affineX
        val y2 = q.affineY
        if (x1 == x2) {
            return if (y1 == y2) ecDouble(p) else ECPoint.POINT_INFINITY
        }
        val num = y2.subtract(y1).mod(P256_P)
        val den = x2.subtract(x1).mod(P256_P).modInverse(P256_P)
        val slope = num.multiply(den).mod(P256_P)
        val xr = slope.modPow(TWO, P256_P).subtract(x1).subtract(x2).mod(P256_P)
        val yr = slope.multiply(x1.subtract(xr)).subtract(y1).mod(P256_P)
        return ECPoint(xr, yr)
    }

    fun parsePrivateKeyPkcs8(pkcs8Bytes: ByteArray): PrivateKey {
        val privKey = KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(pkcs8Bytes))
        require(privKey is ECPrivateKey && privKey.params.curve.field.fieldSize == 256) {
            "المفتاح الخاص ليس من نوع ECDSA P-256"
        }
        return privKey
    }

    fun parsePublicKeyPem(pem: String): PublicKey {
        val clean = pem.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("---") && !it.startsWith("#") }
            .joinToString("")
        require(clean.isNotEmpty()) { "المفتاح العام فارغ" }
        val spki = runCatching { Base64.getDecoder().decode(clean) }
            .getOrElse { throw IllegalArgumentException("تنسيق المفتاح العام غير صالح") }
        val key = runCatching {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
        }.getOrElse { throw IllegalArgumentException("المفتاح العام ليس بصيغة ECDSA P-256 صالحة") }
        require(key is ECPublicKey && key.params.curve.field.fieldSize == 256) {
            "المفتاح العام يجب أن يكون على منحنى P-256"
        }
        return key
    }

    fun computeFingerprint(spkiBytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(spkiBytes)
            .joinToString("") { "%02X".format(it) }
            .take(16)

    fun formatKeyringEntry(kid: String, publicKeyPem: String): String =
        "# kid: ${validateKid(kid)}\n${publicKeyPem.trim()}\n"

    fun formatCombinedKeyring(entries: List<Pair<String, String>>): String =
        entries.joinToString("\n") { (kid, pubPem) -> formatKeyringEntry(kid, pubPem) }

    fun encodePem(label: String, derBytes: ByteArray): String {
        val b64 = Base64.getEncoder().encodeToString(derBytes)
        val lines = b64.chunked(64).joinToString("\n")
        return "-----BEGIN $label-----\n$lines\n-----END $label-----\n"
    }

    fun generateLicenseId(nowMs: Long = System.currentTimeMillis()): String {
        val day = LICENSE_DATE_FMT.format(Instant.ofEpochMilli(nowMs))
        val rnd = ByteArray(3).also(secureRandom::nextBytes)
        val hex = rnd.joinToString("") { "%02X".format(it) }
        return "LIC-$day-$hex"
    }

    fun sanitizeToken(rawToken: String): String {
        var cleaned = rawToken
            .replace(INVISIBLE_CHARS_REGEX, "")
            .trim()
            .trim('"', '\'', '«', '»', '`', '*')
            .trim()
        val embedded = SLK1_EMBEDDED_REGEX.find(cleaned)
        if (embedded != null) return embedded.value
        if (cleaned.startsWith("$SLK1_PREFIX.")) {
            cleaned = cleaned.replace(Regex("\\s+"), "")
        }
        return cleaned
    }

    /**
     * Issues a signed FULL VERSION (LIFETIME) SLK1 token and performs mandatory immediate self-verification.
     */
    fun issueFullVersionToken(
        privateKey: PrivateKey,
        publicKey: PublicKey,
        kid: String,
        deviceCode: String,
        licenseId: String = generateLicenseId(),
        issuedAtMs: Long = System.currentTimeMillis()
    ): IssuedLicenseResult {
        val validKid = validateKid(kid)
        val normalizedDevice = DeviceCodeValidator.normalize(deviceCode)
        require(DeviceCodeValidator.isValid(normalizedDevice)) {
            "رمز الجهاز غير صالح أو يحتوي على خطأ إملائي (فشل فحص رقم التحقق)"
        }
        val cleanLicenseId = licenseId.trim()
        require(cleanLicenseId.isNotBlank()) { "معرّف الترخيص مطلوب" }

        val payload = JSONObject()
            .put("v", 1)
            .put("kid", validKid)
            .put("product", PRODUCT_SMARTLEDGER)
            .put("type", TYPE_LOCAL)
            .put("licenseId", cleanLicenseId)
            .put("deviceCode", normalizedDevice)
            .put("plan", PLAN_LIFETIME)
            .put("iat", issuedAtMs)

        val payloadB64 = b64UrlEncode(payload.toString().toByteArray(Charsets.UTF_8))
        val signingInput = "$SLK1_PREFIX.$payloadB64"

        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey, secureRandom)
        signer.update(signingInput.toByteArray(Charsets.UTF_8))
        val derSig = signer.sign()
        val p1363Sig = derToP1363(derSig)
        require(p1363Sig.size == 64) { "فشل إنشاء التوقيع الرقمي" }

        val token = "$signingInput.${b64UrlEncode(p1363Sig)}"

        // Mandatory immediate self-verification before returning token to owner
        val check = verifyToken(
            rawToken = token,
            keyring = mapOf(validKid to publicKey),
            expectedDeviceCode = normalizedDevice
        )
        check(check.valid && check.plan == PLAN_LIFETIME && check.deviceCode == normalizedDevice) {
            "فشل التحقق الذاتي من رمز التفعيل المولّد: ${check.errorMessage ?: "خطأ غير معروف"}"
        }

        return IssuedLicenseResult(
            token = token,
            licenseId = cleanLicenseId,
            kid = validKid,
            deviceCode = normalizedDevice,
            plan = PLAN_LIFETIME,
            issuedAt = issuedAtMs
        )
    }

    fun verifyToken(
        rawToken: String,
        keyring: Map<String, PublicKey>,
        expectedDeviceCode: String? = null
    ): VerificationResult {
        val token = sanitizeToken(rawToken)
        if (token.isBlank()) {
            return VerificationResult(valid = false, errorMessage = "يرجى لصق رمز التفعيل أو استيراد ملف .slic")
        }
        val parts = token.split('.')
        if (parts.size != 3 || parts[0] != SLK1_PREFIX || parts.any { it.isBlank() }) {
            return VerificationResult(valid = false, errorMessage = "صيغة رمز التفعيل غير مكتملة أو منسوخة بشكل ناقص")
        }
        if (!BASE64URL_SEGMENT_REGEX.matches(parts[1]) || !BASE64URL_SEGMENT_REGEX.matches(parts[2])) {
            return VerificationResult(valid = false, errorMessage = "الرمز يحتوي على رموز تالفة أو أحرف غير صالحة")
        }

        val bodyBytes = runCatching { b64UrlDecode(parts[1]) }.getOrElse {
            return VerificationResult(valid = false, errorMessage = "تعذر قراءة محتوى رمز التفعيل")
        }
        val sigBytes = runCatching { b64UrlDecode(parts[2]) }.getOrElse {
            return VerificationResult(valid = false, errorMessage = "تعذر قراءة التوقيع الرقمي")
        }
        val json = runCatching { JSONObject(String(bodyBytes, Charsets.UTF_8)) }.getOrElse {
            return VerificationResult(valid = false, errorMessage = "بيانات رمز التفعيل غير صالحة أو تالفة")
        }

        val kid = json.optString("kid").trim().ifBlank { DEFAULT_KID }.uppercase()
        val version = json.optInt("v", 0).takeIf { it > 0 }
        val licenseId = json.optString("licenseId").takeIf { it.isNotBlank() }
        val product = json.optString("product").takeIf { it.isNotBlank() }
        val type = json.optString("type").trim().uppercase().takeIf { it.isNotBlank() }
        val plan = json.optString("plan").trim().uppercase().takeIf { it.isNotBlank() }
        val deviceCode = json.optString("deviceCode").takeIf { it.isNotBlank() }?.let(DeviceCodeValidator::normalize)
        val iat = json.optLong("iat", 0L).takeIf { it > 0L }
        val trialEndsAt = json.optLong("trialEndsAt", 0L).takeIf { it > 0L }

        fun fail(msg: String) = VerificationResult(
            valid = false,
            errorMessage = msg,
            licenseId = licenseId,
            kid = kid,
            product = product,
            type = type,
            plan = plan,
            deviceCode = deviceCode,
            issuedAt = iat,
            trialEndsAt = trialEndsAt,
            version = version,
            rawPayloadJson = json.toString(2)
        )

        if (!KID_REGEX.matches(kid) || kid == "LOCAL1") {
            return fail("معرّف مفتاح التوقيع غير مدعوم ($kid)")
        }

        val pubKey = keyring[kid]
            ?: return fail("لا يوجد مفتاح عام مطابق للمعرّف ($kid) ضمن المفاتيح المحفوظة")

        val derSig = runCatching { toDerEcdsaSignature(sigBytes) }.getOrElse {
            return fail("بنية التوقيع الرقمي تالفة أو ناقصة")
        }

        val sigOk = runCatching {
            val verifier = Signature.getInstance("SHA256withECDSA")
            verifier.initVerify(pubKey)
            verifier.update("${parts[0]}.${parts[1]}".toByteArray(Charsets.UTF_8))
            verifier.verify(derSig)
        }.getOrDefault(false)

        if (!sigOk) {
            return fail("التوقيع غير مطابق للمفتاح العام ($kid) — تم تعديل الرمز أو وُقِّع بمفتاح مختلف")
        }
        if (product != PRODUCT_SMARTLEDGER) {
            return fail("الرمز يخص منتجاً آخر غير «الدفتر الذكي»")
        }
        if (type != TYPE_LOCAL) {
            return fail("نوع الترخيص لا يطابق صيغة التفعيل المحلي")
        }
        if (version == null || licenseId == null || iat == null) {
            return fail("بعض الحقول الأساسية ناقصة في رمز التفعيل")
        }
        if (deviceCode == null || !DeviceCodeValidator.isValid(deviceCode)) {
            return fail("رمز الجهاز الموجود داخل التفعيل غير صالح")
        }
        if (!expectedDeviceCode.isNullOrBlank()) {
            val normExpected = DeviceCodeValidator.normalize(expectedDeviceCode)
            if (normExpected != deviceCode) {
                return fail("الرمز سليم لكنه مخصص لجهاز آخر ($deviceCode) وليس ($normExpected)")
            }
        }
        if (plan != PLAN_LIFETIME && plan != "TRIAL") {
            return fail("نوع الخطة داخل الرمز غير معروف")
        }

        return VerificationResult(
            valid = true,
            licenseId = licenseId,
            kid = kid,
            product = product,
            type = type,
            plan = plan,
            deviceCode = deviceCode,
            issuedAt = iat,
            trialEndsAt = trialEndsAt,
            version = version,
            matchedKeyKid = kid,
            rawPayloadJson = json.toString(2)
        )
    }

    fun formatWhatsAppMessage(
        token: String,
        deviceCode: String,
        customerName: String = ""
    ): String {
        val greeting = if (customerName.trim().isNotEmpty()) {
            "مرحباً ${customerName.trim()}،"
        } else {
            "مرحباً بك،"
        }
        val cleanDevice = WesternDigits.normalize(DeviceCodeValidator.normalize(deviceCode))
        return listOf(
            greeting,
            "تم تفعيل النسخة الكاملة (مدى الحياة) من تطبيق «الدفتر الذكي» بنجاح.",
            "رمز الجهاز: $cleanDevice",
            "",
            "انسخ هذه الرسالة كما هي والصقها في شاشة «تفعيل النسخة الكاملة» داخل التطبيق:",
            token
        ).joinToString("\n")
    }

    fun b64UrlEncode(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun b64UrlDecode(segment: String): ByteArray {
        val clean = segment.trim().trimEnd('=')
        return Base64.getUrlDecoder().decode(clean)
    }

    fun derToP1363(der: ByteArray): ByteArray {
        require(der.isNotEmpty() && der[0] == 0x30.toByte()) { "Invalid DER signature" }
        var offset = 2
        if ((der[1].toInt() and 0x80) != 0) {
            offset = 2 + (der[1].toInt() and 0x7F)
        }
        require(der[offset] == 0x02.toByte()) { "Invalid DER r marker" }
        val rLen = der[offset + 1].toInt() and 0xFF
        val rStart = offset + 2
        val rBytes = der.copyOfRange(rStart, rStart + rLen)

        val sOffset = rStart + rLen
        require(der[sOffset] == 0x02.toByte()) { "Invalid DER s marker" }
        val sLen = der[sOffset + 1].toInt() and 0xFF
        val sStart = sOffset + 2
        val sBytes = der.copyOfRange(sStart, sStart + sLen)

        val out = ByteArray(64)
        copyFixed32(rBytes, out, 0)
        copyFixed32(sBytes, out, 32)
        return out
    }

    private fun copyFixed32(src: ByteArray, dst: ByteArray, dstOffset: Int) {
        val clean = if (src.size > 32 && src[0].toInt() == 0) src.copyOfRange(src.size - 32, src.size) else src
        require(clean.size <= 32) { "ECDSA integer overflow" }
        val start = dstOffset + (32 - clean.size)
        System.arraycopy(clean, 0, dst, start, clean.size)
    }

    private fun toDerEcdsaSignature(sig: ByteArray): ByteArray {
        if (sig.size == 64) {
            val r = sig.copyOfRange(0, 32)
            val s = sig.copyOfRange(32, 64)
            require(r.any { it.toInt() != 0 } && s.any { it.toInt() != 0 }) { "Zero ECDSA signature" }
            val rDer = unsignedBigIntToDerBytes(r)
            val sDer = unsignedBigIntToDerBytes(s)
            val bodyLen = 2 + rDer.size + 2 + sDer.size
            val out = ByteArrayOutputStream(bodyLen + 4)
            out.write(0x30)
            if (bodyLen >= 128) out.write(0x81)
            out.write(bodyLen)
            out.write(0x02); out.write(rDer.size); out.write(rDer)
            out.write(0x02); out.write(sDer.size); out.write(sDer)
            return out.toByteArray()
        }
        if (sig.size >= 8 && sig[0] == 0x30.toByte()) {
            return sig
        }
        throw IllegalArgumentException("Invalid ECDSA signature length")
    }

    private fun unsignedBigIntToDerBytes(bytes: ByteArray): ByteArray {
        var start = 0
        while (start < bytes.size - 1 && bytes[start].toInt() == 0) start++
        val slice = bytes.copyOfRange(start, bytes.size)
        return if ((slice[0].toInt() and 0x80) != 0) byteArrayOf(0x00) + slice else slice
    }
}
