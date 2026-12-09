package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Check
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadSurface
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import com.swordfish.lemuroid.app.purplepad.PurplePadGamePrefs
import com.swordfish.lemuroid.lib.library.db.entity.Game
import kotlinx.coroutines.launch

private enum class CheatLoad { IDLE, LOADING, NOT_FOUND, ERROR }

/**
 * PurplePad cheat list: tick the cheats you want, then "Terapkan" saves them,
 * closes the menu and the game resumes with them on.
 */
@Composable
fun GameMenuCheatsScreen(
    game: Game,
    onApply: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var refresh by remember { mutableIntStateOf(0) }
    var loadState by remember { mutableStateOf(CheatLoad.IDLE) }

    val cheats = remember(refresh) { CheatRepository.cachedCheats(context, game) }
    var selected by remember { mutableStateOf(PurplePadGamePrefs.enabledCheats(context, game)) }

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

    val selectableIds = cheats.filterNot { it.isHeader }.map { it.id }.toSet()
    val selectedCount = selected.count { it in selectableIds }

    Column(modifier = Modifier.fillMaxSize()) {
        // Upright: one column. Sideways: several columns so most lists fit without scrolling.
        val configuration = LocalConfiguration.current
        val landscape = configuration.screenWidthDp > configuration.screenHeightDp
        val columns =
            when {
                !landscape -> 1
                minOf(configuration.screenWidthDp, configuration.screenHeightDp) >= 600 -> 4
                else -> 3
            }
        val full: androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

        LazyVerticalGrid(
            columns = GridCells.Fixed(columns),
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(if (landscape) 6.dp else 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = if (landscape) 8.dp else 16.dp),
        ) {
            item(span = full) {
                Notice(stringResource(R.string.purplepad_cheats_warning))
            }

            if (!CheatRepository.isCached(context, game) && loadState != CheatLoad.LOADING) {
                item(span = full) {
                    Box {
                        OutlinedButton(onClick = { downloadList() }) {
                            Text(text = stringResource(R.string.purplepad_cheats_download), color = PurplePadLavender)
                        }
                    }
                }
            }

            when (loadState) {
                CheatLoad.LOADING ->
                    item(span = full) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CircularProgressIndicator(color = PurplePadLavender, strokeWidth = 2.dp, modifier = Modifier.padding(4.dp))
                            Text(text = stringResource(R.string.purplepad_cheats_downloading), color = Color.White)
                        }
                    }
                CheatLoad.NOT_FOUND -> item(span = full) { Notice(stringResource(R.string.purplepad_cheats_not_found)) }
                CheatLoad.ERROR -> item(span = full) { Notice(stringResource(R.string.purplepad_cheats_error)) }
                CheatLoad.IDLE -> Unit
            }

            cheats.forEachIndexed { index, cheat ->
                val showCustomHeader = cheat.isCustom && (index == 0 || !cheats[index - 1].isCustom)
                if (showCustomHeader) {
                    item(key = "custom-header", span = full) { SectionHeader(stringResource(R.string.purplepad_cheats_custom)) }
                }
                if (cheat.isHeader) {
                    item(key = "h$index", span = full) { SectionHeader(cheat.description) }
                } else {
                    item(key = "c$index-${cheat.id}") {
                        CheatRow(
                            cheat = cheat,
                            checked = cheat.id in selected,
                            compact = landscape,
                            onToggle = {
                                selected = if (cheat.id in selected) selected - cheat.id else selected + cheat.id
                            },
                        )
                    }
                }
            }
        }

        // Bottom bar: always visible above the list.
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(PurplePadSurface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Button(
                onClick = { selected = emptySet() },
                enabled = selectedCount > 0,
                modifier = Modifier.height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = PurplePadSurfaceHigh,
                        contentColor = Color.White,
                        disabledContainerColor = PurplePadSurfaceHigh,
                        disabledContentColor = PurplePadMuted,
                    ),
            ) { Text(stringResource(R.string.purplepad_cheats_clear), fontWeight = FontWeight.SemiBold) }
            Button(
                onClick = {
                    // Save exactly the ticked cheats, then close the menu: the game applies them on resume.
                    val current = PurplePadGamePrefs.enabledCheats(context, game)
                    (current + selected).forEach { id ->
                        PurplePadGamePrefs.setCheatEnabled(context, game, id, id in selected)
                    }
                    onApply()
                },
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(26.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePadPurple, contentColor = Color.White),
            ) {
                Text(
                    stringResource(R.string.purplepad_cheats_apply, selectedCount),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }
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
    compact: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = if (compact) 44.dp else 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (checked) Color(0xFF3F3550) else PurplePadSurfaceHigh)
                .clickable(onClick = onToggle)
                .padding(horizontal = if (compact) 10.dp else 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 12.dp),
    ) {
        Box(
            modifier =
                Modifier
                    .size(if (compact) 22.dp else 24.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .then(
                        if (checked) {
                            Modifier.background(PurplePadPurple)
                        } else {
                            Modifier.border(2.dp, Color(0xFF6B6675), RoundedCornerShape(7.dp))
                        },
                    ),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
        }
        Text(
            text = cheat.description,
            fontSize = if (compact) 13.sp else 14.sp,
            maxLines = if (compact) 2 else Int.MAX_VALUE,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            modifier = Modifier.weight(1f),
        )
    }
}

