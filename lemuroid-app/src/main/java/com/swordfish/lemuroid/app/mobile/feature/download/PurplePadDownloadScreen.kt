package com.swordfish.lemuroid.app.mobile.feature.download

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadBackground
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavender
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavenderLight
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadMuted
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadOutline
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurple
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurpleDeep
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadSurface
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadSurfaceHigh
import com.swordfish.lemuroid.app.purplepad.DownloadQueue
import com.swordfish.lemuroid.app.purplepad.DownloadWork
import com.swordfish.lemuroid.app.purplepad.MediafireBrowserActivity
import com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper

/**
 * PurplePad Download page (opened from the download icon on the home screen).
 * Phone: one column. Tablet / wide screen: link card and options on the left, progress on the right.
 */
@Composable
fun PurplePadDownloadScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val workFlow =
        remember {
            WorkManager.getInstance(context.applicationContext).getWorkInfosForUniqueWorkFlow(DownloadWork.UNIQUE_NAME)
        }
    val infos by workFlow.collectAsState(initial = emptyList())
    val queue by remember { DownloadQueue.flow(context) }.collectAsState()
    val queued = queue.orEmpty()
    val current = infos.firstOrNull { it.state == WorkInfo.State.RUNNING }
    val scheduled = infos.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED }
    LaunchedEffect(queued.size, current != null, scheduled) {
        if (queued.isNotEmpty() && current == null && !scheduled) DownloadWork.ensureRunning(context)
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize().background(PurplePadBackground)) {
        val wide = maxWidth >= 720.dp
        val k = if (wide) 1.15f else 1f
        if (wide) {
            Row(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 36.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    LinkCard(k)
                    OptionsCard(k)
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    ProgressCard(current, queued, k)
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LinkCard(k)
                ProgressCard(current, queued, k)
                OptionsCard(k)
            }
        }
    }
}

@Composable
private fun Card(
    k: Float,
    content: @Composable () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape((18 * k).dp))
                .background(PurplePadSurface)
                .padding((16 * k).dp),
    ) { content() }
}

@Composable
private fun LinkCard(k: Float) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var text by remember { mutableStateOf("") }
    val links = DownloadWork.links(text)

    Card(k) {
        Text("Tempel Link", fontSize = (13 * k).sp, color = PurplePadMuted, modifier = Modifier.padding(bottom = (10 * k).dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2,
            maxLines = 5,
            placeholder = { Text("https://drive.google.com/…", color = PurplePadMuted) },
            shape = RoundedCornerShape((14 * k).dp),
            trailingIcon = {
                IconButton(onClick = {
                    clipboard.getText()?.text?.let { pasted ->
                        text = if (text.isBlank()) pasted.trim() else text.trimEnd() + "\n" + pasted.trim()
                    }
                }) { Icon(Icons.Filled.ContentPaste, contentDescription = "Tempel", tint = PurplePadLavender) }
            },
            colors =
                OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PurplePadLavender,
                    unfocusedBorderColor = PurplePadLavender,
                    cursorColor = PurplePadLavender,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                ),
        )
        Row(modifier = Modifier.padding(top = (10 * k).dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip(Icons.Outlined.Folder, "Drive: langsung diunduh", k)
            Chip(Icons.Outlined.Link, "Mediafire: buka halamannya", k)
        }
        Button(
            enabled = links.isNotEmpty(),
            onClick = {
                // Mediafire pages are opened in the app so the site's own Download button can be used;
                // everything else goes straight into the background queue.
                val (mediafire, others) = links.partition { MediafireBrowserActivity.isMediafirePage(it) }
                if (others.isNotEmpty()) DownloadWork.enqueue(context, others)
                if (mediafire.isNotEmpty()) MediafireBrowserActivity.open(context, mediafire)
                text = ""
            },
            modifier = Modifier.fillMaxWidth().padding(top = (14 * k).dp).height((50 * k).dp),
            shape = RoundedCornerShape((25 * k).dp),
            colors = ButtonDefaults.buttonColors(containerColor = PurplePadPurple, contentColor = Color.White),
        ) {
            Text(
                if (links.size > 1) "Download ${links.size} link" else "Download",
                fontSize = (15 * k).sp,
                fontWeight = FontWeight.ExtraBold,
            )
        }
    }
}

@Composable
private fun Chip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    k: Float,
) {
    Row(
        modifier =
            Modifier
                .clip(RoundedCornerShape((10 * k).dp))
                .background(PurplePadSurfaceHigh)
                .padding(horizontal = (9 * k).dp, vertical = (5 * k).dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(icon, contentDescription = null, tint = PurplePadLavender, modifier = Modifier.size((13 * k).dp))
        Text(label, fontSize = (11 * k).sp, color = PurplePadLavenderLight, maxLines = 1)
    }
}

@Composable
private fun ProgressCard(
    current: WorkInfo?,
    queued: List<String>,
    k: Float,
) {
    val context = LocalContext.current
    Card(k) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "SEDANG DIUNDUH",
                fontSize = (11 * k).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = PurplePadLavender,
                modifier = Modifier.weight(1f),
            )
            if (queued.isNotEmpty()) {
                TextButton(onClick = { DownloadWork.cancel(context) }) {
                    Text("Batalkan semua", color = PurplePadLavender, fontSize = (12 * k).sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        if (queued.isEmpty() && current == null) {
            Text("Belum ada yang diunduh.", fontSize = (13 * k).sp, color = PurplePadMuted, modifier = Modifier.padding(top = 6.dp))
            return@Card
        }

        val progress = current?.progress
        val name = progress?.getString(DownloadWork.KEY_NAME) ?: "Menunggu koneksi internet…"
        val done = progress?.getLong(DownloadWork.KEY_DONE, 0) ?: 0
        val total = progress?.getLong(DownloadWork.KEY_TOTAL, -1) ?: -1
        val speed = progress?.getLong(DownloadWork.KEY_SPEED, 0) ?: 0
        val index = progress?.getInt(DownloadWork.KEY_INDEX, 0) ?: 0
        val count = progress?.getInt(DownloadWork.KEY_COUNT, 0) ?: 0
        val extracting = progress?.getBoolean(DownloadWork.KEY_EXTRACTING, false) ?: false
        val title = DownloadWork.displayName(queued.firstOrNull())
        val percent = if (total > 0) (done * 100 / total).toInt() else null

        Row(modifier = Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((10 * k).dp)) {
            Box(
                modifier = Modifier.size((40 * k).dp).clip(RoundedCornerShape((12 * k).dp)).background(PurplePadPurpleDeep),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Outlined.Folder, contentDescription = null, tint = PurplePadLavenderLight, modifier = Modifier.size((20 * k).dp)) }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontSize = (14 * k).sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (count > 1) "File $index dari $count · $name" else name,
                    fontSize = (12 * k).sp,
                    color = PurplePadMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (percent != null && !extracting) {
                Text("$percent%", fontSize = (16 * k).sp, fontWeight = FontWeight.ExtraBold, color = PurplePadLavender)
            }
        }
        val barModifier = Modifier.fillMaxWidth().padding(top = (12 * k).dp).height((6 * k).dp).clip(RoundedCornerShape(3.dp))
        if (percent != null && !extracting) {
            LinearProgressIndicator(progress = { percent / 100f }, modifier = barModifier, color = PurplePadLavender, trackColor = PurplePadBackground)
            Text(
                "${DownloadWork.formatBytes(done)} / ${DownloadWork.formatBytes(total)} · ${DownloadWork.formatBytes(speed)}/s",
                fontSize = (11 * k).sp,
                color = PurplePadMuted,
                modifier = Modifier.padding(top = 6.dp),
            )
        } else {
            LinearProgressIndicator(modifier = barModifier, color = PurplePadLavender, trackColor = PurplePadBackground)
            if (extracting) Text("Mengekstrak…", fontSize = (11 * k).sp, color = PurplePadMuted, modifier = Modifier.padding(top = 6.dp))
        }

        val waiting = queued.size - 1
        Box(modifier = Modifier.fillMaxWidth().padding(top = (12 * k).dp).height(1.dp).background(PurplePadOutline))
        Text(
            (if (waiting > 0) "$waiting link menunggu di antrean · " else "") + "kalau sinyal putus, lanjut sendiri",
            fontSize = (12 * k).sp,
            color = PurplePadMuted,
            modifier = Modifier.padding(top = (10 * k).dp),
        )
    }
}

@Composable
private fun OptionsCard(k: Float) {
    val context = LocalContext.current
    val prefs = remember { SharedPreferencesHelper.getSharedPreferences(context) }
    var extract by remember { mutableStateOf(prefs.getBoolean(DownloadWork.PREF_AUTO_EXTRACT, true)) }
    Card(k) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Ekstrak arsip otomatis", fontSize = (14 * k).sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                Text(".zip, .7z, .rar dibuka setelah selesai", fontSize = (11.5f * k).sp, color = PurplePadMuted)
            }
            Switch(
                checked = extract,
                onCheckedChange = {
                    extract = it
                    prefs.edit().putBoolean(DownloadWork.PREF_AUTO_EXTRACT, it).apply()
                },
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = PurplePadPurple,
                        uncheckedThumbColor = PurplePadMuted,
                        uncheckedTrackColor = PurplePadBackground,
                    ),
            )
        }
        Box(modifier = Modifier.fillMaxWidth().padding(top = (12 * k).dp).height(1.dp).background(PurplePadOutline))
        Row(modifier = Modifier.padding(top = (10 * k).dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Folder, contentDescription = null, tint = PurplePadLavender, modifier = Modifier.size((14 * k).dp))
            Text("Disimpan di /PurplePad lalu langsung masuk daftar game", fontSize = (12 * k).sp, color = PurplePadMuted)
        }
    }
}
