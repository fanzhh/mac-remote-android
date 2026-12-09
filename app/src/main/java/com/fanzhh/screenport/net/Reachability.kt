package com.fanzhh.screenport.net

import com.fanzhh.screenport.data.HostProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

internal suspend fun probeEndpointReachable(host: String, port: Int): Boolean = withContext(Dispatchers.IO) {
    val trimmed = host.trim()
    if (trimmed.isBlank() || port !in 1..65535) return@withContext false
    val timeout = reachabilityTimeoutMillis(trimmed)
    runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(trimmed, port), timeout)
        }
        true
    }.getOrDefault(false)
}

private fun probeTarget(profile: HostProfile): Pair<String, Int> {
    val host = if (profile.sshEnabled) profile.effectiveSshHost else profile.host
    val port = if (profile.sshEnabled) profile.sshPort else profile.port
    return host to port
}

/**
 * Short TCP probe for the saved host's screen-sharing endpoint (and optional
 * fallback address in parallel). SSH hosts are probed on their SSH port
 * because the screen-sharing port only exists inside the tunnel.
 */
internal suspend fun probeHostReachable(
    profile: HostProfile,
    probe: suspend (String, Int) -> Boolean = ::probeEndpointReachable,
): Boolean {
    val (primaryHost, primaryPort) = probeTarget(profile)
    if (profile.fallbackHost.isBlank()) {
        return probe(primaryHost, primaryPort)
    }
    val fallbackProfile = profile.targetingHost(profile.fallbackHost)
    val (fallbackHost, fallbackPort) = probeTarget(fallbackProfile)
    return coroutineScope {
        val primary = async { probe(primaryHost, primaryPort) }
        val fallback = async { probe(fallbackHost, fallbackPort) }
        primary.await() || fallback.await()
    }
}

/**
 * Picks the best reachable address when a host has a fallback address (for
 * example LAN primary + Tailscale fallback). Always prefers the primary
 * address when reachable, switching to fallback automatically when away.
 */
internal suspend fun selectReachableProfile(
    profile: HostProfile,
    probe: suspend (String, Int) -> Boolean = ::probeEndpointReachable,
): HostProfile {
    if (profile.fallbackHost.isBlank()) return profile
    val (primaryHost, primaryPort) = probeTarget(profile)
    val fallbackProfile = profile.targetingHost(profile.fallbackHost)
    val (fallbackHost, fallbackPort) = probeTarget(fallbackProfile)
    return coroutineScope {
        val primary = async { probe(primaryHost, primaryPort) }
        val fallback = async { probe(fallbackHost, fallbackPort) }
        when {
            primary.await() -> {
                fallback.cancel()
                profile
            }
            fallback.await() -> fallbackProfile
            else -> profile
        }
    }
}

/** True for loopback, link-local, RFC1918 LAN addresses, and .local Bonjour names. */
internal fun isLanHost(host: String): Boolean {
    val value = host.trim().lowercase()
    if (value.isEmpty()) return false
    if (value.endsWith(".local") || value == "localhost" || value.startsWith("127.")) {
        return true
    }
    return runCatching {
        val address = InetAddress.getByName(value)
        address.isSiteLocalAddress || address.isLoopbackAddress || address.isLinkLocalAddress
    }.getOrDefault(false)
}

/** LAN endpoints answer fast; other routes (Tailscale, public IP) get a longer budget. */
internal fun reachabilityTimeoutMillis(host: String): Int =
    if (isLanHost(host)) LAN_TIMEOUT_MS else REMOTE_TIMEOUT_MS

private const val LAN_TIMEOUT_MS = 800
private const val REMOTE_TIMEOUT_MS = 2_500
