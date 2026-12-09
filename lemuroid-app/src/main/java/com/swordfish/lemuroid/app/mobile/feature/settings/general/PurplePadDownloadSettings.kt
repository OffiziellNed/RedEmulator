package com.swordfish.lemuroid.app.mobile.feature.settings.general

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavender
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadMuted
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadOutline
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurple
import com.swordfish.lemuroid.app.purplepad.DownloadWork
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState
import kotlinx.coroutines.flow.map

/** PurplePad: paste a Google Drive / Mediafire link and the app downloads it into the PurplePad folder. */
@Composable
fun PurplePadDownloadSettings() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var link by remember { mutableStateOf("") }

    val workFlow =
        remember {
            WorkManager.getInstance(context.applicationContext)
                .getWorkInfosForUniqueWorkFlow(DownloadWork.UNIQUE_NAME)
                .map { it.lastOrNull() }
        }
    val info by workFlow.collectAsState(initial = null)
    val running = info?.state == WorkInfo.State.RUNNING || info?.state == WorkInfo.State.ENQUEUED

    LemuroidCardSettingsGroup(
        title = { Text(text = "Download") },
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Tempel link Google Drive atau Mediafire. File disimpan di folder PurplePad lalu langsung masuk daftar game.",
                fontSize = 12.sp,
                color = PurplePadMuted,
            )
            OutlinedTextField(
                value = link,
                onValueChange = { link = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = { Text("https://drive.google.com/…") },
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    IconButton(onClick = { clipboard.getText()?.text?.let { link = it.trim() } }) {
                        Icon(Icons.Filled.ContentPaste, contentDescription = "Tempel", tint = PurplePadLavender)
                    }
                },
                colors =
                    OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PurplePadLavender,
                        unfocusedBorderColor = PurplePadOutline,
                        cursorColor = PurplePadLavender,
                    ),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    enabled = link.isNotBlank() && !running,
                    onClick = {
                        DownloadWork.enqueue(context, link.trim())
                        link = ""
                    },
                    shape = RoundedCornerShape(22.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePadPurple, contentColor = Color.White),
                ) { Text("Download", fontWeight = FontWeight.Bold) }
                if (running) {
                    OutlinedButton(onClick = { DownloadWork.cancel(context) }, shape = RoundedCornerShape(22.dp)) {
                        Text("Batal", color = PurplePadLavender)
                    }
                }
            }
            DownloadStatus(info)
        }

        LemuroidSettingsSwitch(
            state = booleanPreferenceState(DownloadWork.PREF_AUTO_EXTRACT, true),
            title = { Text("Ekstrak arsip otomatis") },
            subtitle = { Text("File .zip, .7z dan .rar langsung dibuka setelah selesai") },
        )
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(PREF_AUTO_CHEATS, true),
            title = { Text("Unduh cheat otomatis") },
            subtitle = { Text("Daftar cheat diambil saat menu Cheat pertama kali dibuka") },
        )
    }
}

const val PREF_AUTO_CHEATS = "purplepad_auto_cheats"

@Composable
private fun DownloadStatus(info: WorkInfo?) {
    if (info == null) return
    when (info.state) {
        WorkInfo.State.ENQUEUED -> Text("Menunggu…", fontSize = 13.sp, color = PurplePadMuted)
        WorkInfo.State.RUNNING -> {
            val progress = info.progress
            val name = progress.getString(DownloadWork.KEY_NAME) ?: "Membaca link…"
            val done = progress.getLong(DownloadWork.KEY_DONE, 0)
            val total = progress.getLong(DownloadWork.KEY_TOTAL, -1)
            val speed = progress.getLong(DownloadWork.KEY_SPEED, 0)
            val extracting = progress.getBoolean(DownloadWork.KEY_EXTRACTING, false)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1)
                if (extracting) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PurplePadLavender)
                    Text("Mengekstrak…", fontSize = 12.sp, color = PurplePadMuted)
                } else if (total > 0) {
                    LinearProgressIndicator(
                        progress = { (done.toFloat() / total).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = PurplePadLavender,
                    )
                    Text(
                        "${DownloadWork.formatBytes(done)} / ${DownloadWork.formatBytes(total)} · ${DownloadWork.formatBytes(speed)}/s",
                        fontSize = 12.sp,
                        color = PurplePadMuted,
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = PurplePadLavender)
                    if (done > 0) Text(DownloadWork.formatBytes(done), fontSize = 12.sp, color = PurplePadMuted)
                }
            }
        }
        WorkInfo.State.SUCCEEDED ->
            Text(
                "Selesai: ${info.outputData.getString(DownloadWork.KEY_NAME).orEmpty()} (ada di folder PurplePad, library diperbarui)",
                fontSize = 13.sp,
                color = PurplePadLavender,
            )
        WorkInfo.State.FAILED ->
            Text(
                info.outputData.getString(DownloadWork.KEY_ERROR) ?: "Download gagal.",
                fontSize = 13.sp,
                color = Color(0xFFFF8A80),
            )
        WorkInfo.State.CANCELLED -> Text("Download dibatalkan.", fontSize = 13.sp, color = PurplePadMuted)
        WorkInfo.State.BLOCKED -> Unit
    }
}
