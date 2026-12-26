package com.fanzhh.screenport.data

import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R
import com.fanzhh.screenport.protocol.AuthMode
import com.fanzhh.screenport.protocol.RfbPixelFormat
import java.util.UUID

enum class QualityMode(val labelRes: Int, private val fallbackLabel: String, val fixedFormat: RfbPixelFormat?) {
    AUTO(R.string.quality_auto, "Auto (Recommended)", null),
    HIGH(R.string.quality_high, "High (32-bit)", RfbPixelFormat.TRUE_COLOR_32),
    BALANCED(R.string.quality_balanced, "Smooth (16-bit)", RfbPixelFormat.RGB565_16);

    val label: String get() = I18n.t(labelRes, fallbackLabel)
}

enum class SshAuth { PASSWORD, PRIVATE_KEY }

/** How non-ASCII text is delivered to an Apple screen-sharing session. */
enum class ChinesePasteChannel { SSH, RFB }

enum class SessionMode { TOUCHPAD, DIRECT }

data class HostProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val host: String = "",
    /** Optional fallback address (e.g. Tailscale IP) used when [host] is unreachable. */
    val fallbackHost: String = "",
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
    val appleVirtualDisplay: Boolean = true,
    val chinesePasteChannel: ChinesePasteChannel = ChinesePasteChannel.SSH,
    val preferredMode: SessionMode = SessionMode.TOUCHPAD,
    val preferredQuality: QualityMode = QualityMode.AUTO,
    val preferredResolution: String? = null,
    val preferredVirtualHiDpi: Boolean = true,
    val preferredZoom: Float = 1.0f,
) {
    val displayName: String
        get() = name.ifBlank { host.ifBlank { I18n.t(R.string.common_unnamed_mac, "未命名电脑") } }

    val endpoint: String get() = if (port == 5900) host else "$host:$port"

    val endpointSummary: String
        get() = if (fallbackHost.isBlank()) endpoint else I18n.t(R.string.common_fallback_summary, "%1\$s · 备用 %2\$s", endpoint, fallbackHost)

    val effectiveSshHost: String get() = sshHost.ifBlank { host }

    val sshEndpoint: String get() = if (sshPort == 22) effectiveSshHost else "$effectiveSshHost:$sshPort"

    /** Returns a copy targeting [selectedHost] for both RFB and (when blank) SSH. */
    fun targetingHost(selectedHost: String): HostProfile {
        val target = selectedHost.trim()
        if (target.isBlank() || target == host) return this
        val updatedSshHost = if (sshHost.isBlank() || sshHost == host) target else sshHost
        return copy(host = target, sshHost = updatedSshHost)
    }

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
        fallbackHost = fallbackHost.trim(),
        name = name.trim(),
        username = username.trim(),
        sshUser = sshUser.trim(),
    )
}

data class AppSettings(
    val clipboardSync: Boolean = false,
    val pictureInPicture: Boolean = true,
    val keepScreenOn: Boolean = true,
    val autoKeyboardOnText: Boolean = true,
)
