package com.fanzhh.screenport.net

import com.hierynomus.sshj.transport.cipher.BlockCiphers
import com.hierynomus.sshj.transport.cipher.GcmCiphers
import net.schmizz.sshj.DefaultConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.SecurityUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

private val sshCryptoLock = Any()

private fun ensureSshCryptoReady() {
    if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) is BouncyCastleProvider &&
        SecurityUtils.getSecurityProvider() == null
    ) {
        return
    }
    synchronized(sshCryptoLock) {
        // Android ships a stripped platform provider named "BC". Replace it with the
        // full Bouncy Castle provider appended at the end of the JCA list so native
        // Conscrypt handles hardware-accelerated AES/GCM/HMAC first while X25519 and
        // Ed25519 still resolve through Bouncy Castle.
        val provider = BouncyCastleProvider()
        if (Security.getProvider(provider.name) !is BouncyCastleProvider) {
            Security.removeProvider(provider.name)
            check(Security.addProvider(provider) > 0) { "无法初始化 SSH 加密提供程序" }
        }
        SecurityUtils.setRegisterBouncyCastle(false)
        SecurityUtils.setSecurityProvider(null)
    }
}

internal fun createSshConfig(): DefaultConfig {
    ensureSshCryptoReady()
    val config = DefaultConfig()
    // Prefer hardware-accelerated AES-GCM / AES-CTR over sshj's pure-Java ChaCha20
    // so bulk VNC frame decryption does not bottleneck mobile CPUs.
    val preferred = listOf(
        BlockCiphers.AES128CTR(),
        GcmCiphers.AES128GCM(),
        BlockCiphers.AES256CTR(),
        GcmCiphers.AES256GCM(),
    )
    val preferredNames = preferred.map { it.name }.toSet()
    val remaining = config.cipherFactories.filterNot { it.name in preferredNames }
    config.cipherFactories = preferred + remaining
    return config
}

internal fun createSshClient(): SSHClient = SSHClient(createSshConfig())

