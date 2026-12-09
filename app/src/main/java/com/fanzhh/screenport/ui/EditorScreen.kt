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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fanzhh.screenport.R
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
            text.isNullOrBlank() -> error = context.getString(R.string.editor_err_key_read)
            text.length > 512 * 1024 -> error = context.getString(R.string.editor_err_key_large)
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
            hostValue.isBlank() -> context.getString(R.string.editor_err_host_blank)
            hostValue.contains(' ') -> context.getString(R.string.editor_err_host_space)
            fallbackHostValue.contains(' ') -> context.getString(R.string.editor_err_fallback_space)
            portValue == null || portValue !in 1..65535 -> context.getString(R.string.editor_err_port)
            authMode == AuthMode.MAC_ACCOUNT && username.isBlank() -> context.getString(R.string.editor_err_user)
            sshEnabled && sshUser.isBlank() -> context.getString(R.string.editor_err_ssh_user)
            sshEnabled && (sshPortValue == null || sshPortValue !in 1..65535) -> context.getString(R.string.editor_err_ssh_port)
            sshEnabled && sshAuth == SshAuth.PRIVATE_KEY && sshKey.isBlank() -> context.getString(R.string.editor_err_ssh_key)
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
                    Icon(Icons.Rounded.ArrowBack, contentDescription = stringResource(R.string.common_back), tint = TextPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (editing) R.string.editor_title_edit else R.string.editor_title_add),
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                    Text(
                        stringResource(if (editing) R.string.editor_sub_edit else R.string.editor_sub_add),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary,
                    )
                }
                TextButton(onClick = { save() }) {
                    Text(stringResource(R.string.common_save), color = Accent, fontWeight = FontWeight.SemiBold)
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
                SectionCard(stringResource(R.string.editor_sec_conn), Icons.Rounded.Computer) {
                    ScreenPortField(
                        value = name,
                        onValueChange = { name = it },
                        label = stringResource(R.string.editor_name_label),
                        placeholder = stringResource(R.string.editor_name_hint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(10.dp))
                    ScreenPortField(
                        value = host,
                        onValueChange = { host = it },
                        label = stringResource(R.string.editor_host_label),
                        placeholder = stringResource(R.string.editor_host_hint),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (authMode != AuthMode.NONE) {
                        Spacer(Modifier.height(10.dp))
                        if (authMode != AuthMode.VNC_PASSWORD) {
                            ScreenPortField(
                                value = username,
                                onValueChange = { username = it },
                                label = stringResource(R.string.cred_mac_user),
                                placeholder = stringResource(R.string.editor_user_hint),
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
                            label = stringResource(
                                if (authMode == AuthMode.VNC_PASSWORD) R.string.cred_vnc_pass else R.string.cred_mac_pass,
                            ),
                            placeholder = stringResource(R.string.editor_pass_hint),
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
                            stringResource(R.string.editor_keystore_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary,
                        )
                    }
                }

                SectionCard(stringResource(R.string.editor_sec_display), Icons.Rounded.Computer) {
                    val vncOnly = authMode == AuthMode.VNC_PASSWORD || authMode == AuthMode.NONE
                    DisplayModeOption(
                        title = stringResource(R.string.editor_mode_virtual_title),
                        subtitle = stringResource(
                            if (vncOnly) R.string.editor_mode_virtual_vnc else R.string.editor_mode_virtual_sub,
                        ),
                        selected = appleVirtualDisplay && !vncOnly,
                        enabled = !vncOnly,
                        onClick = { appleVirtualDisplay = true },
                    )
                    Spacer(Modifier.height(8.dp))
                    DisplayModeOption(
                        title = stringResource(R.string.editor_mode_physical_title),
                        subtitle = stringResource(R.string.editor_mode_physical_sub),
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
                                stringResource(R.string.editor_advanced_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                stringResource(R.string.editor_advanced_sub),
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
                                    label = stringResource(R.string.editor_fallback_label),
                                    placeholder = stringResource(R.string.editor_fallback_hint),
                                    modifier = Modifier.weight(1.6f),
                                )
                                ScreenPortField(
                                    value = portText,
                                    onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                                    label = stringResource(R.string.editor_port_label),
                                    placeholder = "5900",
                                    modifier = Modifier.weight(0.8f),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                )
                            }

                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    stringResource(R.string.editor_auth_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextSecondary,
                                )
                                Row(
                                    Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                ) {
                                    ChoiceChip(
                                        stringResource(R.string.editor_auth_mac),
                                        authMode == AuthMode.AUTO || authMode == AuthMode.MAC_ACCOUNT,
                                    ) {
                                        authMode = AuthMode.AUTO
                                    }
                                    ChoiceChip(stringResource(R.string.editor_auth_vnc), authMode == AuthMode.VNC_PASSWORD) {
                                        authMode = AuthMode.VNC_PASSWORD
                                        appleVirtualDisplay = false
                                    }
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        stringResource(R.string.editor_ssh_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        stringResource(R.string.editor_ssh_sub),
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
                                        label = stringResource(R.string.editor_ssh_host_label),
                                        placeholder = stringResource(R.string.editor_ssh_host_hint),
                                        modifier = Modifier.weight(1.6f),
                                    )
                                    ScreenPortField(
                                        value = sshPortText,
                                        onValueChange = { sshPortText = it.filter(Char::isDigit).take(5) },
                                        label = stringResource(R.string.editor_ssh_port_label),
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
                                    label = stringResource(R.string.editor_ssh_user_label),
                                    placeholder = stringResource(R.string.editor_ssh_user_hint),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                                    ChoiceChip(stringResource(R.string.editor_ssh_auth_pass), sshAuth == SshAuth.PASSWORD) {
                                        sshAuth = SshAuth.PASSWORD
                                    }
                                    ChoiceChip(stringResource(R.string.editor_ssh_auth_key), sshAuth == SshAuth.PRIVATE_KEY) {
                                        sshAuth = SshAuth.PRIVATE_KEY
                                    }
                                }
                                if (sshAuth == SshAuth.PASSWORD) {
                                    ScreenPortField(
                                        value = sshPassword,
                                        onValueChange = { sshPassword = it },
                                        label = stringResource(R.string.cred_ssh_pass),
                                        placeholder = stringResource(R.string.editor_pass_hint),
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
                                        label = stringResource(R.string.editor_ssh_key_label),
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
                                            Text(stringResource(R.string.editor_ssh_import_key))
                                        }
                                        Spacer(Modifier.weight(1f))
                                        SmallPill(
                                            stringResource(if (sshKey.isBlank()) R.string.editor_ssh_key_empty else R.string.editor_ssh_key_loaded),
                                            color = if (sshKey.isBlank()) TextTertiary else Success,
                                            background = SuccessSoft,
                                        )
                                    }
                                    ScreenPortField(
                                        value = sshPassword,
                                        onValueChange = { sshPassword = it },
                                        label = stringResource(R.string.editor_ssh_passphrase),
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
                                        stringResource(R.string.editor_view_only_title),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextPrimary,
                                    )
                                    Text(
                                        stringResource(R.string.editor_view_only_sub),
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
                        stringResource(if (editing) R.string.editor_btn_save_edit else R.string.editor_btn_add),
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
                        Text(stringResource(R.string.editor_btn_delete), color = Danger)
                    }
                }
                Spacer(Modifier.height(6.dp))
            }
        }
    }

    if (confirmDelete && onDelete != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.editor_delete_confirm_title)) },
            text = { Text(stringResource(R.string.home_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        onDelete()
                    },
                ) { Text(stringResource(R.string.common_delete), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.common_cancel)) }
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
