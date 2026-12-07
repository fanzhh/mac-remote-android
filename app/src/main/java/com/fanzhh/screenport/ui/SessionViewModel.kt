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
import com.fanzhh.screenport.data.AppSettings
import com.fanzhh.screenport.data.ChinesePasteChannel
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.ProfileStore
import com.fanzhh.screenport.net.createTransport
import com.fanzhh.screenport.net.RfbTransport
import com.fanzhh.screenport.net.SshConnectionException
import com.fanzhh.screenport.net.SshTransport
import com.fanzhh.screenport.protocol.AuthMode
import com.fanzhh.screenport.protocol.CountingInputStream
import com.fanzhh.screenport.protocol.Credentials
import com.fanzhh.screenport.protocol.DirtyRect
import com.fanzhh.screenport.protocol.KeyModifiers
import com.fanzhh.screenport.protocol.RfbCallbacks
import com.fanzhh.screenport.protocol.RfbClient
import com.fanzhh.screenport.protocol.RfbException
import com.fanzhh.screenport.protocol.RfbOptions
import com.fanzhh.screenport.protocol.X11Keys
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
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

/**
 * Owns one VNC session: the transport (direct or SSH), the RFB client, the
 * decoded framebuffer, input forwarding and clipboard sync.
 *
 * All socket writes happen on a dedicated input thread so that pointer moves
 * stay ordered and never block the UI thread.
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

    private var job: Job? = null

    @Volatile private var transport: RfbTransport? = null
    @Volatile private var rfb: RfbClient? = null
    @Volatile private var counting: CountingInputStream? = null
    @Volatile private var connectionId = 0
    private val frameDispatchPending = AtomicBoolean(false)

    val usesVirtualDisplay: Boolean
        get() = profile.appleVirtualDisplay && profile.sshEnabled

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
            appendLine("ScreenPort 诊断日志")
            appendLine("会话 ${profile.displayName} · ${profile.endpoint} · ssh=${profile.sshEnabled} · 虚拟显示=$usesVirtualDisplay")
            appendLine("生成 ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date())} · 条目 ${snapshot.size}")
            snapshot.forEach { appendLine("${it.atMillis}  ${it.message}") }
        }
        target.writeText(text)
        return text
    }

    private val displayResizeMutex = Mutex()

    suspend fun resizeVirtualDisplay(size: IntSize) {
        if (!usesVirtualDisplay) return
        val client = rfb ?: throw IOException("屏幕共享已断开")
        withContext(Dispatchers.IO) {
            displayResizeMutex.withLock {
                ensureActive()
                if (rfb === client) client.requestVirtualDisplaySize(size.width, size.height)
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
        lastActiveFrameNanos = 0L
        nextResolutionChangeNanos = System.nanoTime() + 6_000_000_000L
        slowFrames = 0
        fastFrames = 0
    }

    private fun observeVirtualFrame(receivedAt: Long, receiveNanos: Long) {
        if (automaticResolutionCount <= 1) return
        if (automaticResolutionIndex < 0) automaticResolutionIndex = automaticResolutionCount - 1
        if (lastActiveFrameNanos == 0L || receivedAt - lastActiveFrameNanos > 2_500_000_000L) {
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
        if (cooling) return
        val next = when {
            slowFrames >= 3 -> (automaticResolutionIndex + 1).coerceAtMost(automaticResolutionCount - 1)
            fastFrames >= 10 -> (automaticResolutionIndex - 1).coerceAtLeast(0)
            else -> return
        }
        if (next == automaticResolutionIndex) return
        nextResolutionChangeNanos = receivedAt + 12_000_000_000L
        slowFrames = 0
        fastFrames = 0
        val previous = automaticResolutionIndex
        automaticResolutionIndex = next
        recordDiagnostic("自动换档 $previous→$next")
    }

    // --- Observable session state ------------------------------------------------

    var phase by mutableStateOf(SessionPhase.CONNECTING)
        private set

    var stage by mutableStateOf("正在准备连接…")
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

    var cursorX by mutableFloatStateOf(0f)
        private set

    var cursorY by mutableFloatStateOf(0f)
        private set

    private var scrollAccumulator = 0f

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
                phase = SessionPhase.CONNECTED
                stage = "已连接"
                startStats()
            }
        }

        override fun onAuthenticated(method: String) {
            postForConnection(connection) {
                authMethod = method
                stage = "认证成功，正在加载画面…"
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
            if (now - lastFrameDiagnosticNanos >= 1_000_000_000L) {
                lastFrameDiagnosticNanos = now
                recordDiagnostic("帧 ${dirty.width}×${dirty.height} active=${receiveNanos / 1_000_000}ms")
            }
            if (receiveNanos > 0) postForConnection(connection) { observeVirtualFrame(receivedAt, receiveNanos) }
            copyFrame(connection, dirty)
        }

        override fun onClipboard(text: String) {
            postForConnection(connection) { handleRemoteClipboard(text) }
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

    fun connect() {
        if (job?.isActive == true) return
        teardown()
        val connection = connectionId
        val newTransport = createTransport(profile, store, appContext.cacheDir)
        transport = newTransport
        phase = SessionPhase.CONNECTING
        stage = if (profile.sshEnabled) "正在通过 SSH 建立隧道…" else "正在连接 ${profile.endpoint}…"
        error = null
        authMethod = ""
        framesPerSecond = 0
        bytesPerSecond = 0
        automaticResolutionIndex = -1
        lastFrameDiagnosticNanos = 0L
        resetResolutionSamples()

        job = scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val newSocket = newTransport.open()
                    if (connection != connectionId) throw CancellationException()
                    newSocket.soTimeout = 20_000
                    val counter = CountingInputStream(newSocket.getInputStream())
                    postForConnection(connection) { stage = "正在协商屏幕共享协议…" }
                    val newClient = RfbClient(
                        rawInput = counter,
                        rawOutput = newSocket.getOutputStream(),
                        credentials = Credentials(
                            username = profile.username,
                            password = profile.password,
                            authMode = profile.authMode,
                            allowNone = profile.authMode == AuthMode.NONE,
                        ),
                        callbacks = callbacks(connection),
                        options = RfbOptions(
                            appleVirtualDisplay = profile.appleVirtualDisplay && profile.sshEnabled,
                            viewOnly = viewOnly,
                        ),
                    )
                    try {
                        newClient.onDiagnostic = { message -> recordDiagnostic(message) }
                        synchronized(connectionLock) {
                            if (connection != connectionId) throw CancellationException()
                            counting = counter
                            rfb = newClient
                        }
                        if (usesVirtualDisplay) {
                            val resources = appContext.resources
                            val display = resources.configuration
                            val density = resources.displayMetrics.density
                            val window = IntSize(
                                (display.screenWidthDp * density).roundToInt(),
                                (display.screenHeightDp * density).roundToInt(),
                            )
                            virtualResolutions(window).lastOrNull()?.size?.let { size ->
                                newClient.requestVirtualDisplaySize(size.width, size.height)
                            }
                        }
                        try {
                            newClient.connect()
                        } catch (failure: EOFException) {
                            throw RfbException("屏幕共享在握手时提前关闭。请检查 Mac 的屏幕共享和端口 ${profile.port}。", failure)
                        } catch (failure: SocketTimeoutException) {
                            throw RfbException("屏幕共享握手超时。请检查 Mac 的屏幕共享和端口 ${profile.port}。", failure)
                        }
                        newSocket.soTimeout = 0
                        newClient.loop()
                    } finally {
                        runCatching { newSocket.close() }
                        runCatching { newClient.close() }
                    }
                }
                fail(connection, "服务器关闭了屏幕共享连接，请重试。")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                fail(connection, humanize(failure))
            } finally {
                closeTransport(newTransport)
            }
        }
    }

    fun retry() {
        connect()
    }

    fun disconnect() {
        job?.cancel()
        job = null
        teardown()
        stopStats()
        phase = SessionPhase.CLOSED
        stage = "已断开连接"
    }

    fun close() {
        job?.cancel()
        job = null
        teardown()
        stopStats()
        mainHandler.removeCallbacksAndMessages(null)
        runCatching {
            clipboardManager?.removePrimaryClipChangedListener(clipboardListener)
        }
        inputExecutor.shutdownNow()
        scope.cancel()
        phase = SessionPhase.CLOSED
    }

    private fun teardown() {
        synchronized(connectionLock) {
            connectionId++
            rfb = null
            counting = null
        }
        stopStats()
        pendingText?.let { finishText(it, "连接已断开，草稿已保留。重试前请检查远端输入。") }
        textFrameProbe.set(null)
        lastPointerClick = null
        transport?.let(::closeTransport)
        transport = null
        scrollAccumulator = 0f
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
            is RfbException -> message.ifBlank { "远程桌面协议错误" }
            is SshConnectionException -> message
            is EOFException -> "屏幕共享连接已断开。请确认 Mac 在线，然后重试。"
            is SocketTimeoutException ->
                "连接超时。请确认 Mac 已开机、与手机处于同一网络，并已打开屏幕共享。"
            is ConnectException ->
                "无法连接到 ${profile.endpoint}。请检查地址/端口，以及 Mac 的“屏幕共享”是否已开启。"
            is UnknownHostException ->
                "找不到主机 ${profile.host}。请检查地址拼写，或在路由器上确认 Mac 的 IP。"
            is NoRouteToHostException ->
                "网络不可达。请确认手机与 Mac 连接的是同一个 Wi-Fi。"
            is IOException -> "远程连接已中断。请确认网络及 Mac 在线，然后重试。"
            else -> if (message.isBlank()) "连接失败（${t.javaClass.simpleName}）" else "连接失败：$message"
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
                }
            }
        }
    }

    private fun updateDisplayedGeometry(width: Int, height: Int) {
        if (remoteWidth == width && remoteHeight == height) return
        cursorX = if (remoteWidth == 0) width / 2f else cursorX.coerceIn(0f, (width - 1).toFloat())
        cursorY = if (remoteHeight == 0) height / 2f else cursorY.coerceIn(0f, (height - 1).toFloat())
        remoteWidth = width
        remoteHeight = height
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

    private fun onLocalClipboardChanged() {
        if (!clipboardSync || viewOnly || phase != SessionPhase.CONNECTED) return
        val clip = runCatching { clipboardManager?.primaryClip }.getOrNull() ?: return
        if (clip.itemCount == 0) return
        val text = runCatching { clip.getItemAt(0).coerceToText(appContext)?.toString() }
            .getOrNull()
            ?: return
        if (text.isBlank() || text == lastRemoteClipboard) return
        if (text.length > 256 * 1024) return
        submitInput { it.sendClientCutText(text) }
    }

    private fun handleRemoteClipboard(text: String) {
        var value = text
        if (value.length > 512 * 1024) value = value.take(512 * 1024)
        lastRemoteClipboard = value
        if (!clipboardSync || value.isEmpty()) return
        if (value == runCatching { clipboardManager?.primaryClip }
                ?.getOrNull()?.getItemAt(0)?.coerceToText(appContext)?.toString()
        ) {
            return
        }
        runCatching {
            clipboardManager?.setPrimaryClip(ClipData.newPlainText("Mac", value))
        }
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
                fail(connection, humanize(failure))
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
        cursorX = (cursorX + deltaX * scale).coerceIn(0f, (width - 1).toFloat())
        cursorY = (cursorY + deltaY * scale).coerceIn(0f, (height - 1).toFloat())
        sendPointerAtCursor(0)
    }

    fun setCursor(x: Float, y: Float, buttonMask: Int = 0) {
        val width = remoteWidth
        val height = remoteHeight
        if (width <= 0 || height <= 0) return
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

    fun clickAt(x: Float, y: Float, button: Int = 1) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        cursorX = x.coerceIn(0f, (remoteWidth - 1).coerceAtLeast(1).toFloat())
        cursorY = y.coerceIn(0f, (remoteHeight - 1).coerceAtLeast(1).toFloat())
        enqueueClick(button, moveFirst = true)
    }

    private fun enqueueClick(button: Int, moveFirst: Boolean) {
        val x = cursorX.roundToInt()
        val y = cursorY.roundToInt()
        val queued = submitInput { client ->
            if (moveFirst) client.sendPointerEvent(x, y, 0)
            client.sendPointerEvent(x, y, button)
            Thread.sleep(24)
            client.sendPointerEvent(x, y, 0)
        }
        if (queued) lastPointerClick = PointerClick(x, y, button)
    }

    fun pointerDown(x: Float, y: Float, buttonMask: Int) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        cursorX = x.coerceIn(0f, (remoteWidth - 1).coerceAtLeast(1).toFloat())
        cursorY = y.coerceIn(0f, (remoteHeight - 1).coerceAtLeast(1).toFloat())
        val px = cursorX.roundToInt()
        val py = cursorY.roundToInt()
        submitInput {
            it.sendPointerEvent(px, py, 0)
            it.sendPointerEvent(px, py, buttonMask)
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
        var guard = 0
        while (abs(scrollAccumulator) >= threshold && guard++ < 12) {
            val up = scrollAccumulator > 0
            scrollAccumulator += if (up) -threshold else threshold
            val mask = if (up) 8 else 16
            val px = x.roundToInt().coerceAtLeast(0)
            val py = y.roundToInt().coerceAtLeast(0)
            submitInput { client ->
                client.sendPointerEvent(px, py, mask)
                Thread.sleep(16)
                client.sendPointerEvent(px, py, 0)
            }
        }
    }

    fun tapKey(keysym: Int, modifiers: KeyModifiers = KeyModifiers()) {
        if (phase != SessionPhase.CONNECTED || viewOnly) return
        submitInput { client -> pressCombo(client, keysym, modifiers) }
    }

    private fun pressCombo(client: RfbClient, keysym: Int, modifiers: KeyModifiers) {
        val modifierKeysyms = X11Keys.modifierKeysyms(modifiers)
        modifierKeysyms.forEach { client.sendKeyEvent(it, true) }
        client.sendKeyEvent(keysym, true)
        client.sendKeyEvent(keysym, false)
        modifierKeysyms.asReversed().forEach { client.sendKeyEvent(it, false) }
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
            onComplete("会话无法发送文本，草稿已保留。")
            return
        }
        if (pendingText != null) {
            onComplete("已有文字正在发送，草稿已保留。")
            return
        }
        val useKeys = typeOnly || text.all { it in ' '..'~' || it == '\n' || it == '\t' || it == '\r' }
        val ssh = transport as? SshTransport
        // Apple screen sharing defaults to the SSH clipboard; the RFB channel is
        // the experimental path that pastes over the existing screen-sharing socket.
        val chineseViaSsh = !useKeys && client.isAppleServer &&
            profile.chinesePasteChannel == ChinesePasteChannel.SSH
        if (chineseViaSsh && ssh == null) {
            onComplete("向这台 Mac 粘贴中文或表情需要启用 SSH 隧道，或在电脑设置中改用 RFB 剪贴板（实验）。")
            return
        }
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
        if (!submitInput { active ->
            val started = System.nanoTime()
            var error: String? = null
            try {
                if (useKeys) {
                    writeTextKeys(active, text)
                } else {
                    if (chineseViaSsh) {
                        val sshStarted = System.nanoTime()
                        recordDiagnostic("SSH 剪贴板开始 len=${text.length}")
                        try {
                            checkNotNull(ssh).copyTextToMac(text)
                            recordDiagnostic("SSH 剪贴板完成 ${(System.nanoTime() - sshStarted) / 1_000_000}ms")
                        } catch (failure: IOException) {
                            recordDiagnostic(
                                "SSH 剪贴板失败 ${(System.nanoTime() - sshStarted) / 1_000_000}ms: ${failure.message}",
                            )
                            error = "${failure.message ?: "主机剪贴板写入失败"}，草稿已保留。"
                            return@submitInput
                        }
                    } else {
                        val rfbStarted = System.nanoTime()
                        recordDiagnostic("RFB 剪贴板开始 len=${text.length}")
                        try {
                            active.sendClientCutText(text)
                            Thread.sleep(180)
                        } catch (failure: IOException) {
                            recordDiagnostic(
                                "RFB 剪贴板失败 ${(System.nanoTime() - rfbStarted) / 1_000_000}ms: ${failure.message}",
                            )
                            throw failure
                        }
                        recordDiagnostic("RFB 剪贴板完成 ${(System.nanoTime() - rfbStarted) / 1_000_000}ms")
                    }
                    if (rfb !== active) throw EOFException()
                    pressCombo(active, 'v'.code, KeyModifiers(meta = true))
                }
                val writtenAt = System.nanoTime()
                if (connection == connectionId) textFrameProbe.set(TextFrameProbe(connection, writtenAt))
            } catch (failure: Exception) {
                error = "发送中断，草稿已保留。重试前请检查远端输入。"
                if (failure is IOException || failure is InterruptedException) throw failure
            } finally {
                val elapsed = (System.nanoTime() - started) / 1_000_000
                Log.d("ScreenPortTiming", "text_queue_ms=${(started - queuedAt) / 1_000_000} text_write_ms=$elapsed ok=${error == null}")
                recordDiagnostic(
                    "批量写入完成 len=${text.length} 排队=${(started - queuedAt) / 1_000_000}ms 写入=${elapsed}ms 结果=${error ?: "ok"}",
                )
                postForConnection(connection) { finishText(write, error) }
            }
        }) finishText(write, "会话已断开，草稿已保留。")
    }

    private fun writeTextKeys(client: RfbClient, text: String) {
        val keys = IntArray(if (client.isAppleServer) 1 else 64)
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
            if (client.isAppleServer && index < text.length) Thread.sleep(8)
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
