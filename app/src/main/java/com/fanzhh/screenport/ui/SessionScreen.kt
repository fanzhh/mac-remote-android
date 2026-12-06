package com.fanzhh.screenport.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fanzhh.screenport.protocol.AuthMode
import com.fanzhh.screenport.protocol.KeyModifiers
import com.fanzhh.screenport.protocol.X11Keys
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Viewport zoom/pan shared between the toolbar and the canvas gestures. */
private class ViewTransform {
    var zoom by mutableFloatStateOf(1f)
    var pan by mutableStateOf(Offset.Zero)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionScreen(
    session: SessionViewModel,
    onExit: () -> Unit,
    onEnterPip: (() -> Unit)?,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val transform = remember { ViewTransform() }
    var mode by remember { mutableStateOf(com.fanzhh.screenport.data.SessionMode.TOUCHPAD) }
    var keyboardVisible by remember { mutableStateOf(false) }
    var toolbarVisible by rememberSaveable { mutableStateOf(true) }
    var shortcutsVisible by remember { mutableStateOf(false) }
    var inputText by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    var exitConfirmVisible by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var sticky by remember { mutableStateOf(KeyModifiers()) }
    val inPip = SessionWindowState.inPip
    var adaptMacDisplay by rememberSaveable { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    val configuration = LocalConfiguration.current
    val localDensity = LocalDensity.current
    val density = localDensity.density
    val imeVisible = WindowInsets.ime.getBottom(localDensity) > 0
    val targetWidth = if (session.profile.appleVirtualDisplay) viewportSize.width
        else (configuration.screenWidthDp * density).toInt()
    val targetHeight = if (session.profile.appleVirtualDisplay) viewportSize.height
        else (configuration.screenHeightDp * density).toInt()

    LaunchedEffect(
        adaptMacDisplay, session.phase, session.viewOnly, inPip,
        keyboardVisible, imeVisible, targetWidth, targetHeight,
    ) {
        if ((!adaptMacDisplay && !session.profile.appleVirtualDisplay) || session.phase != SessionPhase.CONNECTED || session.viewOnly ||
            inPip || keyboardVisible || imeVisible || targetWidth <= 0 || targetHeight <= 0
        ) return@LaunchedEffect
        delay(350)
        try {
            session.adaptMacDisplay(targetWidth, targetHeight)
            transform.zoom = 1f
            transform.pan = Offset.Zero
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            adaptMacDisplay = false
            Toast.makeText(
                context,
                failure.message ?: "无法调整 Mac 分辨率",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    val focusRequester = remember { FocusRequester() }

    DisposableEffect(Unit) {
        SessionWindowState.active = true
        SessionWindowState.aspectRatio = 1.6f
        onDispose {
            SessionWindowState.active = false
            SessionWindowState.inPip = false
        }
    }

    DisposableEffect(session.settings.keepScreenOn, activity) {
        val window = activity?.window
        if (window != null && session.settings.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val previousBehavior = controller?.systemBarsBehavior
        if (controller != null) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (previousBehavior != null) controller.systemBarsBehavior = previousBehavior
        }
    }

    DisposableEffect(Unit) {
        session.connect()
        onDispose { session.close() }
    }

    LaunchedEffect(session.phase) {
        if (session.phase == SessionPhase.CLOSED) onExit()
    }

    LaunchedEffect(session.phase, keyboardVisible, inPip, menuExpanded, shortcutsVisible) {
        if (session.phase == SessionPhase.CONNECTED &&
            !keyboardVisible && !inPip && !menuExpanded && !shortcutsVisible
        ) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun requestExit() {
        when (session.phase) {
            SessionPhase.CONNECTED, SessionPhase.CONNECTING -> exitConfirmVisible = true
            else -> onExit()
        }
    }

    fun closeKeyboard() {
        keyboard?.hide()
        keyboardVisible = false
    }

    LaunchedEffect(session.phase, session.viewOnly, inPip) {
        if (keyboardVisible && (session.phase != SessionPhase.CONNECTED || session.viewOnly || inPip)) {
            closeKeyboard()
        }
    }

    BackHandler {
        if (keyboardVisible) {
            closeKeyboard()
            return@BackHandler
        }
        when (session.phase) {
            SessionPhase.CONNECTED, SessionPhase.CONNECTING -> exitConfirmVisible = true
            else -> onExit()
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
            .background(PageBackground),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds()
                .focusRequester(focusRequester)
                .onPreviewKeyEvent { event -> session.handleHardwareKey(event.nativeKeyEvent) }
                .focusable(),
        ) {
            RemoteCanvas(
                session = session,
                mode = mode,
                viewOnly = session.viewOnly,
                transform = transform,
                modifier = Modifier.fillMaxSize(),
            )

            if (!inPip && toolbarVisible) {
                TopBar(
                    session = session,
                    modifier = Modifier.align(Alignment.TopCenter),
                    menuExpanded = menuExpanded,
                    onMenuExpandedChange = { menuExpanded = it },
                    keyboardVisible = keyboardVisible,
                    onToggleKeyboard = {
                        if (!session.viewOnly) {
                            shortcutsVisible = false
                            keyboardVisible = !keyboardVisible
                        }
                    },
                    onHideToolbar = { toolbarVisible = false },
                    onBack = { requestExit() },
                    onToggleViewOnly = { session.toggleViewOnly() },
                    onClipboardSync = { session.updateClipboardSync(!session.clipboardSync) },
                    onRefresh = { session.requestFullFrame() },
                    onEnterPip = onEnterPip,
                    onDisconnect = { requestExit() },
                    onFitScreen = {
                        transform.zoom = 1f
                        transform.pan = Offset.Zero
                    },
                    adaptMacDisplay = adaptMacDisplay,
                    viewportSize = viewportSize,
                    onToggleMacDisplay = { adaptMacDisplay = !adaptMacDisplay },
                    onZoomIn = {
                        transform.zoom = (transform.zoom * 1.35f).coerceIn(1f, 6f)
                    },
                    onZoomOut = {
                        transform.zoom = (transform.zoom / 1.35f).coerceIn(1f, 6f)
                        if (transform.zoom <= 1.01f) transform.pan = Offset.Zero
                    },
                )
            }

            if (!inPip && !toolbarVisible) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                ) {
                    IconButton(
                        onClick = { toolbarVisible = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Panel.copy(alpha = 0.72f)),
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            contentDescription = "显示工具栏",
                            tint = TextPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            if (!inPip && session.phase == SessionPhase.CONNECTED && !keyboardVisible) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                ) {
                    ControlBar(
                        mode = mode,
                        onToggleMode = {
                            mode = if (mode == com.fanzhh.screenport.data.SessionMode.TOUCHPAD) {
                                com.fanzhh.screenport.data.SessionMode.DIRECT
                            } else {
                                com.fanzhh.screenport.data.SessionMode.TOUCHPAD
                            }
                        },
                        keyboardEnabled = !session.viewOnly,
                        onToggleKeyboard = {
                            if (!session.viewOnly) {
                                shortcutsVisible = false
                                keyboardVisible = true
                            }
                        },
                        onLeftClick = { session.click(1) },
                        onRightClick = { session.click(4) },
                        zoom = transform.zoom,
                        onFit = {
                            transform.zoom = 1f
                            transform.pan = Offset.Zero
                        },
                    )
                }
            }

            if (!inPip && keyboardVisible && !session.viewOnly && session.phase == SessionPhase.CONNECTED) {
                val inputFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    inputFocus.requestFocus()
                    keyboard?.show()
                }
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal,
                            ),
                        )
                        .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
                        .background(Panel.copy(alpha = 0.85f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    if (!imeVisible) {
                        KeyboardPanel(
                            sticky = sticky,
                            onToggleCtrl = { sticky = sticky.copy(ctrl = !sticky.ctrl) },
                            onToggleAlt = { sticky = sticky.copy(alt = !sticky.alt) },
                            onToggleMeta = { sticky = sticky.copy(meta = !sticky.meta) },
                            onToggleShift = { sticky = sticky.copy(shift = !sticky.shift) },
                            onKey = { session.tapKey(it, sticky) },
                            onText = {
                                inputFocus.requestFocus()
                                keyboard?.show()
                            },
                            onShortcuts = { shortcutsVisible = true },
                        )
                    }
                    RemoteTextInput(
                        text = inputText,
                        showTypeAction = !imeVisible,
                        onTextChange = { inputText = it.take(4000) },
                        focusRequester = inputFocus,
                        onClose = { closeKeyboard() },
                        onSend = {
                            if (inputText.isNotEmpty()) {
                                session.pasteText(inputText)
                                inputText = ""
                            }
                        },
                        onType = {
                            if (inputText.isNotEmpty()) {
                                session.typeText(inputText)
                                inputText = ""
                            }
                        },
                    )
                }
            }
        }

        when (session.phase) {
            SessionPhase.CONNECTING -> ConnectingOverlay(
                session = session,
                onCancel = {
                    session.disconnect()
                    onExit()
                },
            )

            SessionPhase.ERROR -> ErrorOverlay(
                session = session,
                onRetry = { session.retry() },
                onBack = { onExit() },
            )

            else -> Unit
        }
    }

    if (exitConfirmVisible) {
        AlertDialog(
            onDismissRequest = { exitConfirmVisible = false },
            title = { Text("结束远程会话？") },
            text = {
                Text(
                    if (session.phase == SessionPhase.CONNECTING) {
                        "连接尚未完成，返回后将中止连接。"
                    } else {
                        "返回将断开与 ${session.desktopName} 的连接。"
                    },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        exitConfirmVisible = false
                        session.disconnect()
                        onExit()
                    },
                ) {
                    Text("断开", color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { exitConfirmVisible = false }) { Text("取消") }
            },
        )
    }

    if (shortcutsVisible) {
        ModalBottomSheet(
            onDismissRequest = { shortcutsVisible = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Panel,
        ) {
            ShortcutsSheet(
                onShortcut = { keysym, modifiers ->
                    session.tapKey(keysym, modifiers)
                    shortcutsVisible = false
                },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Remote framebuffer + gestures
// ---------------------------------------------------------------------------

@Composable
private fun RemoteCanvas(
    session: SessionViewModel,
    mode: com.fanzhh.screenport.data.SessionMode,
    viewOnly: Boolean,
    transform: ViewTransform,
    modifier: Modifier = Modifier,
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val phase = session.phase
    val connected = phase == SessionPhase.CONNECTED

    Box(
        modifier
            .onSizeChanged { viewport = it }
            .pointerInput(mode, viewOnly, connected) {
                if (!connected) return@pointerInput
                val remoteWidth = session.remoteWidth
                val remoteHeight = session.remoteHeight
                if (remoteWidth <= 0 || remoteHeight <= 0) return@pointerInput

                fun fitScale(): Float {
                    if (viewport.width == 0 || viewport.height == 0) return 1f
                    return min(
                        viewport.width.toFloat() / remoteWidth,
                        viewport.height.toFloat() / remoteHeight,
                    ) * transform.zoom
                }

                fun clampedPan(candidate: Offset, zoomValue: Float): Offset {
                    if (viewport.width == 0) return Offset.Zero
                    val scale = min(
                        viewport.width.toFloat() / remoteWidth,
                        viewport.height.toFloat() / remoteHeight,
                    ) * zoomValue
                    val maxX = ((remoteWidth * scale - viewport.width) / 2f).coerceAtLeast(0f)
                    val maxY = ((remoteHeight * scale - viewport.height) / 2f).coerceAtLeast(0f)
                    return Offset(
                        candidate.x.coerceIn(-maxX, maxX),
                        candidate.y.coerceIn(-maxY, maxY),
                    )
                }

                fun imageOrigin(scale: Float): Offset {
                    val pan = clampedPan(transform.pan, transform.zoom)
                    return Offset(
                        (viewport.width - remoteWidth * scale) / 2f + pan.x,
                        (viewport.height - remoteHeight * scale) / 2f + pan.y,
                    )
                }

                fun toRemote(position: Offset): Offset? {
                    val scale = fitScale()
                    if (scale <= 0f) return null
                    val origin = imageOrigin(scale)
                    val rx = (position.x - origin.x) / scale
                    val ry = (position.y - origin.y) / scale
                    if (rx < 0f || ry < 0f || rx > remoteWidth || ry > remoteHeight) return null
                    return Offset(rx, ry)
                }

                if (viewOnly) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        var previousCentroid: Offset? = null
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            val centroid = event.calculateCentroid()
                            val zoomChange = event.calculateZoom()
                            if (abs(zoomChange - 1f) > 0.01f) {
                                transform.zoom = (transform.zoom * zoomChange).coerceIn(1f, 6f)
                            }
                            val previous = previousCentroid
                            if (previous != null && pressed.size >= 2) {
                                transform.pan = clampedPan(
                                    transform.pan + (centroid - previous),
                                    transform.zoom,
                                )
                            }
                            previousCentroid = centroid
                            if (transform.zoom <= 1.01f) transform.pan = Offset.Zero
                            event.changes.forEach { it.consume() }
                        }
                    }
                    return@pointerInput
                }

                if (mode == com.fanzhh.screenport.data.SessionMode.TOUCHPAD) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val startedAt = down.uptimeMillis
                        var lastEventAt = startedAt
                        var lastPosition = down.position
                        var singleTravel = 0f
                        var multiTravel = 0f
                        var maxPointers = 1
                        var lastCentroid: Offset? = null
                        var pinchUsed = false

                        while (true) {
                            val event = awaitPointerEvent()
                            lastEventAt = event.changes.maxOfOrNull { it.uptimeMillis } ?: lastEventAt
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            maxPointers = maxOf(maxPointers, pressed.size)
                            if (pressed.size == 1) {
                                val change = pressed.first()
                                val delta = change.position - lastPosition
                                singleTravel += delta.getDistance()
                                if (singleTravel > 4f && !pinchUsed) {
                                    session.touchpadMove(
                                        delta.x,
                                        delta.y,
                                        size.width.toFloat(),
                                    )
                                }
                                lastPosition = change.position
                                lastCentroid = null
                                change.consume()
                            } else {
                                val centroid = event.calculateCentroid()
                                val zoomChange = event.calculateZoom()
                                if (abs(zoomChange - 1f) > 0.02f) {
                                    pinchUsed = true
                                    transform.zoom =
                                        (transform.zoom * zoomChange).coerceIn(1f, 6f)
                                    transform.pan = clampedPan(
                                        transform.pan + event.calculatePan(),
                                        transform.zoom,
                                    )
                                    if (transform.zoom <= 1.01f) transform.pan = Offset.Zero
                                } else {
                                    val previous = lastCentroid
                                    if (previous != null) {
                                        val delta = centroid - previous
                                        multiTravel += delta.getDistance()
                                        if (!pinchUsed) session.scroll(delta.y)
                                    }
                                }
                                lastCentroid = centroid
                                event.changes.forEach { it.consume() }
                            }
                        }

                        val duration = lastEventAt - startedAt
                        if (!pinchUsed && maxPointers == 1 &&
                            singleTravel < 12f && duration < 420
                        ) {
                            session.click(1)
                        } else if (!pinchUsed && maxPointers >= 2 &&
                            multiTravel < 20f && duration < 520
                        ) {
                            session.click(4)
                        }
                    }
                } else {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        val touchSlop = viewConfiguration.touchSlop
                        val startedAt = down.uptimeMillis
                        var lastEventAt = startedAt
                        var lastPosition = down.position
                        var singleTravel = 0f
                        var dragging = false
                        var multi = false
                        var pinchUsed = false
                        var maxPointers = 1
                        var multiTravel = 0f
                        var lastCentroid: Offset? = null
                        var multiStartCentroid: Offset? = null
                        val downRemote = toRemote(down.position)
                        var lastRemote = downRemote ?: Offset.Zero

                        while (true) {
                            val event = awaitPointerEvent()
                            lastEventAt = event.changes.maxOfOrNull { it.uptimeMillis } ?: lastEventAt
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            maxPointers = maxOf(maxPointers, pressed.size)

                            if (multi) {
                                if (pressed.size >= 2) {
                                    val centroid = event.calculateCentroid()
                                    if (multiStartCentroid == null) multiStartCentroid = centroid
                                    val zoomChange = event.calculateZoom()
                                    if (abs(zoomChange - 1f) > 0.02f) {
                                        pinchUsed = true
                                        transform.zoom =
                                            (transform.zoom * zoomChange).coerceIn(1f, 6f)
                                        transform.pan = clampedPan(
                                            transform.pan + event.calculatePan(),
                                            transform.zoom,
                                        )
                                        if (transform.zoom <= 1.01f) transform.pan = Offset.Zero
                                    } else {
                                        val previous = lastCentroid
                                        if (previous != null) {
                                            val delta = centroid - previous
                                            multiTravel += delta.getDistance()
                                            if (!pinchUsed) {
                                                val at = toRemote(centroid)
                                                session.scroll(
                                                    delta.y,
                                                    at?.x ?: session.cursorX,
                                                    at?.y ?: session.cursorY,
                                                )
                                            }
                                        }
                                    }
                                    lastCentroid = centroid
                                }
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            if (pressed.size > 1) {
                                multi = true
                                if (dragging) {
                                    session.pointerUp(lastRemote.x, lastRemote.y)
                                    dragging = false
                                }
                                multiStartCentroid = event.calculateCentroid()
                                lastCentroid = multiStartCentroid
                                event.changes.forEach { it.consume() }
                                continue
                            }

                            val change = pressed.first()
                            val position = change.position
                            val delta = position - lastPosition
                            singleTravel += delta.getDistance()
                            lastPosition = position
                            val remote = toRemote(position)
                            if (remote != null) {
                                if (!dragging && singleTravel > touchSlop) {
                                    dragging = true
                                    downRemote?.let {
                                        session.pointerDown(it.x, it.y, 1)
                                    }
                                }
                                if (dragging) {
                                    session.pointerMove(remote.x, remote.y, 1)
                                }
                                lastRemote = remote
                            }
                            change.consume()
                        }

                        if (dragging) {
                            session.pointerUp(lastRemote.x, lastRemote.y)
                        }
                        val duration = lastEventAt - startedAt
                        if (multi) {
                            if (!pinchUsed && multiTravel < 22f && duration < 520) {
                                multiStartCentroid?.let { centroid ->
                                    toRemote(centroid)?.let { remote ->
                                        session.clickAt(remote.x, remote.y, 4)
                                    }
                                }
                            }
                        } else if (!pinchUsed && maxPointers == 1 &&
                            singleTravel < 12f && duration < 450
                        ) {
                            downRemote?.let { session.clickAt(it.x, it.y, 1) }
                        }
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            drawRect(PageBackground)
            val version = session.frameTick
            val bitmap = session.bitmap
            if (bitmap != null && version >= 0 && session.remoteWidth > 0) {
                val baseScale = min(
                    size.width / bitmap.width,
                    size.height / bitmap.height,
                ) * transform.zoom
                val pan = {
                    val maxX = ((bitmap.width * baseScale - size.width) / 2f)
                        .coerceAtLeast(0f)
                    val maxY = ((bitmap.height * baseScale - size.height) / 2f)
                        .coerceAtLeast(0f)
                    Offset(
                        transform.pan.x.coerceIn(-maxX, maxX),
                        transform.pan.y.coerceIn(-maxY, maxY),
                    )
                }()
                val left = (size.width - bitmap.width * baseScale) / 2f + pan.x
                val top = (size.height - bitmap.height * baseScale) / 2f + pan.y
                val dstWidth = (bitmap.width * baseScale).roundToInt()
                val dstHeight = (bitmap.height * baseScale).roundToInt()
                synchronized(session.bitmapLock) {
                    drawImage(
                        image = bitmap.asImageBitmap(),
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(bitmap.width, bitmap.height),
                        dstOffset = IntOffset(left.roundToInt(), top.roundToInt()),
                        dstSize = IntSize(dstWidth, dstHeight),
                        filterQuality = if (baseScale < 0.999f) {
                            FilterQuality.Medium
                        } else {
                            FilterQuality.None
                        },
                    )
                }

                if (mode == com.fanzhh.screenport.data.SessionMode.TOUCHPAD &&
                    session.phase == SessionPhase.CONNECTED
                ) {
                    val cx = left + session.cursorX * baseScale
                    val cy = top + session.cursorY * baseScale
                    if (cx in -40f..size.width + 40f && cy in -40f..size.height + 40f) {
                        drawCursor(cx, cy, 17.dp.toPx())
                    }
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawCursor(x: Float, y: Float, s: Float) {
    val path = Path().apply {
        moveTo(x, y)
        lineTo(x, y + s)
        lineTo(x + s * 0.28f, y + s * 0.78f)
        lineTo(x + s * 0.46f, y + s * 1.08f)
        lineTo(x + s * 0.6f, y + s * 1.02f)
        lineTo(x + s * 0.45f, y + s * 0.72f)
        lineTo(x + s * 0.72f, y + s * 0.7f)
        close()
    }
    drawPath(path, Color.White)
    drawPath(path, Color(0xCC000000), style = Stroke(width = 1.6f))
}

// ---------------------------------------------------------------------------
// Chrome
// ---------------------------------------------------------------------------

@Composable
private fun TopBar(
    session: SessionViewModel,
    modifier: Modifier = Modifier,
    menuExpanded: Boolean,
    onMenuExpandedChange: (Boolean) -> Unit,
    keyboardVisible: Boolean,
    onToggleKeyboard: () -> Unit,
    onHideToolbar: () -> Unit,
    onBack: () -> Unit,
    onToggleViewOnly: () -> Unit,
    onClipboardSync: () -> Unit,
    onRefresh: () -> Unit,
    onEnterPip: (() -> Unit)?,
    onDisconnect: () -> Unit,
    onFitScreen: () -> Unit,
    adaptMacDisplay: Boolean,
    viewportSize: IntSize,
    onToggleMacDisplay: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(Panel.copy(alpha = 0.72f))
            .statusBarsPadding()
            .padding(start = 4.dp, end = 4.dp, top = 2.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = TextPrimary)
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = session.desktopName,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                val dotColor = when (session.phase) {
                    SessionPhase.CONNECTED -> Success
                    SessionPhase.CONNECTING -> Warning
                    else -> Danger
                }
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(50))
                        .background(dotColor),
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = when (session.phase) {
                        SessionPhase.CONNECTED -> buildString {
                            append("${session.remoteWidth}×${session.remoteHeight}")
                            if (session.authMethod.isNotBlank()) {
                                append(" · ")
                                append(session.authMethod)
                            }
                        }

                        SessionPhase.CONNECTING -> session.stage
                        else -> "未连接"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (session.profile.sshEnabled) {
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        Icons.Rounded.Lock,
                        contentDescription = "SSH 加密",
                        tint = Success,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }

        if (session.phase == SessionPhase.CONNECTED) {
            SmallPill(
                text = "${session.framesPerSecond} fps",
                color = Success,
                background = SuccessSoft,
            )
            Spacer(Modifier.width(6.dp))
            SmallPill(
                text = formatRate(session.bytesPerSecond),
                color = TextSecondary,
            )
        }

        if (session.viewOnly) {
            Spacer(Modifier.width(4.dp))
            Icon(
                Icons.Rounded.VisibilityOff,
                contentDescription = "观察模式",
                tint = Warning,
                modifier = Modifier.size(17.dp),
            )
        }

        Box {
            IconButton(onClick = { onMenuExpandedChange(true) }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = TextPrimary)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { onMenuExpandedChange(false) },
                containerColor = PanelSoft,
            ) {
                DropdownMenuItem(
                    text = { Text(if (keyboardVisible) "隐藏键盘" else "显示键盘") },
                    leadingIcon = {
                        Icon(
                            if (keyboardVisible) Icons.Rounded.KeyboardHide else Icons.Rounded.Keyboard,
                            contentDescription = null,
                        )
                    },
                    onClick = {
                        onMenuExpandedChange(false)
                        onToggleKeyboard()
                    },
                )
                DropdownMenuItem(
                    text = { Text("查看观察模式") },
                    leadingIcon = {
                        Icon(
                            if (session.viewOnly) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = null,
                        )
                    },
                    trailingIcon = {
                        if (session.viewOnly) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Accent)
                        }
                    },
                    onClick = {
                        onMenuExpandedChange(false)
                        onToggleViewOnly()
                    },
                )
                DropdownMenuItem(
                    text = { Text("同步剪贴板") },
                    leadingIcon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
                    trailingIcon = {
                        if (session.clipboardSync) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = Accent)
                        }
                    },
                    onClick = {
                        onMenuExpandedChange(false)
                        onClipboardSync()
                    },
                )
                DropdownMenuItem(
                    text = { Text("适合屏幕") },
                    leadingIcon = { Icon(Icons.Rounded.FitScreen, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onFitScreen()
                    },
                )
                if (session.profile.appleVirtualDisplay) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                "虚拟显示器：${session.remoteWidth}×${session.remoteHeight}\n" +
                                    "手机窗口：${viewportSize.width}×${viewportSize.height}",
                            )
                        },
                        onClick = { onMenuExpandedChange(false) },
                    )
                } else if (session.profile.sshEnabled && !session.viewOnly) {
                    DropdownMenuItem(
                        text = { Text("Mac 分辨率跟随手机") },
                        trailingIcon = {
                            if (adaptMacDisplay) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Accent)
                            }
                        },
                        onClick = {
                            onMenuExpandedChange(false)
                            onToggleMacDisplay()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text("放大") },
                    leadingIcon = { Icon(Icons.Rounded.ZoomIn, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onZoomIn()
                    },
                )
                DropdownMenuItem(
                    text = { Text("缩小") },
                    leadingIcon = { Icon(Icons.Rounded.ZoomOut, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onZoomOut()
                    },
                )
                DropdownMenuItem(
                    text = { Text("刷新画面") },
                    leadingIcon = { Icon(Icons.Rounded.Refresh, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onRefresh()
                    },
                )
                DropdownMenuItem(
                    text = { Text("隐藏顶部工具栏") },
                    leadingIcon = { Icon(Icons.Rounded.VisibilityOff, contentDescription = null) },
                    onClick = {
                        onMenuExpandedChange(false)
                        onHideToolbar()
                    },
                )
                if (onEnterPip != null) {
                    DropdownMenuItem(
                        text = { Text("画中画") },
                        leadingIcon = {
                            Icon(Icons.Rounded.PictureInPictureAlt, contentDescription = null)
                        },
                        onClick = {
                            onMenuExpandedChange(false)
                            onEnterPip()
                        },
                    )
                }
                HorizontalDivider(color = PanelBorder)
                DropdownMenuItem(
                    text = { Text("断开连接", color = Danger) },
                    leadingIcon = {
                        Icon(Icons.Rounded.ArrowBack, contentDescription = null, tint = Danger)
                    },
                    onClick = {
                        onMenuExpandedChange(false)
                        onDisconnect()
                    },
                )
            }
        }
    }
}

@Composable
private fun ControlBar(
    mode: com.fanzhh.screenport.data.SessionMode,
    onToggleMode: () -> Unit,
    keyboardEnabled: Boolean,
    onToggleKeyboard: () -> Unit,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit,
    zoom: Float,
    onFit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Panel)
            .border(1.dp, PanelBorder, RoundedCornerShape(22.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(AccentSoft)
                .clickable(onClick = onToggleMode)
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(17.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    if (mode == com.fanzhh.screenport.data.SessionMode.TOUCHPAD) "触控板" else "直接操作",
                    style = MaterialTheme.typography.labelMedium,
                    color = TextPrimary,
                )
            }
        }
        Spacer(Modifier.weight(1f))
        BarButton(label = "左", icon = null, onClick = onLeftClick)
        Spark(6.dp)
        BarButton(label = "右", icon = null, onClick = onRightClick)
        Spark(6.dp)
        if (zoom > 1.01f) {
            IconButton(
                onClick = onFit,
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(PanelSoft),
            ) {
                Icon(
                    Icons.Rounded.FitScreen,
                    contentDescription = "适合屏幕",
                    tint = TextSecondary,
                    modifier = Modifier.size(19.dp),
                )
            }
            Spark(6.dp)
        }
        IconButton(
            onClick = onToggleKeyboard,
            enabled = keyboardEnabled,
            modifier = Modifier
                .size(42.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(PanelSoft),
        ) {
            Icon(
                Icons.Rounded.Keyboard,
                contentDescription = "打开手机键盘",
                tint = if (keyboardEnabled) TextPrimary else TextTertiary,
                modifier = Modifier.size(21.dp),
            )
        }
    }
}

@Composable
private fun Spark(width: androidx.compose.ui.unit.Dp) {
    Spacer(Modifier.width(width))
}

@Composable
private fun BarButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(13.dp))
            .background(PanelSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(
                icon,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(15.dp),
            )
            Spacer(Modifier.width(4.dp))
        }
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
        )
    }
}

@Composable
private fun KeyboardPanel(
    sticky: KeyModifiers,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onToggleMeta: () -> Unit,
    onToggleShift: () -> Unit,
    onKey: (Int) -> Unit,
    onText: () -> Unit,
    onShortcuts: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .border(1.dp, PanelBorder, RoundedCornerShape(20.dp))
            .padding(10.dp),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ModifierKey("⌃ Ctrl", sticky.ctrl, onToggleCtrl)
            ModifierKey("⌥ Opt", sticky.alt, onToggleAlt)
            ModifierKey("⌘ Cmd", sticky.meta, onToggleMeta)
            ModifierKey("⇧ Shift", sticky.shift, onToggleShift)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            KeyCap("Esc", X11Keys.ESCAPE, onKey)
            KeyCap("Tab", X11Keys.TAB, onKey)
            KeyCap("←", X11Keys.LEFT, onKey)
            KeyCap("↑", X11Keys.UP, onKey)
            KeyCap("↓", X11Keys.DOWN, onKey)
            KeyCap("→", X11Keys.RIGHT, onKey)
            KeyCap("⌫", X11Keys.BACKSPACE, onKey)
            KeyCap("⏎", X11Keys.RETURN, onKey)
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(
                "F1" to X11Keys.F1,
                "F2" to X11Keys.F2,
                "F3" to X11Keys.F3,
                "F4" to X11Keys.F4,
                "F5" to X11Keys.F5,
                "F6" to X11Keys.F6,
                "F7" to X11Keys.F7,
                "F8" to X11Keys.F8,
                "F9" to X11Keys.F9,
                "F10" to X11Keys.F10,
                "F11" to X11Keys.F11,
                "F12" to X11Keys.F12,
            ).forEach { (label, keysym) -> KeyCap(label, keysym, onKey) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = onText,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.TextFields, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("输入文字")
            }
            OutlinedButton(
                onClick = onShortcuts,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.Keyboard, null, Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("快捷键")
            }
        }
    }
}

@Composable
private fun ModifierKey(label: String, active: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Accent else PanelSoft)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) OnAccent else TextSecondary,
        )
    }
}

@Composable
private fun KeyCap(label: String, keysym: Int, onKey: (Int) -> Unit) {
    Box(
        Modifier
            .widthIn(min = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(PanelSoft)
            .clickable { onKey(keysym) }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
        )
    }
}

@Composable
private fun ConnectingOverlay(session: SessionViewModel, onCancel: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(PageBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(32.dp),
        ) {
            CircularProgressIndicator(
                color = Accent,
                strokeWidth = 3.dp,
                modifier = Modifier.size(46.dp),
            )
            Spacer(Modifier.height(22.dp))
            Text(
                if (session.profile.sshEnabled) "正在建立加密会话" else "正在连接 Mac",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                session.stage,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = session.profile.endpoint,
                style = MaterialTheme.typography.bodySmall,
                color = TextTertiary,
            )
            if (session.profile.sshEnabled) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "SSH ${session.profile.sshEndpoint}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Success,
                )
            }
            if (session.profile.authMode == AuthMode.AUTO) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "将优先使用 Mac 登录账户（Apple 认证），失败时回退到 VNC 密码。",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )
            }
            Spacer(Modifier.height(26.dp))
            TextButton(onClick = onCancel) { Text("取消") }
        }
    }
}

@Composable
private fun ErrorOverlay(session: SessionViewModel, onRetry: () -> Unit, onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(PageBackground),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 440.dp)
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .size(62.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(DangerSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.CloudOff,
                    contentDescription = null,
                    tint = Danger,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "无法连接到这台 Mac",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                session.error ?: "未知错误",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(13.dp),
                ) { Text("返回") }
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = OnAccent,
                    ),
                ) { Text("重试") }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Text input and shortcuts
// ---------------------------------------------------------------------------

@Composable
private fun RemoteTextInput(
    text: String,
    showTypeAction: Boolean,
    onTextChange: (String) -> Unit,
    focusRequester: FocusRequester,
    onClose: () -> Unit,
    onSend: () -> Unit,
    onType: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = onTextChange,
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            placeholder = { Text("输入并发送到 Mac", color = TextTertiary) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedBorderColor = Accent,
                unfocusedBorderColor = PanelBorder,
                cursorColor = Accent,
            ),
        )
        TextButton(onClick = onSend, enabled = text.isNotEmpty()) { Text("发送") }
        IconButton(onClick = onClose) {
            Icon(Icons.Rounded.KeyboardHide, contentDescription = "收起键盘")
        }
    }
    if (showTypeAction && text.isNotEmpty()) {
        TextButton(onClick = onType) { Text("逐字键入") }
    }
}

private data class ShortcutItem(
    val label: String,
    val detail: String,
    val keysym: Int,
    val modifiers: KeyModifiers,
)

private val shortcuts = listOf(
    ShortcutItem("聚焦搜索", "Spotlight", ' '.code, KeyModifiers(meta = true)),
    ShortcutItem("复制", "⌘C", 'c'.code, KeyModifiers(meta = true)),
    ShortcutItem("粘贴", "⌘V", 'v'.code, KeyModifiers(meta = true)),
    ShortcutItem("剪切", "⌘X", 'x'.code, KeyModifiers(meta = true)),
    ShortcutItem("撤销", "⌘Z", 'z'.code, KeyModifiers(meta = true)),
    ShortcutItem("全选", "⌘A", 'a'.code, KeyModifiers(meta = true)),
    ShortcutItem("保存", "⌘S", 's'.code, KeyModifiers(meta = true)),
    ShortcutItem("切换应用", "⌘Tab", X11Keys.TAB, KeyModifiers(meta = true)),
    ShortcutItem("关闭窗口", "⌘W", 'w'.code, KeyModifiers(meta = true)),
    ShortcutItem("退出应用", "⌘Q", 'q'.code, KeyModifiers(meta = true)),
    ShortcutItem("调度中心", "F3", X11Keys.F3, KeyModifiers()),
    ShortcutItem("显示桌面", "F11", X11Keys.F11, KeyModifiers()),
    ShortcutItem("锁定屏幕", "⌃⌘Q", 'q'.code, KeyModifiers(ctrl = true, meta = true)),
    ShortcutItem("截取全屏", "⌘⇧3", '3'.code, KeyModifiers(meta = true, shift = true)),
    ShortcutItem("区域截图", "⌘⇧4", '4'.code, KeyModifiers(meta = true, shift = true)),
    ShortcutItem("截图工具栏", "⌘⇧5", '5'.code, KeyModifiers(meta = true, shift = true)),
    ShortcutItem("上一个桌面", "⌃←", X11Keys.LEFT, KeyModifiers(ctrl = true)),
    ShortcutItem("下一个桌面", "⌃→", X11Keys.RIGHT, KeyModifiers(ctrl = true)),
    ShortcutItem("表情与符号", "⌃⌘Space", ' '.code, KeyModifiers(ctrl = true, meta = true)),
)

@Composable
private fun ShortcutsSheet(onShortcut: (Int, KeyModifiers) -> Unit) {
    Column(Modifier.padding(bottom = 20.dp)) {
        Text(
            "macOS 快捷键",
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Text(
            "点击即可发送到远程 Mac",
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Spacer(Modifier.height(8.dp))
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 460.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            shortcuts.forEach { item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onShortcut(item.keysym, item.modifiers) }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        item.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    SmallPill(item.detail, color = Accent, background = AccentSoft)
                }
            }
        }
    }
}

fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
