package com.fanzhh.screenport.net

import net.schmizz.sshj.common.SecurityUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.Provider
import java.security.Security

class SshCryptoTest {
    @Test
    fun sshjCanExchangeX25519KeysWhenPlatformProviderAlreadyUsesBcName() {
        val previousSshProvider = SecurityUtils.getSecurityProvider()
        val previous = Security.getProvider("BC")
        val previousPosition = Security.getProviders().indexOf(previous) + 1
        Security.removeProvider("BC")
        Security.addProvider(object : Provider("BC", 1.0, "Stub platform provider") {})
        try {
            createSshClient().use {
                assertTrue(Security.getProvider("BC") is BouncyCastleProvider)
                val generator = SecurityUtils.getKeyPairGenerator("X25519")
                val alice = generator.generateKeyPair()
                val bob = generator.generateKeyPair()
                val aliceAgreement = SecurityUtils.getKeyAgreement("X25519")
                val bobAgreement = SecurityUtils.getKeyAgreement("X25519")
                aliceAgreement.init(alice.private)
                bobAgreement.init(bob.private)
                aliceAgreement.doPhase(bob.public, true)
                bobAgreement.doPhase(alice.public, true)
                assertArrayEquals(aliceAgreement.generateSecret(), bobAgreement.generateSecret())
            }
        } finally {
            Security.removeProvider("BC")
            if (previous != null) Security.insertProviderAt(previous, previousPosition)
            SecurityUtils.setSecurityProvider(previousSshProvider)
        }
    }

    @Test
    fun sshConfigPrefersHardwareAcceleratedAesBeforeChaCha20() {
        val names = createSshConfig().cipherFactories.map { it.name }
        val aesGcm = names.indexOf("aes128-gcm@openssh.com")
        val aesCtr = names.indexOf("aes128-ctr")
        val chacha = names.indexOf("chacha20-poly1305@openssh.com")
        assertTrue("aes128-gcm should be present", aesGcm >= 0)
        assertTrue("aes128-ctr should be present", aesCtr >= 0)
        assertTrue("aes128-gcm should precede pure-Java chacha20", aesGcm < chacha)
        assertTrue("aes128-ctr should precede pure-Java chacha20", aesCtr < chacha)
    }
}
