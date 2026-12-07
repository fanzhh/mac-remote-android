package com.fanzhh.screenport.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.fanzhh.screenport.protocol.AuthMode
import com.fanzhh.screenport.data.SessionMode
import com.fanzhh.screenport.protocol.KeyModifiers
import androidx.compose.runtime.withFrameNanos
import com.fanzhh.screenport.protocol.X11Keys
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Viewport zoom/pan shared between the toolbar and the canvas gestures. */
private class ViewTransform {
    private var zoom by mutableFloatStateOf(1f)
    private var pan by mutableStateOf(Offset.Zero)

    val isZoomed: Boolean get() = zoom > 1f

    fun viewport(bounds: IntSize, desktop: IntSize, fitBounds: IntSize = bounds, shift: Offset = Offset.Zero) =
        RemoteViewport(bounds, desktop, zoom, pan, fitBounds, shift)

    fun followVerticalEdge(viewport: RemoteViewport, cursorY: Float, movement: Float, edge: Float) {
        val adjustment = viewport.edgePanY(cursorY, movement, edge)
        if (adjustment != 0f) pan = viewport.pan + Offset(0f, adjustment)
    }

    fun followHorizontalEdge(viewport: RemoteViewport, cursorX: Float, movement: Float, edge: Float) {
        val adjustment = viewport.edgePanX(cursorX, movement, edge)
        if (adjustment != 0f) pan = viewport.pan + Offset(adjustment, 0f)
    }

    fun reset() {
        zoom = 1f
        pan = Offset.Zero
    }

    fun change(
        bounds: IntSize,
        desktop: IntSize,
        anchor: Offset,
        delta: Offset,
        factor: Float,
        fitBounds: IntSize = bounds,
        shift: Offset = Offset.Zero,
    ) {
        val current = viewport(bounds, desktop, fitBounds, shift)
        if (current.scale <= 0f) return
        val nextZoom = (zoom * factor).coerceIn(1f, 6f)
        val center = Offset(bounds.width / 2f, bounds.height / 2f)
        val nextPan = anchor - center + delta - (anchor - center - current.pan) * (nextZoom / zoom)
        pan = RemoteViewport(bounds, desktop, nextZoom, nextPan, fitBounds, shift).pan
        zoom = nextZoom
    }
}

internal class RemoteViewport(
    private val bounds: IntSize,
    private val desktop: IntSize,
    zoom: Float,
    offset: Offset,
    fitBounds: IntSize = bounds,
    shift: Offset = Offset.Zero,
) {
    val scale = if (desktop.width > 0 && desktop.height > 0 && bounds.width > 0 && bounds.height > 0) {
        min(fitBounds.width.toFloat() / desktop.width, fitBounds.height.toFloat() / desktop.height) * zoom
    } else {
        0f
    }
    val width = desktop.width * scale
    val height = desktop.height * scale
    private val maxX = ((width - bounds.width) / 2f).coerceAtLeast(0f)
    private val maxY = ((height - bounds.height) / 2f).coerceAtLeast(0f)
    val pan = Offset(offset.x.coerceIn(-maxX, maxX), offset.y.coerceIn(-maxY, maxY))
    val origin = Offset((bounds.width - width) / 2f, (bounds.height - height) / 2f) + pan + shift

    fun edgePanY(cursorY: Float, movement: Float, edge: Float): Float {
        if (maxY == 0f) return 0f
        val margin = edge.coerceAtMost(bounds.height / 3f)
        val y = origin.y + cursorY * scale
        val target = when {
            movement < 0f && y < margin -> pan.y + margin - y
            movement > 0f && y > bounds.height - margin -> pan.y + bounds.height - margin - y
            else -> pan.y
        }
        return target.coerceIn(-maxY, maxY) - pan.y
    }

    fun edgePanX(cursorX: Float, movement: Float, edge: Float): Float {
        if (maxX == 0f) return 0f
        val margin = edge.coerceAtMost(bounds.width / 3f)
        val x = origin.x + cursorX * scale
        val target = when {
            movement < 0f && x < margin -> pan.x + margin - x
            movement > 0f && x > bounds.width - margin -> pan.x + bounds.width - margin - x
            else -> pan.x
        }
        return target.coerceIn(-maxX, maxX) - pan.x
    }

    fun toRemote(position: Offset, clamp: Boolean = false): Offset? {
        if (scale <= 0f || position == Offset.Unspecified) return null
        val point = (position - origin) / scale
        if (!clamp && (point.x < 0f || point.y < 0f || point.x >= desktop.width || point.y >= desktop.height)) {
            return null
        }
        return Offset(point.x.coerceIn(0f, (desktop.width - 1).toFloat()), point.y.coerceIn(0f, (desktop.height - 1).toFloat()))
    }
}

private enum class MultiTouch { UNDECIDED, TRANSFORM, SCROLL }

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
    var mode by rememberSaveable { mutableStateOf(SessionMode.DIRECT) }
    var keyboardVisible by remember { mutableStateOf(false) }
    var controlKeysVisible by remember { mutableStateOf(false) }
    var shortcutsVisible by remember { mutableStateOf(false) }
    var editor by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var automaticText by rememberSaveable { mutableStateOf(true) }
    var writingText by remember { mutableStateOf(false) }
    var textFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var exitConfirmVisible by remember { mutableStateOf(false) }
    var railPopup by remember { mutableStateOf<String?>(null) }
    var railExpanded by remember { mutableStateOf(false) }
    var kbOffset by remember { mutableStateOf(Offset.Zero) }
    var kbPanelSize by remember { mutableStateOf(IntSize.Zero) }
    var kbAvailableSize by remember { mutableStateOf(IntSize.Zero) }
    var kbOpacity by rememberSaveable { mutableFloatStateOf(0.72f) }
    var kbSettingsVisible by remember { mutableStateOf(false) }
    var sticky by remember { mutableStateOf(KeyModifiers()) }
    val inPip = SessionWindowState.inPip
    var resolutionDialogVisible by remember { mutableStateOf(false) }
    var manualResolution by rememberSaveable { mutableStateOf<String?>(null) }
    var lastResolutionTarget by remember { mutableStateOf<IntSize?>(null) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val resolutions = remember(viewportSize, session.usesVirtualDisplay) {
        if (session.usesVirtualDisplay) virtualResolutions(viewportSize) else emptyList()
    }
    val distinctResolutions = remember(resolutions) { resolutions.distinctBy { it.size } }
    val manualSize = resolutions.firstOrNull { it.label == manualResolution }?.size
    val automaticIndex = session.automaticResolutionIndex.let {
        if (it < 0) distinctResolutions.lastIndex else it.coerceAtMost(distinctResolutions.lastIndex)
    }
    val targetResolution = manualSize ?: distinctResolutions.getOrNull(automaticIndex)?.size
    val layoutCanvasSize = if (imeVisible && viewportSize != IntSize.Zero) viewportSize else canvasSize

    LaunchedEffect(session, distinctResolutions, manualResolution, inPip) {
        session.configureAutomaticResolution(if (manualResolution == null && !inPip) distinctResolutions.size else 0)
    }
    LaunchedEffect(session.phase, inPip, targetResolution) {
        if (session.phase != SessionPhase.CONNECTED) {
            lastResolutionTarget = null
            return@LaunchedEffect
        }
        if (inPip || targetResolution == null || targetResolution == lastResolutionTarget) return@LaunchedEffect
        delay(350)
        try {
            session.resizeVirtualDisplay(targetResolution)
            lastResolutionTarget = targetResolution
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Toast.makeText(context, failure.message ?: "无法调整虚拟显示器分辨率", Toast.LENGTH_LONG).show()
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

    LaunchedEffect(session.phase, keyboardVisible, inPip, railPopup, railExpanded, shortcutsVisible) {
        if (session.phase == SessionPhase.CONNECTED &&
            !keyboardVisible && !inPip && railPopup == null && !railExpanded && !shortcutsVisible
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
        if (automaticText && editor.composition != null) {
            automaticText = false
            editor = editor.copy(composition = null)
        }
        keyboard?.hide()
        focusManager.clearFocus()
        keyboardVisible = false
    }

    fun sendEditorText(typeOnly: Boolean = false) {
        if (writingText || editor.text.isEmpty() || editor.composition != null) return
        // Keep the submitted prefix separate from new edits while it is being written.
        var end = editor.text.length.coerceAtMost(4000)
        if (end < editor.text.length && Character.isHighSurrogate(editor.text[end - 1])) end--
        val submitted = editor.text.substring(0, end)
        val remainder = editor.text.substring(end)
        val dispatchedAutomatically = automaticText
        if (dispatchedAutomatically) editor = TextFieldValue(remainder, TextRange(remainder.length))
        writingText = true
        textFeedback = null
        session.sendText(submitted, typeOnly) { error ->
            writingText = false
            if (error != null) {
                if (dispatchedAutomatically) {
                    val restored = submitted + editor.text
                    editor = TextFieldValue(restored, TextRange(restored.length))
                    automaticText = false
                }
                textFeedback = error
            } else if (!dispatchedAutomatically) {
                editor = TextFieldValue(remainder, TextRange(remainder.length))
                textFeedback = "已写入连接，请查看远端画面。"
                keyboard?.hide()
                focusManager.clearFocus()
            }
        }
    }

    val hasCommittedText = editor.text.isNotEmpty() && editor.composition == null
    LaunchedEffect(automaticText, hasCommittedText, writingText, session.phase, session.viewOnly) {
        if (!automaticText || !hasCommittedText || writingText || session.phase != SessionPhase.CONNECTED ||
            session.viewOnly
        ) return@LaunchedEffect
        // Collect nearby commits into a single write, including one SSH paste for a burst of Chinese text.
        delay(160)
        if (automaticText && session.phase == SessionPhase.CONNECTED && !session.viewOnly) sendEditorText()
    }

    LaunchedEffect(session.phase, session.viewOnly, inPip) {
        if (session.phase == SessionPhase.ERROR && automaticText && editor.text.isNotEmpty()) {
            automaticText = false
            editor = editor.copy(composition = null)
            textFeedback = "连接已断开，草稿已保留。"
        }
        if (keyboardVisible && (session.phase != SessionPhase.CONNECTED || session.viewOnly || inPip)) {
            closeKeyboard()
        }
    }

    BackHandler {
        if (railPopup != null) {
            railPopup = null
            return@BackHandler
        }
        if (railExpanded) {
            railExpanded = false
            return@BackHandler
        }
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
            .background(Color.Black),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clipToBounds(),
        ) {
            RemoteCanvas(
                session = session,
                mode = mode,
                viewOnly = session.viewOnly,
                transform = transform,
                onGestureStart = {
                    railPopup = null
                    railExpanded = false
                    if (!imeVisible) focusRequester.requestFocus()
                },
                layoutBounds = if (imeVisible) layoutCanvasSize else IntSize.Zero,
                verticalShift = if (imeVisible) {
                    WindowInsets.ime.getBottom(LocalDensity.current) + kbPanelSize.height + with(LocalDensity.current) {
                        8.dp.roundToPx()
                    }
                } else {
                    0
                },
                modifier = Modifier.fillMaxSize()
                    .clipToBounds()
                    .onSizeChanged { canvasSize = it }
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event -> session.handleHardwareKey(event.nativeKeyEvent) }
                    .focusable(),
            )

            if (session.phase == SessionPhase.CONNECTED) {
                Text(
                    "接收 ${formatRate(session.bytesPerSecond)}",
                    modifier = Modifier.align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 8.dp, top = 6.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    color = Color.White.copy(alpha = 0.66f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            if (!inPip && keyboardVisible && !session.viewOnly && session.phase == SessionPhase.CONNECTED) {
                val inputFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    inputFocus.requestFocus()
                    withFrameNanos { }
                    keyboard?.show()
                }
                val maxUp = (kbAvailableSize.height - kbPanelSize.height).coerceAtLeast(0).toFloat()
                val maxAcross = (kbAvailableSize.width - kbPanelSize.width).coerceAtLeast(0) / 2f
                Box(
                    Modifier.matchParentSize()
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .onSizeChanged { kbAvailableSize = it },
                ) {
                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .padding(4.dp)
                            .widthIn(max = 380.dp)
                            .fillMaxWidth(0.87f)
                            .offset {
                                IntOffset(
                                    kbOffset.x.coerceIn(-maxAcross, maxAcross).roundToInt(),
                                    kbOffset.y.coerceIn(-maxUp, 0f).roundToInt(),
                                )
                            }
                            .onSizeChanged { kbPanelSize = it }
                            .clip(RoundedCornerShape(16.dp))
                            .background(Panel.copy(alpha = kbOpacity))
                            .border(1.dp, PanelBorder.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .pointerInput(maxAcross, maxUp) {
                                        detectDragGestures { change, drag ->
                                            change.consume()
                                            val currentX = kbOffset.x.coerceIn(-maxAcross, maxAcross)
                                            val currentY = kbOffset.y.coerceIn(-maxUp, 0f)
                                            kbOffset = Offset(
                                                (currentX + drag.x).coerceIn(-maxAcross, maxAcross),
                                                (currentY + drag.y).coerceIn(-maxUp, 0f),
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Rounded.DragIndicator,
                                    contentDescription = "拖动调整位置",
                                    tint = TextTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            TextButton(onClick = {
                                controlKeysVisible = !controlKeysVisible
                                if (controlKeysVisible) {
                                    keyboard?.hide()
                                    focusManager.clearFocus()
                                }
                            }) {
                                Text(if (controlKeysVisible) "收起控制键" else "控制键")
                            }
                            IconButton(
                                onClick = { kbSettingsVisible = !kbSettingsVisible },
                                modifier = Modifier.size(38.dp),
                            ) {
                                Icon(Icons.Rounded.Tune, contentDescription = "键盘透明度", tint = TextSecondary)
                            }
                            IconButton(onClick = { closeKeyboard() }, modifier = Modifier.size(38.dp)) {
                                Icon(Icons.Rounded.KeyboardHide, contentDescription = "收起键盘", tint = TextSecondary)
                            }
                        }
                        if (kbSettingsVisible) {
                            Slider(
                                modifier = Modifier.semantics { contentDescription = "面板不透明度" },
                                value = kbOpacity,
                                onValueChange = { kbOpacity = it },
                                valueRange = 0.28f..1f,
                            )
                        }
                        if (controlKeysVisible && !imeVisible) {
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
                            value = editor,
                            automatic = automaticText,
                            writing = writingText,
                            feedback = textFeedback,
                            onValueChange = {
                                if (automaticText || !writingText) editor = it
                            },
                            onChangeMode = {
                                automaticText = !automaticText
                                if (!automaticText) editor = editor.copy(composition = null)
                                textFeedback = null
                            },
                            showTypeAction = !imeVisible,
                            focusRequester = inputFocus,
                            onSend = { sendEditorText() },
                            onType = { sendEditorText(typeOnly = true) },
                        )
                    }
                }
            }

            if (!inPip && railPopup != null) {
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 64.dp, top = 8.dp, bottom = 8.dp)
                        .widthIn(max = 320.dp)
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(18.dp))
                        .background(Panel.copy(alpha = 0.88f))
                        .border(1.dp, PanelBorder.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .padding(6.dp),
                ) {
                    when (railPopup) {
                        "pointer" -> {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AccentSoft)
                                    .clickable {
                                        mode = if (mode == SessionMode.TOUCHPAD) {
                                            SessionMode.DIRECT
                                        } else {
                                            SessionMode.TOUCHPAD
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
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
                                        if (mode == SessionMode.TOUCHPAD) "触控板模式" else "直接操作模式",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = TextPrimary,
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BarButton(
                                    label = "左键",
                                    icon = null,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        railPopup = null
                                        railExpanded = false
                                        session.click(1)
                                    },
                                )
                                BarButton(
                                    label = "右键",
                                    icon = null,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        railPopup = null
                                        railExpanded = false
                                        session.click(4)
                                    },
                                )
                            }
                        }

                        "zoom" -> {
                            PopupAction("适合屏幕", Icons.Rounded.FitScreen) {
                                transform.reset()
                            }
                            PopupAction("放大", Icons.Rounded.ZoomIn) {
                                transform.change(canvasSize, IntSize(session.remoteWidth, session.remoteHeight),
                                    Offset(canvasSize.width / 2f, canvasSize.height / 2f), Offset.Zero, 1.35f, layoutCanvasSize)
                            }
                            PopupAction("缩小", Icons.Rounded.ZoomOut) {
                                transform.change(canvasSize, IntSize(session.remoteWidth, session.remoteHeight),
                                    Offset(canvasSize.width / 2f, canvasSize.height / 2f), Offset.Zero, 1f / 1.35f, layoutCanvasSize)
                            }
                        }

                        else -> {
                            Text(
                                text = session.desktopName,
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp),
                            ) {
                                Box(
                                    Modifier
                                        .size(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            when (session.phase) {
                                                SessionPhase.CONNECTED -> Success
                                                SessionPhase.CONNECTING -> Warning
                                                else -> Danger
                                            },
                                        ),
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
                                    modifier = Modifier.weight(1f),
                                )
                                if (session.profile.sshEnabled) {
                                    Icon(
                                        Icons.Rounded.Lock,
                                        contentDescription = "SSH 加密",
                                        tint = Success,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                            }
                            if (session.phase == SessionPhase.CONNECTED) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                ) {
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
                            }
                            HorizontalDivider(color = PanelBorder)
                            PopupToggle(
                                label = "观察模式",
                                icon = Icons.Rounded.VisibilityOff,
                                active = session.viewOnly,
                                onClick = { session.toggleViewOnly() },
                            )
                            PopupToggle(
                                label = "同步剪贴板",
                                icon = Icons.Rounded.ContentPaste,
                                active = session.clipboardSync,
                                onClick = { session.updateClipboardSync(!session.clipboardSync) },
                            )
                            PopupAction("分辨率", Icons.Rounded.FitScreen) {
                                railPopup = null
                                railExpanded = false
                                closeKeyboard()
                                resolutionDialogVisible = true
                            }
                            PopupAction("分享日志", Icons.Rounded.Share) {
                                railPopup = null
                                railExpanded = false
                                shareDiagnostics(context, session)
                            }
                            if (session.profile.appleVirtualDisplay) {
                                Text(
                                    text = "虚拟显示器 ${session.remoteWidth}×${session.remoteHeight}\n" +
                                        "手机窗口 ${viewportSize.width}×${viewportSize.height}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextTertiary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            PopupAction("刷新画面", Icons.Rounded.Refresh) {
                                session.requestFullFrame()
                            }
                            if (onEnterPip != null) {
                                PopupAction("画中画", Icons.Rounded.PictureInPictureAlt) {
                                    onEnterPip()
                                }
                            }
                            HorizontalDivider(color = PanelBorder)
                            PopupAction("断开连接", Icons.Rounded.ArrowBack, danger = true) {
                                requestExit()
                            }
                        }
                    }
                }
            }

            if (!inPip) {
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding()
                        .padding(end = 8.dp, top = 8.dp, bottom = 8.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    RailIcon(
                        icon = Icons.Rounded.Tune,
                        contentDescription = if (railExpanded) "收起控制栏" else "展开控制栏",
                        active = railExpanded,
                        onClick = {
                            if (railPopup != null) {
                                railPopup = null
                            } else {
                                railExpanded = !railExpanded
                            }
                        },
                    )
                    if (railExpanded) {
                        RailIcon(
                            icon = Icons.Rounded.ArrowBack,
                            contentDescription = "退出会话",
                            onClick = {
                                railExpanded = false
                                requestExit()
                            },
                        )
                        RailIcon(
                            icon = Icons.Rounded.Keyboard,
                            contentDescription = "系统键盘",
                            active = keyboardVisible,
                            enabled = !session.viewOnly,
                            onClick = {
                                if (!session.viewOnly) {
                                    shortcutsVisible = false
                                    railPopup = null
                                    railExpanded = false
                                    if (keyboardVisible) {
                                        closeKeyboard()
                                    } else {
                                        controlKeysVisible = false
                                        keyboardVisible = true
                                    }
                                }
                            },
                        )
                        RailIcon(
                            icon = Icons.Rounded.TouchApp,
                            contentDescription = "指针控制",
                            active = railPopup == "pointer",
                            onClick = { railPopup = if (railPopup == "pointer") null else "pointer" },
                        )
                        RailIcon(
                            icon = Icons.Rounded.FitScreen,
                            contentDescription = "缩放",
                            active = railPopup == "zoom",
                            onClick = { railPopup = if (railPopup == "zoom") null else "zoom" },
                        )
                        RailIcon(
                            icon = Icons.Rounded.Refresh,
                            contentDescription = "刷新画面",
                            onClick = {
                                railExpanded = false
                                session.requestFullFrame()
                            },
                        )
                        RailIcon(
                            icon = if (session.viewOnly) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = "观察模式",
                            active = session.viewOnly,
                            onClick = {
                                railExpanded = false
                                session.toggleViewOnly()
                            },
                        )
                        RailIcon(
                            icon = Icons.Rounded.ContentPaste,
                            contentDescription = "剪贴板同步",
                            active = session.clipboardSync,
                            onClick = {
                                railExpanded = false
                                session.updateClipboardSync(!session.clipboardSync)
                            },
                        )
                        if (onEnterPip != null) {
                            RailIcon(
                                icon = Icons.Rounded.PictureInPictureAlt,
                                contentDescription = "画中画",
                                onClick = {
                                    railExpanded = false
                                    onEnterPip()
                                },
                            )
                        }
                        RailIcon(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = "更多",
                            active = railPopup == "menu",
                            onClick = { railPopup = if (railPopup == "menu") null else "menu" },
                        )
                    }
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
                hasTextDraft = editor.text.isNotEmpty(),
                onRetry = { session.retry() },
                onBack = { onExit() },
            )

            else -> Unit
        }
    }

    if (resolutionDialogVisible && !inPip && session.phase == SessionPhase.CONNECTED) {
        DisplayResolutionDialog(
            session = session,
            presets = distinctResolutions,
            manualSize = manualSize,
            onDismiss = { resolutionDialogVisible = false },
            onSelect = { label ->
                resolutionDialogVisible = false
                manualResolution = label
            },
        )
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

@Composable
private fun DisplayResolutionDialog(
    session: SessionViewModel,
    presets: List<VirtualResolution>,
    manualSize: IntSize?,
    onDismiss: () -> Unit,
    onSelect: (String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("分辨率") },
        text = {
            Column(
                Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text("当前画面 ${session.remoteWidth} × ${session.remoteHeight}")
                if (!session.usesVirtualDisplay) {
                    Text("按手机窗口等比显示，传输保持原始分辨率。")
                } else if (presets.isEmpty()) {
                    Text("手机窗口比例超出虚拟屏可选尺寸。")
                } else {
                    PopupToggle(
                        label = "自动匹配网络（默认 33.3%）",
                        icon = Icons.Rounded.FitScreen,
                        active = manualSize == null,
                        onClick = { onSelect(null) },
                    )
                    presets.forEach { (label, size) ->
                        PopupToggle(
                            label = "$label · ${size.width} × ${size.height}",
                            icon = Icons.Rounded.FitScreen,
                            active = size == manualSize,
                            onClick = { onSelect(label) },
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

// ---------------------------------------------------------------------------
// Remote framebuffer + gestures
// ---------------------------------------------------------------------------

@Composable
private fun RemoteCanvas(
    session: SessionViewModel,
    mode: SessionMode,
    viewOnly: Boolean,
    transform: ViewTransform,
    onGestureStart: () -> Unit,
    layoutBounds: IntSize,
    verticalShift: Int = 0,
    modifier: Modifier = Modifier,
) {
    val connected = session.phase == SessionPhase.CONNECTED
    val desktop = IntSize(session.remoteWidth, session.remoteHeight)
    val dismissControls by rememberUpdatedState(onGestureStart)
    val click = session.lastPointerClick
    // Kept from the old IME layout: the keyboard no longer shrinks the picture;
    // it shifts the unchanged-scale image up so the Mac's bottom stays visible.
    val imeShrunk = layoutBounds != IntSize.Zero && layoutBounds.height > 0
    val imeShift = if (imeShrunk && verticalShift > 0) Offset(0f, -verticalShift.toFloat()) else Offset.Zero
    val clickProgress = remember(click) { Animatable(0f) }
    LaunchedEffect(click) {
        if (click != null) clickProgress.animateTo(1f, tween(durationMillis = 440))
    }

    Canvas(
        modifier.pointerInput(mode, viewOnly, connected, desktop, layoutBounds, imeShift) {
            if (!connected || desktop.width <= 0 || desktop.height <= 0) return@pointerInput
            val direct = mode == SessionMode.DIRECT

            fun viewport() = transform.viewport(size, desktop, size, imeShift)

            fun click(position: Offset, button: Int) {
                if (viewOnly) return
                if (direct) {
                    viewport().toRemote(position)?.let {
                        session.clickAt(it.x, it.y, button)
                    }
                } else {
                    session.click(button)
                }
            }

            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                dismissControls()
                val slop = viewConfiguration.touchSlop
                val downRemote = viewport().toRemote(down.position)
                var lastRemote = downRemote ?: Offset.Zero
                var dragging = false
                var moved = false
                var multiOrigin: Offset? = null
                var multiTouch = MultiTouch.UNDECIDED
                var pendingPan = Offset.Zero
                var pendingZoom = 1f
                var releasedAt = down.uptimeMillis
                var completed = false

                fun releaseDrag() {
                    if (dragging) session.pointerUp(lastRemote.x, lastRemote.y)
                    dragging = false
                }

                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) {
                            releasedAt = event.changes.maxOf { it.uptimeMillis }
                            completed = true
                            break
                        }
                        if (pressed.size >= 2) {
                            val first = pressed[0]
                            val second = pressed[1]
                            if (multiOrigin == null) {
                                multiOrigin = (first.position + second.position) / 2f
                                releaseDrag()
                            }
                            val anchor = event.calculateCentroid(useCurrent = false)
                            val pan = event.calculatePan()
                            val zoom = event.calculateZoom()
                            if (multiTouch == MultiTouch.UNDECIDED) {
                                pendingPan += pan
                                pendingZoom *= zoom
                                val pinchDistance = abs(1f - pendingZoom) * event.calculateCentroidSize(false)
                                multiTouch = when {
                                    pinchDistance > slop -> MultiTouch.TRANSFORM
                                    pendingPan.getDistance() <= slop -> MultiTouch.UNDECIDED
                                    transform.isZoomed || viewOnly -> MultiTouch.TRANSFORM
                                    else -> MultiTouch.SCROLL
                                }
                                if (multiTouch == MultiTouch.TRANSFORM && anchor != Offset.Unspecified) {
                                    transform.change(size, desktop, anchor - (pendingPan - pan), pendingPan, pendingZoom, size, imeShift)
                                }
                                if (multiTouch == MultiTouch.SCROLL) {
                                    val remote = viewport().toRemote(multiOrigin)
                                    session.scroll(pendingPan.y, remote?.x ?: session.cursorX, remote?.y ?: session.cursorY)
                                }
                            } else if (multiTouch == MultiTouch.TRANSFORM && anchor != Offset.Unspecified) {
                                transform.change(size, desktop, anchor, pan, zoom, size, imeShift)
                            } else if (multiTouch == MultiTouch.SCROLL) {
                                val remote = viewport().toRemote(event.calculateCentroid())
                                session.scroll(pan.y, remote?.x ?: session.cursorX, remote?.y ?: session.cursorY)
                            }
                        } else if (multiOrigin == null) {
                            val change = pressed.single()
                            val travel = change.position - down.position
                            val delta = if (moved) change.position - change.previousPosition else travel
                            moved = moved || travel.getDistance() > slop
                            if (moved) {
                                when {
                                    viewOnly -> transform.change(size, desktop, change.previousPosition, delta, 1f, size, imeShift)
                                    !direct -> {
                                        val display = viewport()
                                        session.touchpadMove(delta.x, delta.y, display.width)
                                        transform.followVerticalEdge(display, session.cursorY, delta.y, 32.dp.toPx())
                                        transform.followHorizontalEdge(display, session.cursorX, delta.x, 32.dp.toPx())
                                    }
                                    downRemote != null -> {
                                        if (!dragging) {
                                            session.pointerDown(downRemote.x, downRemote.y, 1)
                                            dragging = true
                                        }
                                        viewport().toRemote(change.position, clamp = true)?.let {
                                            lastRemote = it
                                            session.pointerMove(it.x, it.y, 1)
                                        }
                                    }
                                }
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }
                } finally {
                    releaseDrag()
                }
                val secondTap = multiOrigin
                if (completed && !moved) {
                    if (secondTap == null) click(down.position, 1)
                    else if (multiTouch == MultiTouch.UNDECIDED && releasedAt - down.uptimeMillis < 520) {
                        click(secondTap, 4)
                    }
                }
            }
        },
    ) {
        drawRect(Color.Black)
        session.frameTick
        val bitmap = session.bitmap ?: return@Canvas
        val bounds = IntSize(size.width.roundToInt(), size.height.roundToInt())
        val bitmapSize = IntSize(bitmap.width, bitmap.height)
        val display = transform.viewport(bounds, bitmapSize, bounds, imeShift)
        if (display.scale <= 0f) return@Canvas
        synchronized(session.bitmapLock) {
            drawImage(
                image = bitmap.asImageBitmap(),
                srcSize = bitmapSize,
                dstOffset = IntOffset(display.origin.x.roundToInt(), display.origin.y.roundToInt()),
                dstSize = IntSize(display.width.roundToInt().coerceAtLeast(1), display.height.roundToInt().coerceAtLeast(1)),
                filterQuality = FilterQuality.Low,
            )
        }
        if (click != null && connected && !viewOnly && !SessionWindowState.inPip) {
            val progress = clickProgress.value
            if (progress < 1f) {
                val center = display.origin + Offset(click.x.toFloat(), click.y.toFloat()) * display.scale
                val radius = (8f + 14f * progress).dp.toPx()
                val opacity = 1f - progress
                val color = if (click.button == 4) Color(0xFFFFB347) else Color(0xFF38DCFF)
                drawCircle(Color.Black.copy(alpha = opacity * 0.62f), radius, center, style = Stroke(5.dp.toPx()))
                drawCircle(color.copy(alpha = opacity), radius, center, style = Stroke(2.5.dp.toPx()))
            }
        }
        if (mode == SessionMode.TOUCHPAD && connected && !viewOnly) {
            val cursor = display.origin + Offset(session.cursorX, session.cursorY) * display.scale
            if (cursor.x in -40f..size.width + 40f && cursor.y in -40f..size.height + 40f) {
                drawCursor(cursor.x, cursor.y, 17.dp.toPx())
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
// Chrome: right-edge icon rail + popup panels
// ---------------------------------------------------------------------------

@Composable
private fun RailIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) Accent.copy(alpha = 0.85f) else Panel.copy(alpha = 0.5f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = contentDescription,
            tint = when {
                active -> OnAccent
                enabled -> TextPrimary
                else -> TextTertiary
            },
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun PopupToggle(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    active: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        if (active) {
            Icon(Icons.Rounded.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun PopupAction(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (danger) Danger else TextSecondary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (danger) Danger else TextPrimary,
        )
    }
}

@Composable
private fun BarButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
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
            .padding(vertical = 4.dp),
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
private fun ErrorOverlay(session: SessionViewModel, hasTextDraft: Boolean, onRetry: () -> Unit, onBack: () -> Unit) {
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
            if (hasTextDraft) {
                Text("文字草稿已保留，重连后可继续编辑或发送。", color = TextSecondary)
            }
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
    value: TextFieldValue,
    automatic: Boolean,
    writing: Boolean,
    feedback: String?,
    onValueChange: (TextFieldValue) -> Unit,
    onChangeMode: () -> Unit,
    showTypeAction: Boolean,
    focusRequester: FocusRequester,
    onSend: () -> Unit,
    onType: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f).focusRequester(focusRequester),
            placeholder = { Text(if (automatic) "输入即发送" else "输入并发送到 Mac", color = TextTertiary) },
            singleLine = true,
            readOnly = !automatic && writing,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = !automatic, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (!automatic) onSend() }),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                focusedBorderColor = Accent,
                unfocusedBorderColor = PanelBorder,
                cursorColor = Accent,
            ),
        )
        if (!automatic) {
            TextButton(onClick = onSend, enabled = !writing && value.text.isNotEmpty() && value.composition == null) {
                Text("发送")
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onChangeMode, enabled = !writing && (automatic || value.text.isEmpty())) {
            Text(if (automatic) "改为手动" else "开启即时输入")
        }
        if (automatic && writing) {
            Text("正在写入连接…", color = TextSecondary, style = MaterialTheme.typography.labelSmall)
        }
        if (!automatic && showTypeAction && value.text.isNotEmpty()) {
            TextButton(onClick = onType, enabled = !writing && value.composition == null) { Text("逐字键入") }
        }
    }
    if (!automatic && (writing || feedback != null)) {
        Text(
            if (writing) "正在写入连接…" else feedback.orEmpty(),
            color = TextSecondary,
            style = MaterialTheme.typography.labelSmall,
        )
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

private fun shareDiagnostics(context: Context, session: SessionViewModel) {
    val file = java.io.File(context.cacheDir, "screenport-diagnostics.txt")
    val text = runCatching { session.writeDiagnostics(file) }.getOrElse { failure ->
        Toast.makeText(context, failure.message ?: "无法写入诊断日志", Toast.LENGTH_LONG).show()
        return
    }
    val share = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(share, "分享诊断日志").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        Toast.makeText(context, "没有可用的分享应用，日志已写入 cache/screenport-diagnostics.txt", Toast.LENGTH_LONG).show()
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
