package com.frange.zigurat.presentation.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.draw.scale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frange.zigurat.presentation.components.AppIcons

@Composable
fun SettingsScreen(
    host: String,
    onHost: (String) -> Unit,
    autoSync: Boolean,
    onAutoSync: (Boolean) -> Unit,
    status: String,
    busy: Boolean,
    remoteUpdatedAt: Long,
    castEnabled: Boolean,
    onCastEnabled: (Boolean) -> Unit,
    language: String,
    bufferSeconds: Int,
    autoBuffer: Boolean,
    onBuffer: (Int?, Boolean) -> Unit,
    updateStatus: String,
    checkingUpdate: Boolean,
    onCheckUpdate: () -> Unit,
    onLanguage: (String) -> Unit,
    castBuffer: Int = 15,
    autoUpdate: Boolean = true,
    onAutoUpdate: (Boolean) -> Unit = {},
    showAutoUpdate: Boolean = false,
    onCastBuffer: (Int) -> Unit = {},
    onDownload: () -> Unit,
    onUpload: () -> Unit,
    onOrganize: () -> Unit = {},
    newVersion: String? = null,
    checking: Boolean = false,
    checkLabel: String = "",
    onCheckLinks: (all: Boolean) -> Unit = {},
    onResetTicks: () -> Unit = {},
    autoCheck: Boolean = true,
    onAutoCheck: (Boolean) -> Unit = {},
    uploadPassword: String = "mkmk",
    onUploadPassword: (String) -> Unit = {},
    ciriacoUrl: String = "",
    onCiriacoUrl: (String) -> Unit = {},
    ciriacoStatus: String = "",
    ciriacoBusy: Boolean = false,
    onCiriacoUpdate: () -> Unit = {},
    onBack: () -> Unit
) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onBack).padding(8.dp)) {
                AppIcons.Back(MaterialTheme.colorScheme.onSurface)
            }
            Text(t("settings"), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }

        var askPassword by remember { mutableStateOf(false) }
        var password by remember { mutableStateOf("") }
        var passwordBad by remember { mutableStateOf(false) }
        if (askPassword) AlertDialog(
            onDismissRequest = { askPassword = false },
            title = { Text(t("upload_password")) },
            text = {
                Column {
                    OutlinedTextField(
                        password, { password = it; passwordBad = false }, singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        isError = passwordBad
                    )
                    if (passwordBad) Text(t("upload_password_bad"), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (password == uploadPassword) { askPassword = false; password = ""; onUpload() } else passwordBad = true
                }) { Text(t("accept")) }
            },
            dismissButton = { TextButton(onClick = { askPassword = false; password = "" }) { Text(t("cancel")) } }
        )

        var confirmReset by remember { mutableStateOf(false) }
        if (confirmReset) AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(t("reset_ticks")) },
            text = { Text(t("reset_ticks_ask")) },
            confirmButton = { TextButton(onClick = { confirmReset = false; onResetTicks() }) { Text(t("accept")) } },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(t("cancel")) } }
        )
        var changePw by remember { mutableStateOf(false) }
        var oldPw by remember { mutableStateOf("") }
        var newPw by remember { mutableStateOf("") }
        var changeBad by remember { mutableStateOf(false) }
        var tabIdx by remember { mutableStateOf(0) }
        if (changePw) AlertDialog(
            onDismissRequest = { changePw = false },
            title = { Text(t("pw_change")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val hide = androidx.compose.ui.text.input.PasswordVisualTransformation()
                    OutlinedTextField(oldPw, { oldPw = it; changeBad = false }, singleLine = true, label = { Text(t("pw_current")) }, visualTransformation = hide, isError = changeBad)
                    OutlinedTextField(newPw, { newPw = it }, singleLine = true, label = { Text(t("pw_new")) }, visualTransformation = hide)
                    if (changeBad) Text(t("upload_password_bad"), fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = newPw.isNotBlank(), onClick = {
                    if (oldPw == uploadPassword) { onUploadPassword(newPw); changePw = false } else changeBad = true
                }) { Text(t("accept")) }
            },
            dismissButton = { TextButton(onClick = { changePw = false }) { Text(t("cancel")) } }
        )

        @Composable
        fun card(content: @Composable ColumnScope.() -> Unit) = Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp), content = content
        )

        @Composable
        fun title(text: String) = Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)

        @Composable
        fun chips(content: @Composable RowScope.() -> Unit) =
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), content = content)

        @Composable
        fun toggle(label: String, on: Boolean, change: (Boolean) -> Unit) =
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Switch(checked = on, onCheckedChange = change, modifier = Modifier.scale(0.8f))
                Text(label, fontSize = 13.sp)
            }

        val canSync = !busy && LibrarySync.urlFor(host) != null
        val tabs = buildList {
            add(t("tab_general"))
            if (TvRelay.backend != null || true) add(t("tab_tv"))
            add(t("tab_server"))
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tabs.forEachIndexed { i, label ->
                FilterChip(selected = tabIdx == i, onClick = { tabIdx = i }, label = { Text(label) })
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (tabIdx) {
                0 -> {
                    card {
                        title(t("settings_language"))
                        chips {
                            I18n.languages.forEach { (code, label) ->
                                FilterChip(selected = language == code, onClick = { onLanguage(code) }, label = { Text(label) })
                            }
                        }
                    }
                    card {
                        title(t("settings_buffer"))
                        chips {
                            FilterChip(selected = autoBuffer, onClick = { onBuffer(null, true) }, label = { Text(t("buffer_auto", bufferSeconds)) })
                            listOf(3, 6, 10, 15, 20, 30).forEach { sec ->
                                FilterChip(selected = !autoBuffer && bufferSeconds == sec, onClick = { onBuffer(sec, false) }, label = { Text("$sec s") })
                            }
                        }
                    }
                }
                1 -> card {
                    title(t("settings_cast"))
                    toggle(t("settings_cast_toggle"), castEnabled, onCastEnabled)
                    if (TvRelay.backend != null) {
                        title(t("cast_buffer"))
                        chips {
                            listOf(5, 10, 15, 20, 30, 45).forEach { sec ->
                                FilterChip(selected = castBuffer == sec, onClick = { onCastBuffer(sec) }, label = { Text("$sec s") })
                            }
                        }
                    }
                }
                else -> {
                    card {
                        title(t("settings_shared"))
                        CompactField(host, onHost, "192.168.1.7", Modifier.fillMaxWidth())
                        toggle(t("settings_autosync"), autoSync, onAutoSync)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onDownload, enabled = canSync) { Text(t("sync_download")) }
                            OutlinedButton(onClick = { password = ""; passwordBad = false; askPassword = true }, enabled = canSync) { Text(t("settings_upload")) }
                            OutlinedButton(onClick = { oldPw = ""; newPw = ""; changeBad = false; changePw = true }) { Text(t("pw_change_btn")) }
                        }
                        if (remoteUpdatedAt > 0) Text(t("server_list_date", LibrarySync.formatDate(remoteUpdatedAt)), fontSize = 12.sp, color = muted)
                        if (status.isNotBlank()) Text(status, fontSize = 12.sp, color = if (status.startsWith("✕")) MaterialTheme.colorScheme.error else muted)
                    }
                    card {
                        title("Ciriaco")
                        Text(t("ciriaco_help"), fontSize = 12.sp, color = muted)
                        CompactField(ciriacoUrl, onCiriacoUrl, "https://…", Modifier.fillMaxWidth())
                        Button(onClick = onCiriacoUpdate, enabled = !ciriacoBusy && ciriacoUrl.isNotBlank()) { Text(t("ciriaco_update")) }
                        if (ciriacoStatus.isNotBlank()) Text(ciriacoStatus, fontSize = 12.sp, color = if (ciriacoStatus.startsWith("✕")) MaterialTheme.colorScheme.error else muted)
                    }
                    card {
                        title(t("check_title"))
                        toggle(t("check_auto"), autoCheck, onAutoCheck)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (checking) OutlinedButton(onClick = { onCheckLinks(false) }) { Text(checkLabel) }
                            else {
                                OutlinedButton(onClick = { onCheckLinks(false) }) { Text(t("check_links")) }
                                OutlinedButton(onClick = { onCheckLinks(true) }) { Text(t("check_all")) }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { confirmReset = true }) { Text(t("reset_ticks")) }
                            OutlinedButton(onClick = onOrganize) { Text(t("organize_btn")) }
                        }
                    }
                }
            }
        }

        HorizontalDivider()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                "Zigurat Player - v${AppInfo.VERSION} - " + (newVersion?.let { t("version_new", it) } ?: t("version_latest")),
                fontSize = 12.sp, color = if (newVersion != null) MaterialTheme.colorScheme.primary else muted, modifier = Modifier.weight(1f)
            )
            if (showAutoUpdate) toggle(t("update_auto"), autoUpdate, onAutoUpdate)
            OutlinedButton(enabled = !checkingUpdate, onClick = onCheckUpdate) { Text(t("update_check"), fontSize = 12.sp) }
        }
        if (updateStatus.isNotBlank()) Text(updateStatus, fontSize = 12.sp, color = muted, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp))
    }
}
