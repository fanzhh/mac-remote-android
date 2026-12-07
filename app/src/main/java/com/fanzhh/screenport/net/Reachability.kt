package com.fanzhh.screenport.net

import com.fanzhh.screenport.data.HostProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Short TCP probe for the saved host's screen-sharing endpoint. SSH hosts are
 * probed on their SSH port because the screen-sharing port only exists inside
 * the tunnel.
 */
internal suspend fun probeHostReachable(profile: HostProfile): Boolean = withContext(Dispatchers.IO) {
    val host = if (profile.sshEnabled) profile.effectiveSshHost else profile.host
    val port = if (profile.sshEnabled) profile.sshPort else profile.port
    if (host.isBlank() || port !in 1..65535) return@withContext false
    val timeout = reachabilityTimeoutMillis(host)
    runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeout)
        }
        true
    }.getOrDefault(false)
}

/** LAN endpoints answer fast; other routes (Tailscale, public IP) get a longer budget. */
internal fun reachabilityTimeoutMillis(host: String): Int {
    val value = host.trim().lowercase()
    if (value.endsWith(".local") || value == "localhost" || value.startsWith("127.")) {
        return LAN_TIMEOUT_MS
    }
    return runCatching {
        val address = InetAddress.getByName(value)
        if (address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress) {
            LAN_TIMEOUT_MS
        } else {
            REMOTE_TIMEOUT_MS
        }
    }.getOrDefault(REMOTE_TIMEOUT_MS)
}

private const val LAN_TIMEOUT_MS = 800
private const val REMOTE_TIMEOUT_MS = 2_500
