package com.fanzhh.screenport.net

import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.SecurityUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

private val sshCryptoReady by lazy {
    // Android can register a reduced provider under the same name. SSHJ
    // resolves the name through JCA later, including when it selects X25519.
    val provider = BouncyCastleProvider()
    if (Security.getProvider(provider.name) !is BouncyCastleProvider) {
        Security.removeProvider(provider.name)
        check(Security.addProvider(provider) > 0) { "无法初始化 SSH 加密提供程序" }
    }
    SecurityUtils.setSecurityProvider(provider.name)
}

internal fun createSshClient(): SSHClient {
    sshCryptoReady
    return SSHClient()
}
