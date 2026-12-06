package com.fanzhh.screenport.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanzhh.screenport.data.AppSettings
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.SshAuth
import com.fanzhh.screenport.net.NearbyHost
import com.fanzhh.screenport.protocol.AuthMode

@Composable
fun HomeScreen(
    hosts: List<HostProfile>,
    settings: AppSettings,
    nearby: List<NearbyHost>,
    scanning: Boolean,
    discoveryError: String?,
    onToggleScan: (Boolean) -> Unit,
    onConnect: (HostProfile, Boolean) -> Unit,
    onEdit: (HostProfile) -> Unit,
    onDelete: (HostProfile) -> Unit,
    onAdd: () -> Unit,
    onAddNearby: (NearbyHost) -> Unit,
    onSaveSettings: (AppSettings) -> Unit,
) {
    var credentialHost by remember { mutableStateOf<HostProfile?>(null) }
    var deleteHost by remember { mutableStateOf<HostProfile?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }

    fun requestConnect(host: HostProfile) {
        if (host.needsCredentials()) {
            credentialHost = host
        } else {
            onConnect(host, true)
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                containerColor = Accent,
                contentColor = Color(0xFF081020),
                shape = RoundedCornerShape(18.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("添加电脑", fontWeight = FontWeight.SemiBold)
            }
        },
    ) { scaffoldPadding ->
        ScreenPortBackground {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(scaffoldPadding),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 18.dp,
                    bottom = 110.dp,
                ),
            ) {
                item { HomeHeader(onSettings = { settingsOpen = true }) }
                item { Spacer(Modifier.height(22.dp)) }
                item { HeroPanel() }
                item { Spacer(Modifier.height(26.dp)) }

                item {
                    SectionHeader(
                        title = "附近的 Mac",
                        trailing = {
                            TextButton(onClick = { onToggleScan(!scanning) }) {
                                Icon(
                                    if (scanning) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = Accent,
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    if (scanning) "停止" else "扫描",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Accent,
                                )
                            }
                        },
                    )
                }
                item {
                    Spacer(Modifier.height(8.dp))
                    NearbyPanel(
                        nearby = nearby,
                        scanning = scanning,
                        error = discoveryError,
                        onStartScan = { onToggleScan(true) },
                        onAddNearby = onAddNearby,
                    )
                }
                item { Spacer(Modifier.height(26.dp)) }

                item {
                    SectionHeader(
                        title = "我的电脑",
                        trailing = {
                            if (hosts.isNotEmpty()) {
                                SmallPill("${hosts.size} 台")
                            }
                        },
                    )
                }
                item { Spacer(Modifier.height(10.dp)) }

                if (hosts.isEmpty()) {
                    item {
                        EmptyHostsPanel(onAdd = onAdd, onScan = { onToggleScan(true) })
                    }
                } else {
                    items(hosts, key = { it.id }) { host ->
                        HostCard(
                            host = host,
                            onOpen = { requestConnect(host) },
                            onEdit = { onEdit(host) },
                            onDelete = { deleteHost = host },
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }

                item { Spacer(Modifier.height(18.dp)) }
                item { SetupHintPanel() }
            }
        }
    }

    if (settingsOpen) {
        SettingsDialog(
            settings = settings,
            onDismiss = { settingsOpen = false },
            onChange = onSaveSettings,
        )
    }

    credentialHost?.let { host ->
        CredentialDialog(
            host = host,
            onDismiss = { credentialHost = null },
            onConnect = { updated, rememberCredentials ->
                credentialHost = null
                onConnect(updated, rememberCredentials)
            },
        )
    }

    deleteHost?.let { host ->
        AlertDialog(
            onDismissRequest = { deleteHost = null },
            title = { Text("删除“${host.displayName}”？") },
            text = { Text("只会删除手机上的连接记录，不会影响 Mac。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteHost = null
                        onDelete(host)
                    },
                ) { Text("删除", color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleteHost = null }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun HomeHeader(onSettings: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BrandMark(46)
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                "ScreenPort",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary,
            )
            Text(
                "远程访问家中的 Mac",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = TextSecondary)
        }
    }
}

@Composable
private fun HeroPanel() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFF1B2744), Color(0xFF121A2B), Color(0xFF101624)),
                ),
            )
            .border(1.dp, Color(0x2E7C9AFF), RoundedCornerShape(24.dp))
            .padding(20.dp),
    ) {
        Text(
            "macOS 屏幕共享，\n放进你的口袋。",
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            lineHeight = 34.sp,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            "原生 RFB 协议 + Apple 账户认证，支持 ZRLE 压缩、SSH 隧道与 Bonjour 自动发现。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallPill("RFB 3.8", color = Mint, background = Color(0x1A5ADBC3))
            SmallPill("Apple 认证", color = Accent, background = Color(0x1F7C9AFF))
            SmallPill("ZRLE", color = TextSecondary)
            SmallPill("SSH", color = Peach, background = Color(0x1FFFB27A))
        }
    }
}

@Composable
private fun NearbyPanel(
    nearby: List<NearbyHost>,
    scanning: Boolean,
    error: String?,
    onStartScan: () -> Unit,
    onAddNearby: (NearbyHost) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x99141A26))
            .border(1.dp, PanelBorder, RoundedCornerShape(20.dp))
            .padding(14.dp),
    ) {
        when {
            error != null && !scanning -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = Peach, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onStartScan) { Text("重试", color = Accent) }
                }
            }

            nearby.isNotEmpty() -> {
                nearby.forEachIndexed { index, host ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onAddNearby(host) }
                            .padding(horizontal = 6.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0x1A5ADBC3)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Computer,
                                null,
                                tint = Mint,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(Modifier.width(11.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                host.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                "${host.host}:${host.port}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary,
                            )
                        }
                        SmallPill("添加", color = Accent, background = Color(0x1F7C9AFF))
                    }
                    if (index != nearby.lastIndex) {
                        HorizontalDivider(color = Color(0x14FFFFFF))
                    }
                }
                if (scanning) {
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 2.dp,
                            color = Accent,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "仍在扫描局域网中的 Mac…",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                }
            }

            scanning -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = Accent,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "正在扫描 _rfb._tcp…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                        Text(
                            "请确认 Mac 与手机在同一 Wi-Fi，且已开启屏幕共享。",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                }
            }

            else -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Wifi, null, tint = TextSecondary, modifier = Modifier.size(19.dp))
                    Spacer(Modifier.width(9.dp))
                    Text(
                        "发现局域网中启用了屏幕共享的 Mac",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onStartScan) { Text("扫描", color = Accent) }
                }
            }
        }
    }
}

@Composable
private fun EmptyHostsPanel(onAdd: () -> Unit, onScan: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0x66141A26))
            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(20.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(Color(0x1A7C9AFF)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Computer, null, tint = Accent, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(13.dp))
        Text("还没有添加电脑", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(Modifier.height(5.dp))
        Text(
            "手动输入 Mac 的地址，或扫描附近开启了屏幕共享的 Mac。",
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            OutlinedButton(
                onClick = onScan,
                shape = RoundedCornerShape(12.dp),
            ) {
                Icon(Icons.Rounded.Search, null, Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("扫描附近")
            }
            Button(
                onClick = onAdd,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Color(0xFF081020),
                ),
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("添加电脑")
            }
        }
    }
}

@Composable
private fun HostCard(
    host: HostProfile,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(19.dp))
            .background(Color(0xCC141A26))
            .border(1.dp, PanelBorder, RoundedCornerShape(19.dp))
            .clickable(onClick = onOpen)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A3C68), Color(0xFF1B2437)),
                    ),
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Computer, null, tint = Accent, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    host.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (host.viewOnly) {
                    Spacer(Modifier.width(6.dp))
                    SmallPill(
                        "观察",
                        color = Peach,
                        background = Color(0x1FFFB27A),
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                host.endpoint,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                SmallPill(authLabel(host.authMode), color = TextSecondary)
                if (host.sshEnabled) {
                    SmallPill("SSH", color = Mint, background = Color(0x1A5ADBC3))
                }
                if (host.username.isNotBlank()) {
                    SmallPill(host.username, color = Accent, background = Color(0x157C9AFF))
                }
            }
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "更多", tint = TextTertiary)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = PanelSoft,
            ) {
                DropdownMenuItem(
                    text = { Text("编辑") },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text("删除", color = Danger) },
                    leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = Danger) },
                    onClick = {
                        menuExpanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun SetupHintPanel() {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0x66141A26))
            .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(18.dp))
            .padding(15.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lightbulb, null, tint = Peach, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                "让 Mac 准备好被访问",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            "1. 在 Mac 上打开 系统设置 → 通用 → 共享 → 屏幕共享\n" +
                "2. 添加允许访问的用户，并记下 Mac 的局域网 IP\n" +
                "3. 允许“屏幕共享”通过 Mac 防火墙；家庭网络外建议配合 VPN\n" +
                "4. 公网访问可启用「远程登录」并通过 SSH 隧道加密，或使用 Tailscale",
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
            lineHeight = 20.sp,
        )
    }
}

// ---------------------------------------------------------------------------
// Dialogs
// ---------------------------------------------------------------------------

@Composable
private fun CredentialDialog(
    host: HostProfile,
    onDismiss: () -> Unit,
    onConnect: (HostProfile, Boolean) -> Unit,
) {
    var username by remember(host.id) { mutableStateOf(host.username) }
    var password by remember(host.id) { mutableStateOf(host.password) }
    var sshPassword by remember(host.id) { mutableStateOf(host.sshPassword) }
    var showPassword by remember { mutableStateOf(false) }
    var showSshPassword by remember { mutableStateOf(false) }
    var rememberCredentials by remember { mutableStateOf(true) }

    val needsUsername = host.authMode == AuthMode.AUTO || host.authMode == AuthMode.MAC_ACCOUNT
    val needsSshPassword =
        host.sshEnabled && host.sshAuth == SshAuth.PASSWORD && host.sshPassword.isBlank()
    val canConnect = (!needsUsername || username.isNotBlank()) &&
        (host.authMode == AuthMode.NONE || password.isNotBlank()) &&
        (!needsSshPassword || sshPassword.isNotBlank())

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("连接到 ${host.displayName}")
                Text(
                    host.endpoint,
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                )
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    if (host.authMode == AuthMode.VNC_PASSWORD) {
                        "这台 Mac 使用 VNC 密码认证。"
                    } else {
                        "使用 Mac 的登录账户通过 Apple 认证（加密的 DH + AES 握手）。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(14.dp))
                if (needsUsername) {
                    ScreenPortField(
                        value = username,
                        onValueChange = { username = it },
                        label = "Mac 用户名",
                        placeholder = "登录名，如 alice",
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = {
                            Icon(Icons.Rounded.Person, null, tint = TextTertiary)
                        },
                    )
                    Spacer(Modifier.height(10.dp))
                }
                if (host.authMode != AuthMode.NONE) {
                    ScreenPortField(
                        value = password,
                        onValueChange = { password = it },
                        label = if (host.authMode == AuthMode.VNC_PASSWORD) "VNC 密码" else "Mac 登录密码",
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
                    Spacer(Modifier.height(10.dp))
                }
                if (needsSshPassword) {
                    ScreenPortField(
                        value = sshPassword,
                        onValueChange = { sshPassword = it },
                        label = "SSH 密码",
                        placeholder = "用于 ${host.sshUser.ifBlank { "SSH 用户" }}@${host.sshEndpoint}",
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
                    Spacer(Modifier.height(10.dp))
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { rememberCredentials = !rememberCredentials }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = rememberCredentials,
                        onCheckedChange = { rememberCredentials = it },
                        colors = CheckboxDefaults.colors(checkedColor = Accent),
                    )
                    Text(
                        "记住凭据（Android Keystore 加密）",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }
                if (host.sshEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = Mint, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "连接将通过 SSH 隧道加密",
                            style = MaterialTheme.typography.labelSmall,
                            color = Mint,
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConnect(
                        host.copy(
                            username = username.trim(),
                            password = password,
                            sshPassword = sshPassword,
                        ),
                        rememberCredentials,
                    )
                },
                enabled = canConnect,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Accent,
                    contentColor = Color(0xFF081020),
                ),
            ) { Text("连接") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun SettingsDialog(
    settings: AppSettings,
    onDismiss: () -> Unit,
    onChange: (AppSettings) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                SettingsToggle(
                    title = "同步剪贴板",
                    subtitle = "在手机和 Mac 之间自动同步纯文本",
                    checked = settings.clipboardSync,
                    onCheckedChange = { onChange(settings.copy(clipboardSync = it)) },
                )
                SettingsToggle(
                    title = "离开时进入画中画",
                    subtitle = "切换到其他应用时悬浮显示远程画面",
                    checked = settings.pictureInPicture,
                    onCheckedChange = { onChange(settings.copy(pictureInPicture = it)) },
                )
                SettingsToggle(
                    title = "保持屏幕常亮",
                    subtitle = "会话期间不自动熄屏",
                    checked = settings.keepScreenOn,
                    onCheckedChange = { onChange(settings.copy(keepScreenOn = it)) },
                )
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(color = PanelBorder)
                Spacer(Modifier.height(12.dp))
                Text(
                    "ScreenPort 1.0.0\n" +
                        "RFB 3.8 · Apple ARD 认证 · VNC 密码 · ZRLE · SSH 隧道\n\n" +
                        "凭据由 Android Keystore AES-GCM 加密后保存在本机；SSH 主机密钥采用首次信任并固定（TOFU）。",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    lineHeight = 16.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("完成") }
        },
    )
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = TextTertiary)
        }
        Spacer(Modifier.width(10.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF081020),
                checkedTrackColor = Accent,
                uncheckedThumbColor = TextTertiary,
                uncheckedTrackColor = PanelSoft,
            ),
        )
    }
}

private fun authLabel(mode: AuthMode): String = when (mode) {
    AuthMode.AUTO -> "自动认证"
    AuthMode.MAC_ACCOUNT -> "Mac 账户"
    AuthMode.VNC_PASSWORD -> "VNC 密码"
    AuthMode.NONE -> "无认证"
}
