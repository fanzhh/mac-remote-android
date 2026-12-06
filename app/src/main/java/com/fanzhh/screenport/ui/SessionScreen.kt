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
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.Tune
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
    var shortcutsVisible by remember { mutableStateOf(false) }
    var inputText by rememberSaveable { mutableStateOf("") }
    val keyboard = LocalSoftwareKeyboardController.current
    var exitConfirmVisible by remember { mutableStateOf(false) }
    var railPopup by remember { mutableStateOf<String?>(null) }
    var railExpanded by remember { mutableStateOf(false) }
    var kbOffset by remember { mutableStateOf(Offset.Zero) }
    var kbPanelSize by remember { mutableStateOf(IntSize.Zero) }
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
        keyboard?.hide()
        keyboardVisible = false
    }

    LaunchedEffect(session.phase, session.viewOnly, inPip) {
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

            if (!inPip && keyboardVisible && !session.viewOnly && session.phase == SessionPhase.CONNECTED) {
                val inputFocus = remember { FocusRequester() }
                val maxUp = (viewportSize.height - kbPanelSize.height).toFloat()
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
                        .onSizeChanged { kbPanelSize = it }
                        .offset { IntOffset(kbOffset.x.roundToInt(), kbOffset.y.roundToInt()) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(vertical = 2.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(onDrag = { change, drag ->
                                    change.consume()
                                    val nextY = (kbOffset.y + drag.y).coerceIn(-maxUp.coerceAtLeast(0f), 0f)
                                    kbOffset = Offset(kbOffset.x, nextY)
                                })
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

            if (!inPip && (railPopup != null || railExpanded)) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clickable {
                            railPopup = null
                            railExpanded = false
                        },
                )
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
                                        mode = if (mode == com.fanzhh.screenport.data.SessionMode.TOUCHPAD) {
                                            com.fanzhh.screenport.data.SessionMode.DIRECT
                                        } else {
                                            com.fanzhh.screenport.data.SessionMode.TOUCHPAD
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
                                        if (mode == com.fanzhh.screenport.data.SessionMode.TOUCHPAD) "触控板模式" else "直接操作模式",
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
                                    onClick = { session.click(1) },
                                )
                                BarButton(
                                    label = "右键",
                                    icon = null,
                                    modifier = Modifier.weight(1f),
                                    onClick = { session.click(4) },
                                )
                            }
                        }

                        "zoom" -> {
                            PopupAction("适合屏幕", Icons.Rounded.FitScreen) {
                                transform.zoom = 1f
                                transform.pan = Offset.Zero
                            }
                            PopupAction("放大", Icons.Rounded.ZoomIn) {
                                transform.zoom = (transform.zoom * 1.35f).coerceIn(1f, 6f)
                            }
                            PopupAction("缩小", Icons.Rounded.ZoomOut) {
                                transform.zoom = (transform.zoom / 1.35f).coerceIn(1f, 6f)
                                if (transform.zoom <= 1.01f) transform.pan = Offset.Zero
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
                            if (session.profile.sshEnabled && !session.viewOnly) {
                                PopupToggle(
                                    label = "Mac 分辨率跟随手机",
                                    icon = Icons.Rounded.FitScreen,
                                    active = adaptMacDisplay,
                                    onClick = { adaptMacDisplay = !adaptMacDisplay },
                                )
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
                        .padding(end = 8.dp, top = 8.dp, bottom = 8.dp),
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
                            contentDescription = "键盘",
                            active = keyboardVisible,
                            enabled = !session.viewOnly,
                            onClick = {
                                if (!session.viewOnly) {
                                    shortcutsVisible = false
                                    railPopup = null
                                    railExpanded = false
                                    if (keyboardVisible) closeKeyboard() else keyboardVisible = true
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
