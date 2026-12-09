package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadBackground
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavender
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadMuted
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurple
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadSurfaceHigh
import com.swordfish.lemuroid.app.purplepad.Cheat
import com.swordfish.lemuroid.app.purplepad.CheatRepository
import com.swordfish.lemuroid.app.purplepad.CustomCheat
import com.swordfish.lemuroid.app.purplepad.PurplePadGamePrefs
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.launch

private enum class CheatLoad { IDLE, LOADING, NOT_FOUND, ERROR }

/** PurplePad cheat list: switches per cheat, plus the user's own codes. Applied when the menu closes. */
@Composable
fun GameMenuCheatsScreen(game: Game) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var loadState by remember { mutableStateOf(CheatLoad.IDLE) }
    var showAddDialog by remember { mutableStateOf(false) }

    val cheats = remember(refresh) { CheatRepository.cachedCheats(context, game) }
    var enabled by remember(refresh) { mutableStateOf(PurplePadGamePrefs.enabledCheats(context, game)) }

    fun downloadList() {
        loadState = CheatLoad.LOADING
        scope.launch {
            loadState =
                try {
                    if (CheatRepository.download(context, game)) CheatLoad.IDLE else CheatLoad.NOT_FOUND
                } catch (e: Exception) {
                    CheatLoad.ERROR
                }
            refresh++
        }
    }

    LaunchedEffect(Unit) {
        val auto =
            com.swordfish.lemuroid.lib.preferences.SharedPreferencesHelper.getSharedPreferences(context)
                .getBoolean(com.swordfish.lemuroid.app.mobile.feature.settings.general.PREF_AUTO_CHEATS, true)
        if (auto && !CheatRepository.isCached(context, game)) downloadList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.purplepad_cheats_warning),
                fontSize = 12.sp,
                color = PurplePadMuted,
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showAddDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = PurplePadPurple, contentColor = Color.White),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Text(text = stringResource(R.string.purplepad_cheats_add), modifier = Modifier.padding(start = 6.dp))
                }
                if (!CheatRepository.isCached(context, game) && loadState != CheatLoad.LOADING) {
                    OutlinedButton(onClick = { downloadList() }) {
                        Text(text = stringResource(R.string.purplepad_cheats_download), color = PurplePadLavender)
                    }
                }
            }
        }

        when (loadState) {
            CheatLoad.LOADING ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = PurplePadLavender, strokeWidth = 2.dp, modifier = Modifier.padding(4.dp))
                        Text(text = stringResource(R.string.purplepad_cheats_downloading), color = Color.White)
                    }
                }
            CheatLoad.NOT_FOUND -> item { Notice(stringResource(R.string.purplepad_cheats_not_found)) }
            CheatLoad.ERROR -> item { Notice(stringResource(R.string.purplepad_cheats_error)) }
            CheatLoad.IDLE -> Unit
        }

        itemsIndexed(cheats, key = { index, cheat -> "$index-${cheat.id}" }) { index, cheat ->
            val showCustomHeader = cheat.isCustom && (index == 0 || !cheats[index - 1].isCustom)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showCustomHeader) SectionHeader(stringResource(R.string.purplepad_cheats_custom))
                if (cheat.isHeader) {
                    SectionHeader(cheat.description)
                } else {
                    CheatRow(
                        cheat = cheat,
                        checked = cheat.id in enabled,
                        onCheckedChange = { on ->
                            PurplePadGamePrefs.setCheatEnabled(context, game, cheat.id, on)
                            enabled = PurplePadGamePrefs.enabledCheats(context, game)
                        },
                        onDelete =
                            if (cheat.isCustom) {
                                {
                                    PurplePadGamePrefs.setCheatEnabled(context, game, cheat.id, false)
                                    val remaining =
                                        PurplePadGamePrefs.customCheats(context, game)
                                            .filterNot { it.name == cheat.description && it.code == cheat.code }
                                    PurplePadGamePrefs.setCustomCheats(context, game, remaining)
                                    refresh++
                                }
                            } else {
                                null
                            },
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        AddCheatDialog(
            isPsp = game.systemId == SystemID.PSP.dbname,
            onDismiss = { showAddDialog = false },
            onSave = { name, code ->
                val custom = PurplePadGamePrefs.customCheats(context, game) + CustomCheat(name, code)
                PurplePadGamePrefs.setCustomCheats(context, game, custom)
                PurplePadGamePrefs.setCheatEnabled(context, game, Cheat(name, code, isCustom = true).id, true)
                showAddDialog = false
                refresh++
            },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = PurplePadLavender,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
    )
}

@Composable
private fun Notice(text: String) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = Color.White,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PurplePadSurfaceHigh)
                .padding(12.dp),
    )
}

@Composable
private fun CheatRow(
    cheat: Cheat,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onDelete: (() -> Unit)?,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(PurplePadSurfaceHigh)
                .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = cheat.description,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.purplepad_cheats_delete), tint = PurplePadMuted)
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = PurplePadPurple,
                    uncheckedThumbColor = PurplePadMuted,
                    uncheckedTrackColor = PurplePadBackground,
                ),
        )
    }
}

@Composable
private fun AddCheatDialog(
    isPsp: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.purplepad_cheats_add)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.purplepad_cheats_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text(stringResource(R.string.purplepad_cheats_code)) },
                    placeholder = {
                        Text(
                            stringResource(
                                if (isPsp) R.string.purplepad_cheats_code_hint_psp else R.string.purplepad_cheats_code_hint_psx,
                            ),
                        )
                    },
                    minLines = 3,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && code.isNotBlank(),
                onClick = { onSave(name.trim(), code.trim()) },
            ) { Text(stringResource(R.string.purplepad_save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.purplepad_cancel)) }
        },
    )
}
