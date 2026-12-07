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
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.TextFields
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
import com.fanzhh.screenport.data.ChinesePasteChannel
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
    var portText by remember(initial?.id) {
        mutableStateOf((initial?.port ?: 5900).toString())
    }
    var authMode by remember(initial?.id) {
        mutableStateOf(initial?.authMode ?: AuthMode.AUTO)
    }
    var username by remember(initial?.id) { mutableStateOf(initial?.username.orEmpty()) }
    var password by remember(initial?.id) { mutableStateOf(initial?.password.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }

    var appleVirtualDisplay by remember(initial?.id) { mutableStateOf(initial?.appleVirtualDisplay ?: false) }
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
    var chinesePasteChannel by remember(initial?.id) {
        mutableStateOf(initial?.chinesePasteChannel ?: ChinesePasteChannel.SSH)
    }

    var viewOnly by remember(initial?.id) { mutableStateOf(initial?.viewOnly ?: false) }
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
        val portValue = portText.trim().ifEmpty { "5900" }.toIntOrNull()
        val sshPortValue = sshPortText.trim().ifEmpty { "22" }.toIntOrNull()
        error = when {
            hostValue.isBlank() -> "请填写 Mac 的地址"
            hostValue.contains(' ') -> "地址中不能包含空格"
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

        val base = initial ?: HostProfile()
        onSave(
            base.copy(
                name = name.trim(),
                host = hostValue,
                port = portValue ?: 5900,
                username = username.trim(),
                password = password,
                authMode = authMode,
                viewOnly = viewOnly,
                sshEnabled = sshEnabled,
                appleVirtualDisplay = sshEnabled && appleVirtualDisplay,
                sshHost = sshHost.trim(),
                sshPort = sshPortValue ?: 22,
                sshUser = sshUser.trim(),
                sshAuth = sshAuth,
                sshPassword = sshPassword,
                sshKey = sshKey,
                chinesePasteChannel = chinesePasteChannel,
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
                SectionCard("这台 Mac", Icons.Rounded.Computer) {
                    ScreenPortField(
                        value = name,
                        onValueChange = { name = it },
                        label = "名称（可选）",
                        placeholder = "如：客厅的 Mac mini",
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ScreenPortField(
                            value = host,
                            onValueChange = { host = it },
                            label = "地址",
                            placeholder = "192.168.1.20 或 mac.local",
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
                    Spacer(Modifier.height(7.dp))
                    Text(
                        "macOS 屏幕共享默认使用 5900 端口。局域网内可直接填写 Bonjour 名称，如「Alice 的 Mac mini.local」。",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }

                SectionCard("登录认证", Icons.Rounded.Person) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        ChoiceChip("自动", authMode == AuthMode.AUTO) {
                            authMode = AuthMode.AUTO
                        }
                        ChoiceChip("Mac 账户", authMode == AuthMode.MAC_ACCOUNT) {
                            authMode = AuthMode.MAC_ACCOUNT
                        }
                        ChoiceChip("VNC 密码", authMode == AuthMode.VNC_PASSWORD) {
                            authMode = AuthMode.VNC_PASSWORD
                        }
                        ChoiceChip("无认证", authMode == AuthMode.NONE) {
                            authMode = AuthMode.NONE
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        when (authMode) {
                            AuthMode.AUTO -> "优先使用 Apple Remote Desktop 认证（系统登录账户）；服务器不支持时回退到 VNC 密码。"
                            AuthMode.MAC_ACCOUNT -> "使用 Mac 的登录用户名与密码，握手为 DH + AES-128，不会明文发送密码。"
                            AuthMode.VNC_PASSWORD -> "使用 macOS「屏幕共享 → 电脑设置」中配置的 VNC 密码。"
                            AuthMode.NONE -> "仅适用于允许无认证的旧版服务器。macOS 默认不允许，因此通常无法使用。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                    if (authMode != AuthMode.NONE) {
                        Spacer(Modifier.height(12.dp))
                        if (authMode != AuthMode.VNC_PASSWORD) {
                            ScreenPortField(
                                value = username,
                                onValueChange = { username = it },
                                label = "Mac 用户名",
                                placeholder = "macOS 登录名（短名称）",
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
                            "密码使用 Android Keystore AES-GCM 加密后保存在本机；也可留空，连接时再输入。",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                }

                SectionCard("SSH 加密隧道", Icons.Rounded.Lock) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "通过 SSH 连接",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                            Text(
                                "先登录 Mac 的 SSH，再把 5900 端口转发到本机。适合公网访问，也可替代 Tailscale。",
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
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Mac 虚拟显示器（实验）", modifier = Modifier.weight(1f))
                            Switch(
                                checked = appleVirtualDisplay,
                                onCheckedChange = { appleVirtualDisplay = it },
                            )
                        }
                        Spacer(Modifier.height(13.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ScreenPortField(
                                value = sshHost,
                                onValueChange = { sshHost = it },
                                label = "SSH 主机（可选）",
                                placeholder = "默认为上面的地址",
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
                        Spacer(Modifier.height(10.dp))
                        ScreenPortField(
                            value = sshUser,
                            onValueChange = { sshUser = it },
                            label = "SSH 用户名",
                            placeholder = "Mac 登录名",
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                            ChoiceChip("密码", sshAuth == SshAuth.PASSWORD) {
                                sshAuth = SshAuth.PASSWORD
                            }
                            ChoiceChip("私钥", sshAuth == SshAuth.PRIVATE_KEY) {
                                sshAuth = SshAuth.PRIVATE_KEY
                            }
                        }
                        Spacer(Modifier.height(10.dp))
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
                            Spacer(Modifier.height(8.dp))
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
                            Spacer(Modifier.height(10.dp))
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
                        Spacer(Modifier.height(7.dp))
                        Text(
                            "SSH 主机密钥在首次连接时固定（TOFU）；密钥变化会拒绝连接。",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                }

                SectionCard("中文输入通道", Icons.Rounded.TextFields) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        ChoiceChip(
                            "SSH 剪贴板（默认）",
                            chinesePasteChannel == ChinesePasteChannel.SSH,
                        ) {
                            chinesePasteChannel = ChinesePasteChannel.SSH
                        }
                        ChoiceChip(
                            "RFB 剪贴板（实验）",
                            chinesePasteChannel == ChinesePasteChannel.RFB,
                        ) {
                            chinesePasteChannel = ChinesePasteChannel.RFB
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    Text(
                        when (chinesePasteChannel) {
                            ChinesePasteChannel.SSH ->
                                "中文与表情经 SSH 会话写入 Mac 剪贴板后按 ⌘V。稳定，但每次多一次 SSH 往返。"
                            ChinesePasteChannel.RFB ->
                                "直接在同一条屏幕共享连接里发送剪贴板文本再按 ⌘V，不经过 SSH。实验功能，需在真机确认 Mac 接受。"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }

                SectionCard("会话选项", Icons.Rounded.Visibility) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                "观察模式",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                            )
                            Text(
                                "只看画面，不发送鼠标和键盘事件；仍可查看与缩放。",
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

                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Panel)
                        .border(1.dp, PanelBorder, RoundedCornerShape(16.dp))
                        .padding(14.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.Info,
                            null,
                            tint = Warning,
                            modifier = Modifier.size(17.dp),
                        )
                        Spacer(Modifier.width(7.dp))
                        Text(
                            "在 Mac 上准备",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "系统设置 → 通用 → 共享 → 屏幕共享，添加你的用户并开启。\n" +
                            "若要使用 SSH 隧道，还需在「远程登录」中启用 SSH。\n" +
                            "建议为 Mac 设置固定 DHCP 地址，或在路由器中分配静态 IP。",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                        lineHeight = 18.sp,
                    )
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
