package com.fanzhh.screenport.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.KeyEvent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntSize
import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R
import com.fanzhh.screenport.data.AppSettings
import com.fanzhh.screenport.data.ChinesePasteChannel
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.ProfileStore
import com.fanzhh.screenport.data.QualityMode
import com.fanzhh.screenport.data.SessionMode
import com.fanzhh.screenport.net.createTransport
import com.fanzhh.screenport.net.isLanHost
import com.fanzhh.screenport.net.RfbTransport
import com.fanzhh.screenport.net.selectReachableProfile
import com.fanzhh.screenport.net.SshConnectionException
import com.fanzhh.screenport.net.SshTransport
import com.fanzhh.screenport.protocol.AuthMode
import com.fanzhh.screenport.protocol.CountingInputStream
import com.fanzhh.screenport.protocol.Credentials
import com.fanzhh.screenport.protocol.DirtyRect
import com.fanzhh.screenport.protocol.KeyModifiers
import com.fanzhh.screenport.protocol.RemoteCursor
import com.fanzhh.screenport.protocol.RemoteCursorKind
import com.fanzhh.screenport.protocol.RfbCallbacks
import com.fanzhh.screenport.protocol.RfbClient
import com.fanzhh.screenport.protocol.RfbException
import com.fanzhh.screenport.protocol.RfbOptions
import com.fanzhh.screenport.protocol.RfbPixelFormat
import com.fanzhh.screenport.protocol.VirtualDisplayUnsupportedException
import com.fanzhh.screenport.protocol.X11Keys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.EOFException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SessionPhase { CONNECTING, CONNECTED, ERROR, CLOSED }

internal fun initialPixelFormatFor(mode: QualityMode, lanHost: Boolean): RfbPixelFormat =
    mode.fixedFormat ?: if (lanHost) RfbPixelFormat.TRUE_COLOR_32 else RfbPixelFormat.RGB565_16

internal fun isAutoReconnectable(failure: Throwable?): Boolean = when (failure) {
    null -> true
    is RfbException, is SshConnectionException -> false
    is IOException -> true
    else -> false
}

internal fun reconnectDelayMillis(attempt: Int): Long = when (attempt) {
    1 -> 1_500L
    2 -> 3_000L
    else -> 5_000L
}

internal data class LocalClipSnapshot(val text: String, val timestamp: Long)

/**
 * Tracks phone and Mac clipboard snapshots independently so a remote Mac copy
 * can never be clobbered back by stale phone clipboard text when Android
 * window focus changes or delays/blocks setPrimaryClip().
 */
internal class ClipboardSyncState {
    var lastObservedLocal: LocalClipSnapshot? = null
        private set
    var lastRemoteText: String? = null
        private set
    var pendingLocalWrite: String? = null
        private set

    fun shouldPushLocal(current: LocalClipSnapshot?, force: Boolean): Boolean {
        if (current == null || current.text.isBlank() || current.text.length > 256 * 1024) {
            return false
        }
        val previous = lastObservedLocal
        val unchanged = previous != null &&
            current.text == previous.text &&
            (current.timestamp == previous.timestamp || current.timestamp == 0L || previous.timestamp == 0L)
        if (!force && unchanged) return false
        lastObservedLocal = current
        if (!force && current.text == lastRemoteText) return false
        return true
    }

    fun notePushedToRemote(text: String) {
        lastRemoteText = text
        pendingLocalWrite = null
    }

    fun onRemoteReceived(text: String, force: Boolean): Boolean {
        if (text.isEmpty()) return false
        val changed = text != lastRemoteText
        lastRemoteText = text
        if (!force && !changed) return false
        pendingLocalWrite = text
        return true
    }

    fun confirmLocalWrite(actualAfterWrite: LocalClipSnapshot?, expectedText: String) {
        if (actualAfterWrite != null && actualAfterWrite.text == expectedText) {
            lastObservedLocal = actualAfterWrite
            if (pendingLocalWrite == expectedText) pendingLocalWrite = null
        }
    }

    fun clearPendingLocalWrite() {
        pendingLocalWrite = null
    }
}

/**
 * Decides when a virtual-display session should renegotiate color depth after
 * resolution scaling can no longer help (for example when a portrait phone is
 * already pinned at the 800 px width floor).
 */
internal class VirtualColorDepthAdapter {
    private var lastFrameNanos = 0L
    private var nextChangeNanos = 0L
    private var slowFrames = 0
    private var fastFrames = 0

    fun reset(nowNanos: Long, warmupNanos: Long = WARMUP_NANOS) {
        lastFrameNanos = 0L
        nextChangeNanos = nowNanos + warmupNanos
        slowFrames = 0
        fastFrames = 0
    }

    fun observe(
        receivedAtNanos: Long,
        receiveNanos: Long,
        currentFormat: RfbPixelFormat,
        atLowestResolution: Boolean,
        atHighestResolution: Boolean,
        lanHost: Boolean,
    ): RfbPixelFormat? {
        val idleGap = if (lastFrameNanos == 0L) 0L else (receivedAtNanos - receiveNanos) - lastFrameNanos
        if (lastFrameNanos == 0L || idleGap > IDLE_RESET_NANOS) {
            slowFrames = 0
            fastFrames = 0
        }
        lastFrameNanos = receivedAtNanos

        if (atLowestResolution && receiveNanos >= SLOW_FRAME_NANOS) {
            slowFrames++
            fastFrames = 0
        } else if (atHighestResolution && receiveNanos <= FAST_FRAME_NANOS) {
            fastFrames++
            slowFrames = 0
        } else {
            slowFrames = 0
            fastFrames = 0
        }

        if (receivedAtNanos < nextChangeNanos) return null

        if (atLowestResolution && slowFrames >= SLOW_STREAK_TO_DOWNSHIFT) {
            // macOS screensharingd rejects 8-bit SetPixelFormat ("Only 16 or 32 bit
            // pixels supported"), so 16-bit RGB565 is the lowest valid Apple depth.
            val lower = when (currentFormat) {
                RfbPixelFormat.TRUE_COLOR_32 -> RfbPixelFormat.RGB565_16
                RfbPixelFormat.RGB565_16, RfbPixelFormat.RGB332_8 -> null
            }
            if (lower != null) {
                slowFrames = 0
                fastFrames = 0
                nextChangeNanos = receivedAtNanos + DOWNSHIFT_COOLDOWN_NANOS
                return lower
            }
        }

        if (atHighestResolution && fastFrames >= FAST_STREAK_TO_UPSHIFT) {
            val higher = when (currentFormat) {
                RfbPixelFormat.RGB332_8 -> RfbPixelFormat.RGB565_16
                RfbPixelFormat.RGB565_16 -> if (lanHost) RfbPixelFormat.TRUE_COLOR_32 else null
                RfbPixelFormat.TRUE_COLOR_32 -> null
            }
            if (higher != null) {
                slowFrames = 0
                fastFrames = 0
                nextChangeNanos = receivedAtNanos + UPSHIFT_COOLDOWN_NANOS
                return higher
            }
        }
        return null
    }

    companion object {
        internal const val WARMUP_NANOS = 8_000_000_000L
        internal const val IDLE_RESET_NANOS = 5_000_000_000L
        internal const val SLOW_FRAME_NANOS = 500_000_000L
        internal const val FAST_FRAME_NANOS = 60_000_000L
        internal const val SLOW_STREAK_TO_DOWNSHIFT = 3
        internal const val FAST_STREAK_TO_UPSHIFT = 20
        internal const val DOWNSHIFT_COOLDOWN_NANOS = 30_000_000_000L
        internal const val UPSHIFT_COOLDOWN_NANOS = 45_000_000_000L
    }
}

/**
 * Owns one VNC session: the transport (direct or SSH), the RFB client, the
 * decoded framebuffer, input forwarding and clipboard sync.
 *
 * Pointer and key writes run on a dedicated input thread, while out-of-band
 * SSH clipboard writes run on a separate clipboard thread so a slow remote
 * paste can never freeze clicks or keystrokes.
 */
class SessionViewModel(
    context: Context,
    val profile: HostProfile,
    private val store: ProfileStore,
    initialSettings: AppSettings,
) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val inputExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "screenport-input").apply { isDaemon = true }
    }
    private val clipboardExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "screenport-clipboard").apply { isDaemon = true }
    }

    private var job: Job? = null
    private var reconnectJob: Job? = null
    private var clipboardPollJob: Job? = null
    private var everConnected = false
    private val clipboardPollInFlight = AtomicBoolean(false)
    private var pendingRemotePullCallback: ((String?) -> Unit)? = null
    private var lastRightClickNanos = 0L

    @Volatile private var transport: RfbTransport? = null
    @Volatile private var activeSocket: java.net.Socket? = null
    @Volatile private var rfb: RfbClient? = null
    @Volatile private var counting: CountingInputStream? = null
    @Volatile private var connectionId = 0
    @Volatile private var sessionIsLanHost = false
    @Volatile private var lastRequestedVirtualSize: IntSize? = null
    private val pendingVirtualFormatSwitch = AtomicReference<RfbPixelFormat?>(null)
    private val pendingDisplayModeSwitch = AtomicReference<Boolean?>(null)
    private val renegotiatingVirtualFormat = AtomicBoolean(false)
    private val virtualColorDepthAdapter = VirtualColorDepthAdapter()
    private val frameDispatchPending = AtomicBoolean(false)
    @Volatile private var heldMouseButtons = 0

    var usesVirtualDisplay by mutableStateOf(
        profile.appleVirtualDisplay &&
            profile.authMode != AuthMode.VNC_PASSWORD &&
            profile.authMode != AuthMode.NONE,
    )
        private set

    var displayNotice by mutableStateOf<String?>(null)
        private set

    fun clearDisplayNotice() {
        displayNotice = null
    }

    class CursorGraphic(
        val bitmap: Bitmap,
        val hotspotX: Int,
        val hotspotY: Int,
        val kind: RemoteCursorKind,
    )

    var remoteCursor by mutableStateOf<CursorGraphic?>(null)
        private set

    var isLeftDragging by mutableStateOf(false)
        private set

    var autoKeyboardOnText by mutableStateOf(initialSettings.autoKeyboardOnText)
        private set

    // --- Diagnostics -------------------------------------------------------------
    // Content-free: lengths, durations and state only. Never user text.

    private data class Diagnostic(val atMillis: Long, val message: String)
    private val diagnostics = ArrayDeque<Diagnostic>()
    private val diagnosticsLock = Any()
    @Volatile private var lastFrameDiagnosticNanos = 0L

    fun recordDiagnostic(message: String) {
        val entry = Diagnostic(System.currentTimeMillis(), message)
        synchronized(diagnosticsLock) {
            if (diagnostics.size >= 200) diagnostics.removeFirst()
            diagnostics.addLast(entry)
        }
    }

    /** Writes the ring buffer to [target] and returns the written text. */
    fun writeDiagnostics(target: java.io.File): String {
        val snapshot = synchronized(diagnosticsLock) { diagnostics.toList() }
        val text = buildString {
            appendLine("GlassPort 诊断日志")
            appendLine("会话 ${profile.displayName} · ${profile.endpoint} · ssh=${profile.sshEnabled} · 虚拟显示=$usesVirtualDisplay")
            appendLine("生成 ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} · 条目 ${snapshot.size}")
            snapshot.forEach { appendLine("${it.atMillis}  ${it.message}") }
        }
        target.writeText(text)
        return text
    }

    private val displayResizeMutex = Mutex()

    suspend fun resizeVirtualDisplay(size: IntSize, hiDpi: Boolean = virtualHiDpi) {
        if (!usesVirtualDisplay) return
        lastRequestedVirtualSize = size
        val client = rfb ?: throw IOException("屏幕共享已断开")
        withContext(Dispatchers.IO) {
            displayResizeMutex.withLock {
                ensureActive()
                if (rfb === client) client.requestVirtualDisplaySize(size.width, size.height, hiDpi)
            }
        }
    }

    /** -1 means "start from the smallest 33.3% preset". */
    var automaticResolutionIndex by mutableIntStateOf(-1)
        private set

    private var automaticResolutionCount = 0
    private var lastActiveFrameNanos = 0L
    private var nextResolutionChangeNanos = 0L
    private var slowFrames = 0
    private var fastFrames = 0

    fun configureAutomaticResolution(count: Int) {
        automaticResolutionCount = count
        if (count > 0) automaticResolutionIndex = automaticResolutionIndex.coerceAtMost(count - 1)
        resetResolutionSamples()
    }

    private fun resetResolutionSamples() {
        val now = System.nanoTime()
        lastActiveFrameNanos = 0L
        nextResolutionChangeNanos = now + 6_000_000_000L
        slowFrames = 0
        fastFrames = 0
        virtualColorDepthAdapter.reset(now)
    }

    private fun observeVirtualFrame(receivedAt: Long, receiveNanos: Long) {
        if (!usesVirtualDisplay) return
        if (automaticResolutionCount > 1) {
            if (automaticResolutionIndex < 0) automaticResolutionIndex = automaticResolutionCount - 1
            val idleGap = if (lastActiveFrameNanos == 0L) 0L else (receivedAt - receiveNanos) - lastActiveFrameNanos
            if (lastActiveFrameNanos == 0L || idleGap > 2_500_000_000L) {
                slowFrames = 0
                fastFrames = 0
            }
            lastActiveFrameNanos = receivedAt
            slowFrames = if (receiveNanos >= 150_000_000L) slowFrames + 1 else 0
            fastFrames = if (receiveNanos <= 45_000_000L) fastFrames + 1 else 0
            val cooling = receivedAt < nextResolutionChangeNanos
            if (slowFrames == 3 || fastFrames == 10) {
                recordDiagnostic("自动档 slow=$slowFrames fast=$fastFrames 档位=$automaticResolutionIndex 冷却=$cooling")
            }
            if (!cooling) {
                val next = when {
                    slowFrames >= 3 -> (automaticResolutionIndex + 1).coerceAtMost(automaticResolutionCount - 1)
                    fastFrames >= 10 -> (automaticResolutionIndex - 1).coerceAtLeast(0)
                    else -> automaticResolutionIndex
                }
                if (next != automaticResolutionIndex) {
                    nextResolutionChangeNanos = receivedAt + 12_000_000_000L
                    slowFrames = 0
                    fastFrames = 0
                    val previous = automaticResolutionIndex
                    automaticResolutionIndex = next
                    recordDiagnostic("自动换档 $previous→$next")
                    virtualColorDepthAdapter.reset(receivedAt)
                    return
                }
            }
        }

        if (qualityMode != QualityMode.AUTO || pendingText != null || renegotiatingVirtualFormat.get()) return
        val currentFormat = rfb?.currentPixelFormat ?: return
        val atLowestResolution = automaticResolutionCount <= 1 || automaticResolutionIndex >= automaticResolutionCount - 1
        val atHighestResolution = automaticResolutionCount <= 1 || automaticResolutionIndex <= 0
        val nextFormat = virtualColorDepthAdapter.observe(
            receivedAtNanos = receivedAt,
            receiveNanos = receiveNanos,
            currentFormat = currentFormat,
            atLowestResolution = atLowestResolution,
            atHighestResolution = atHighestResolution,
            lanHost = sessionIsLanHost,
        ) ?: return
        recordDiagnostic("虚拟屏自动切色深 ${currentFormat.bitsPerPixel}→${nextFormat.bitsPerPixel}位")
        triggerVirtualFormatSwitch(nextFormat)
    }

    private fun triggerVirtualFormatSwitch(target: RfbPixelFormat) {
        if (!usesVirtualDisplay || phase != SessionPhase.CONNECTED || transport == null) return
        if (!renegotiatingVirtualFormat.compareAndSet(false, true)) return
        pendingVirtualFormatSwitch.set(target)
        closeActiveRfbForRenegotiation()
    }

    /** Switches between phone-proportioned Apple Virtual Display and native physical screen mirroring. */
    fun switchVirtualDisplay(enabled: Boolean) {
        if (enabled == usesVirtualDisplay) return
        if (enabled && (profile.authMode == AuthMode.VNC_PASSWORD || profile.authMode == AuthMode.NONE)) {
            displayNotice = I18n.t(R.string.notice_virtual_needs_account, "Virtual display requires macOS account login")
            return
        }
        usesVirtualDisplay = enabled
        lastRequestedVirtualSize = null
        automaticResolutionIndex = -1
        remoteCursor = null
        remoteWidth = 0
        remoteHeight = 0
        userMovedPointerSinceConnect = false
        displayNotice = if (enabled) {
            I18n.t(R.string.notice_switching_virtual, "Switching to phone-fitted virtual display…")
        } else {
            I18n.t(R.string.notice_switching_physical, "Releasing virtual display and restoring Mac screen…")
        }
        persistHostPreference { it.copy(appleVirtualDisplay = enabled) }
        recordDiagnostic(if (enabled) "会话内切换为适配手机虚拟屏" else "会话内切换为保持 Mac 原屏")
        if (phase != SessionPhase.CONNECTED || transport == null) return
        if (!renegotiatingVirtualFormat.compareAndSet(false, true)) return
        pendingDisplayModeSwitch.set(enabled)
        closeActiveRfbForRenegotiation()
    }

    private fun closeActiveRfbForRenegotiation() {
        val (oldClient, oldSocket) = synchronized(connectionLock) {
            val pair = rfb to activeSocket
            rfb = null
            activeSocket = null
            pair
        }
        Dispatchers.IO.dispatch(EmptyCoroutineContext) {
            runCatching { oldSocket?.close() }
            runCatching { oldClient?.close() }
        }
    }

    fun updateAutoKeyboardOnText(enabled: Boolean) {
        if (autoKeyboardOnText == enabled) return
        autoKeyboardOnText = enabled
        settings = settings.copy(autoKeyboardOnText = enabled)
        store.saveSettings(settings)
    }

    // --- Observable session state ------------------------------------------------

    var phase by mutableStateOf(SessionPhase.CONNECTING)
        private set

    var stage by mutableStateOf(I18n.t(R.string.stage_preparing, "Preparing connection…"))
        private set

    var error by mutableStateOf<String?>(null)
        private set

    var desktopName by mutableStateOf(profile.displayName)
        private set

    var authMethod by mutableStateOf("")
        private set

    var remoteWidth by mutableIntStateOf(0)
        private set

    var remoteHeight by mutableIntStateOf(0)
        private set

    var framesPerSecond by mutableIntStateOf(0)
        private set

    var bytesPerSecond by mutableLongStateOf(0L)
        private set

    var activeEndpoint by mutableStateOf(profile.endpoint)
        private set

    var reconnecting by mutableStateOf(false)
        private set

    var reconnectAttempt by mutableIntStateOf(0)
        private set

    val maxReconnectAttempts: Int = 3

    var qualityMode by mutableStateOf(profile.preferredQuality)
        private set

    var sessionMode by mutableStateOf(profile.preferredMode)
        private set

    var manualResolution by mutableStateOf(profile.preferredResolution)
        private set

    var virtualHiDpi by mutableStateOf(profile.preferredVirtualHiDpi)
        private set

    var preferredZoom by mutableFloatStateOf(profile.preferredZoom.coerceIn(1.0f, 3.0f))
        private set

    var activeColorBits by mutableIntStateOf(32)
        private set

    private fun persistHostPreference(transform: (HostProfile) -> HostProfile) {
        runCatching {
            val saved = store.loadHosts().firstOrNull { it.id == profile.id } ?: return
            store.upsert(transform(saved))
        }
    }

    fun updateSessionMode(mode: SessionMode) {
        if (sessionMode == mode) return
        sessionMode = mode
        persistHostPreference { it.copy(preferredMode = mode) }
    }

    fun selectManualResolution(label: String?) {
        if (manualResolution == label) return
        manualResolution = label
        persistHostPreference { it.copy(preferredResolution = label) }
    }

    fun selectVirtualHiDpi(enabled: Boolean) {
        if (virtualHiDpi == enabled) return
        virtualHiDpi = enabled
        lastRequestedVirtualSize = null
        automaticResolutionIndex = -1
        persistHostPreference { it.copy(preferredVirtualHiDpi = enabled) }
        recordDiagnostic(if (enabled) "虚拟屏切换 Retina HiDPI 2x" else "虚拟屏切换标准 1x")
    }

    fun fallbackVirtualHiDpiTo1x() {
        if (!virtualHiDpi) return
        recordDiagnostic("Mac 未接受当前比例的 2x 虚拟屏（实际 ${remoteWidth}×${remoteHeight}），自动切回标准 1x 适配手机屏幕")
        selectVirtualHiDpi(false)
    }

    fun selectPreferredZoom(zoom: Float) {
        val clamped = zoom.coerceIn(1.0f, 3.0f)
        if (abs(preferredZoom - clamped) < 0.01f) return
        preferredZoom = clamped
        persistHostPreference { it.copy(preferredZoom = clamped) }
    }

    fun selectQualityMode(mode: QualityMode) {
        if (qualityMode == mode) return
        qualityMode = mode
        persistHostPreference { it.copy(preferredQuality = mode) }
        recordDiagnostic("切换画质 ${mode.label}")
        if (phase != SessionPhase.CONNECTED) return
        if (usesVirtualDisplay) {
            val target = initialPixelFormatFor(mode, sessionIsLanHost)
            if (rfb?.currentPixelFormat == target) {
                virtualColorDepthAdapter.reset(System.nanoTime())
                return
            }
            // Renegotiate over the existing SSH tunnel without flashing a full reconnect.
            triggerVirtualFormatSwitch(target)
        } else {
            rfb?.requestPixelFormat(mode.fixedFormat)
            requestFullFrame()
        }
    }

    /** Incremented after every decoded frame so Canvas redraws. */
    var frameTick by mutableIntStateOf(0)
        private set

    var viewOnly by mutableStateOf(profile.viewOnly)
        private set

    var clipboardSync by mutableStateOf(initialSettings.clipboardSync)
        private set

    var settings by mutableStateOf(initialSettings)
        private set

    var lastRemoteClipboard by mutableStateOf("")
        private set

    private val clipboardState = ClipboardSyncState()

    var cursorX by mutableFloatStateOf(0f)
        private set

    var cursorY by mutableFloatStateOf(0f)
        private set

    /** Increments whenever the cursor is auto-centered on connect/display switch so UI runs the spotlight intro. */
    var cursorSpotlightToken by mutableIntStateOf(0)
        private set

    private var userMovedPointerSinceConnect = false

    private var scrollAccumulator = 0f
    private val scrollController = LatencySafeScrollController()
    var scrollWaitingForFrame by mutableStateOf(false)
        private set
    private val scrollDrainRunnable = Runnable { drainPendingScroll() }

    /** Guarded by [bitmapLock]; read from the Canvas draw scope. */
    @Volatile
    var bitmap: Bitmap? = null
        private set

    val bitmapLock = Any()

    private var decodedBitmap: Bitmap? = null
    private var captureScratch = IntArray(0)
    private val connectionLock = Any()
    private val pressedKeys = HashMap<Int, List<Int>>()
    private val modifierKeyCounts = HashMap<Int, Int>()
    private val motionLock = Any()
    private data class PointerMotion(val client: RfbClient, val mask: Int, var x: Int, var y: Int)
    private var pendingMotion: PointerMotion? = null

    // --- Clipboard ---------------------------------------------------------------

    private val clipboardManager =
        appContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        onLocalClipboardChanged()
    }

    // --- Stats -------------------------------------------------------------------

    private var lastStatsBytes = 0L
    private var lastStatsFrames = 0L
    private var lastStatsAt = 0L

    private val statsRunnable = object : Runnable {
        override fun run() {
            val client = rfb ?: return
            val now = SystemClock.elapsedRealtime()
            val bytes = counting?.bytesRead?.get() ?: 0L
            val frames = client.framesReceived
            if (lastStatsAt > 0) {
                val elapsed = (now - lastStatsAt).coerceAtLeast(1)
                bytesPerSecond = ((bytes - lastStatsBytes) * 1000 / elapsed).coerceAtLeast(0)
                framesPerSecond = (((frames - lastStatsFrames) * 1000) / elapsed).toInt()
            }
            lastStatsBytes = bytes
            lastStatsFrames = frames
            lastStatsAt = now
            mainHandler.postDelayed(this, 1000)
        }
    }

    // --- Callbacks from the RFB read loop ---------------------------------------

    private fun callbacks(connection: Int) = object : RfbCallbacks {
        override fun onConnected(desktopName: String, width: Int, height: Int) {
            postForConnection(connection) {
                this@SessionViewModel.desktopName =
                    desktopName.ifBlank { profile.displayName }
                if (!usesVirtualDisplay && remoteWidth == 0) updateDisplayedGeometry(width, height)
                everConnected = true
                reconnecting = false
                reconnectAttempt = 0
                phase = SessionPhase.CONNECTED
                stage = I18n.t(R.string.stage_connected, "Connected")
                startStats()
                startRemoteClipboardPolling(connection)
            }
        }

        override fun onAuthenticated(method: String) {
            postForConnection(connection) {
                authMethod = method
                stage = I18n.t(R.string.stage_auth_ok, "Authenticated, loading screen…")
            }
        }

        override fun onFrame(dirty: DirtyRect?) {
            if (dirty == null || connection != connectionId) return
            val client = rfb ?: return
            val receivedAt = client.lastPixelFrameNanos
            val receiveNanos = client.activeFrameReceiveNanos
            val probe = textFrameProbe.get()
            if (probe != null && probe.connection == connection && receivedAt >= probe.writtenAt &&
                textFrameProbe.compareAndSet(probe, null)
            ) {
                Log.d("ScreenPortTiming", "next_pixel_frame_ms=${(receivedAt - probe.writtenAt) / 1_000_000}")
            }
            // Sample frame arrivals once per second: at 30 fps every frame would
            // flush the 200-entry ring and hide the input/SSH diagnostics.
            val now = System.nanoTime()
            val bits = client.currentPixelFormat.bitsPerPixel
            if (bits != activeColorBits) {
                postForConnection(connection) { activeColorBits = bits }
            }
            if (now - lastFrameDiagnosticNanos >= 1_000_000_000L) {
                lastFrameDiagnosticNanos = now
                val kb = (client.lastFrameBytes + 512) / 1024
                val enc = client.lastFrameEncoding.ifEmpty { "-" }
                recordDiagnostic("帧 ${dirty.width}×${dirty.height} ${kb}KB $enc ${bits}bit active=${receiveNanos / 1_000_000}ms")
            }
            if (receiveNanos > 0) postForConnection(connection) { observeVirtualFrame(receivedAt, receiveNanos) }
            copyFrame(connection, dirty)
        }

        override fun onClipboard(text: String) {
            postForConnection(connection) { handleRemoteClipboard(text) }
        }

        override fun onCursor(cursor: RemoteCursor) {
            if (connection != connectionId) return
            val graphic = if (cursor.width > 0 && cursor.height > 0 && cursor.argb.size >= cursor.width * cursor.height) {
                val bmp = Bitmap.createBitmap(cursor.width, cursor.height, Bitmap.Config.ARGB_8888)
                bmp.setPixels(cursor.argb, 0, cursor.width, 0, 0, cursor.width, cursor.height)
                CursorGraphic(bmp, cursor.hotspotX, cursor.hotspotY, cursor.kind)
            } else {
                null
            }
            postForConnection(connection) {
                remoteCursor = graphic
            }
        }

        override fun onBell() {
            // macOS terminal bell; nothing audible on the phone.
        }
    }

    init {
        runCatching { clipboardManager?.addPrimaryClipChangedListener(clipboardListener) }
        SessionWindowState.autoPip = initialSettings.pictureInPicture
        SessionWindowState.aspectRatio = 1.6f
    }

    // --- Connection lifecycle ----------------------------------------------------

    fun connect(isAutoReconnect: Boolean = false) {
        if (job?.isActive == true) return
        reconnectJob?.cancel()
        reconnectJob = null
        if (isAutoReconnect) {
            teardownForReconnect()
        } else {
            teardown()
            phase = SessionPhase.CONNECTING
            reconnecting = false
            reconnectAttempt = 0
        }
        val connection = connectionId
        stage = when {
            isAutoReconnect -> I18n.t(R.string.stage_reconnecting, "Reconnecting (%1\$d/%2\$d)…", reconnectAttempt, maxReconnectAttempts)
            profile.fallbackHost.isNotBlank() -> I18n.t(R.string.stage_probing, "Finding reachable address…")
            profile.sshEnabled -> I18n.t(R.string.stage_ssh, "Establishing SSH tunnel…")
            else -> I18n.t(R.string.stage_connecting_to, "Connecting to %1\$s…", profile.endpoint)
        }
        error = null
        authMethod = ""
        framesPerSecond = 0
        bytesPerSecond = 0
        if (!isAutoReconnect) {
            automaticResolutionIndex = -1
            userMovedPointerSinceConnect = false
        }
        lastFrameDiagnosticNanos = 0L
        resetResolutionSamples()

        job = scope.launch {
            var activeTransport: RfbTransport? = null
            try {
                withContext(Dispatchers.IO) {
                    val resolvedProfile = selectReachableProfile(profile)
                    if (connection != connectionId) throw CancellationException()
                    if (resolvedProfile.host != profile.host) {
                        recordDiagnostic("主地址不可达，自动切换备用地址 ${resolvedProfile.host}")
                    }
                    postForConnection(connection) {
                        activeEndpoint = resolvedProfile.endpoint
                        if (!isAutoReconnect) {
                            stage = if (resolvedProfile.sshEnabled) {
                                I18n.t(R.string.stage_ssh, "Establishing SSH tunnel…")
                            } else {
                                I18n.t(R.string.stage_connecting_to, "Connecting to %1\$s…", resolvedProfile.endpoint)
                            }
                        }
                    }
                    val newTransport = createTransport(resolvedProfile, store, appContext.cacheDir)
                    activeTransport = newTransport
                    transport = newTransport

                    val targetHost = if (resolvedProfile.sshEnabled) resolvedProfile.effectiveSshHost else resolvedProfile.host
                    val lanHost = isLanHost(targetHost)
                    sessionIsLanHost = lanHost
                    var activeFormat = initialPixelFormatFor(qualityMode, lanHost)
                    var activeVirtualDisplay = usesVirtualDisplay
                    var fellBackFromVirtual = false
                    var firstAttempt = true
                    while (connection == connectionId) {
                        postForConnection(connection) { activeColorBits = activeFormat.bitsPerPixel }
                        val newSocket = if (firstAttempt) {
                            newTransport.open()
                        } else {
                            newTransport.openAdditionalSocket()
                        }
                        if (connection != connectionId) {
                            runCatching { newSocket.close() }
                            throw CancellationException()
                        }
                        newSocket.soTimeout = 20_000
                        val counter = CountingInputStream(newSocket.getInputStream())
                        if (firstAttempt && !isAutoReconnect) {
                            postForConnection(connection) { stage = I18n.t(R.string.stage_negotiating, "Negotiating Screen Sharing…") }
                        }
                        val newClient = RfbClient(
                            rawInput = counter,
                            rawOutput = newSocket.getOutputStream(),
                            credentials = Credentials(
                                username = resolvedProfile.username,
                                password = resolvedProfile.password,
                                authMode = resolvedProfile.authMode,
                                allowNone = resolvedProfile.authMode == AuthMode.NONE,
                            ),
                            callbacks = callbacks(connection),
                            options = RfbOptions(
                                appleVirtualDisplay = activeVirtualDisplay,
                                viewOnly = viewOnly,
                                initialPixelFormat = activeFormat,
                                adaptivePixelFormat = qualityMode == QualityMode.AUTO && !activeVirtualDisplay,
                            ),
                        )
                        var modeSwitchTo: Boolean? = null
                        var formatSwitchTo: RfbPixelFormat? = null
                        try {
                            newClient.onDiagnostic = { message -> recordDiagnostic(message) }
                            synchronized(connectionLock) {
                                if (connection != connectionId) throw CancellationException()
                                activeSocket = newSocket
                                counting = counter
                                rfb = newClient
                            }
                            if (activeVirtualDisplay) {
                                val desiredSize = lastRequestedVirtualSize ?: run {
                                    val resources = appContext.resources
                                    val display = resources.configuration
                                    val density = resources.displayMetrics.density
                                    val window = IntSize(
                                        (display.screenWidthDp * density).roundToInt(),
                                        (display.screenHeightDp * density).roundToInt(),
                                    )
                                    virtualResolutions(window, virtualHiDpi).lastOrNull()?.size
                                }
                                desiredSize?.let { size ->
                                    lastRequestedVirtualSize = size
                                    newClient.requestVirtualDisplaySize(size.width, size.height, virtualHiDpi)
                                }
                            }
                            try {
                                newClient.connect()
                            } catch (unsupported: VirtualDisplayUnsupportedException) {
                                if (activeVirtualDisplay && !fellBackFromVirtual && connection == connectionId) {
                                    fellBackFromVirtual = true
                                    modeSwitchTo = false
                                    recordDiagnostic("虚拟屏不受支持（${unsupported.message}），自动回退保持 Mac 原屏")
                                    postForConnection(connection) {
                                        usesVirtualDisplay = false
                                        remoteCursor = null
                                        remoteWidth = 0
                                        remoteHeight = 0
                                        displayNotice = I18n.t(R.string.notice_fallback_physical, "Virtual display not supported on this host; switched to native Mac screen")
                                        stage = I18n.t(R.string.stage_switching_native, "Switching to native Mac screen…")
                                    }
                                } else {
                                    throw unsupported
                                }
                            } catch (failure: EOFException) {
                                throw RfbException(I18n.t(R.string.err_handshake_eof, "Screen Sharing closed during handshake (port %1\$d).", resolvedProfile.port), failure)
                            } catch (failure: SocketTimeoutException) {
                                throw RfbException(I18n.t(R.string.err_handshake_timeout, "Screen Sharing handshake timed out (port %1\$d).", resolvedProfile.port), failure)
                            }
                            if (modeSwitchTo == null) {
                                newSocket.soTimeout = 0
                                renegotiatingVirtualFormat.set(false)
                                if (!firstAttempt) {
                                    postForConnection(connection) {
                                        resetResolutionSamples()
                                        startStats()
                                    }
                                }
                                firstAttempt = false
                                newClient.loop()
                            }
                        } catch (io: IOException) {
                            val modeTarget = pendingDisplayModeSwitch.getAndSet(null)
                            if (modeTarget != null && connection == connectionId) {
                                modeSwitchTo = modeTarget
                            } else {
                                val switchTarget = pendingVirtualFormatSwitch.getAndSet(null)
                                if (switchTarget != null && connection == connectionId) {
                                    formatSwitchTo = switchTarget
                                } else {
                                    throw io
                                }
                            }
                        } finally {
                            synchronized(connectionLock) {
                                if (activeSocket === newSocket) activeSocket = null
                                if (rfb === newClient) rfb = null
                            }
                            runCatching { newSocket.close() }
                            runCatching { newClient.close() }
                        }
                        val nextMode = modeSwitchTo ?: pendingDisplayModeSwitch.getAndSet(null)
                        if (nextMode != null && connection == connectionId) {
                            val leavingVirtual = activeVirtualDisplay && !nextMode
                            activeVirtualDisplay = nextMode
                            if (nextMode) fellBackFromVirtual = false
                            firstAttempt = false
                            // Wait after socket close so macOS screensharingd destroys GlassPort Virtual
                            // Display and restores the Mac's native physical monitor resolution first.
                            Thread.sleep(if (leavingVirtual) 1800 else 300)
                            continue
                        }
                        val nextFormat = formatSwitchTo ?: pendingVirtualFormatSwitch.getAndSet(null)
                        if (nextFormat != null && connection == connectionId) {
                            activeFormat = nextFormat
                            firstAttempt = false
                            Thread.sleep(150)
                            continue
                        }
                        break
                    }
                }
                handleDisconnect(connection, null, I18n.t(R.string.err_server_closed, "The Mac closed the Screen Sharing connection. Please retry."))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                handleDisconnect(connection, failure, humanize(failure))
            } finally {
                renegotiatingVirtualFormat.set(false)
                pendingVirtualFormatSwitch.set(null)
                pendingDisplayModeSwitch.set(null)
                activeTransport?.let(::closeTransport)
            }
        }
    }

    private fun handleDisconnect(connection: Int, failure: Exception?, message: String) {
        postForConnection(connection) {
            job?.cancel()
            job = null
            if (everConnected && isAutoReconnectable(failure) && reconnectAttempt < maxReconnectAttempts) {
                val nextAttempt = reconnectAttempt + 1
                reconnectAttempt = nextAttempt
                reconnecting = true
                error = null
                stage = I18n.t(R.string.stage_reconnecting, "Reconnecting (%1\$d/%2\$d)…", nextAttempt, maxReconnectAttempts)
                recordDiagnostic("自动重连计划 $nextAttempt/$maxReconnectAttempts: $message")
                teardownForReconnect()
                reconnectJob?.cancel()
                reconnectJob = scope.launch {
                    delay(reconnectDelayMillis(nextAttempt))
                    if (phase != SessionPhase.CLOSED) connect(isAutoReconnect = true)
                }
                return@postForConnection
            }
            reconnecting = false
            reconnectAttempt = 0
            teardown()
            phase = SessionPhase.ERROR
            error = message
            stage = ""
        }
    }

    fun retry() {
        reconnectJob?.cancel()
        reconnectJob = null
        job?.cancel()
        job = null
        reconnectAttempt = 0
        reconnecting = false
        connect(isAutoReconnect = false)
    }

    fun disconnect() {
        everConnected = false
        reconnectJob?.cancel()
        reconnectJob = null
        job?.cancel()
        job = null
        reconnecting = false
        reconnectAttempt = 0
        teardown()
        stopStats()
        phase = SessionPhase.CLOSED
        stage = I18n.t(R.string.stage_disconnected, "Disconnected")
    }

    fun close() {
        everConnected = false
        reconnectJob?.cancel()
        reconnectJob = null
        job?.cancel()
        job = null
        reconnecting = false
        reconnectAttempt = 0
        teardown()
        stopStats()
        mainHandler.removeCallbacksAndMessages(null)
        runCatching {
            clipboardManager?.removePrimaryClipChangedListener(clipboardListener)
        }
        inputExecutor.shutdownNow()
        clipboardExecutor.shutdownNow()
        scope.cancel()
        phase = SessionPhase.CLOSED
    }

    /** Tears down only the broken socket/transport while keeping the last bitmap visible. */
    private fun teardownForReconnect() {
        pendingVirtualFormatSwitch.set(null)
        pendingDisplayModeSwitch.set(null)
        renegotiatingVirtualFormat.set(false)
        synchronized(connectionLock) {
            connectionId++
            activeSocket = null
            rfb = null
            counting = null
        }
        stopStats()
        pendingText?.let { finishText(it, I18n.t(R.string.session_text_reconnecting, "Connection interrupted. Draft kept while reconnecting…")) }
        textFrameProbe.set(null)
        transport?.let(::closeTransport)
        transport = null
        scrollAccumulator = 0f
        scrollController.reset()
        scrollWaitingForFrame = false
        mainHandler.removeCallbacks(scrollDrainRunnable)
        heldMouseButtons = 0
        isLeftDragging = false
        clipboardState.clearPendingLocalWrite()
        clipboardPollJob?.cancel()
        clipboardPollJob = null
        pendingRemotePullCallback?.invoke(I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept."))
        pendingRemotePullCallback = null
        synchronized(motionLock) { pendingMotion = null }
        if (!inputExecutor.isShutdown) {
            inputExecutor.execute {
                pressedKeys.clear()
                modifierKeyCounts.clear()
            }
        }
    }

    private fun teardown() {
        pendingVirtualFormatSwitch.set(null)
        pendingDisplayModeSwitch.set(null)
        renegotiatingVirtualFormat.set(false)
        synchronized(connectionLock) {
            connectionId++
            activeSocket = null
            rfb = null
            counting = null
        }
        lastRequestedVirtualSize = null
        stopStats()
        pendingText?.let { finishText(it, I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept.")) }
        textFrameProbe.set(null)
        lastPointerClick = null
        transport?.let(::closeTransport)
        transport = null
        scrollAccumulator = 0f
        scrollController.reset()
        scrollWaitingForFrame = false
        mainHandler.removeCallbacks(scrollDrainRunnable)
        heldMouseButtons = 0
        isLeftDragging = false
        clipboardState.clearPendingLocalWrite()
        clipboardPollJob?.cancel()
        clipboardPollJob = null
        pendingRemotePullCallback?.invoke(I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept."))
        pendingRemotePullCallback = null
        synchronized(motionLock) { pendingMotion = null }
        synchronized(bitmapLock) {
            bitmap = null
            decodedBitmap = null
            captureScratch = IntArray(0)
        }
        frameDispatchPending.set(false)
        if (!inputExecutor.isShutdown) {
            inputExecutor.execute {
                pressedKeys.clear()
                modifierKeyCounts.clear()
            }
        }
        remoteWidth = 0
        remoteHeight = 0
        userMovedPointerSinceConnect = false
        remoteCursor = null
    }

    private fun closeTransport(active: RfbTransport) {
        Dispatchers.IO.dispatch(EmptyCoroutineContext) { runCatching { active.close() } }
    }

    private fun fail(connection: Int, message: String) {
        postForConnection(connection) {
            job?.cancel()
            job = null
            teardown()
            phase = SessionPhase.ERROR
            error = message
            stage = ""
        }
    }

    private inline fun postForConnection(connection: Int, crossinline action: () -> Unit) {
        mainHandler.post {
            if (connection == connectionId && phase != SessionPhase.CLOSED) action()
        }
    }

    private fun humanize(t: Throwable): String {
        val message = t.message.orEmpty().trim()
        return when (t) {
            is RfbException -> localizeRfbError(message)
            is SshConnectionException -> message
            is EOFException -> I18n.t(R.string.err_eof, "Screen Sharing disconnected. Make sure your Mac is awake and retry.")
            is SocketTimeoutException ->
                I18n.t(R.string.err_timeout, "Connection timed out. Ensure your Mac is awake and Screen Sharing is enabled.")
            is ConnectException ->
                I18n.t(R.string.err_refused, "Unable to connect to %1\$s. Check address/port and macOS Screen Sharing.", profile.endpoint)
            is UnknownHostException ->
                I18n.t(R.string.err_unknown_host, "Cannot find host %1\$s. Check the address or Mac IP.", profile.host)
            is NoRouteToHostException ->
                I18n.t(R.string.err_no_route, "Network unreachable. Make sure your phone and Mac are on the same Wi-Fi or Tailscale.")
            is IOException -> I18n.t(R.string.err_io, "Connection interrupted. Check your network and Mac, then retry.")
            else -> I18n.t(R.string.err_generic, "Connection failed: %1\$s", message.ifBlank { t.javaClass.simpleName })
        }
    }

    private fun localizeRfbError(message: String): String {
        if (message.isBlank()) return I18n.t(R.string.err_rfb_generic, "Remote desktop protocol error")
        return when {
            message == "服务器拒绝连接" -> I18n.t(R.string.err_rfb_server_rejected, "The Mac rejected the connection.")
            message == "这台 Mac 需要登录账户，请填写用户名和密码" || message == "Apple 认证需要 Mac 用户名和登录密码" ->
                I18n.t(R.string.err_rfb_needs_mac_account, "This Mac requires a macOS login username and password.")
            message == "这台 Mac 需要密码" || message == "请填写 VNC 密码" ->
                I18n.t(R.string.err_rfb_needs_vnc_password, "This Mac requires a VNC password.")
            message.startsWith("认证失败（错误码 ") -> {
                val code = message.substringAfter("认证失败（错误码 ").substringBefore("）").toIntOrNull() ?: 1
                I18n.t(R.string.err_rfb_auth_failed, "Authentication failed (code %1\$d).", code)
            }
            message.startsWith("远程屏幕过大（") -> {
                val dims = message.substringAfter("远程屏幕过大（").substringBefore("）").ifBlank { "?" }
                I18n.t(R.string.err_rfb_screen_too_large, "Remote screen (%1\$s) exceeds device decoding or memory capacity.", dims)
            }
            message.contains("虚拟显示器") ->
                I18n.t(R.string.err_rfb_virtual_unsupported, "This Mac does not support virtual display configuration. Check macOS version and account login.")
            else -> I18n.t(R.string.err_rfb_protocol_error, "Remote desktop protocol error (%1\$s).", message)
        }
    }

    // --- Framebuffer -------------------------------------------------------------

    private fun copyFrame(connection: Int, dirty: DirtyRect) {
        if (connection != connectionId) return
        val client = rfb ?: return
        val width = client.width
        val height = client.height
        if (width <= 0 || height <= 0) return
        var rect = dirty
        if (rect.width <= 0 || rect.height <= 0) return
        if (rect.x < 0 || rect.y < 0 || rect.x + rect.width > width || rect.y + rect.height > height) {
            rect = DirtyRect(0, 0, width, height)
        }

        val count = rect.width * rect.height
        val scratch = synchronized(bitmapLock) {
            if (connection != connectionId) return
            if (captureScratch.size < count) captureScratch = IntArray(count)
            captureScratch
        }
        client.readRegion(rect.x, rect.y, rect.width, rect.height, scratch)
        synchronized(bitmapLock) {
            if (connection != connectionId) return
            var current = decodedBitmap
            if (current == null || current.width != width || current.height != height) {
                current = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                decodedBitmap = current
            }
            current.setPixels(scratch, 0, rect.width, rect.x, rect.y, rect.width, rect.height)
            if (frameDispatchPending.compareAndSet(false, true)) {
                postForConnection(connection) {
                    synchronized(bitmapLock) {
                        frameDispatchPending.set(false)
                        decodedBitmap?.let {
                            bitmap = it
                            updateDisplayedGeometry(it.width, it.height)
                            frameTick++
                        }
                    }
                    scrollController.onFrameArrived(SystemClock.elapsedRealtime())
                    if (scrollController.pendingCount != 0) {
                        drainPendingScroll()
                    } else {
                        scrollWaitingForFrame = false
                    }
                }
            }
        }
    }

    private fun updateDisplayedGeometry(width: Int, height: Int) {
        if (remoteWidth == width && remoteHeight == height) return
        val shouldCenter = remoteWidth == 0 || !userMovedPointerSinceConnect
        val prevW = remoteWidth
        val prevH = remoteHeight
        remoteWidth = width
        remoteHeight = height
        if (shouldCenter) {
            cursorX = width / 2f
            cursorY = height / 2f
            if (!viewOnly) {
                val cx = cursorX.roundToInt()
                val cy = cursorY.roundToInt()
                submitMotion(cx, cy, heldMouseButtons)
            }
            cursorSpotlightToken++
        } else if (prevW > 0 && prevH > 0) {
            cursorX = (cursorX * width / prevW.toFloat()).coerceIn(0f, (width - 1).toFloat())
            cursorY = (cursorY * height / prevH.toFloat()).coerceIn(0f, (height - 1).toFloat())
        } else {
            cursorX = cursorX.coerceIn(0f, (width - 1).toFloat())
            cursorY = cursorY.coerceIn(0f, (height - 1).toFloat())
        }
        lastPointerClick = null
        SessionWindowState.aspectRatio = aspectRatioFor(width, height)
    }

    private fun aspectRatioFor(width: Int, height: Int): Float {
        if (width <= 0 || height <= 0) return 1.6f
        return (width.toFloat() / height.toFloat()).coerceIn(0.42f, 2.39f)
    }

    // --- Connection stats --------------------------------------------------------

    private fun startStats() {
        lastStatsBytes = counting?.bytesRead?.get() ?: 0L
        lastStatsFrames = rfb?.framesReceived ?: 0L
        lastStatsAt = SystemClock.elapsedRealtime()
        mainHandler.removeCallbacks(statsRunnable)
        mainHandler.postDelayed(statsRunnable, 1000)
    }

    private fun stopStats() {
        mainHandler.removeCallbacks(statsRunnable)
    }

    // --- Clipboard ---------------------------------------------------------------

    fun updateClipboardSync(enabled: Boolean) {
        clipboardSync = enabled
        settings = settings.copy(clipboardSync = enabled)
        store.saveSettings(settings)
    }

    fun toggleViewOnly() {
        viewOnly = !viewOnly
        val observe = viewOnly
        submitInput(allowViewOnly = true) { it.setViewOnly(observe) }
    }

    fun setPictureInPictureEnabled(enabled: Boolean) {
        settings = settings.copy(pictureInPicture = enabled)
        store.saveSettings(settings)
        SessionWindowState.autoPip = enabled
    }

    private fun readLocalClipSnapshot(): LocalClipSnapshot? {
        val clip = runCatching { clipboardManager?.primaryClip }.getOrNull() ?: return null
        if (clip.itemCount == 0) return null
        val text = runCatching { clip.getItemAt(0).coerceToText(appContext)?.toString() }.getOrNull()
            ?: return null
        val timestamp = runCatching { clip.description?.timestamp ?: 0L }.getOrDefault(0L)
        return LocalClipSnapshot(text, timestamp)
    }

    private fun onLocalClipboardChanged() {
        syncLocalClipboard(force = false)
    }

    /**
     * Called when the activity regains window focus (Android 10+ grants clipboard access here).
     * First flushes any pending Mac→Phone write that couldn't commit while a dialog/sheet held focus,
     * then checks whether the user actually copied new text on the phone.
     */
    fun onWindowFocusGained() {
        if (!clipboardSync || phase != SessionPhase.CONNECTED) return
        val pendingRemote = clipboardState.pendingLocalWrite
        if (pendingRemote != null) {
            writeToLocalClipboard(pendingRemote)
        }
        if (!viewOnly) {
            syncLocalClipboard(force = false)
        }
    }

    private fun writeToLocalClipboard(text: String) {
        val before = readLocalClipSnapshot()
        if (before?.text == text) {
            clipboardState.confirmLocalWrite(before, text)
            return
        }
        runCatching {
            clipboardManager?.setPrimaryClip(ClipData.newPlainText("Mac", text))
        }
        clipboardState.confirmLocalWrite(readLocalClipSnapshot(), text)
    }

    /**
     * Reads Android's current clipboard (when window focus permits) and pushes it to the Mac
     * only if the phone's clipboard actually changed since last observed (or [force] is true).
     */
    fun syncLocalClipboard(force: Boolean = false, onResult: ((String?) -> Unit)? = null) {
        if ((!clipboardSync && !force) || viewOnly || phase != SessionPhase.CONNECTED) {
            onResult?.invoke(I18n.t(R.string.err_clip_not_ready, "Session is not ready to sync clipboard."))
            return
        }
        val snapshot = readLocalClipSnapshot()
        if (snapshot == null || snapshot.text.isBlank()) {
            onResult?.invoke(I18n.t(R.string.err_clip_empty_phone, "Phone clipboard is empty or clipboard access is not focused yet."))
            return
        }
        if (snapshot.text.length > 256 * 1024) {
            onResult?.invoke(I18n.t(R.string.err_clip_too_long, "Clipboard content is too large (over 256 KB)."))
            return
        }
        if (!clipboardState.shouldPushLocal(snapshot, force)) {
            onResult?.invoke(null)
            return
        }
        pushClipboardToMac(snapshot.text, sendCmdV = false, onResult = onResult)
    }

    /** Syncs the phone's current clipboard to the Mac and immediately sends ⌘V. */
    fun pasteLocalClipboardToMac(onResult: (String?) -> Unit) {
        if (viewOnly || phase != SessionPhase.CONNECTED) {
            onResult(I18n.t(R.string.err_clip_not_ready, "Session is not ready to sync clipboard."))
            return
        }
        val snapshot = readLocalClipSnapshot()
        if (snapshot == null || snapshot.text.isBlank()) {
            onResult(I18n.t(R.string.err_clip_empty_phone, "Phone clipboard is empty or clipboard access is not focused yet."))
            return
        }
        if (snapshot.text.length > 256 * 1024) {
            onResult(I18n.t(R.string.err_clip_too_long, "Clipboard content is too large (over 256 KB)."))
            return
        }
        clipboardState.shouldPushLocal(snapshot, force = true)
        pushClipboardToMac(snapshot.text, sendCmdV = true, onResult = onResult)
    }

    /**
     * One-tap paste for the keyboard dock: pushes newer phone clipboard text if changed,
     * otherwise sends ⌘V directly so Mac-copied content is never overwritten.
     */
    fun pasteSmart() {
        if (viewOnly || phase != SessionPhase.CONNECTED) return
        if (clipboardSync) {
            val snapshot = readLocalClipSnapshot()
            if (snapshot != null && snapshot.text.isNotBlank() && snapshot.text.length <= 256 * 1024 &&
                clipboardState.shouldPushLocal(snapshot, force = false)
            ) {
                pushClipboardToMac(snapshot.text, sendCmdV = true, onResult = null)
                return
            }
        }
        tapKey('v'.code, KeyModifiers(meta = true))
    }

    private fun pushClipboardToMac(
        text: String,
        sendCmdV: Boolean,
        onResult: ((String?) -> Unit)?,
    ) {
        val client = rfb ?: run {
            onResult?.invoke(I18n.t(R.string.err_clip_not_ready, "Session is not ready to sync clipboard."))
            return
        }
        val connection = connectionId
        val ssh = transport as? SshTransport
        val useSsh = ssh != null && client.isAppleServer &&
            profile.chinesePasteChannel == ChinesePasteChannel.SSH
        clipboardState.notePushedToRemote(text)
        lastRemoteClipboard = text
        if (useSsh) {
            if (clipboardExecutor.isShutdown) {
                onResult?.invoke(I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept."))
                return
            }
            clipboardExecutor.execute {
                if (connection != connectionId || rfb !== client) {
                    postForConnection(connection) { onResult?.invoke(I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept.")) }
                    return@execute
                }
                val started = System.nanoTime()
                var usedChannel = "SSH"
                var failureMsg: String? = null
                try {
                    checkNotNull(ssh).copyTextToMac(text)
                } catch (sshFailure: IOException) {
                    recordDiagnostic("SSH 同步剪贴板失败，回退 RFB: ${sshFailure.message}")
                    usedChannel = "RFB-fallback"
                    try {
                        client.sendClientCutText(text)
                    } catch (rfbFailure: IOException) {
                        failureMsg = rfbFailure.message ?: I18n.t(R.string.err_clip_sync_failed, "Clipboard sync failed.")
                    }
                }
                val elapsedMs = (System.nanoTime() - started) / 1_000_000
                recordDiagnostic("剪贴板同步 len=${text.length} channel=$usedChannel ${elapsedMs}ms ok=${failureMsg == null}")
                if (failureMsg != null) {
                    postForConnection(connection) { onResult?.invoke(failureMsg) }
                    return@execute
                }
                if (sendCmdV) {
                    enqueueInput(client) { active ->
                        if (rfb === active) pressCombo(active, 'v'.code, KeyModifiers(meta = true))
                        postForConnection(connection) { onResult?.invoke(null) }
                    }
                } else {
                    postForConnection(connection) { onResult?.invoke(null) }
                }
            }
            return
        }

        val queued = submitInput { active ->
            val started = System.nanoTime()
            active.sendClientCutText(text)
            val elapsedMs = (System.nanoTime() - started) / 1_000_000
            recordDiagnostic("剪贴板同步 len=${text.length} channel=RFB ${elapsedMs}ms ok=true")
            if (sendCmdV) {
                Thread.sleep(40)
                if (rfb === active) pressCombo(active, 'v'.code, KeyModifiers(meta = true))
            }
            postForConnection(connection) { onResult?.invoke(null) }
        }
        if (!queued) {
            onResult?.invoke("会话尚未就绪")
        }
    }

    private fun startRemoteClipboardPolling(connection: Int) {
        clipboardPollJob?.cancel()
        clipboardPollJob = scope.launch {
            while (connection == connectionId && phase == SessionPhase.CONNECTED) {
                delay(1_500)
                if (connection != connectionId || phase != SessionPhase.CONNECTED) break
                if (!clipboardSync) continue
                if (transport is SshTransport) {
                    pullRemoteClipboard(force = false, silent = true)
                }
            }
        }
    }

    /**
     * Pulls the Mac's current plain-text clipboard onto the phone.
     * - With SSH enabled: reads UTF-8 text via the persistent out-of-band `pbpaste` helper.
     * - Direct Virtual Display without SSH: sends Apple `0x0b` fetch and parses `0x1f` reply.
     */
    fun pullRemoteClipboard(
        force: Boolean = false,
        silent: Boolean = false,
        onResult: ((String?) -> Unit)? = null,
    ) {
        val client = rfb
        if (client == null || phase != SessionPhase.CONNECTED) {
            onResult?.invoke(I18n.t(R.string.err_clip_not_ready, "Session is not ready to sync clipboard."))
            return
        }
        val connection = connectionId
        val ssh = transport as? SshTransport
        if (ssh != null) {
            if (clipboardExecutor.isShutdown) {
                onResult?.invoke(I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept."))
                return
            }
            if (silent && !clipboardPollInFlight.compareAndSet(false, true)) return
            if (!silent) clipboardPollInFlight.set(true)
            clipboardExecutor.execute {
                try {
                    if (connection != connectionId || rfb !== client) {
                        postForConnection(connection) { onResult?.invoke(I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept.")) }
                        return@execute
                    }
                    val text = ssh.readTextFromMac()
                    postForConnection(connection) {
                        if (text.isEmpty()) {
                            if (!silent) onResult?.invoke(I18n.t(R.string.err_clip_empty_mac, "Mac clipboard is empty."))
                        } else {
                            handleRemoteClipboard(text, force = force)
                            onResult?.invoke(null)
                        }
                    }
                } catch (failure: IOException) {
                    if (!silent) {
                        recordDiagnostic("获取 Mac 剪贴板失败: ${failure.message}")
                        postForConnection(connection) {
                            onResult?.invoke(failure.message ?: I18n.t(R.string.err_clip_sync_failed, "Clipboard sync failed."))
                        }
                    }
                } finally {
                    clipboardPollInFlight.set(false)
                }
            }
            return
        }

        if (usesVirtualDisplay) {
            if (onResult != null) {
                pendingRemotePullCallback = onResult
                scope.launch {
                    delay(2_500)
                    if (pendingRemotePullCallback === onResult) {
                        pendingRemotePullCallback = null
                        onResult(I18n.t(R.string.err_clip_mac_not_text, "Mac returned no plain-text clipboard content."))
                    }
                }
            }
            val queued = submitInput(allowViewOnly = true) { it.requestApplePasteboard() }
            if (!queued && onResult != null) {
                if (pendingRemotePullCallback === onResult) pendingRemotePullCallback = null
                onResult(I18n.t(R.string.err_clip_not_ready, "Session is not ready to sync clipboard."))
            }
            return
        }

        if (force) {
            if (lastRemoteClipboard.isNotEmpty()) {
                handleRemoteClipboard(lastRemoteClipboard, force = true)
                onResult?.invoke(null)
            } else {
                onResult?.invoke(I18n.t(R.string.err_clip_no_mac_text, "No Mac clipboard text received yet (copy text on your Mac first)."))
            }
        }
    }

    private fun scheduleRemoteClipboardPullAfterAction(delayMs: Long) {
        if (!clipboardSync || phase != SessionPhase.CONNECTED) return
        val connection = connectionId
        scope.launch {
            delay(delayMs)
            if (connection == connectionId && phase == SessionPhase.CONNECTED && clipboardSync) {
                pullRemoteClipboard(force = false, silent = true)
            }
        }
    }

    private fun handleRemoteClipboard(text: String, force: Boolean = false) {
        var value = text
        if (value.length > 512 * 1024) value = value.take(512 * 1024)
        val pendingCallback = pendingRemotePullCallback.also { pendingRemotePullCallback = null }
        if (value.isEmpty()) {
            pendingCallback?.invoke(I18n.t(R.string.err_clip_empty_mac, "Mac clipboard is empty."))
            return
        }
        if (!clipboardSync && !force && pendingCallback == null) return
        val shouldWrite = clipboardState.onRemoteReceived(value, force = force || pendingCallback != null)
        lastRemoteClipboard = value
        if (shouldWrite) {
            writeToLocalClipboard(value)
            recordDiagnostic("收到 Mac 剪贴板 len=${value.length}")
        }
        pendingCallback?.invoke(null)
    }

    // --- Input -------------------------------------------------------------------

    private fun submitInput(allowViewOnly: Boolean = false, block: (RfbClient) -> Unit): Boolean {
        val client = rfb ?: return false
        if (phase != SessionPhase.CONNECTED || (viewOnly && !allowViewOnly) || inputExecutor.isShutdown) return false
        synchronized(motionLock) { pendingMotion = null }
        enqueueInput(client, block)
        return true
    }

    private fun enqueueInput(client: RfbClient, block: (RfbClient) -> Unit) {
        val connection = connectionId
        inputExecutor.execute {
            if (connection != connectionId || rfb !== client) return@execute
            try {
                block(client)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            } catch (failure: IOException) {
                if (renegotiatingVirtualFormat.get() ||
                    pendingVirtualFormatSwitch.get() != null ||
                    pendingDisplayModeSwitch.get() != null
                ) return@execute
                handleDisconnect(connection, failure, humanize(failure))
            }
        }
    }

    private fun submitMotion(x: Int, y: Int, mask: Int) {
        val client = rfb ?: return
        if (phase != SessionPhase.CONNECTED || viewOnly || inputExecutor.isShutdown) return
        val motion = synchronized(motionLock) {
            val current = pendingMotion
            if (current != null && current.client === client && current.mask == mask) {
                current.x = x
                current.y = y
                return
            }
            PointerMotion(client, mask, x, y).also { pendingMotion = it }
        }
        enqueueInput(client) {
            val (px, py) = synchronized(motionLock) {
                if (pendingMotion === motion) pendingMotion = null
                motion.x to motion.y
            }
            it.sendPointerEvent(px, py, mask)
        }
    }

    fun touchpadMove(deltaX: Float, deltaY: Float, surfaceWidthPx: Float) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        val width = remoteWidth
        val height = remoteHeight
        if (width <= 0 || height <= 0 || surfaceWidthPx <= 0f) return
        val sensitivity = 1.35f
        val scale = width / surfaceWidthPx * sensitivity
        userMovedPointerSinceConnect = true
        cursorX = (cursorX + deltaX * scale).coerceIn(0f, (width - 1).toFloat())
        cursorY = (cursorY + deltaY * scale).coerceIn(0f, (height - 1).toFloat())
        sendPointerAtCursor(heldMouseButtons)
    }

    fun setCursor(x: Float, y: Float, buttonMask: Int = 0) {
        val width = remoteWidth
        val height = remoteHeight
        if (width <= 0 || height <= 0) return
        userMovedPointerSinceConnect = true
        cursorX = x.coerceIn(0f, (width - 1).toFloat())
        cursorY = y.coerceIn(0f, (height - 1).toFloat())
        sendPointerAtCursor(buttonMask)
    }

    private fun sendPointerAtCursor(buttonMask: Int) {
        if (viewOnly) return
        val x = cursorX.roundToInt()
        val y = cursorY.roundToInt()
        submitMotion(x, y, buttonMask)
    }

    internal class PointerClick(val x: Int, val y: Int, val button: Int)

    internal var lastPointerClick by mutableStateOf<PointerClick?>(null)
        private set

    fun click(button: Int = 1) {
        enqueueClick(button, moveFirst = false)
    }

    fun pressMouseButton(buttonMask: Int) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        userMovedPointerSinceConnect = true
        noteMouseActionForClipboard(buttonMask)
        heldMouseButtons = heldMouseButtons or buttonMask
        isLeftDragging = (heldMouseButtons and 1) != 0
        val x = cursorX.roundToInt()
        val y = cursorY.roundToInt()
        val mask = heldMouseButtons
        val queued = submitInput { it.sendPointerEvent(x, y, mask) }
        if (queued) lastPointerClick = PointerClick(x, y, buttonMask)
    }

    private fun noteMouseActionForClipboard(buttonMask: Int) {
        val now = System.nanoTime()
        if (buttonMask == 4) {
            lastRightClickNanos = now
        } else if (buttonMask == 1 && lastRightClickNanos != 0L && now - lastRightClickNanos <= 8_000_000_000L) {
            lastRightClickNanos = 0L
            // User likely clicked an item in the macOS context menu (e.g. Copy).
            scheduleRemoteClipboardPullAfterAction(350)
        }
    }

    fun releaseMouseButton(buttonMask: Int) {
        val previous = heldMouseButtons
        val next = previous and buttonMask.inv()
        heldMouseButtons = next
        isLeftDragging = (next and 1) != 0
        if (previous == next || phase != SessionPhase.CONNECTED) return
        val x = cursorX.roundToInt()
        val y = cursorY.roundToInt()
        submitInput(allowViewOnly = true) { it.sendPointerEvent(x, y, next) }
    }

    fun clickAt(x: Float, y: Float, button: Int = 1) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        userMovedPointerSinceConnect = true
        cursorX = x.coerceIn(0f, (remoteWidth - 1).coerceAtLeast(1).toFloat())
        cursorY = y.coerceIn(0f, (remoteHeight - 1).coerceAtLeast(1).toFloat())
        enqueueClick(button, moveFirst = true)
    }

    private fun enqueueClick(button: Int, moveFirst: Boolean) {
        userMovedPointerSinceConnect = true
        noteMouseActionForClipboard(button)
        val x = cursorX.roundToInt()
        val y = cursorY.roundToInt()
        val queued = submitInput { client ->
            client.sendPointerDown(x, y, button, moveFirst)
            Thread.sleep(8)
            client.sendPointerEvent(x, y, 0)
        }
        if (queued) lastPointerClick = PointerClick(x, y, button)
    }

    fun pointerDown(x: Float, y: Float, buttonMask: Int) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        userMovedPointerSinceConnect = true
        cursorX = x.coerceIn(0f, (remoteWidth - 1).coerceAtLeast(1).toFloat())
        cursorY = y.coerceIn(0f, (remoteHeight - 1).coerceAtLeast(1).toFloat())
        if ((buttonMask and 1) != 0) isLeftDragging = true
        val px = cursorX.roundToInt()
        val py = cursorY.roundToInt()
        submitInput {
            it.sendPointerDown(px, py, buttonMask, moveFirst = true)
        }
    }

    fun pointerMove(x: Float, y: Float, buttonMask: Int) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        cursorX = x.coerceIn(0f, (remoteWidth - 1).coerceAtLeast(1).toFloat())
        cursorY = y.coerceIn(0f, (remoteHeight - 1).coerceAtLeast(1).toFloat())
        val px = cursorX.roundToInt()
        val py = cursorY.roundToInt()
        submitMotion(px, py, buttonMask)
    }

    fun pointerUp(x: Float, y: Float) {
        isLeftDragging = false
        if (phase != SessionPhase.CONNECTED) return
        val px = x.coerceIn(0f, (remoteWidth - 1).coerceAtLeast(1).toFloat()).roundToInt()
        val py = y.coerceIn(0f, (remoteHeight - 1).coerceAtLeast(1).toFloat()).roundToInt()
        submitInput(allowViewOnly = true) { it.sendPointerEvent(px, py, 0) }
    }

    /** Two-finger scroll: positive delta scrolls up (wheel button 4). */
    fun scroll(deltaY: Float, x: Float = cursorX, y: Float = cursorY) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        scrollAccumulator += deltaY
        val threshold = 42f
        var ticks = 0
        val up = scrollAccumulator > 0
        while (abs(scrollAccumulator) >= threshold && ticks < 6) {
            if ((scrollAccumulator > 0) != up) break
            scrollAccumulator += if (up) -threshold else threshold
            ticks++
        }
        if (ticks == 0) return
        val mask = if (up) 8 else 16
        val px = x.roundToInt().coerceAtLeast(0)
        val py = y.roundToInt().coerceAtLeast(0)
        submitInput { client ->
            client.sendScrollTicks(px, py, mask, ticks)
        }
    }

    /**
     * Enqueues discrete scroll steps from the side scroll bar (+1 = up, -1 = down).
     * Paced by [LatencySafeScrollController] so high-latency links never accumulate runaway bursts.
     */
    fun enqueueScrollStep(steps: Int) {
        if (phase != SessionPhase.CONNECTED || viewOnly || steps == 0) return
        scrollController.enqueue(steps)
        drainPendingScroll()
    }

    /** Immediately drops any unsent scroll steps when the user lifts their finger off the scroll bar. */
    fun cancelPendingScroll() {
        scrollController.cancel()
        scrollWaitingForFrame = false
        mainHandler.removeCallbacks(scrollDrainRunnable)
    }

    private fun drainPendingScroll() {
        mainHandler.removeCallbacks(scrollDrainRunnable)
        if (phase != SessionPhase.CONNECTED || viewOnly) {
            scrollController.cancel()
            scrollWaitingForFrame = false
            return
        }
        val now = SystemClock.elapsedRealtime()
        val dispatch = scrollController.pollDispatch(now)
        if (dispatch != 0) {
            val mask = if (dispatch > 0) 8 else 16
            val ticks = abs(dispatch)
            val px = cursorX.roundToInt().coerceAtLeast(0)
            val py = cursorY.roundToInt().coerceAtLeast(0)
            submitInput { client ->
                client.sendScrollTicks(px, py, mask, ticks)
            }
        }
        scrollWaitingForFrame = scrollController.isWaitingForAck
        val nextDelay = scrollController.nextPollDelayMs(now)
        if (nextDelay != null) {
            mainHandler.postDelayed(scrollDrainRunnable, nextDelay)
        }
    }

    fun tapKey(keysym: Int, modifiers: KeyModifiers = KeyModifiers()) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        submitInput { client -> pressCombo(client, keysym, modifiers) }
        if (modifiers.meta && (keysym == 'c'.code || keysym == 'C'.code || keysym == 'x'.code || keysym == 'X'.code)) {
            scheduleRemoteClipboardPullAfterAction(280)
        }
    }

    private fun pressCombo(client: RfbClient, keysym: Int, modifiers: KeyModifiers) {
        client.sendKeyCombo(X11Keys.modifierKeysyms(modifiers), keysym)
    }

    fun requestFullFrame() {
        submitInput(allowViewOnly = true) { it.requestFullFrame() }
    }

    private class TextWrite(val complete: (String?) -> Unit)
    private data class TextFrameProbe(val connection: Int, val writtenAt: Long)
    private val textFrameProbe = AtomicReference<TextFrameProbe?>()
    private var pendingText: TextWrite? = null

    private fun finishText(write: TextWrite, error: String?) {
        if (pendingText !== write) return
        pendingText = null
        write.complete(error)
    }

    /** Completes on the main thread after local writes or when the connection is torn down. */
    fun sendText(text: String, typeOnly: Boolean, onComplete: (String?) -> Unit) {
        val client = rfb
        if (client == null || phase != SessionPhase.CONNECTED || viewOnly) {
            onComplete(I18n.t(R.string.session_text_cannot_send, "Cannot send text right now. Draft kept."))
            return
        }
        if (pendingText != null) {
            onComplete(I18n.t(R.string.session_text_busy, "Another text send is in progress. Draft kept."))
            return
        }
        val useKeys = typeOnly || text.all { it in ' '..'~' || it == '\n' || it == '\t' || it == '\r' }
        val ssh = transport as? SshTransport
        // Apple screen sharing defaults to SSH clipboard when SSH is active;
        // when connected directly (e.g. Tailscale/LAN without SSH), automatically
        // use Apple's in-band RFB pasteboard so Chinese & emoji input still works.
        val chineseViaSsh = !useKeys && client.isAppleServer &&
            profile.chinesePasteChannel == ChinesePasteChannel.SSH &&
            ssh != null
        val channel = when {
            useKeys -> "keys"
            chineseViaSsh -> "SSH"
            else -> "RFB"
        }
        val write = TextWrite(onComplete)
        pendingText = write
        val connection = connectionId
        val queuedAt = System.nanoTime()
        recordDiagnostic("文本提交 len=${text.length} channel=$channel")
        if (chineseViaSsh) {
            if (clipboardExecutor.isShutdown) {
                finishText(write, I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept."))
                return
            }
            clipboardExecutor.execute {
                if (connection != connectionId || rfb !== client) {
                    postForConnection(connection) { finishText(write, I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept.")) }
                    return@execute
                }
                val started = System.nanoTime()
                val sshStarted = System.nanoTime()
                recordDiagnostic("SSH 剪贴板开始 len=${text.length}")
                try {
                    checkNotNull(ssh).copyTextToMac(text)
                    recordDiagnostic("SSH 剪贴板完成 ${(System.nanoTime() - sshStarted) / 1_000_000}ms")
                } catch (failure: IOException) {
                    val elapsed = (System.nanoTime() - started) / 1_000_000
                    recordDiagnostic(
                        "SSH 剪贴板失败 ${(System.nanoTime() - sshStarted) / 1_000_000}ms: ${failure.message}",
                    )
                    val msg = failure.message ?: I18n.t(R.string.session_text_interrupted, "Send interrupted. Draft kept. Check remote input before retrying.")
                    Log.d("ScreenPortTiming", "text_queue_ms=${(started - queuedAt) / 1_000_000} text_write_ms=$elapsed ok=false")
                    recordDiagnostic(
                        "批量写入完成 len=${text.length} 排队=${(started - queuedAt) / 1_000_000}ms 写入=${elapsed}ms 结果=$msg",
                    )
                    postForConnection(connection) { finishText(write, msg) }
                    return@execute
                }
                if (connection != connectionId || rfb !== client || inputExecutor.isShutdown) {
                    postForConnection(connection) { finishText(write, I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept.")) }
                    return@execute
                }
                enqueueInput(client) { active ->
                    var error: String? = null
                    try {
                        if (rfb !== active) throw EOFException()
                        pressCombo(active, 'v'.code, KeyModifiers(meta = true))
                        val writtenAt = System.nanoTime()
                        if (connection == connectionId) textFrameProbe.set(TextFrameProbe(connection, writtenAt))
                    } catch (failure: Exception) {
                        error = I18n.t(R.string.session_text_interrupted, "Send interrupted. Draft kept. Check remote input before retrying.")
                        if (failure is IOException || failure is InterruptedException) throw failure
                    } finally {
                        val elapsed = (System.nanoTime() - started) / 1_000_000
                        Log.d("ScreenPortTiming", "text_queue_ms=${(started - queuedAt) / 1_000_000} text_write_ms=$elapsed ok=${error == null}")
                        recordDiagnostic(
                            "批量写入完成 len=${text.length} 排队=${(started - queuedAt) / 1_000_000}ms 写入=${elapsed}ms 结果=${error ?: "ok"}",
                        )
                        postForConnection(connection) { finishText(write, error) }
                    }
                }
            }
            return
        }
        if (!submitInput { active ->
            val started = System.nanoTime()
            var error: String? = null
            try {
                if (useKeys) {
                    writeTextKeys(active, text)
                } else {
                    val rfbStarted = System.nanoTime()
                    recordDiagnostic("RFB 剪贴板开始 len=${text.length}")
                    try {
                        active.sendClientCutText(text)
                        Thread.sleep(40)
                    } catch (failure: IOException) {
                        recordDiagnostic(
                            "RFB 剪贴板失败 ${(System.nanoTime() - rfbStarted) / 1_000_000}ms: ${failure.message}",
                        )
                        throw failure
                    }
                    recordDiagnostic("RFB 剪贴板完成 ${(System.nanoTime() - rfbStarted) / 1_000_000}ms")
                    if (rfb !== active) throw EOFException()
                    pressCombo(active, 'v'.code, KeyModifiers(meta = true))
                }
                val writtenAt = System.nanoTime()
                if (connection == connectionId) textFrameProbe.set(TextFrameProbe(connection, writtenAt))
            } catch (failure: Exception) {
                error = I18n.t(R.string.session_text_interrupted, "Send interrupted. Draft kept. Check remote input before retrying.")
                if (failure is IOException || failure is InterruptedException) throw failure
            } finally {
                val elapsed = (System.nanoTime() - started) / 1_000_000
                Log.d("ScreenPortTiming", "text_queue_ms=${(started - queuedAt) / 1_000_000} text_write_ms=$elapsed ok=${error == null}")
                recordDiagnostic(
                    "批量写入完成 len=${text.length} 排队=${(started - queuedAt) / 1_000_000}ms 写入=${elapsed}ms 结果=${error ?: "ok"}",
                )
                postForConnection(connection) { finishText(write, error) }
            }
        }) finishText(write, I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept."))
    }

    private fun writeTextKeys(client: RfbClient, text: String) {
        val keys = IntArray(if (client.isAppleServer) 8 else 64)
        var index = 0
        while (index < text.length) {
            if (rfb !== client) throw EOFException()
            var count = 0
            while (count < keys.size && index < text.length) {
                val codePoint = text.codePointAt(index)
                index += Character.charCount(codePoint)
                keys[count++] = when (codePoint) {
                    '\n'.code, '\r'.code -> X11Keys.RETURN
                    '\t'.code -> X11Keys.TAB
                    else -> if (codePoint in 0x20..0xFF) codePoint else 0x01000000 or codePoint
                }
            }
            client.sendKeyPresses(keys, count)
            recordDiagnostic("socket 按键 count=$count")
            if (client.isAppleServer && index < text.length) Thread.sleep(4)
        }
    }

    /** Handles physical keyboard events; returns true when consumed. */
    fun handleHardwareKey(event: KeyEvent): Boolean {
        if (phase != SessionPhase.CONNECTED) return false
        if (event.action != KeyEvent.ACTION_DOWN && event.action != KeyEvent.ACTION_UP) {
            return false
        }
        if (X11Keys.isModifierKey(event.keyCode)) return true
        if (viewOnly) return true
        val keysym = X11Keys.keysymFor(event) ?: return false
        val modifiers = X11Keys.modifiersFor(event)
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (event.repeatCount == 0) {
                submitInput { client ->
                    val modifierKeysyms = X11Keys.modifierKeysyms(modifiers)
                    pressedKeys[keysym] = modifierKeysyms
                    modifierKeysyms.forEach { modifier ->
                        val count = modifierKeyCounts.getOrDefault(modifier, 0)
                        if (count == 0) client.sendKeyEvent(modifier, true)
                        modifierKeyCounts[modifier] = count + 1
                    }
                    client.sendKeyEvent(keysym, true)
                }
            }
        } else {
            submitInput { client ->
                val modifierKeysyms = pressedKeys.remove(keysym) ?: return@submitInput
                client.sendKeyEvent(keysym, false)
                modifierKeysyms.asReversed().forEach { modifier ->
                    val count = modifierKeyCounts[modifier] ?: 0
                    when {
                        count <= 1 -> {
                            modifierKeyCounts.remove(modifier)
                            client.sendKeyEvent(modifier, false)
                        }
                        else -> modifierKeyCounts[modifier] = count - 1
                    }
                }
            }
        }
        return true
    }

    // --- Test/utility hooks ------------------------------------------------------

    fun currentPixel(x: Int, y: Int): Int = rfb?.pixelAt(x, y) ?: 0
}
