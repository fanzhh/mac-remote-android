package com.fanzhh.screenport.data

import net.i2p.crypto.eddsa.EdDSAPublicKey
import net.i2p.crypto.eddsa.spec.EdDSANamedCurveTable
import net.i2p.crypto.eddsa.spec.EdDSAPrivateKeySpec
import net.i2p.crypto.eddsa.spec.EdDSAPublicKeySpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LicenseManagerTest {

    @Test
    fun ed25519LicenseRoundTripVerifiesAndRejectsTampering() {
        val seed = ByteArray(32) { (it * 7 + 13).toByte() }
        val spec = EdDSANamedCurveTable.getByName("Ed25519")
        val pubBytes = EdDSAPublicKey(EdDSAPublicKeySpec(EdDSAPrivateKeySpec(seed, spec).a, spec)).abyte
        val pubHex = pubBytes.joinToString("") { "%02x".format(it) }

        val code = LicenseVerifier.sign("GP260001", "E", seed)
        assertTrue(code.startsWith("GP1-"))

        val verified = LicenseVerifier.verify(code, pubHex)
        assertNotNull(verified)
        assertEquals("GP260001", verified!!.licenseId)
        assertEquals("E", verified.tierCode)
        assertEquals("早鸟永久买断", verified.tierLabel)

        // Tolerates whitespace and lowercase paste
        val messy = "  ${code.lowercase().replace("-", " - ")} \n"
        assertEquals(verified, LicenseVerifier.verify(messy, pubHex))

        // Rejects single-character tamper in signature or payload
        val tamperedSig = code.dropLast(1) + if (code.last() == 'A') 'B' else 'A'
        assertNull(LicenseVerifier.verify(tamperedSig, pubHex))
        assertNull(LicenseVerifier.verify("GP1-INVALID-CODE", pubHex))
        // Rejects wrong public key (production key must reject test-seed signature)
        assertNull(LicenseVerifier.verify(code, LicenseVerifier.PRODUCTION_PUBLIC_KEY_HEX))
    }

    @Test
    fun productionKeygenFounderKeyVerifiesAgainstEmbeddedPublicKey() {
        val founderCode =
            "GP1-GF6EOUBNIZHVKTSEIVJC2MBQGF6EM-NO4PTFGAXFNKBCJOYB72LJDWNJENN57G5HGKZOKH7Z35JAZXBNQG45IF6ADK5GIYCVBXEGFRV544O7AI7BV4DP67OH5LRJHBYLQUWDY"
        val verified = LicenseVerifier.verify(founderCode)
        assertNotNull(verified)
        assertEquals("GP-FOUNDER-001", verified!!.licenseId)
        assertEquals("F", verified.tierCode)
        assertEquals("创始永久买断", verified.tierLabel)
    }

    @Test
    fun trialStartsOnFirstConnectCountsDownFourteenDaysAndGuardsAgainstClockRollback() {
        val day = 24L * 60 * 60 * 1000L
        val t0 = 1_796_000_000_000L

        // Before first Mac connection -> TrialNotStarted, can connect
        val beforeStart = LicenseVerifier.evaluateStatus(null, 0L, 0L, t0)
        assertEquals(LicenseStatus.TrialNotStarted, beforeStart)
        assertTrue(beforeStart.canConnect)

        // Day 1 active -> 14 days left
        val day1 = LicenseVerifier.evaluateStatus(null, t0, t0, t0 + 1_000L)
        assertTrue(day1 is LicenseStatus.TrialActive)
        assertEquals(14, (day1 as LicenseStatus.TrialActive).daysLeft)
        assertTrue(day1.canConnect)

        // Day 11 (10.5 days elapsed) -> 4 days left
        val day11 = LicenseVerifier.evaluateStatus(null, t0, t0 + 10 * day + day / 2, t0 + 10 * day + day / 2)
        assertEquals(4, (day11 as LicenseStatus.TrialActive).daysLeft)

        // Day 15 -> expired, cannot connect
        val expired = LicenseVerifier.evaluateStatus(null, t0, t0 + 14 * day + 1_000L, t0 + 14 * day + 1_000L)
        assertTrue(expired is LicenseStatus.TrialExpired)
        assertFalse(expired.canConnect)

        // Clock rolled back by 10 days after expiry -> still expired via maxObservedWallMillis
        val rolledBack = LicenseVerifier.evaluateStatus(null, t0, t0 + 14 * day + 1_000L, t0 + 4 * day)
        assertTrue(rolledBack is LicenseStatus.TrialExpired)
        assertFalse(rolledBack.canConnect)

        // Valid license overrides expired trial
        val licensed = LicenseVerifier.evaluateStatus(
            VerifiedLicense("GP260001", "E"),
            t0,
            t0 + 30 * day,
            t0 + 30 * day,
        )
        assertTrue(licensed is LicenseStatus.Licensed)
        assertTrue(licensed.canConnect)
    }
}
