package com.fanzhh.screenport.data

import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R
import net.i2p.crypto.eddsa.EdDSAEngine
import net.i2p.crypto.eddsa.EdDSAPrivateKey
import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPrivateKeySpec
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec
import java.security.MessageDigest

data class VerifiedLicense(
    val licenseId: String,
    val tierCode: String,
) {
    val tierLabel: String
        get() = when (tierCode) {
            "E" -> I18n.t(R.string.license_tier_early, "早鸟永久买断")
            "F" -> I18n.t(R.string.license_tier_founder, "创始永久买断")
            else -> I18n.t(R.string.license_tier_standard, "永久买断")
        }
}

sealed interface LicenseStatus {
    val canConnect: Boolean

    data class Licensed(val license: VerifiedLicense) : LicenseStatus {
        override val canConnect: Boolean = true
    }

    data object TrialNotStarted : LicenseStatus {
        override val canConnect: Boolean = true
    }

    data class TrialActive(
        val daysLeft: Int,
        val expiresAtMillis: Long,
    ) : LicenseStatus {
        override val canConnect: Boolean = true
    }

    data class TrialExpired(val startedAtMillis: Long) : LicenseStatus {
        override val canConnect: Boolean = false
    }
}

/**
 * Pure offline Ed25519 license verification and 7-day trial state evaluation.
 *
 * Key format: `GP1-<BASE32_PAYLOAD>-<BASE32_ED25519_SIG>`
 * Payload UTF-8: `1|<licenseId>|<tierCode>` (e.g. `1|GP260001|E`)
 */
object LicenseVerifier {
    internal const val PRODUCTION_PUBLIC_KEY_HEX =
        "d4425291fa811246a10f3535b546442e6e03b76f94cb519649a580e81bb105f0"

    internal const val TRIAL_DURATION_DAYS = 14
    internal const val TRIAL_DURATION_MS = TRIAL_DURATION_DAYS * 24L * 60 * 60 * 1000L
    internal const val CLOCK_ROLLBACK_TOLERANCE_MS = 2L * 60 * 60 * 1000L

    private const val PREFIX = "GP1"
    private val SIGN_DOMAIN = "GLASSPORT-LIC-V1:".toByteArray(Charsets.US_ASCII)
    private val ED25519_SPEC = EdDSANamedCurveTable.getByName("Ed25519")
    private const val BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun verify(
        rawCode: String,
        publicKeyHex: String = PRODUCTION_PUBLIC_KEY_HEX,
    ): VerifiedLicense? {
        val cleaned = rawCode.trim().replace(Regex("\\s+"), "").uppercase()
        val parts = cleaned.split('-')
        if (parts.size != 3 || parts[0] != PREFIX) return null
        val payloadBytes = base32Decode(parts[1]) ?: return null
        val sigBytes = base32Decode(parts[2]) ?: return null
        if (payloadBytes.isEmpty() || sigBytes.size != 64) return null

        val pubKeyBytes = hexToBytes(publicKeyHex) ?: return null
        if (pubKeyBytes.size != 32) return null

        val validSignature = runCatching {
            val pubKey = EdDSAPublicKey(EdDSAPublicKeySpec(pubKeyBytes, ED25519_SPEC))
            val engine = EdDSAEngine(MessageDigest.getInstance(ED25519_SPEC.hashAlgorithm))
            engine.initVerify(pubKey)
            engine.update(SIGN_DOMAIN)
            engine.update(payloadBytes)
            engine.verify(sigBytes)
        }.getOrDefault(false)
        if (!validSignature) return null

        val payload = String(payloadBytes, Charsets.UTF_8)
        val fields = payload.split('|')
        if (fields.size != 3 || fields[0] != "1") return null
        val licenseId = fields[1].trim()
        val tierCode = fields[2].trim()
        if (licenseId.isEmpty() || licenseId.length > 40 || tierCode.isEmpty()) return null
        return VerifiedLicense(licenseId = licenseId, tierCode = tierCode)
    }

    internal fun sign(
        licenseId: String,
        tierCode: String,
        privateSeed: ByteArray,
    ): String {
        require(privateSeed.size == 32) { "Ed25519 seed must be 32 bytes" }
        val payloadBytes = "1|$licenseId|$tierCode".toByteArray(Charsets.UTF_8)
        val privKey = EdDSAPrivateKey(EdDSAPrivateKeySpec(privateSeed, ED25519_SPEC))
        val engine = EdDSAEngine(MessageDigest.getInstance(ED25519_SPEC.hashAlgorithm))
        engine.initSign(privKey)
        engine.update(SIGN_DOMAIN)
        engine.update(payloadBytes)
        val sig = engine.sign()
        return "$PREFIX-${base32Encode(payloadBytes)}-${base32Encode(sig)}"
    }

    fun evaluateStatus(
        verifiedLicense: VerifiedLicense?,
        firstConnectedAtMillis: Long,
        maxObservedWallMillis: Long,
        nowMillis: Long,
    ): LicenseStatus {
        if (verifiedLicense != null) return LicenseStatus.Licensed(verifiedLicense)
        if (firstConnectedAtMillis <= 0L) return LicenseStatus.TrialNotStarted
        val effectiveNow = if (
            maxObservedWallMillis > 0L &&
            nowMillis + CLOCK_ROLLBACK_TOLERANCE_MS < maxObservedWallMillis
        ) {
            maxObservedWallMillis
        } else {
            nowMillis
        }
        val expiresAt = firstConnectedAtMillis + TRIAL_DURATION_MS
        val remaining = expiresAt - effectiveNow
        if (remaining <= 0L) return LicenseStatus.TrialExpired(firstConnectedAtMillis)
        val dayMs = 24L * 60 * 60 * 1000L
        val daysLeft = ((remaining + dayMs - 1L) / dayMs).toInt().coerceIn(1, TRIAL_DURATION_DAYS)
        return LicenseStatus.TrialActive(daysLeft = daysLeft, expiresAtMillis = expiresAt)
    }

    internal fun base32Encode(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val out = StringBuilder((bytes.size * 8 + 4) / 5)
        var buffer = 0
        var bitsLeft = 0
        for (b in bytes) {
            buffer = (buffer shl 8) or (b.toInt() and 0xff)
            bitsLeft += 8
            while (bitsLeft >= 5) {
                bitsLeft -= 5
                out.append(BASE32_ALPHABET[(buffer ushr bitsLeft) and 0x1f])
            }
        }
        if (bitsLeft > 0) {
            out.append(BASE32_ALPHABET[(buffer shl (5 - bitsLeft)) and 0x1f])
        }
        return out.toString()
    }

    internal fun base32Decode(text: String): ByteArray? {
        if (text.isEmpty()) return ByteArray(0)
        val out = ByteArray((text.length * 5) / 8)
        var outIndex = 0
        var buffer = 0
        var bitsLeft = 0
        for (ch in text) {
            val value = BASE32_ALPHABET.indexOf(ch)
            if (value < 0) return null
            buffer = (buffer shl 5) or value
            bitsLeft += 5
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out[outIndex++] = ((buffer ushr bitsLeft) and 0xff).toByte()
            }
        }
        if (bitsLeft > 0 && (buffer and ((1 shl bitsLeft) - 1)) != 0) return null
        return out.copyOf(outIndex)
    }

    private fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return ByteArray(hex.length / 2) { i ->
            val hi = Character.digit(hex[i * 2], 16)
            val lo = Character.digit(hex[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return null
            ((hi shl 4) or lo).toByte()
        }
    }
}
