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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanzhh.screenport.AppLanguage
import com.fanzhh.screenport.AppMeta
import com.fanzhh.screenport.I18n
import com.fanzhh.screenport.R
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
                Text(stringResource(R.string.home_add_mac), fontWeight = FontWeight.SemiBold)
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
                            title = stringResource(R.string.license_banner_expired_title),
                            subtitle = stringResource(
                                R.string.license_banner_expired_sub,
                                AppMeta.EARLY_BIRD_PRICE_CN,
                                AppMeta.EARLY_BIRD_PRICE_GLOBAL,
                            ),
                            expired = true,
                            onClick = { licenseDialogOpen = true },
                        )
                    }
                } else if (licenseStatus is LicenseStatus.TrialActive && licenseStatus.daysLeft <= 4) {
                    item {
                        Spacer(Modifier.height(14.dp))
                        LicenseBanner(
                            title = stringResource(R.string.license_banner_active_title, licenseStatus.daysLeft),
                            subtitle = stringResource(
                                R.string.license_banner_active_sub,
                                AppMeta.EARLY_BIRD_PRICE_CN,
                                AppMeta.EARLY_BIRD_PRICE_GLOBAL,
                            ),
                            expired = false,
                            onClick = { licenseDialogOpen = true },
                        )
                    }
                }
                item { Spacer(Modifier.height(18.dp)) }

                item {
                    SectionHeader(title = stringResource(R.string.home_my_macs))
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
                        title = stringResource(R.string.home_nearby_macs),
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
                                    stringResource(if (scanning) R.string.home_stop else R.string.home_scan),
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
            title = { Text(stringResource(R.string.home_delete_title, host.displayName)) },
            text = { Text(stringResource(R.string.home_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteHost = null
                        onDelete(host)
                    },
                ) { Text(stringResource(R.string.common_delete), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { deleteHost = null }) { Text(stringResource(R.string.common_cancel)) }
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
                Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.home_refresh_status), tint = TextSecondary)
            }
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.home_settings), tint = TextSecondary)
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
                    TextButton(onClick = onStartScan) { Text(stringResource(R.string.common_retry), color = Accent) }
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
                        SmallPill(stringResource(R.string.common_add), color = Accent, background = AccentSoft)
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
                            stringResource(R.string.home_scanning_still),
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
                            stringResource(R.string.home_scanning_title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                        Text(
                            stringResource(R.string.home_scanning_hint),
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
                        stringResource(R.string.home_discover_idle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onStartScan) { Text(stringResource(R.string.home_scan), color = Accent) }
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
        Text(stringResource(R.string.home_empty_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(Modifier.height(5.dp))
        Text(
            stringResource(R.string.home_empty_desc),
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
                Text(stringResource(R.string.home_scan_nearby))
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
                Text(stringResource(R.string.home_add_mac))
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
                        stringResource(R.string.home_pill_view_only),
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
                    true -> SmallPill(stringResource(R.string.home_status_online), color = Success, background = SuccessSoft)
                    false -> SmallPill(stringResource(R.string.home_status_offline), color = TextTertiary, background = PanelSoft)
                    null -> if (checking) {
                        SmallPill(stringResource(R.string.home_status_checking), color = TextTertiary, background = PanelSoft)
                    }
                }
                if (host.appleVirtualDisplay && host.authMode != AuthMode.VNC_PASSWORD && host.authMode != AuthMode.NONE) {
                    SmallPill(stringResource(R.string.home_pill_virtual), color = Accent, background = AccentSoft)
                } else if (host.authMode == AuthMode.VNC_PASSWORD) {
                    SmallPill(stringResource(R.string.home_pill_vnc_pass), color = TextSecondary)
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
                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.common_more), tint = TextTertiary)
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                containerColor = PanelSoft,
            ) {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.common_edit)) },
                    leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    onClick = {
                        menuExpanded = false
                        onEdit()
                    },
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.common_delete), color = Danger) },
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
                stringResource(R.string.home_setup_title),
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
        }
        Spacer(Modifier.height(9.dp))
        Text(
            stringResource(R.string.home_setup_steps),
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
                Text(stringResource(R.string.cred_title, host.displayName))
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
                    stringResource(
                        if (host.authMode == AuthMode.VNC_PASSWORD) R.string.cred_vnc_hint else R.string.cred_ard_hint,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(14.dp))
                if (needsUsername) {
                    ScreenPortField(
                        value = username,
                        onValueChange = { username = it },
                        label = stringResource(R.string.cred_mac_user),
                        placeholder = stringResource(R.string.cred_mac_user_hint),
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
                        label = stringResource(
                            if (host.authMode == AuthMode.VNC_PASSWORD) R.string.cred_vnc_pass else R.string.cred_mac_pass,
                        ),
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
                        label = stringResource(R.string.cred_ssh_pass),
                        placeholder = stringResource(
                            R.string.cred_ssh_pass_for,
                            host.sshUser.ifBlank { "SSH" },
                            host.sshEndpoint,
                        ),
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
                        stringResource(R.string.cred_remember),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }
                if (host.sshEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Lock, null, tint = Success, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            stringResource(R.string.cred_ssh_badge),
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
            ) { Text(stringResource(R.string.common_connect)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) }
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
    val context = LocalContext.current
    var changelogVisible by remember { mutableStateOf(false) }
    var languageDialogVisible by remember { mutableStateOf(false) }
    val currentLanguage = remember { I18n.savedLanguage(context) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_title)) },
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
                                is LicenseStatus.Licensed -> stringResource(R.string.license_status_licensed, licenseStatus.license.tierLabel)
                                is LicenseStatus.TrialNotStarted -> stringResource(R.string.license_status_not_started)
                                is LicenseStatus.TrialActive -> stringResource(R.string.license_status_active, licenseStatus.daysLeft)
                                is LicenseStatus.TrialExpired -> stringResource(R.string.license_status_expired)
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
                                is LicenseStatus.Licensed -> stringResource(R.string.license_sub_id, licenseStatus.license.licenseId)
                                is LicenseStatus.TrialNotStarted -> stringResource(R.string.license_sub_not_started)
                                is LicenseStatus.TrialActive -> stringResource(
                                    R.string.license_sub_active,
                                    AppMeta.EARLY_BIRD_PRICE_CN,
                                    AppMeta.EARLY_BIRD_PRICE_GLOBAL,
                                )
                                is LicenseStatus.TrialExpired -> stringResource(R.string.license_sub_expired)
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
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { languageDialogVisible = true }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(
                            if (currentLanguage == AppLanguage.SYSTEM) {
                                stringResource(R.string.settings_language_system)
                            } else {
                                currentLanguage.nativeLabel
                            },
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
                HorizontalDivider(color = PanelBorder)
                Spacer(Modifier.height(6.dp))
                SettingsToggle(
                    title = stringResource(R.string.settings_clipboard_title),
                    subtitle = stringResource(R.string.settings_clipboard_sub),
                    checked = settings.clipboardSync,
                    onCheckedChange = { onChange(settings.copy(clipboardSync = it)) },
                )
                SettingsToggle(
                    title = stringResource(R.string.settings_autokb_title),
                    subtitle = stringResource(R.string.settings_autokb_sub),
                    checked = settings.autoKeyboardOnText,
                    onCheckedChange = { onChange(settings.copy(autoKeyboardOnText = it)) },
                )
                SettingsToggle(
                    title = stringResource(R.string.settings_pip_title),
                    subtitle = stringResource(R.string.settings_pip_sub),
                    checked = settings.pictureInPicture,
                    onCheckedChange = { onChange(settings.copy(pictureInPicture = it)) },
                )
                SettingsToggle(
                    title = stringResource(R.string.settings_awake_title),
                    subtitle = stringResource(R.string.settings_awake_sub),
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
                        Text(stringResource(R.string.settings_changelog_title), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                        Text(
                            stringResource(R.string.settings_changelog_sub, AppMeta.VERSION_NAME),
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
                    stringResource(
                        R.string.settings_about,
                        AppMeta.APP_NAME,
                        AppMeta.VERSION_NAME,
                        AppMeta.WEBSITE_URL,
                        AppMeta.AUTHOR_EMAIL,
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = TextTertiary,
                    lineHeight = 16.sp,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_done)) }
        },
    )

    if (languageDialogVisible) {
        AlertDialog(
            onDismissRequest = { languageDialogVisible = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    AppLanguage.entries.forEach { lang ->
                        val selected = lang == currentLanguage
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) AccentSoft else Color.Transparent)
                                .clickable {
                                    languageDialogVisible = false
                                    if (lang != currentLanguage) {
                                        I18n.setLanguage(context, lang)
                                        onDismiss()
                                        context.findActivity()?.recreate()
                                    }
                                }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (lang == AppLanguage.SYSTEM) {
                                    stringResource(R.string.settings_language_system)
                                } else {
                                    lang.nativeLabel
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (selected) Accent else TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            if (selected) {
                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { languageDialogVisible = false }) { Text(stringResource(R.string.common_close)) }
            },
        )
    }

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
            text = stringResource(if (expired) R.string.license_cta_unlock else R.string.license_cta_buy),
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

    fun openPurchaseUrl(url: String) {
        if (url.isNotBlank()) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure {
                Toast.makeText(
                    context,
                    context.getString(R.string.license_browser_error, AppMeta.AUTHOR_EMAIL),
                    Toast.LENGTH_LONG,
                ).show()
            }
        } else {
            runCatching {
                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cm?.setPrimaryClip(ClipData.newPlainText("GlassPort Email", AppMeta.AUTHOR_EMAIL))
            }
            Toast.makeText(
                context,
                context.getString(R.string.license_checkout_coming, AppMeta.AUTHOR_EMAIL),
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.license_dialog_title, AppMeta.APP_NAME)) },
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
                                stringResource(R.string.license_status_licensed, status.license.tierLabel),
                                style = MaterialTheme.typography.titleSmall,
                                color = Success,
                            )
                            Text(
                                stringResource(R.string.license_active_detail, status.license.licenseId),
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                lineHeight = 18.sp,
                            )
                        }
                    }

                    else -> {
                        val headerText = when (status) {
                            is LicenseStatus.TrialNotStarted -> stringResource(R.string.license_header_not_started)
                            is LicenseStatus.TrialActive -> stringResource(R.string.license_header_active, status.daysLeft)
                            is LicenseStatus.TrialExpired -> stringResource(R.string.license_header_expired)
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
                                stringResource(
                                    R.string.license_offer_title,
                                    AppMeta.EARLY_BIRD_PRICE_CN,
                                    AppMeta.EARLY_BIRD_PRICE_GLOBAL,
                                ),
                                style = MaterialTheme.typography.titleSmall,
                                color = Accent,
                            )
                            Text(
                                stringResource(
                                    R.string.license_offer_sub,
                                    AppMeta.REGULAR_PRICE_CN,
                                    AppMeta.REGULAR_PRICE_GLOBAL,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                lineHeight = 16.sp,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { openPurchaseUrl(AppMeta.PURCHASE_URL_CN) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = OnAccent),
                            ) {
                                Text(stringResource(R.string.license_buy_cn, AppMeta.EARLY_BIRD_PRICE_CN), maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = { openPurchaseUrl(AppMeta.PURCHASE_URL_GLOBAL) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                            ) {
                                Text(stringResource(R.string.license_buy_global, AppMeta.EARLY_BIRD_PRICE_GLOBAL), maxLines = 1)
                            }
                        }
                        HorizontalDivider(color = PanelBorder)
                        Text(
                            stringResource(R.string.license_have_key),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextPrimary,
                        )
                        ScreenPortField(
                            value = code,
                            onValueChange = {
                                code = it
                                feedback = null
                            },
                            label = stringResource(R.string.license_key_label),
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
                                            context.getString(R.string.license_activated_toast, AppMeta.APP_NAME),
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
                            Text(stringResource(R.string.license_activate_btn))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
        },
    )
}

@Composable
private fun ChangelogDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_changelog_title)) },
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
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_close)) }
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
