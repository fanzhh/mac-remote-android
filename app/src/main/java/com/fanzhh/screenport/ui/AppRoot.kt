package com.fanzhh.screenport.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.fanzhh.screenport.MainActivity
import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.LicenseManager
import com.fanzhh.screenport.data.ProfileStore
import com.fanzhh.screenport.net.NearbyDiscovery
import com.fanzhh.screenport.net.probeHostReachable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

private sealed interface Screen {
    data object Home : Screen
    data class Editor(val draft: HostProfile?) : Screen
    data class Session(val host: HostProfile) : Screen
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val store = remember { ProfileStore(context) }
    val licenseManager = remember { LicenseManager(context) }
    var hosts by remember { mutableStateOf(store.loadHosts()) }
    var settings by remember { mutableStateOf(store.loadSettings()) }
    var screen by remember { mutableStateOf<Screen>(Screen.Home) }

    // Reachability is probed on launch and on manual refresh; never triggers a
    // Bonjour scan, which stays manual by design.
    var hostStatus by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var probing by remember { mutableStateOf(false) }
    var probeRequest by remember { mutableIntStateOf(0) }
    LaunchedEffect(hosts, probeRequest) {
        if (hosts.isEmpty()) {
            hostStatus = emptyMap()
            probing = false
            return@LaunchedEffect
        }
        probing = true
        hostStatus = coroutineScope {
            hosts.map { host -> async { host.id to probeHostReachable(host) } }.awaitAll().toMap()
        }
        probing = false
    }

    val discovery = remember { NearbyDiscovery(context) }
    val nearby by discovery.services.collectAsState()
    val scanning by discovery.scanning.collectAsState()
    val discoveryError by discovery.error.collectAsState()

    val discoveryPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.NEARBY_WIFI_DEVICES
    } else {
        Manifest.permission.ACCESS_FINE_LOCATION
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (screen !is Screen.Home) return@rememberLauncherForActivityResult
        if (granted) {
            discovery.start()
        } else {
            discovery.error.value = I18n.t(R.string.home_nearby_permission, "需要附近设备权限才能扫描局域网。请在系统设置中允许后重试。")
        }
    }

    fun hasDiscoveryPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, discoveryPermission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun startDiscovery() {
        if (screen !is Screen.Home) return
        if (hasDiscoveryPermission()) {
            discovery.start()
        } else {
            permissionLauncher.launch(discoveryPermission)
        }
    }

    val atHome = screen is Screen.Home
    LaunchedEffect(atHome, SessionWindowState.windowFocusCount) {
        if (atHome) licenseManager.refresh()
    }
    DisposableEffect(atHome) {
        onDispose { discovery.stop() }
    }

    when (val current = screen) {
        Screen.Home -> HomeScreen(
            hosts = hosts,
            settings = settings,
            licenseStatus = licenseManager.status,
            nearby = nearby,
            scanning = scanning,
            discoveryError = discoveryError,
            hostStatus = hostStatus,
            probing = probing,
            onRefresh = {
                licenseManager.refresh()
                probeRequest++
            },
            onToggleScan = { enabled ->
                if (enabled) {
                    startDiscovery()
                } else {
                    discovery.stop()
                }
            },
            onConnect = { host, rememberCredentials ->
                if (rememberCredentials) hosts = store.upsert(host)
                if (licenseManager.refresh().canConnect) {
                    screen = Screen.Session(host)
                }
            },
            onEdit = { host -> screen = Screen.Editor(host) },
            onDelete = { host -> hosts = store.delete(host.id) },
            onAdd = { screen = Screen.Editor(null) },
            onAddNearby = { found ->
                val existing = hosts.firstOrNull {
                    it.host.equals(found.host, ignoreCase = true) && it.port == found.port
                }
                screen = Screen.Editor(
                    existing ?: HostProfile(
                        name = found.name,
                        host = found.host,
                        port = found.port,
                    ),
                )
            },
            onSaveSettings = { updated ->
                settings = updated
                store.saveSettings(updated)
            },
            onActivateLicense = { code -> licenseManager.activate(code) },
        )

        is Screen.Editor -> EditorScreen(
            initial = current.draft,
            onBack = { screen = Screen.Home },
            onSave = { profile ->
                hosts = store.upsert(profile)
                screen = Screen.Home
            },
            onDelete = current.draft?.let { draft ->
                {
                    hosts = store.delete(draft.id)
                    screen = Screen.Home
                }
            },
        )

        is Screen.Session -> {
            val session = remember(current.host) {
                SessionViewModel(
                    context = context,
                    profile = current.host,
                    store = store,
                    initialSettings = settings,
                    onFirstConnected = { licenseManager.markTrialStartedIfNeeded() },
                )
            }
            val supportsPip = remember {
                context.packageManager.hasSystemFeature(
                    android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE,
                )
            }
            SessionScreen(
                session = session,
                onExit = {
                    hosts = store.loadHosts()
                    probeRequest++
                    screen = Screen.Home
                },
                onEnterPip = if (supportsPip) {
                    {
                        (context.findActivity() as? MainActivity)?.enterSessionPip()
                    }
                } else {
                    null
                },
            )
        }
    }
}
