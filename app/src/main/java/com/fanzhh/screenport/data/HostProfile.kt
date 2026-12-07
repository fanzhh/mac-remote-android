package com.fanzhh.screenport.data

import com.fanzhh.screenport.protocol.AuthMode
import java.util.UUID

enum class SshAuth { PASSWORD, PRIVATE_KEY }

/** How non-ASCII text is delivered to an Apple screen-sharing session. */
enum class ChinesePasteChannel { SSH, RFB }

enum class SessionMode { TOUCHPAD, DIRECT }

data class HostProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val host: String = "",
    val port: Int = 5900,
    /** macOS account short name, used by Apple (ARD) authentication. */
    val username: String = "",
    /** macOS login password or VNC password, depending on [authMode]. */
    val password: String = "",
    val authMode: AuthMode = AuthMode.AUTO,
    val viewOnly: Boolean = false,
    val sshEnabled: Boolean = false,
    val sshHost: String = "",
    val sshPort: Int = 22,
    val sshUser: String = "",
    val sshAuth: SshAuth = SshAuth.PASSWORD,
    val sshPassword: String = "",
    val sshKey: String = "",
    val appleVirtualDisplay: Boolean = false,
    val chinesePasteChannel: ChinesePasteChannel = ChinesePasteChannel.SSH,
) {
    val displayName: String get() = name.ifBlank { host.ifBlank { "未命名电脑" } }

    val endpoint: String get() = if (port == 5900) host else "$host:$port"

    val effectiveSshHost: String get() = sshHost.ifBlank { host }

    val sshEndpoint: String get() = if (sshPort == 22) effectiveSshHost else "$effectiveSshHost:$sshPort"

    /** True when a credential has to be collected before connecting. */
    fun needsCredentials(): Boolean {
        if (authMode != AuthMode.NONE) {
            if (password.isBlank()) return true
            if (authMode != AuthMode.VNC_PASSWORD && username.isBlank()) return true
        }
        if (sshEnabled && sshAuth == SshAuth.PASSWORD && sshPassword.isBlank()) return true
        return false
    }

    fun withDefaults(): HostProfile = copy(
        sshHost = sshHost.trim(),
        host = host.trim(),
        name = name.trim(),
        username = username.trim(),
        sshUser = sshUser.trim(),
    )
}

data class AppSettings(
    val clipboardSync: Boolean = true,
    val pictureInPicture: Boolean = true,
    val keepScreenOn: Boolean = true,
)
