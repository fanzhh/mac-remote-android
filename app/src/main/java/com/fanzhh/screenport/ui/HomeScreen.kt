package com.fanzhh.screenport.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanzhh.screenport.AppMeta
import com.fanzhh.screenport.data.ActivationResult
import com.fanzhh.screenport.data.AppSettings
import com.fanzhh.screenport.data.HostProfile
import com.fanzhh.screenport.data.LicenseStatus
import com.fanzhh.screenport.data.SshAuth
import com.fanzhh.screenport.net.NearbyHost
import com.fanzhh.screenport.protocol.AuthMode

@Composable
fun HomeScreen(
    hosts: List<HostProfile>,
    settings: AppSettings,
    licenseStatus: LicenseStatus,
    nearby: List<NearbyHost>,
    scanning: Boolean,
    discoveryError: String?,
    hostStatus: Map<String, Boolean>,
    probing: Boolean,
    onRefresh: () -> Unit,
    onToggleScan: (Boolean) -> Unit,
    onConnect: (HostProfile, Boolean) -> Unit,
    onEdit: (HostProfile) -> Unit,
    onDelete: (HostProfile) -> Unit,
    onAdd: () -> Unit,
    onAddNearby: (NearbyHost) -> Unit,
    onSaveSettings: (AppSettings) -> Unit,
    onActivateLicense: (String) -> ActivationResult,
) {
    var credentialHost by remember { mutableStateOf<HostProfile?>(null) }
    var deleteHost by remember { mutableStateOf<HostProfile?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var licenseDialogOpen by remember { mutableStateOf(false) }

    fun requestConnect(host: HostProfile) {
        if (!licenseStatus.canConnect) {
            licenseDialogOpen = true
            return
        }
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
                contentColor = OnAccent,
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
                item { HomeHeader(onSettings = { settingsOpen = true }, onRefresh = onRefresh, probing = probing) }
                if (licenseStatus is LicenseStatus.TrialExpired) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        LicenseBanner(
                            title = "14 天全功能试用已结束",
                            subtitle = "已保存的电脑配置与密码完整保留 · 早鸟买断 ${AppMeta.EARLY_BIRD_PRICE_CN} / ${AppMeta.EARLY_BIRD_PRICE_GLOBAL} 永久使用",
                            expired = true,
                            onClick = { licenseDialogOpen = true },
                        )
                    }
                } else if (licenseStatus is LicenseStatus.TrialActive && licenseStatus.daysLeft <= 4) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        LicenseBanner(
                            title = "免费试用剩余 ${licenseStatus.daysLeft} 天",
                            subtitle = "一次性早鸟买断 ${AppMeta.EARLY_BIRD_PRICE_CN} / ${AppMeta.EARLY_BIRD_PRICE_GLOBAL} · 无订阅 · 含后续更新",
                            expired = false,
                            onClick = { licenseDialogOpen = true },
                        )
                    }
                }
                item { Spacer(Modifier.height(18.dp)) }

                item {
                    SectionHeader(title = "我的电脑")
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
                            status = hostStatus[host.id],
                            checking = probing && hostStatus.isEmpty(),
                            onOpen = { requestConnect(host) },
                            onEdit = { onEdit(host) },
                            onDelete = { deleteHost = host },
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                }

                item { Spacer(Modifier.height(14.dp)) }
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
                item { Spacer(Modifier.height(18.dp)) }
                item { SetupHintPanel() }
            }
        }
    }

    if (settingsOpen) {
        SettingsDialog(
            settings = settings,
            licenseStatus = licenseStatus,
            onDismiss = { settingsOpen = false },
            onChange = onSaveSettings,
            onOpenLicense = {
                settingsOpen = false
                licenseDialogOpen = true
            },
        )
    }

    if (licenseDialogOpen) {
        LicenseDialog(
            status = licenseStatus,
            onDismiss = { licenseDialogOpen = false },
            onActivate = onActivateLicense,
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
private fun HomeHeader(onSettings: () -> Unit, onRefresh: () -> Unit, probing: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BrandMark(46)
        Spacer(Modifier.width(13.dp))
        Text(
            AppMeta.APP_NAME,
            style = MaterialTheme.typography.headlineMedium,
            color = TextPrimary,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onRefresh) {
            if (probing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Accent,
                )
            } else {
                Icon(Icons.Rounded.Refresh, contentDescription = "刷新状态", tint = TextSecondary)
            }
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = "设置", tint = TextSecondary)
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
            .background(Panel)
            .border(1.dp, PanelBorder, RoundedCornerShape(20.dp))
            .padding(14.dp),
    ) {
        when {
            error != null && !scanning -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Info, null, tint = Warning, modifier = Modifier.size(19.dp))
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
                                .background(SuccessSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Computer,
                                null,
                                tint = Success,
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
                        SmallPill("添加", color = Accent, background = AccentSoft)
                    }
                    if (index != nearby.lastIndex) {
                        HorizontalDivider(color = PanelSoft)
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
                            "正在扫描局域网中的 Mac…",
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
            .background(Panel)
            .border(1.dp, PanelBorder, RoundedCornerShape(20.dp))
            .padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(AccentSoft),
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
                    contentColor = OnAccent,
                ),
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("添加电脑")
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HostCard(
    host: HostProfile,
    status: Boolean?,
    checking: Boolean,
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val offline = status == false
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (offline) 0.55f else 1f)
            .clip(RoundedCornerShape(19.dp))
            .background(Panel)
            .border(1.dp, PanelBorder, RoundedCornerShape(19.dp))
            .combinedClickable(
                onClick = { if (!offline) onOpen() },
                onLongClick = onEdit,
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(15.dp))
                .background(AccentSoft),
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
                        color = Warning,
                        background = WarningSoft,
                    )
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                host.endpointSummary,
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(7.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                when (status) {
                    true -> SmallPill("在线", color = Success, background = SuccessSoft)
                    false -> SmallPill("离线", color = TextTertiary, background = PanelSoft)
                    null -> if (checking) {
                        SmallPill("检测中", color = TextTertiary, background = PanelSoft)
                    }
                }
                if (host.appleVirtualDisplay && host.authMode != AuthMode.VNC_PASSWORD && host.authMode != AuthMode.NONE) {
                    SmallPill("虚拟屏", color = Accent, background = AccentSoft)
                } else if (host.authMode == AuthMode.VNC_PASSWORD) {
                    SmallPill("VNC 密码", color = TextSecondary)
                }
                if (host.sshEnabled) {
                    SmallPill("SSH", color = Success, background = SuccessSoft)
                }
                if (host.username.isNotBlank()) {
                    SmallPill(host.username, color = TextSecondary)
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
            .background(Panel)
            .border(1.dp, PanelBorder, RoundedCornerShape(18.dp))
            .padding(15.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Lightbulb, null, tint = Warning, modifier = Modifier.size(18.dp))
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
                        Icon(Icons.Rounded.Lock, null, tint = Success, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "连接将通过 SSH 隧道加密",
                            style = MaterialTheme.typography.labelSmall,
                            color = Success,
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
                    contentColor = OnAccent,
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
    licenseStatus: LicenseStatus,
    onDismiss: () -> Unit,
    onChange: (AppSettings) -> Unit,
    onOpenLicense: () -> Unit,
) {
    var changelogVisible by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("设置") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            when (licenseStatus) {
                                is LicenseStatus.Licensed -> SuccessSoft
                                is LicenseStatus.TrialExpired -> DangerSoft
                                else -> AccentSoft
                            },
                        )
                        .clickable { onOpenLicense() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = when (licenseStatus) {
                                is LicenseStatus.Licensed -> "已永久激活（${licenseStatus.license.tierLabel}）"
                                is LicenseStatus.TrialNotStarted -> "14 天全功能免费试用"
                                is LicenseStatus.TrialActive -> "14 天试用中 · 剩余 ${licenseStatus.daysLeft} 天"
                                is LicenseStatus.TrialExpired -> "14 天试用已到期"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = when (licenseStatus) {
                                is LicenseStatus.Licensed -> Success
                                is LicenseStatus.TrialExpired -> Danger
                                else -> Accent
                            },
                        )
                        Text(
                            text = when (licenseStatus) {
                                is LicenseStatus.Licensed -> "授权编号 #${licenseStatus.license.licenseId}"
                                is LicenseStatus.TrialNotStarted -> "首次成功连接 Mac 后起算 · 点击输入激活码或买断"
                                is LicenseStatus.TrialActive -> "一次性买断 ${AppMeta.EARLY_BIRD_PRICE_CN} / ${AppMeta.EARLY_BIRD_PRICE_GLOBAL} · 点击激活"
                                is LicenseStatus.TrialExpired -> "点击购买早鸟买断或输入激活码解锁"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(10.dp))
                SettingsToggle(
                    title = "同步剪贴板",
                    subtitle = "在手机和 Mac 之间自动双向同步纯文本",
                    checked = settings.clipboardSync,
                    onCheckedChange = { onChange(settings.copy(clipboardSync = it)) },
                )
                SettingsToggle(
                    title = "点输入区自动弹键盘",
                    subtitle = "检测到文本光标并单击时自动弹出系统键盘",
                    checked = settings.autoKeyboardOnText,
                    onCheckedChange = { onChange(settings.copy(autoKeyboardOnText = it)) },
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
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = PanelBorder)
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { changelogVisible = true }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("版本日志", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(
                            "查看 v${AppMeta.VERSION_NAME} 更新记录",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                    Icon(
                        Icons.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = TextTertiary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "${AppMeta.APP_NAME} v${AppMeta.VERSION_NAME}\n" +
                        "官网：${AppMeta.WEBSITE_URL}\n" +
                        "作者：${AppMeta.AUTHOR_EMAIL}\n\n" +
                        "凭据仅加密保存在本机硬件安全区，直连 Mac 无云端中转。",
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

    if (changelogVisible) {
        ChangelogDialog(onDismiss = { changelogVisible = false })
    }
}

@Composable
private fun LicenseBanner(
    title: String,
    subtitle: String,
    expired: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (expired) DangerSoft else WarningSoft)
            .border(1.dp, if (expired) Danger.copy(alpha = 0.28f) else Warning.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = if (expired) Danger else Warning,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                lineHeight = 16.sp,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = if (expired) "去解锁" else "买断",
            style = MaterialTheme.typography.labelMedium,
            color = if (expired) Danger else Accent,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun LicenseDialog(
    status: LicenseStatus,
    onDismiss: () -> Unit,
    onActivate: (String) -> ActivationResult,
) {
    val context = LocalContext.current
    var code by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<String?>(null) }

    fun openPurchaseUrl(url: String, regionLabel: String) {
        if (url.isNotBlank()) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(context, "无法打开浏览器，请联系 ${AppMeta.AUTHOR_EMAIL}", Toast.LENGTH_LONG).show()
            }
        } else {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("GlassPort Email", AppMeta.AUTHOR_EMAIL))
            }
            Toast.makeText(
                context,
                "$regionLabel 购码页即将上线，已复制作者邮箱 ${AppMeta.AUTHOR_EMAIL}",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${AppMeta.APP_NAME} 永久买断") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                when (status) {
                    is LicenseStatus.Licensed -> {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(SuccessSoft)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "已永久激活 · ${status.license.tierLabel}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Success,
                            )
                            Text(
                                "授权编号：#${status.license.licenseId}\n本机已离线加密保存，断网亦可正常使用。",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                lineHeight = 18.sp,
                            )
                        }
                    }

                    else -> {
                        val headerText = when (status) {
                            is LicenseStatus.TrialNotStarted -> "当前享受 14 天全功能免费试用（首次成功连接 Mac 后开始计时）"
                            is LicenseStatus.TrialActive -> "当前免费试用剩余 ${status.daysLeft} 天，全部功能已开放"
                            is LicenseStatus.TrialExpired -> "14 天全功能试用已结束，已保存主机配置完整保留，激活后立即可继续连接"
                            is LicenseStatus.Licensed -> ""
                        }
                        Text(
                            headerText,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (status is LicenseStatus.TrialExpired) Danger else TextSecondary,
                            lineHeight = 18.sp,
                        )
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AccentSoft)
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "早鸟一次性买断：${AppMeta.EARLY_BIRD_PRICE_CN} / ${AppMeta.EARLY_BIRD_PRICE_GLOBAL}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Accent,
                            )
                            Text(
                                "原价 ${AppMeta.REGULAR_PRICE_CN} / ${AppMeta.REGULAR_PRICE_GLOBAL} · 无订阅 · 无广告 · 无云端中转 · 离线永久可用 · 7 天不兼容全额退款",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                lineHeight = 16.sp,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { openPurchaseUrl(AppMeta.PURCHASE_URL_CN, "国内微信/支付宝") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                            ) {
                                Text("微信/支付宝 ${AppMeta.EARLY_BIRD_PRICE_CN}", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { openPurchaseUrl(AppMeta.PURCHASE_URL_GLOBAL, "海外") },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text("USD ${AppMeta.EARLY_BIRD_PRICE_GLOBAL}", maxLines = 1)
                            }
                        }
                        HorizontalDivider(color = PanelBorder)
                        Text(
                            "已有激活码？粘贴后离线秒验激活：",
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                        )
                        ScreenPortField(
                            value = code,
                            onValueChange = {
                                code = it
                                feedback = null
                            },
                            label = "激活码",
                            placeholder = "GP1-...",
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = false,
                            minLines = 2,
                        )
                        feedback?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = Danger)
                        }
                        Button(
                            onClick = {
                                when (val result = onActivate(code)) {
                                    is ActivationResult.Success -> {
                                        Toast.makeText(
                                            context,
                                            "激活成功！感谢支持 ${AppMeta.APP_NAME}",
                                            Toast.LENGTH_LONG,
                                        ).show()
                                        onDismiss()
                                    }
                                    is ActivationResult.Invalid -> {
                                        feedback = result.message
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Success, contentColor = OnAccent),
                        ) {
                            Text("立即激活")
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        },
    )
}

@Composable
private fun ChangelogDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("版本日志") },
        text = {
            Column(
                Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppMeta.CHANGELOG.forEach { release ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "v${release.version}  ·  ${release.date}",
                            style = MaterialTheme.typography.titleSmall,
                            color = Accent,
                        )
                        release.highlights.forEach { item ->
                            Text(
                                text = "• $item",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                lineHeight = 18.sp,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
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
                checkedThumbColor = OnAccent,
                checkedTrackColor = Accent,
                uncheckedThumbColor = TextTertiary,
                uncheckedTrackColor = PanelSoft,
            ),
        )
    }
}
