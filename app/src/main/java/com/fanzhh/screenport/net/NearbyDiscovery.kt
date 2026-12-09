package com.fanzhh.screenport.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.ArrayDeque

data class NearbyHost(
    val name: String,
    val host: String,
    val port: Int,
)

/**
 * Bonjour discovery for macOS Screen Sharing, which advertises _rfb._tcp.
 * Resolves are serialized because some Android versions only allow one active
 * resolve at a time.
 */
class NearbyDiscovery(context: Context) {
    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(Context.NSD_SERVICE) as? NsdManager

    val services = MutableStateFlow<List<NearbyHost>>(emptyList())
    val scanning = MutableStateFlow(false)
    val error = MutableStateFlow<String?>(null)

    private var listener: NsdManager.DiscoveryListener? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var resolving = false

    fun start() {
        if (listener != null) return
        val manager = nsdManager ?: run {
            error.value = I18n.t(R.string.err_nearby_unsupported, "此设备不支持本地网络发现")
            return
        }
        acquireMulticastLock()
        error.value = null
        val discoveryListener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                scanning.value = true
                error.value = null
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                val type = serviceInfo.serviceType ?: return
                if (!type.contains("_rfb") && !type.contains("_vnc")) return
                enqueueResolve(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                val name = serviceInfo.serviceName ?: return
                services.update { current -> current.filterNot { it.name == name } }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                scanning.value = false
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                scanning.value = false
                error.value = I18n.t(R.string.err_nearby_code, "无法启动本地发现（错误 %1\$d）", errorCode)
                stopInternal(releaseLock = true)
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                scanning.value = false
            }
        }
        listener = discoveryListener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
        }.onFailure {
            error.value = I18n.t(R.string.err_generic, "连接失败：%1\$s", it.message.orEmpty())
            stop()
        }
    }

    fun stop() {
        stopInternal(releaseLock = true)
    }

    private fun stopInternal(releaseLock: Boolean) {
        val current = listener
        listener = null
        if (current != null) {
            runCatching { nsdManager?.stopServiceDiscovery(current) }
        }
        scanning.value = false
        synchronized(resolveQueue) {
            resolveQueue.clear()
            resolving = false
        }
        if (releaseLock) {
            runCatching { multicastLock?.release() }
            multicastLock = null
        }
    }

    private fun enqueueResolve(info: NsdServiceInfo) {
        synchronized(resolveQueue) {
            if (resolveQueue.any { it.serviceName == info.serviceName }) return
            resolveQueue.addLast(info)
        }
        resolveNext()
    }

    private fun resolveNext() {
        val manager = nsdManager ?: return
        val next: NsdServiceInfo?
        synchronized(resolveQueue) {
            if (resolving) return
            next = resolveQueue.pollFirst()
            if (next == null) return
            resolving = true
        }
        runCatching {
            manager.resolveService(next, object : NsdManager.ResolveListener {
                override fun onServiceResolved(serviceInfo: NsdServiceInfo) {
                    val address = serviceInfo.host?.hostAddress
                    if (!address.isNullOrBlank()) {
                        val item = NearbyHost(serviceInfo.serviceName ?: address, address, serviceInfo.port)
                        services.update { current ->
                            (current.filterNot { it.host == item.host && it.port == item.port } + item)
                                .sortedBy { it.name.lowercase() }
                        }
                    }
                    finishResolve()
                }

                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    finishResolve()
                }
            })
        }.onFailure {
            finishResolve()
        }
    }

    private fun finishResolve() {
        synchronized(resolveQueue) { resolving = false }
        resolveNext()
    }

    private fun acquireMulticastLock() {
        if (multicastLock != null) return
        runCatching {
            val wifi = appContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return
            multicastLock = wifi.createMulticastLock("screenport-mdns").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    companion object {
        private const val SERVICE_TYPE = "_rfb._tcp."
    }
}
