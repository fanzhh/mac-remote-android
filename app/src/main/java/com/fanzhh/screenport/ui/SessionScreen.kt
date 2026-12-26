package com.fanzhh.screenport.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.view.WindowManager
import android.widget.Toast
import com.fanzhh.screenport.I18n
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.waitForUpOrCancellation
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardHide
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.UnfoldMore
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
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
import com.fanzhh.screenport.R
import com.fanzhh.screenport.protocol.AuthMode
import com.fanzhh.screenport.data.QualityMode
import com.fanzhh.screenport.data.SessionMode
import com.fanzhh.screenport.protocol.KeyModifiers
import com.fanzhh.screenport.protocol.RemoteCursorKind
import androidx.compose.runtime.withFrameNanos
import com.fanzhh.screenport.protocol.X11Keys
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** Viewport zoom/pan shared between the toolbar and the canvas gestures. */
private class ViewTransform {
    private var zoom by mutableFloatStateOf(1f)
    private var pan by mutableStateOf(Offset.Zero)

    val isZoomed: Boolean get() = zoom > 1.02f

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

    fun zoomTo(
        bounds: IntSize,
        desktop: IntSize,
        targetZoom: Float,
        focusRemote: Offset? = null,
        fitBounds: IntSize = bounds,
        shift: Offset = Offset.Zero,
    ) {
        val nextZoom = targetZoom.coerceIn(1f, 6f)
        if (nextZoom <= 1.01f || bounds.width <= 0 || bounds.height <= 0 || desktop.width <= 0 || desktop.height <= 0) {
            reset()
            return
        }
        val unpanned = RemoteViewport(bounds, desktop, nextZoom, Offset.Zero, fitBounds, shift)
        val desiredPan = if (focusRemote != null && unpanned.scale > 0f) {
            val center = Offset(bounds.width / 2f, bounds.height / 2f)
            val focusOnScreen = unpanned.origin + focusRemote * unpanned.scale
            center - focusOnScreen
        } else {
            pan
        }
        pan = RemoteViewport(bounds, desktop, nextZoom, desiredPan, fitBounds, shift).pan
        zoom = nextZoom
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

internal const val IME_SENTINEL = "\u200B"

/**
 * Pure ASCII commits (English, digits, punctuation, terminal commands) leave immediately
 * with zero debounce; non-ASCII commits (Chinese/emoji) coalesce briefly so a multi-character
 * IME burst ships as a single clipboard paste.
 */
internal fun immediateSendDelayMillis(text: String): Long {
    if (text.isEmpty()) return 0L
    val asciiOnly = text.all { it in ' '..'~' || it == '\n' || it == '\t' || it == '\r' }
    return if (asciiOnly) 0L else 45L
}

internal fun imeSentinelValue(): TextFieldValue = TextFieldValue(IME_SENTINEL, TextRange(1))

internal fun stripImeSentinel(text: String): String = text.removePrefix(IME_SENTINEL)

internal data class ImeEditorChange(
    val nextValue: TextFieldValue,
    val sendBackspace: Boolean = false,
)

/**
 * Keeps an invisible leading sentinel in immediate-send mode so pressing the
 * system keyboard's Backspace key on an empty draft deletes the sentinel and
 * forwards a remote Backspace keystroke to the Mac.
 */
internal fun processImeEditorChange(
    previous: TextFieldValue,
    incoming: TextFieldValue,
    holdDraft: Boolean,
): ImeEditorChange {
    if (holdDraft) {
        val cleaned = stripImeSentinel(incoming.text)
        if (cleaned == incoming.text) return ImeEditorChange(incoming)
        val delta = incoming.text.length - cleaned.length
        return ImeEditorChange(
            TextFieldValue(
                text = cleaned,
                selection = TextRange(
                    (incoming.selection.start - delta).coerceAtLeast(0),
                    (incoming.selection.end - delta).coerceAtLeast(0),
                ),
                composition = incoming.composition?.let {
                    TextRange((it.start - delta).coerceAtLeast(0), (it.end - delta).coerceAtLeast(0))
                },
            ),
        )
    }

    val hadSentinel = previous.text.startsWith(IME_SENTINEL)
    if (hadSentinel && incoming.text.isEmpty() && incoming.composition == null) {
        return ImeEditorChange(nextValue = imeSentinelValue(), sendBackspace = true)
    }
    if (incoming.text.startsWith(IME_SENTINEL)) {
        return ImeEditorChange(incoming)
    }
    val prefixed = IME_SENTINEL + incoming.text
    return ImeEditorChange(
        TextFieldValue(
            text = prefixed,
            selection = TextRange(
                (incoming.selection.start + 1).coerceIn(1, prefixed.length),
                (incoming.selection.end + 1).coerceIn(1, prefixed.length),
            ),
            composition = incoming.composition?.let {
                TextRange(
                    (it.start + 1).coerceIn(1, prefixed.length),
                    (it.end + 1).coerceIn(1, prefixed.length),
                )
            },
        ),
    )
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
    val mode = session.sessionMode
    var keyboardVisible by remember { mutableStateOf(false) }
    var dockCollapsed by remember { mutableStateOf(false) }
    var shortcutsVisible by remember { mutableStateOf(false) }
    var holdDraft by rememberSaveable { mutableStateOf(false) }
    var editor by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(if (holdDraft) TextFieldValue() else imeSentinelValue())
    }
    var writingText by remember { mutableStateOf(false) }
    var textFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    var exitConfirmVisible by remember { mutableStateOf(false) }
    var railPopup by remember { mutableStateOf<String?>(null) }
    var railExpanded by remember { mutableStateOf(false) }
    var scrollBarOpen by remember { mutableStateOf(false) }
    var dockSize by remember { mutableStateOf(IntSize.Zero) }
    var sticky by remember { mutableStateOf(KeyModifiers()) }
    // Snapshot of the last pointed position, taken when the IME opens.
    var imeAnchor by remember { mutableStateOf<Offset?>(null) }
    val inPip = SessionWindowState.inPip
    var resolutionDialogVisible by remember { mutableStateOf(false) }
    val manualResolution = session.manualResolution
    var lastResolutionTarget by remember { mutableStateOf<Pair<IntSize, Boolean>?>(null) }
    var appliedDefaultZoom by remember { mutableStateOf(false) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeVisible = imeBottom > 0
    val resolutions = remember(viewportSize, session.usesVirtualDisplay, session.virtualHiDpi) {
        if (session.usesVirtualDisplay) virtualResolutions(viewportSize, session.virtualHiDpi) else emptyList()
    }
    val distinctResolutions = remember(resolutions) { resolutions.distinctBy { it.size to it.hiDpi } }
    val manualSize = resolutions.firstOrNull { it.label == manualResolution }?.size
    val automaticIndex = session.automaticResolutionIndex.let {
        if (it < 0) distinctResolutions.lastIndex else it.coerceAtMost(distinctResolutions.lastIndex)
    }
    val targetResolution = manualSize ?: distinctResolutions.getOrNull(automaticIndex)?.size
    val imeGap = with(density) { 8.dp.roundToPx() }
    val imeObscuredBottom = if (keyboardVisible && imeVisible) {
        imeBottom + dockSize.height + imeGap
    } else {
        0
    }

    LaunchedEffect(session, distinctResolutions, manualResolution, inPip) {
        session.configureAutomaticResolution(if (manualResolution == null && !inPip) distinctResolutions.size else 0)
    }
    LaunchedEffect(session.phase, inPip, targetResolution, session.virtualHiDpi) {
        if (session.phase != SessionPhase.CONNECTED) {
            lastResolutionTarget = null
            return@LaunchedEffect
        }
        val key = targetResolution?.let { it to session.virtualHiDpi }
        if (inPip || key == null || key == lastResolutionTarget) return@LaunchedEffect
        delay(350)
        try {
            session.resizeVirtualDisplay(key.first, key.second)
            lastResolutionTarget = key
            if (key.second) {
                delay(1_200)
                if (shouldFallbackFromHiDpi(key.first, true, session.remoteWidth, session.remoteHeight)) {
                    session.fallbackVirtualHiDpiTo1x()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            Toast.makeText(context, failure.message ?: context.getString(R.string.session_resize_err), Toast.LENGTH_LONG).show()
        }
    }
    LaunchedEffect(session.phase, session.remoteWidth, session.remoteHeight, canvasSize) {
        if (session.phase != SessionPhase.CONNECTED) {
            appliedDefaultZoom = false
            return@LaunchedEffect
        }
        if (!appliedDefaultZoom && session.remoteWidth > 0 && session.remoteHeight > 0 &&
            canvasSize.width > 0 && canvasSize.height > 0
        ) {
            appliedDefaultZoom = true
            if (session.preferredZoom > 1.05f) {
                transform.zoomTo(
                    bounds = canvasSize,
                    desktop = IntSize(session.remoteWidth, session.remoteHeight),
                    targetZoom = session.preferredZoom,
                    focusRemote = Offset(session.cursorX, session.cursorY),
                )
            }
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

    LaunchedEffect(SessionWindowState.windowFocusCount, session.phase, session.clipboardSync, session.viewOnly) {
        if (session.phase == SessionPhase.CONNECTED && session.clipboardSync) {
            session.onWindowFocusGained()
        }
    }

    LaunchedEffect(session.phase) {
        if (session.phase == SessionPhase.CLOSED) onExit()
    }

    LaunchedEffect(session.usesVirtualDisplay) {
        transform.reset()
    }

    LaunchedEffect(session.displayNotice) {
        val notice = session.displayNotice ?: return@LaunchedEffect
        Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
        session.clearDisplayNotice()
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
        if (editor.composition != null) {
            editor = editor.copy(composition = null)
        }
        keyboard?.hide()
        focusManager.clearFocus()
        keyboardVisible = false
    }

    fun maybeAutoOpenKeyboard() {
        if (!inPip && !keyboardVisible && !session.viewOnly &&
            session.phase == SessionPhase.CONNECTED &&
            session.autoKeyboardOnText &&
            session.remoteCursor?.kind == RemoteCursorKind.IBEAM
        ) {
            shortcutsVisible = false
            railPopup = null
            railExpanded = false
            dockCollapsed = false
            keyboardVisible = true
        }
    }

    val visibleDraft = stripImeSentinel(editor.text)

    fun sendEditorText() {
        val currentText = stripImeSentinel(editor.text)
        if (writingText || currentText.isEmpty() || editor.composition != null) return
        // Keep the submitted prefix separate from new edits while it is being written.
        var end = currentText.length.coerceAtMost(4000)
        if (end < currentText.length && Character.isHighSurrogate(currentText[end - 1])) end--
        val submittedRaw = currentText.substring(0, end)
        val submitted = if (sticky.shift && !sticky.ctrl && !sticky.alt && !sticky.meta &&
            submittedRaw.length == 1 && submittedRaw[0] in 'a'..'z'
        ) {
            sticky = KeyModifiers()
            submittedRaw.uppercase()
        } else {
            submittedRaw
        }
        val remainder = currentText.substring(end)
        val wasHeld = holdDraft
        editor = if (wasHeld) {
            TextFieldValue(remainder, TextRange(remainder.length))
        } else {
            val next = IME_SENTINEL + remainder
            TextFieldValue(next, TextRange(next.length))
        }
        writingText = true
        textFeedback = null
        session.sendText(submitted, typeOnly = false) { error ->
            writingText = false
            if (error != null) {
                val restored = submitted + stripImeSentinel(editor.text)
                editor = TextFieldValue(restored, TextRange(restored.length))
                holdDraft = true
                textFeedback = error
            } else if (wasHeld) {
                textFeedback = I18n.t(R.string.session_text_written, "Sent to Mac. Check the remote screen.")
            }
        }
    }

    val hasCommittedText = visibleDraft.isNotEmpty() && editor.composition == null
    LaunchedEffect(hasCommittedText, visibleDraft, writingText, session.phase, session.reconnecting, session.viewOnly, holdDraft) {
        if (!hasCommittedText || writingText || session.phase != SessionPhase.CONNECTED ||
            session.reconnecting || session.viewOnly || holdDraft
        ) return@LaunchedEffect
        val waitMs = immediateSendDelayMillis(visibleDraft)
        if (waitMs > 0L) delay(waitMs)
        if (session.phase == SessionPhase.CONNECTED && !session.reconnecting && !session.viewOnly && !holdDraft) {
            sendEditorText()
        }
    }

    LaunchedEffect(session.phase, session.viewOnly, inPip) {
        if (session.phase == SessionPhase.ERROR && visibleDraft.isNotEmpty()) {
            editor = TextFieldValue(visibleDraft, TextRange(visibleDraft.length))
            holdDraft = true
            textFeedback = I18n.t(R.string.session_text_disconnected, "Disconnected. Draft kept.")
        }
        if (keyboardVisible && (session.phase != SessionPhase.CONNECTED || session.viewOnly || inPip)) {
            closeKeyboard()
        }
    }

    LaunchedEffect(keyboardVisible) {
        imeAnchor = if (keyboardVisible) Offset(session.cursorX, session.cursorY) else null
    }

    BackHandler {
        if (railPopup != null) {
            railPopup = null
            return@BackHandler
        }
        if (scrollBarOpen) {
            scrollBarOpen = false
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
                onLeftTap = { maybeAutoOpenKeyboard() },
                imeAnchor = if (keyboardVisible && imeVisible) imeAnchor else null,
                imeObscuredBottom = imeObscuredBottom,
                canvasBounds = canvasSize,
                modifier = Modifier.fillMaxSize()
                    .clipToBounds()
                    .onSizeChanged { canvasSize = it }
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event -> session.handleHardwareKey(event.nativeKeyEvent) }
                    .focusable(),
            )

            if (session.phase == SessionPhase.CONNECTED) {
                Text(
                    stringResource(R.string.session_rx_rate, formatRate(session.bytesPerSecond)),
                    modifier = Modifier.align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(start = 8.dp, top = 6.dp)
                        .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp),
                    color = Color.White.copy(alpha = 0.66f),
                    style = MaterialTheme.typography.labelSmall,
                )
            }

            if (!inPip && session.reconnecting && session.phase == SessionPhase.CONNECTED) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 8.dp, start = 12.dp, end = 12.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Panel.copy(alpha = 0.94f))
                        .border(1.dp, PanelBorder, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = Accent,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        session.stage,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                    TextButton(onClick = { session.retry() }) {
                        Text(stringResource(R.string.common_retry), style = MaterialTheme.typography.labelMedium, color = Accent)
                    }
                    TextButton(
                        onClick = {
                            session.disconnect()
                            onExit()
                        },
                    ) {
                        Text(stringResource(R.string.common_disconnect), style = MaterialTheme.typography.labelMedium, color = Danger)
                    }
                }
            }

            if (!inPip && keyboardVisible && !session.viewOnly && session.phase == SessionPhase.CONNECTED) {
                val inputFocus = remember { FocusRequester() }
                LaunchedEffect(Unit) {
                    runCatching { inputFocus.requestFocus() }
                    withFrameNanos { }
                    keyboard?.show()
                }
                // Hidden editor: the system IME talks to it directly and nothing is drawn.
                BasicTextField(
                    value = editor,
                    onValueChange = { value ->
                        val activeMod = sticky
                        if (!holdDraft && (activeMod.ctrl || activeMod.alt || activeMod.meta)) {
                            val rawVisible = stripImeSentinel(value.text)
                            if (rawVisible.length == 1) {
                                val keysym = resolveStickyShortcutKeysym(rawVisible[0], activeMod)
                                if (keysym != null) {
                                    session.tapKey(keysym, activeMod)
                                    sticky = KeyModifiers()
                                    editor = imeSentinelValue()
                                    textFeedback = null
                                    return@BasicTextField
                                }
                            }
                        }
                        val processed = processImeEditorChange(editor, value, holdDraft)
                        editor = processed.nextValue
                        if (processed.sendBackspace) {
                            session.tapKey(X11Keys.BACKSPACE, sticky)
                            if (sticky.any) sticky = KeyModifiers()
                        }
                        textFeedback = null
                    },
                    modifier = Modifier
                        .size(1.dp)
                        .alpha(0f)
                        .focusRequester(inputFocus)
                        .onPreviewKeyEvent { keyEvent ->
                            val native = keyEvent.nativeKeyEvent
                            if (native.action == android.view.KeyEvent.ACTION_DOWN &&
                                !holdDraft && visibleDraft.isEmpty() && editor.composition == null
                            ) {
                                when (native.keyCode) {
                                    android.view.KeyEvent.KEYCODE_DEL -> {
                                        session.tapKey(X11Keys.BACKSPACE, sticky)
                                        if (sticky.any) sticky = KeyModifiers()
                                        return@onPreviewKeyEvent true
                                    }
                                    android.view.KeyEvent.KEYCODE_ENTER,
                                    android.view.KeyEvent.KEYCODE_NUMPAD_ENTER,
                                    -> {
                                        session.tapKey(X11Keys.RETURN, sticky)
                                        if (sticky.any) sticky = KeyModifiers()
                                        return@onPreviewKeyEvent true
                                    }
                                }
                            }
                            false
                        },
                    textStyle = TextStyle(color = Color.Transparent),
                    cursorBrush = SolidColor(Color.Transparent),
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Send,
                    ),
                    keyboardActions = KeyboardActions(
                        onSend = {
                            if (!writingText && !holdDraft) {
                                if (visibleDraft.isNotEmpty()) {
                                    sendEditorText()
                                } else {
                                    session.tapKey(X11Keys.RETURN, sticky)
                                    if (sticky.any) sticky = KeyModifiers()
                                }
                            }
                        },
                    ),
                )
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .offset { IntOffset(0, -imeBottom) }
                        .fillMaxWidth()
                        .onSizeChanged { dockSize = it }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    ImeKeyDock(
                        sticky = sticky,
                        writing = writingText,
                        feedback = textFeedback,
                        collapsed = dockCollapsed,
                        onToggleCtrl = { sticky = sticky.copy(ctrl = !sticky.ctrl) },
                        onToggleAlt = { sticky = sticky.copy(alt = !sticky.alt) },
                        onToggleMeta = { sticky = sticky.copy(meta = !sticky.meta) },
                        onToggleShift = { sticky = sticky.copy(shift = !sticky.shift) },
                        onKey = {
                            session.tapKey(it, sticky)
                            if (sticky.any) sticky = KeyModifiers()
                        },
                        onPaste = { session.pasteSmart() },
                        onRightClick = { session.click(4) },
                        onShortcuts = { shortcutsVisible = true },
                        onCollapse = { dockCollapsed = true },
                        onExpand = { dockCollapsed = false },
                        onClose = { closeKeyboard() },
                    )
                }
            }

            if (!inPip && session.phase == SessionPhase.CONNECTED && !session.viewOnly && !keyboardVisible) {
                if (scrollBarOpen) {
                    EdgeScrollStrip(
                        waitingForFrame = session.scrollWaitingForFrame,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .statusBarsPadding()
                            .navigationBarsPadding()
                            .padding(end = 60.dp),
                        onStep = { step ->
                            railPopup = null
                            railExpanded = false
                            session.enqueueScrollStep(step)
                        },
                        onRelease = { session.cancelPendingScroll() },
                    )
                }
                BottomMouseButtons(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 8.dp),
                    onPress = { button -> session.pressMouseButton(button) },
                    onRelease = { button, wasQuickTap ->
                        session.releaseMouseButton(button)
                        if (button == 1 && wasQuickTap) maybeAutoOpenKeyboard()
                    },
                    onClick = { button ->
                        session.click(button)
                        if (button == 1) maybeAutoOpenKeyboard()
                    },
                )
            }

            if (!inPip && railPopup != null) {
                Column(
                    Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 64.dp, top = 8.dp, bottom = 8.dp)
                        .widthIn(max = 310.dp)
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                        .clip(RoundedCornerShape(18.dp))
                        .background(Panel.copy(alpha = 0.90f))
                        .border(1.dp, PanelBorder.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                        .padding(8.dp),
                ) {
                    Text(
                        text = session.desktopName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                                    append(stringResource(if (session.usesVirtualDisplay) R.string.session_mode_virtual else R.string.session_mode_physical))
                                    append(" · ${session.remoteWidth}×${session.remoteHeight}")
                                }
                                SessionPhase.CONNECTING -> session.stage
                                else -> stringResource(R.string.session_not_connected)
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
                                contentDescription = "SSH",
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
                            Spacer(Modifier.width(6.dp))
                            SmallPill(
                                text = stringResource(R.string.session_color_bits, session.activeColorBits),
                                color = Accent,
                                background = AccentSoft,
                            )
                        }
                    }
                    HorizontalDivider(color = PanelBorder)
                    PopupToggle(
                        label = stringResource(R.string.session_menu_autokb),
                        icon = Icons.Rounded.Keyboard,
                        active = session.autoKeyboardOnText,
                        onClick = { session.updateAutoKeyboardOnText(!session.autoKeyboardOnText) },
                    )
                    PopupToggle(
                        label = stringResource(R.string.session_menu_direct),
                        icon = Icons.Rounded.TouchApp,
                        active = mode == SessionMode.DIRECT,
                        onClick = {
                            session.updateSessionMode(
                                if (mode == SessionMode.DIRECT) SessionMode.TOUCHPAD else SessionMode.DIRECT,
                            )
                        },
                    )
                    PopupToggle(
                        label = stringResource(R.string.session_menu_view_only),
                        icon = Icons.Rounded.VisibilityOff,
                        active = session.viewOnly,
                        onClick = { session.toggleViewOnly() },
                    )
                    HorizontalDivider(color = PanelBorder)
                    PopupAction(stringResource(R.string.session_menu_refresh), Icons.Rounded.Refresh) {
                        railPopup = null
                        railExpanded = false
                        session.requestFullFrame()
                    }
                    if (onEnterPip != null) {
                        PopupAction(stringResource(R.string.session_menu_pip), Icons.Rounded.PictureInPictureAlt) {
                            railPopup = null
                            railExpanded = false
                            onEnterPip()
                        }
                    }
                    PopupAction(stringResource(R.string.session_menu_logs), Icons.Rounded.Share) {
                        railPopup = null
                        railExpanded = false
                        shareDiagnostics(context, session)
                    }
                    HorizontalDivider(color = PanelBorder)
                    PopupAction(stringResource(R.string.session_menu_disconnect), Icons.Rounded.ArrowBack, danger = true) {
                        railPopup = null
                        railExpanded = false
                        requestExit()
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
                        contentDescription = stringResource(if (railExpanded) R.string.session_rail_collapse else R.string.session_rail_expand),
                        active = railExpanded,
                        onClick = {
                            if (railPopup != null) {
                                railPopup = null
                            } else {
                                railExpanded = !railExpanded
                            }
                        },
                    )
                    RailIcon(
                        icon = Icons.Rounded.Keyboard,
                        contentDescription = stringResource(R.string.session_rail_keyboard),
                        active = keyboardVisible,
                        enabled = !session.viewOnly,
                        onClick = {
                            if (!session.viewOnly) {
                                shortcutsVisible = false
                                railPopup = null
                                railExpanded = false
                                scrollBarOpen = false
                                if (keyboardVisible) {
                                    closeKeyboard()
                                } else {
                                    dockCollapsed = false
                                    keyboardVisible = true
                                }
                            }
                        },
                    )
                    RailIcon(
                        icon = Icons.Rounded.UnfoldMore,
                        contentDescription = stringResource(R.string.session_scroll_bar),
                        active = scrollBarOpen,
                        enabled = session.phase == SessionPhase.CONNECTED && !session.viewOnly && !keyboardVisible,
                        onClick = {
                            railPopup = null
                            railExpanded = false
                            scrollBarOpen = !scrollBarOpen
                        },
                    )
                    RailIcon(
                        icon = if (transform.isZoomed) Icons.Rounded.ZoomOut else Icons.Rounded.ZoomIn,
                        contentDescription = stringResource(if (transform.isZoomed) R.string.session_rail_zoom_out else R.string.session_rail_zoom_in),
                        active = transform.isZoomed,
                        enabled = session.phase == SessionPhase.CONNECTED && session.remoteWidth > 0,
                        onClick = {
                            railPopup = null
                            railExpanded = false
                            if (transform.isZoomed) {
                                transform.reset()
                            } else {
                                val targetZoom = if (session.preferredZoom > 1.05f) session.preferredZoom else 1.8f
                                transform.zoomTo(
                                    bounds = canvasSize,
                                    desktop = IntSize(session.remoteWidth, session.remoteHeight),
                                    targetZoom = targetZoom,
                                    focusRemote = Offset(session.cursorX, session.cursorY),
                                )
                            }
                        },
                    )
                    if (railExpanded) {
                        RailIcon(
                            icon = Icons.Rounded.FitScreen,
                            contentDescription = stringResource(R.string.session_rail_display),
                            active = resolutionDialogVisible,
                            enabled = session.phase == SessionPhase.CONNECTED,
                            onClick = {
                                railPopup = null
                                railExpanded = false
                                closeKeyboard()
                                resolutionDialogVisible = true
                            },
                        )
                        RailIcon(
                            icon = Icons.Rounded.MoreVert,
                            contentDescription = stringResource(R.string.common_more),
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
                hasTextDraft = visibleDraft.isNotEmpty(),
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
                session.selectManualResolution(label)
            },
            onSelectZoom = { targetZoom ->
                session.selectPreferredZoom(targetZoom)
                if (targetZoom <= 1.01f) {
                    transform.reset()
                } else {
                    transform.zoomTo(
                        bounds = canvasSize,
                        desktop = IntSize(session.remoteWidth, session.remoteHeight),
                        targetZoom = targetZoom,
                        focusRemote = Offset(session.cursorX, session.cursorY),
                    )
                }
            },
        )
    }

    if (exitConfirmVisible) {
        AlertDialog(
            onDismissRequest = { exitConfirmVisible = false },
            title = { Text(stringResource(R.string.session_exit_title)) },
            text = {
                Text(
                    if (session.phase == SessionPhase.CONNECTING) {
                        stringResource(R.string.session_exit_connecting)
                    } else {
                        stringResource(R.string.session_exit_connected, session.desktopName)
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
                    Text(stringResource(R.string.common_disconnect), color = Danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { exitConfirmVisible = false }) { Text(stringResource(R.string.common_cancel)) }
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
    onSelectZoom: (Float) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.session_display_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(R.string.session_display_mode_hdr),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                PopupToggle(
                    label = stringResource(R.string.session_display_virtual_opt),
                    icon = Icons.Rounded.Computer,
                    active = session.usesVirtualDisplay,
                    onClick = {
                        if (!session.usesVirtualDisplay) {
                            onDismiss()
                            session.switchVirtualDisplay(true)
                        }
                    },
                )
                PopupToggle(
                    label = stringResource(R.string.session_display_physical_opt),
                    icon = Icons.Rounded.FitScreen,
                    active = !session.usesVirtualDisplay,
                    onClick = {
                        if (session.usesVirtualDisplay) {
                            onDismiss()
                            session.switchVirtualDisplay(false)
                        }
                    },
                )
                if (session.usesVirtualDisplay) {
                    HorizontalDivider(color = PanelBorder)
                    Text(
                        stringResource(R.string.session_display_clarity_hdr),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                    )
                    PopupToggle(
                        label = stringResource(R.string.session_display_1x),
                        icon = Icons.Rounded.FitScreen,
                        active = !session.virtualHiDpi,
                        onClick = { session.selectVirtualHiDpi(false) },
                    )
                    PopupToggle(
                        label = stringResource(R.string.session_display_2x),
                        icon = Icons.Rounded.FitScreen,
                        active = session.virtualHiDpi,
                        onClick = { session.selectVirtualHiDpi(true) },
                    )
                    if (presets.size > 1) {
                        HorizontalDivider(color = PanelBorder)
                        Text(
                            stringResource(R.string.session_display_res_hdr, session.remoteWidth, session.remoteHeight),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                        )
                        PopupToggle(
                            label = stringResource(R.string.session_display_res_auto),
                            icon = Icons.Rounded.FitScreen,
                            active = manualSize == null,
                            onClick = { onSelect(null) },
                        )
                        presets.forEach { preset ->
                            PopupToggle(
                                label = "${preset.label} · ${preset.size.width}×${preset.size.height}",
                                icon = Icons.Rounded.FitScreen,
                                active = preset.size == manualSize,
                                onClick = { onSelect(preset.label) },
                            )
                        }
                    }
                }
                HorizontalDivider(color = PanelBorder)
                Text(
                    stringResource(R.string.session_display_zoom_hdr),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                listOf(
                    stringResource(R.string.session_zoom_fit) to 1.0f,
                    stringResource(R.string.session_zoom_16) to 1.6f,
                    stringResource(R.string.session_zoom_20) to 2.0f,
                ).forEach { (label, factor) ->
                    PopupToggle(
                        label = label,
                        icon = if (factor <= 1.01f) Icons.Rounded.FitScreen else Icons.Rounded.ZoomIn,
                        active = abs(session.preferredZoom - factor) < 0.05f,
                        onClick = { onSelectZoom(factor) },
                    )
                }
                HorizontalDivider(color = PanelBorder)
                Text(
                    stringResource(R.string.session_display_quality_hdr, session.activeColorBits),
                    style = MaterialTheme.typography.labelMedium,
                    color = TextSecondary,
                )
                QualityMode.entries.forEach { option ->
                    PopupToggle(
                        label = option.label,
                        icon = Icons.Rounded.Tune,
                        active = session.qualityMode == option,
                        onClick = {
                            onDismiss()
                            session.selectQualityMode(option)
                        },
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) } },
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
    onLeftTap: () -> Unit,
    imeAnchor: Offset?,
    imeObscuredBottom: Int,
    canvasBounds: IntSize,
    modifier: Modifier = Modifier,
) {
    val connected = session.phase == SessionPhase.CONNECTED
    val desktop = IntSize(session.remoteWidth, session.remoteHeight)
    val dismissControls by rememberUpdatedState(onGestureStart)
    val leftTapCallback by rememberUpdatedState(onLeftTap)
    val haptic = LocalHapticFeedback.current
    val click = session.lastPointerClick
    // With the IME open the picture keeps its scale and is translated so the
    // last pointed position sits in the centre of the area above the keyboard.
    val baseViewport = if (canvasBounds.width > 0 && canvasBounds.height > 0) {
        transform.viewport(canvasBounds, desktop, canvasBounds)
    } else {
        null
    }
    val imeShift = if (imeAnchor != null && imeObscuredBottom > 0 &&
        baseViewport != null && baseViewport.scale > 0f
    ) {
        val visibleHeight = (canvasBounds.height - imeObscuredBottom).coerceAtLeast(1)
        val target = Offset(canvasBounds.width / 2f, visibleHeight / 2f)
        target - (baseViewport.origin + imeAnchor * baseViewport.scale)
    } else {
        Offset.Zero
    }
    val clickProgress = remember(click) { Animatable(0f) }
    LaunchedEffect(click) {
        if (click != null) clickProgress.animateTo(1f, tween(durationMillis = 440))
    }
    val spotlightProgress = remember { Animatable(1f) }
    LaunchedEffect(connected, viewOnly, session.cursorSpotlightToken) {
        if (connected && !viewOnly && session.cursorSpotlightToken > 0) {
            spotlightProgress.snapTo(0f)
            spotlightProgress.animateTo(1f, tween(durationMillis = 1200, easing = LinearEasing))
        } else {
            spotlightProgress.snapTo(1f)
        }
    }

    Canvas(
        modifier.pointerInput(mode, viewOnly, connected, desktop, imeShift) {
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
                var longPressDragging = false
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
                    if (longPressDragging) session.releaseMouseButton(1)
                    longPressDragging = false
                }

                try {
                    while (true) {
                        val event = if (!direct && !viewOnly && !moved && !longPressDragging && multiOrigin == null) {
                            val waited = withTimeoutOrNull(350L) { awaitPointerEvent() }
                            if (waited == null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                longPressDragging = true
                                session.pressMouseButton(1)
                                continue
                            }
                            waited
                        } else {
                            awaitPointerEvent()
                        }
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
                if (completed && !moved && !longPressDragging) {
                    if (secondTap == null) {
                        click(down.position, 1)
                        leftTapCallback()
                    } else if (multiTouch == MultiTouch.UNDECIDED && releasedAt - down.uptimeMillis < 520) {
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
        if (connected && !viewOnly && (mode == SessionMode.TOUCHPAD || session.isLeftDragging)) {
            val cursor = display.origin + Offset(session.cursorX, session.cursorY) * display.scale
            if (cursor.x in -60f..size.width + 60f && cursor.y in -60f..size.height + 60f) {
                val intro = cursorSpotlightVisual(spotlightProgress.value)
                if (intro.haloAlpha > 0f && !SessionWindowState.inPip) {
                    drawCircle(
                        color = Color(0xFF38DCFF).copy(alpha = intro.haloAlpha),
                        radius = intro.haloRadiusDp.dp.toPx(),
                        center = cursor,
                    )
                    if (intro.ring1Alpha > 0f) {
                        drawCircle(
                            color = Color.Black.copy(alpha = intro.ring1Alpha * 0.45f),
                            radius = intro.ring1RadiusDp.dp.toPx(),
                            center = cursor,
                            style = Stroke(5.dp.toPx()),
                        )
                        drawCircle(
                            color = Color(0xFF38DCFF).copy(alpha = intro.ring1Alpha),
                            radius = intro.ring1RadiusDp.dp.toPx(),
                            center = cursor,
                            style = Stroke(2.6.dp.toPx()),
                        )
                    }
                    if (intro.ring2Alpha > 0f) {
                        drawCircle(
                            color = Color.White.copy(alpha = intro.ring2Alpha),
                            radius = intro.ring2RadiusDp.dp.toPx(),
                            center = cursor,
                            style = Stroke(2.2.dp.toPx()),
                        )
                    }
                }
                val introScale = if (session.isLeftDragging || SessionWindowState.inPip) 1f else intro.cursorScale
                val remoteCursor = session.remoteCursor
                when {
                    session.isLeftDragging -> drawDragCursor(cursor.x, cursor.y, 18.dp.toPx())
                    remoteCursor != null -> {
                        val maxDim = maxOf(remoteCursor.bitmap.width, remoteCursor.bitmap.height).coerceAtLeast(1)
                        val minScale = 18.dp.toPx() / maxDim.toFloat()
                        val cursorScale = (maxOf(display.scale, minScale).coerceIn(0.6f, 3.0f) * introScale).coerceAtMost(6.5f)
                        val dstW = (remoteCursor.bitmap.width * cursorScale).roundToInt().coerceAtLeast(1)
                        val dstH = (remoteCursor.bitmap.height * cursorScale).roundToInt().coerceAtLeast(1)
                        val dstX = (cursor.x - remoteCursor.hotspotX * cursorScale).roundToInt()
                        val dstY = (cursor.y - remoteCursor.hotspotY * cursorScale).roundToInt()
                        drawImage(
                            image = remoteCursor.bitmap.asImageBitmap(),
                            dstOffset = IntOffset(dstX, dstY),
                            dstSize = IntSize(dstW, dstH),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                    else -> drawCursor(cursor.x, cursor.y, 17.dp.toPx() * introScale)
                }
            }
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawDragCursor(x: Float, y: Float, s: Float) {
    val center = Offset(x, y)
    val haloRadius = s * 0.92f
    drawCircle(Color(0x4438DCFF), radius = haloRadius, center = center)
    drawCircle(Color(0xEE38DCFF), radius = haloRadius, center = center, style = Stroke(width = 2.2f))
    val arm = s * 0.56f
    val tip = s * 0.22f
    val outline = Stroke(width = 4.2f, cap = StrokeCap.Round)
    val inner = Stroke(width = 2.0f, cap = StrokeCap.Round)
    val axes = listOf(
        Offset(x - arm, y) to Offset(x + arm, y),
        Offset(x, y - arm) to Offset(x, y + arm),
    )
    axes.forEach { (start, end) ->
        drawLine(Color(0xCC000000), start, end, strokeWidth = outline.width, cap = StrokeCap.Round)
        drawLine(Color.White, start, end, strokeWidth = inner.width, cap = StrokeCap.Round)
    }
    val arrows = Path().apply {
        // Up
        moveTo(x - tip, y - arm + tip); lineTo(x, y - arm); lineTo(x + tip, y - arm + tip)
        // Down
        moveTo(x - tip, y + arm - tip); lineTo(x, y + arm); lineTo(x + tip, y + arm - tip)
        // Left
        moveTo(x - arm + tip, y - tip); lineTo(x - arm, y); lineTo(x - arm + tip, y + tip)
        // Right
        moveTo(x + arm - tip, y - tip); lineTo(x + arm, y); lineTo(x + arm - tip, y + tip)
    }
    drawPath(arrows, Color(0xCC000000), style = outline)
    drawPath(arrows, Color.White, style = inner)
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
// Chrome: edge scroll strip, bottom mouse bar, right-edge icon rail + popups
// ---------------------------------------------------------------------------

/**
 * Floating vertical scroll thumb (UU-style) docked on the screen edge.
 *
 * Uses pure finger-displacement stepping (never a runaway hold-to-repeat timer)
 * paired with [LatencySafeScrollController] backpressure and instant cancellation on lift
 * so high-latency connections never overshoot.
 */
@Composable
private fun EdgeScrollStrip(
    waitingForFrame: Boolean,
    modifier: Modifier = Modifier,
    onStep: (Int) -> Unit,
    onRelease: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnStep by rememberUpdatedState(onStep)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val thumbOffsetPx = remember { Animatable(0f) }
    var dragging by remember { mutableStateOf(false) }

    val scrollBarLabel = stringResource(R.string.session_scroll_bar)
    val scrollUpLabel = stringResource(R.string.session_scroll_up)
    val scrollDownLabel = stringResource(R.string.session_scroll_down)

    DisposableEffect(Unit) {
        onDispose { currentOnRelease() }
    }

    val containerAlpha = if (dragging) 0.94f else 0.78f
    val borderColor = when {
        dragging && waitingForFrame -> Warning.copy(alpha = 0.90f)
        dragging -> Accent.copy(alpha = 0.85f)
        else -> PanelBorder.copy(alpha = 0.65f)
    }

    Column(
        modifier = modifier
            .width(42.dp)
            .height(236.dp)
            .clip(RoundedCornerShape(21.dp))
            .background(Panel.copy(alpha = containerAlpha))
            .border(1.dp, borderColor, RoundedCornerShape(21.dp))
            .semantics { contentDescription = scrollBarLabel },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnStep(+1)
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowUp,
                contentDescription = scrollUpLabel,
                tint = if (dragging) TextPrimary else TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .pointerInput(Unit) {
                    val stepPx = 22.dp.toPx()
                    val maxTravelPx = 58.dp.toPx()
                    var dragAccumPx = 0f
                    detectVerticalDragGestures(
                        onDragStart = {
                            dragging = true
                            dragAccumPx = 0f
                        },
                        onDragEnd = {
                            dragging = false
                            dragAccumPx = 0f
                            currentOnRelease()
                            scope.launch {
                                thumbOffsetPx.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f))
                            }
                        },
                        onDragCancel = {
                            dragging = false
                            dragAccumPx = 0f
                            currentOnRelease()
                            scope.launch {
                                thumbOffsetPx.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 520f))
                            }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val nextThumb = (thumbOffsetPx.value + dragAmount).coerceIn(-maxTravelPx, maxTravelPx)
                            scope.launch { thumbOffsetPx.snapTo(nextThumb) }
                            // Reversing direction immediately discards stale opposite-sign remainder.
                            if (dragAccumPx != 0f && (dragAccumPx > 0f) != (dragAmount > 0f)) {
                                dragAccumPx = 0f
                            }
                            dragAccumPx += dragAmount
                            while (abs(dragAccumPx) >= stepPx) {
                                // Dragging thumb down (dragAccumPx > 0) scrolls page down (-1); up scrolls up (+1).
                                val step = if (dragAccumPx > 0f) -1 else +1
                                dragAccumPx += if (dragAccumPx > 0f) -stepPx else stepPx
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                currentOnStep(step)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            // Center guide rail
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(124.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(PanelBorder.copy(alpha = if (dragging) 0.65f else 0.45f)),
            )
            // Draggable thumb pill
            Box(
                modifier = Modifier
                    .offset { IntOffset(0, thumbOffsetPx.value.roundToInt()) }
                    .width(30.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        when {
                            dragging && waitingForFrame -> Warning.copy(alpha = 0.34f)
                            dragging -> Accent.copy(alpha = 0.45f)
                            else -> Panel.copy(alpha = 0.92f)
                        },
                    )
                    .border(
                        1.2.dp,
                        when {
                            dragging && waitingForFrame -> Warning
                            dragging -> Accent
                            else -> PanelBorder.copy(alpha = 0.80f)
                        },
                        RoundedCornerShape(13.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.DragIndicator,
                    contentDescription = null,
                    tint = if (dragging) TextPrimary else TextSecondary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    currentOnStep(-1)
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.KeyboardArrowDown,
                contentDescription = scrollDownLabel,
                tint = if (dragging) TextPrimary else TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun BottomMouseButtons(
    modifier: Modifier = Modifier,
    onPress: (Int) -> Unit,
    onRelease: (Int, Boolean) -> Unit,
    onClick: (Int) -> Unit,
) {
    Row(
        modifier = modifier
            .width(124.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(15.dp))
            .background(Panel.copy(alpha = 0.36f))
            .border(1.dp, PanelBorder.copy(alpha = 0.38f), RoundedCornerShape(15.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TranslucentMouseButton(
            label = stringResource(R.string.session_mouse_left),
            button = 1,
            modifier = Modifier.weight(1f),
            onPress = onPress,
            onRelease = onRelease,
            onClick = onClick,
        )
        Box(
            Modifier
                .width(1.dp)
                .height(18.dp)
                .background(PanelBorder.copy(alpha = 0.45f)),
        )
        TranslucentMouseButton(
            label = stringResource(R.string.session_mouse_right),
            button = 4,
            modifier = Modifier.weight(1f),
            onPress = onPress,
            onRelease = onRelease,
            onClick = onClick,
        )
    }
}

@Composable
private fun TranslucentMouseButton(
    label: String,
    button: Int,
    modifier: Modifier = Modifier,
    onPress: (Int) -> Unit,
    onRelease: (Int, Boolean) -> Unit,
    onClick: (Int) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val currentOnPress by rememberUpdatedState(onPress)
    val currentOnRelease by rememberUpdatedState(onRelease)
    val currentOnClick by rememberUpdatedState(onClick)

    DisposableEffect(button) {
        onDispose {
            if (pressed) {
                pressed = false
                currentOnRelease(button, false)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (pressed) Accent.copy(alpha = 0.45f) else Color.Transparent)
            .semantics {
                contentDescription = label
                onClick(label = label) {
                    currentOnClick(button)
                    true
                }
            }
            .pointerInput(button) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    pressed = true
                    currentOnPress(button)
                    var quickTap = false
                    try {
                        val up = waitForUpOrCancellation()
                        if (up != null) {
                            up.consume()
                            quickTap = (up.uptimeMillis - down.uptimeMillis) < 320L
                        }
                    } finally {
                        pressed = false
                        currentOnRelease(button, quickTap)
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        MouseClickIcon(
            isRight = button == 4,
            pressed = pressed,
            modifier = Modifier.size(width = 16.dp, height = 22.dp),
        )
    }
}

@Composable
private fun MouseClickIcon(
    isRight: Boolean,
    pressed: Boolean,
    modifier: Modifier = Modifier,
) {
    val outlineColor = if (pressed) OnAccent else TextPrimary.copy(alpha = 0.88f)
    val fillColor = if (pressed) OnAccent else Accent.copy(alpha = 0.92f)
    Canvas(modifier = modifier) {
        val strokeWidth = 1.5.dp.toPx()
        val inset = strokeWidth / 2f
        val bodyWidth = size.width - strokeWidth
        val bodyHeight = size.height - strokeWidth
        val corner = CornerRadius(bodyWidth * 0.48f, bodyWidth * 0.48f)
        val bodyPath = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(inset, inset, inset + bodyWidth, inset + bodyHeight),
                    cornerRadius = corner,
                ),
            )
        }
        val midX = size.width / 2f
        val splitY = inset + bodyHeight * 0.44f

        clipPath(bodyPath) {
            if (isRight) {
                drawRect(
                    color = fillColor,
                    topLeft = Offset(midX, 0f),
                    size = Size(size.width - midX, splitY),
                )
            } else {
                drawRect(
                    color = fillColor,
                    topLeft = Offset.Zero,
                    size = Size(midX, splitY),
                )
            }
        }

        drawPath(bodyPath, color = outlineColor, style = Stroke(width = strokeWidth))
        drawLine(
            color = outlineColor,
            start = Offset(inset, splitY),
            end = Offset(size.width - inset, splitY),
            strokeWidth = strokeWidth,
        )
        drawLine(
            color = outlineColor,
            start = Offset(midX, inset),
            end = Offset(midX, splitY),
            strokeWidth = strokeWidth,
        )
    }
}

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
private fun ImeKeyDock(
    sticky: KeyModifiers,
    writing: Boolean,
    feedback: String?,
    collapsed: Boolean,
    onToggleCtrl: () -> Unit,
    onToggleAlt: () -> Unit,
    onToggleMeta: () -> Unit,
    onToggleShift: () -> Unit,
    onKey: (Int) -> Unit,
    onPaste: () -> Unit,
    onRightClick: () -> Unit,
    onShortcuts: () -> Unit,
    onCollapse: () -> Unit,
    onExpand: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Panel.copy(alpha = 0.92f))
            .border(1.dp, PanelBorder.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        if (collapsed) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onExpand, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = stringResource(R.string.session_kbd_controls), tint = TextSecondary)
                }
                Text(
                    stringResource(R.string.session_kbd_controls),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.KeyboardHide, contentDescription = stringResource(R.string.session_kbd_hide), tint = TextSecondary)
                }
            }
        } else {
            Row(
                Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCollapse, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = stringResource(R.string.session_kbd_controls), tint = TextSecondary)
                }
                KeyCap("Esc", X11Keys.ESCAPE, onKey)
                KeyCap("Tab", X11Keys.TAB, onKey)
                KeyCap("←", X11Keys.LEFT, onKey)
                KeyCap("↑", X11Keys.UP, onKey)
                KeyCap("↓", X11Keys.DOWN, onKey)
                KeyCap("→", X11Keys.RIGHT, onKey)
                KeyCap("⌫", X11Keys.BACKSPACE, onKey)
                KeyCap("Del", X11Keys.DELETE, onKey)
                KeyCap("⏎", X11Keys.RETURN, onKey)
                TextButton(onClick = onShortcuts) {
                    Text(stringResource(R.string.session_kbd_shortcuts), style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ModifierKey("⌃", sticky.ctrl, onToggleCtrl)
                Spacer(Modifier.width(4.dp))
                ModifierKey("⌥", sticky.alt, onToggleAlt)
                Spacer(Modifier.width(4.dp))
                ModifierKey("⌘", sticky.meta, onToggleMeta)
                Spacer(Modifier.width(4.dp))
                ModifierKey("⇧", sticky.shift, onToggleShift)
                val status = when {
                    writing -> stringResource(R.string.session_kbd_typing)
                    feedback != null -> feedback
                    else -> null
                }
                if (status != null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelSoft)
                        .clickable(onClick = onPaste)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "⌘V",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                    )
                }
                Spacer(Modifier.width(5.dp))
                val rightClickDesc = stringResource(R.string.session_mouse_right)
                Box(
                    Modifier
                        .size(width = 36.dp, height = 32.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(PanelSoft)
                        .semantics { contentDescription = rightClickDesc }
                        .clickable(onClick = onRightClick),
                    contentAlignment = Alignment.Center,
                ) {
                    MouseClickIcon(
                        isRight = true,
                        pressed = false,
                        modifier = Modifier.size(width = 13.dp, height = 18.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.KeyboardHide, contentDescription = stringResource(R.string.session_kbd_hide), tint = TextSecondary)
                }
            }
        }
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
                stringResource(if (session.profile.sshEnabled) R.string.session_connecting_ssh else R.string.session_connecting_direct),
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
                text = session.activeEndpoint,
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
                    stringResource(R.string.session_connecting_auto_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )
            }
            Spacer(Modifier.height(26.dp))
            TextButton(onClick = onCancel) { Text(stringResource(R.string.common_cancel)) }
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
                stringResource(R.string.session_error_title),
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                session.error ?: stringResource(R.string.session_error_unknown),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
            if (hasTextDraft) {
                Text(stringResource(R.string.session_error_draft_kept), color = TextSecondary)
            }
            Spacer(Modifier.height(22.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = onBack,
                    shape = RoundedCornerShape(13.dp),
                ) { Text(stringResource(R.string.common_back)) }
                Button(
                    onClick = onRetry,
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = OnAccent,
                    ),
                ) { Text(stringResource(R.string.common_retry)) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Text input and shortcuts
// ---------------------------------------------------------------------------

private data class ShortcutItem(
    val labelRes: Int,
    val detail: String,
    val keysym: Int,
    val modifiers: KeyModifiers,
)

private val shortcuts = listOf(
    ShortcutItem(R.string.sc_spotlight, "Spotlight", ' '.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_copy, "⌘C", 'c'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_paste, "⌘V", 'v'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_cut, "⌘X", 'x'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_undo, "⌘Z", 'z'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_select_all, "⌘A", 'a'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_save, "⌘S", 's'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_switch_app, "⌘Tab", X11Keys.TAB, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_close_win, "⌘W", 'w'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_quit_app, "⌘Q", 'q'.code, KeyModifiers(meta = true)),
    ShortcutItem(R.string.sc_mission, "F3", X11Keys.F3, KeyModifiers()),
    ShortcutItem(R.string.sc_desktop, "F11", X11Keys.F11, KeyModifiers()),
    ShortcutItem(R.string.sc_lock, "⌃⌘Q", 'q'.code, KeyModifiers(ctrl = true, meta = true)),
    ShortcutItem(R.string.sc_shot_full, "⌘⇧3", '3'.code, KeyModifiers(meta = true, shift = true)),
    ShortcutItem(R.string.sc_shot_area, "⌘⇧4", '4'.code, KeyModifiers(meta = true, shift = true)),
    ShortcutItem(R.string.sc_shot_bar, "⌘⇧5", '5'.code, KeyModifiers(meta = true, shift = true)),
    ShortcutItem(R.string.sc_prev_space, "⌃←", X11Keys.LEFT, KeyModifiers(ctrl = true)),
    ShortcutItem(R.string.sc_next_space, "⌃→", X11Keys.RIGHT, KeyModifiers(ctrl = true)),
    ShortcutItem(R.string.sc_emoji, "⌃⌘Space", ' '.code, KeyModifiers(ctrl = true, meta = true)),
)

@Composable
private fun ShortcutsSheet(onShortcut: (Int, KeyModifiers) -> Unit) {
    Column(Modifier.padding(bottom = 20.dp)) {
        Text(
            stringResource(R.string.session_shortcuts_title),
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        )
        Text(
            stringResource(R.string.session_shortcuts_sub),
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
                        stringResource(item.labelRes),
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
    val file = java.io.File(context.cacheDir, "glassport-diagnostics.txt")
    val text = runCatching { session.writeDiagnostics(file) }.getOrElse { failure ->
        Toast.makeText(context, failure.message ?: context.getString(R.string.session_log_write_err), Toast.LENGTH_LONG).show()
        return
    }
    val share = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
        putExtra(Intent.EXTRA_STREAM, FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file))
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching {
        context.startActivity(Intent.createChooser(share, context.getString(R.string.session_log_export_title)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure {
        Toast.makeText(context, context.getString(R.string.session_log_no_app), Toast.LENGTH_LONG).show()
    }
}

/**
 * Converts a single ASCII character typed on the soft keyboard into an X11 keysym
 * when a non-Shift sticky modifier (⌃/⌥/⌘) is active on the keyboard dock.
 */
internal fun resolveStickyShortcutKeysym(char: Char, modifiers: KeyModifiers): Int? {
    if (!modifiers.ctrl && !modifiers.alt && !modifiers.meta) return null
    if (char !in ' '..'~') return null
    return if (char in 'A'..'Z') char.lowercaseChar().code else char.code
}

fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
