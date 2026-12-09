package com.fanzhh.screenport.ui

import android.widget.Toast

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.SshAuth
import com.fanzhh.screenport.protocol.AuthMode

@Composable
fun EditorScreen(
    initial: HostProfile?,
    onBack: () -> Unit,
    onSave: (HostProfile) -> Unit,
    onDelete: (() -> Unit)?,
) {
    val editing = initial != null
    val context = LocalContext.current

    BackHandler(onBack = onBack)

    var name by remember(initial?.id) { mutableStateOf(initial?.name.orEmpty()) }
    var host by remember(initial?.id) { mutableStateOf(initial?.host.orEmpty()) }
    var fallbackHost by remember(initial?.id) { mutableStateOf(initial?.fallbackHost.orEmpty()) }
    var portText by remember(initial?.id) {
        mutableStateOf((initial?.port ?: 5900).toString())
    }
    var authMode by remember(initial?.id) {
        mutableStateOf(initial?.authMode ?: AuthMode.AUTO)
    }
    var username by remember(initial?.id) { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember(initial?.id) { mutableStateOf(initial?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }

    var appleVirtualDisplay by remember(initial?.id) {
        mutableStateOf(initial?.appleVirtualDisplay ?: true)
    }
    var sshEnabled by remember(initial?.id) { mutableStateOf(initial?.sshEnabled ?: false) }
    var sshHost by remember(initial?.id) { mutableStateOf(initial?.sshHost.orEmpty()) }
    var sshPortText by remember(initial?.id) {
        mutableStateOf((initial?.sshPort ?: 22).toString())
    }
    var sshUser by remember(initial?.id) { mutableStateOf(initial?.sshUser.orEmpty()) }
    var sshAuth by remember(initial?.id) {
        mutableStateOf(initial?.sshAuth ?: SshAuth.PASSWORD)
    }
    var sshPassword by remember(initial?.id) {
        mutableStateOf(initial?.sshPassword.orEmpty())
    }
    var sshKey by remember(initial?.id) { mutableStateOf(initial?.sshKey.orEmpty()) }
    var showSshPassword by remember { mutableStateOf(false) }

    var viewOnly by remember(initial?.id) { mutableStateOf(initial?.viewOnly ?: false) }
    var advancedExpanded by remember(initial?.id) {
        mutableStateOf(
            initial != null && (
                initial.fallbackHost.isNotBlank() ||
                    initial.port != 5900 ||
                    initial.authMode == AuthMode.VNC_PASSWORD ||
                    initial.authMode == AuthMode.NONE ||
                    initial.sshEnabled ||
                    initial.viewOnly
                ),
        )
    }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    val keyPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader().readText()
            }
        }.getOrNull()
        when {
            text.isNullOrBlank() -> error = "无法读取所选的私钥文件"
            text.length > 512 * 1024 -> error = "私钥文件过大"
            else -> {
                sshKey = text
                error = null
            }
        }
    }

    fun save() {
        val hostValue = host.trim()
        val fallbackHostValue = fallbackHost.trim()
        val portValue = portText.trim().ifEmpty { "5900" }.toIntOrNull()
        val sshPortValue = sshPortText.trim().ifEmpty { "22" }.toIntOrNull()
        error = when {
            hostValue.isBlank() -> "请填写 Mac 的地址"
            hostValue.contains(' ') -> "地址中不能包含空格"
            fallbackHostValue.contains(' ') -> "备用地址中不能包含空格"
            portValue == null || portValue !in 1..65535 -> "屏幕共享端口无效"
            authMode == AuthMode.MAC_ACCOUNT && username.isBlank() -> "Mac 账户认证需要用户名"
            sshEnabled && sshUser.isBlank() -> "请填写 SSH 用户名"
            sshEnabled && (sshPortValue == null || sshPortValue !in 1..65535) -> "SSH 端口无效"
            sshEnabled && sshAuth == SshAuth.PRIVATE_KEY && sshKey.isBlank() -> "请粘贴或导入 SSH 私钥"
            else -> null
        }
        if (error != null) {
            Toast.makeText(context, error.orEmpty(), Toast.LENGTH_SHORT).show()
            return
        }

        val effectiveVirtualDisplay = appleVirtualDisplay &&
            authMode != AuthMode.VNC_PASSWORD &&
            authMode != AuthMode.NONE
        val base = initial ?: HostProfile()
        onSave(
            base.copy(
                name = name.trim(),
                host = hostValue,
                fallbackHost = fallbackHostValue,
                port = portValue ?: 5900,
                username = username.trim(),
                password = password,
                authMode = authMode,
                viewOnly = viewOnly,
                sshEnabled = sshEnabled,
                appleVirtualDisplay = effectiveVirtualDisplay,
                sshHost = sshHost.trim(),
                sshPort = sshPortValue ?: 22,
                sshUser = sshUser.trim(),
                sshAuth = sshAuth,
                sshPassword = sshPassword,
                sshKey = sshKey,
            ).withDefaults(),
        )
    }

    ScreenPortBackground {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "返回", tint = TextPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (editing) "编辑电脑" else "添加电脑",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        if (editing) "修改连接参数" else "连接一台运行 macOS 屏幕共享的 Mac",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }
                TextButton(onClick = { save() }) {
                    Text("保存", color = Accent, fontWeight = FontWeight.SemiBold)
                }
            }

            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SectionCard("连接信息", Icons.Rounded.Computer) {
                    ScreenPortField(
                        value = name,
                        onValueChange = { name = it },
                        label = "名称（可选）",
                        placeholder = "如：书房的 MacBook Pro",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    ScreenPortField(
                        value = host,
                        onValueChange = { host = it },
                        label = "Mac 地址",
                        placeholder = "192.168.1.20、mac.local 或 Tailscale IP",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (authMode != AuthMode.NONE) {
                        Spacer(Modifier.height(10.dp))
                        if (authMode != AuthMode.VNC_PASSWORD) {
                            ScreenPortField(
                                value = username,
                                onValueChange = { username = it },
                                label = "Mac 用户名",
                                placeholder = "macOS 登录短名称",
                                modifier = Modifier.fillMaxWidth(),
                                trailingIcon = {
                                    Icon(Icons.Rounded.Person, null, tint = TextTertiary)
                                },
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        ScreenPortField(
                            value = password,
                            onValueChange = { password = it },
                            label = if (authMode == AuthMode.VNC_PASSWORD) "VNC 密码" else "Mac 登录密码",
                            placeholder = "留空则连接时询问",
                            modifier = Modifier.fillMaxWidth(),
                            visualTransformation = if (showPassword) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                IconButton(onClick = { showPassword = !showPassword }) {
                                    Icon(
                                        if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = null,
                                        tint = TextTertiary,
                                    )
                                }
                            },
                        )
                        Spacer(Modifier.height(7.dp))
                        Text(
                            "凭据通过本机硬件密钥加密保存，不经过任何云端服务器。",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                }

                SectionCard("显示模式", Icons.Rounded.Computer) {
                    val vncOnly = authMode == AuthMode.VNC_PASSWORD || authMode == AuthMode.NONE
                    DisplayModeOption(
                        title = "适配手机比例（虚拟屏 · 推荐）",
                        subtitle = if (vncOnly) {
                            "需要 Mac 账户密码登录；当前使用 VNC 密码，已切为保持 Mac 原屏"
                        } else {
                            "连接时自动按手机比例匹配分辨率（支持 Retina 2x），断开后自动恢复 Mac 原分辨率"
                        },
                        selected = appleVirtualDisplay && !vncOnly,
                        enabled = !vncOnly,
                        onClick = { appleVirtualDisplay = true },
                    )
                    Spacer(Modifier.height(8.dp))
                    DisplayModeOption(
                        title = "保持 Mac 原屏（物理屏）",
                        subtitle = "不改动 Mac 显示器分辨率，按原样镜像查看与操作",
                        selected = !appleVirtualDisplay || vncOnly,
                        enabled = true,
                        onClick = { appleVirtualDisplay = false },
                    )
                }

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .background(Panel)
                        .border(1.dp, PanelBorder, RoundedCornerShape(20.dp)),
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { advancedExpanded = !advancedExpanded }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(PanelSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Rounded.Tune, null, tint = TextSecondary, modifier = Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                "高级选项",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                "备用地址、端口、VNC 密码、SSH 隧道、观察模式",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                            )
                        }
                        Icon(
                            if (advancedExpanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                            contentDescription = null,
                            tint = TextTertiary,
                        )
                    }

                    if (advancedExpanded) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ScreenPortField(
                                    value = fallbackHost,
                                    onValueChange = { fallbackHost = it },
                                    label = "备用地址（可选）",
                                    placeholder = "如 Tailscale IP 100.x.y.z",
                                    modifier = Modifier.weight(1.6f),
                                )
                                ScreenPortField(
                                    value = portText,
                                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                                    label = "端口",
                                    placeholder = "5900",
                                    modifier = Modifier.weight(0.8f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "登录方式",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                )
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    ChoiceChip(
                                        "Mac 账户（推荐）",
                                        authMode == AuthMode.AUTO || authMode == AuthMode.MAC_ACCOUNT,
                                    ) {
                                        authMode = AuthMode.AUTO
                                    }
                                    ChoiceChip("VNC 密码", authMode == AuthMode.VNC_PASSWORD) {
                                        authMode = AuthMode.VNC_PASSWORD
                                        appleVirtualDisplay = false
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "通过 SSH 加密隧道连接",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        "公网裸连请开启；局域网或 Tailscale 下关闭可降低延迟",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextTertiary,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(
                                    checked = sshEnabled,
                                    onCheckedChange = {
                                        sshEnabled = it
                                        if (it && sshUser.isBlank()) {
                                            sshUser = username.trim()
                                        }
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = OnAccent,
                                        checkedTrackColor = Success,
                                        uncheckedThumbColor = TextTertiary,
                                        uncheckedTrackColor = PanelSoft,
                                    ),
                                )
                            }

                            if (sshEnabled) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    ScreenPortField(
                                        value = sshHost,
                                        onValueChange = { sshHost = it },
                                        label = "SSH 主机（可选）",
                                        placeholder = "默认同上",
                                        modifier = Modifier.weight(1.6f),
                                    )
                                    ScreenPortField(
                                        value = sshPortText,
                                        onValueChange = { sshPortText = it.filter(Char::isDigit).take(5) },
                                        label = "SSH 端口",
                                        placeholder = "22",
                                        modifier = Modifier.weight(0.8f),
                                        keyboardOptions = KeyboardOptions(
                                            keyboardType = KeyboardType.Number,
                                        ),
                                    )
                                }
                                ScreenPortField(
                                    value = sshUser,
                                    onValueChange = { sshUser = it },
                                    label = "SSH 用户名",
                                    placeholder = "Mac 登录名",
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    ChoiceChip("密码", sshAuth == SshAuth.PASSWORD) {
                                        sshAuth = SshAuth.PASSWORD
                                    }
                                    ChoiceChip("私钥", sshAuth == SshAuth.PRIVATE_KEY) {
                                        sshAuth = SshAuth.PRIVATE_KEY
                                    }
                                }
                                if (sshAuth == SshAuth.PASSWORD) {
                                    ScreenPortField(
                                        value = sshPassword,
                                        onValueChange = { sshPassword = it },
                                        label = "SSH 密码",
                                        placeholder = "留空则连接时询问",
                                        modifier = Modifier.fillMaxWidth(),
                                        visualTransformation = if (showSshPassword) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
                                        trailingIcon = {
                                            IconButton(onClick = { showSshPassword = !showSshPassword }) {
                                                Icon(
                                                    if (showSshPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = null,
                                                    tint = TextTertiary,
                                                )
                                            }
                                        },
                                    )
                                } else {
                                    ScreenPortField(
                                        value = sshKey,
                                        onValueChange = { sshKey = it },
                                        label = "SSH 私钥",
                                        placeholder = "-----BEGIN OPENSSH PRIVATE KEY-----",
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = false,
                                        minLines = 3,
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedButton(
                                            onClick = { keyPicker.launch(arrayOf("*/*")) },
                                            shape = RoundedCornerShape(12.dp),
                                        ) {
                                            Icon(
                                                Icons.Rounded.FolderOpen,
                                                null,
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(Modifier.width(6.dp))
                                            Text("导入私钥文件")
                                        }
                                        Spacer(Modifier.weight(1f))
                                        SmallPill(
                                            if (sshKey.isBlank()) "未选择" else "已载入私钥",
                                            color = if (sshKey.isBlank()) TextTertiary else Success,
                                            background = SuccessSoft,
                                        )
                                    }
                                    ScreenPortField(
                                        value = sshPassword,
                                        onValueChange = { sshPassword = it },
                                        label = "私钥口令（可选）",
                                        modifier = Modifier.fillMaxWidth(),
                                        visualTransformation = if (showSshPassword) {
                                            VisualTransformation.None
                                        } else {
                                            PasswordVisualTransformation()
                                        },
                                        trailingIcon = {
                                            IconButton(onClick = { showSshPassword = !showSshPassword }) {
                                                Icon(
                                                    if (showSshPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = null,
                                                    tint = TextTertiary,
                                                )
                                            }
                                        },
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "观察模式",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        "只看画面，不发送鼠标和键盘操作",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextTertiary,
                                    )
                                }
                                Spacer(Modifier.width(10.dp))
                                Switch(
                                    checked = viewOnly,
                                    onCheckedChange = { viewOnly = it },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = OnAccent,
                                        checkedTrackColor = Warning,
                                        uncheckedThumbColor = TextTertiary,
                                        uncheckedTrackColor = PanelSoft,
                                    ),
                                )
                            }
                        }
                    }
                }

                if (error != null) {
                    Text(
                        error.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Danger,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }

                Spacer(Modifier.height(2.dp))
                Button(
                    onClick = { save() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Accent,
                        contentColor = OnAccent,
                    ),
                ) {
                    Text(
                        if (editing) "保存修改" else "添加这台电脑",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                if (onDelete != null) {
                    TextButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            Icons.Rounded.Delete,
                            null,
                            tint = Danger,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("删除这台电脑", color = Danger)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("删除这台电脑？") },
            text = { Text("只会删除手机上的连接记录，不会影响 Mac。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) { Text("删除", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Panel)
            .border(1.dp, PanelBorder, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AccentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = Accent, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(9.dp))
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        }
        Spacer(Modifier.height(13.dp))
        content()
    }
}

@Composable
private fun DisplayModeOption(
    title: String,
    subtitle: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) AccentSoft else PanelSoft)
            .border(
                1.dp,
                if (selected) Accent else PanelBorder,
                RoundedCornerShape(14.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = if (enabled) TextPrimary else TextTertiary,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
            )
        }
        if (selected) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(if (selected) AccentSoft else PanelSoft)
            .border(
                1.dp,
                if (selected) Accent else PanelBorder,
                RoundedCornerShape(11.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Accent else TextSecondary,
        )
    }
}
