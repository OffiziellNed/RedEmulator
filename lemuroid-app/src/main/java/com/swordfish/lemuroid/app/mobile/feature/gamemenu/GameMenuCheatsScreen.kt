package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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

    val configuration = LocalConfiguration.current
    val landscape = configuration.screenWidthDp > configuration.screenHeightDp
    val isTablet = minOf(configuration.screenWidthDp, configuration.screenHeightDp) >= 600
    val columns =
        when {
            landscape && isTablet -> 4
            landscape -> 3
            isTablet -> 2
            else -> 1
        }
    val rowHeight = if (landscape) 44.dp else 52.dp
    val gap = if (landscape) 6.dp else 8.dp
    // Paged instead of scrolled: every page fits the screen. Section titles are left out here.
    val items = cheats.filterNot { it.isHeader }
    var page by remember(items.size) { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(1) }

    fun applyAndClose() {
        val current = PurplePadGamePrefs.enabledCheats(context, game)
        (current + selected).forEach { id ->
            PurplePadGamePrefs.setCheatEnabled(context, game, id, id in selected)
        }
        onApply()
    }

    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = if (landscape) 6.dp else 10.dp)) {
        Text(
            text = stringResource(R.string.purplepad_cheats_warning),
            fontSize = 12.sp,
            color = PurplePadMuted,
            maxLines = if (landscape) 1 else 2,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(gap))

        BoxWithConstraints(
            modifier =
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(pageCount) {
                        var dragged = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragged = 0f },
                            onDragEnd = {
                                if (dragged < -80f && page < pageCount - 1) page++
                                if (dragged > 80f && page > 0) page--
                            },
                        ) { _, amount -> dragged += amount }
                    },
        ) {
            val rows = maxOf(1, ((maxHeight + gap) / (rowHeight + gap)).toInt())
            val perPage = rows * columns
            pageCount = maxOf(1, (items.size + perPage - 1) / perPage)
            if (page >= pageCount) page = pageCount - 1

            when {
                loadState == CheatLoad.LOADING ->
                    Row(
                        modifier = Modifier.align(Alignment.Center),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        CircularProgressIndicator(color = PurplePadLavender, strokeWidth = 2.dp)
                        Text(text = stringResource(R.string.purplepad_cheats_downloading), color = Color.White)
                    }
                items.isEmpty() ->
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        val message =
                            when (loadState) {
                                CheatLoad.ERROR -> R.string.purplepad_cheats_error
                                CheatLoad.NOT_FOUND -> R.string.purplepad_cheats_not_found
                                else -> null
                            }
                        if (message != null) Notice(stringResource(message))
                        OutlinedButton(onClick = { downloadList() }) {
                            Text(text = stringResource(R.string.purplepad_cheats_download), color = PurplePadLavender)
                        }
                    }
                else -> {
                    val pageItems = items.drop(page * perPage).take(perPage)
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        pageItems.chunked(columns).forEach { rowItems ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                rowItems.forEach { cheat ->
                                    Box(modifier = Modifier.weight(1f).height(rowHeight)) {
                                        CheatRow(
                                            cheat = cheat,
                                            checked = cheat.id in selected,
                                            compact = true,
                                            onToggle = {
                                                selected = if (cheat.id in selected) selected - cheat.id else selected + cheat.id
                                            },
                                        )
                                    }
                                }
                                repeat(columns - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(gap))
        val pager: @Composable () -> Unit = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PagerButton(Icons.AutoMirrored.Filled.KeyboardArrowLeft, enabled = page > 0) { page-- }
                Text(
                    text = "${page + 1} / $pageCount",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
                PagerButton(Icons.AutoMirrored.Filled.KeyboardArrowRight, enabled = page < pageCount - 1) { page++ }
            }
        }
        val clearButton: @Composable (Modifier) -> Unit = { modifier ->
            Button(
                onClick = { selected = emptySet() },
                enabled = selectedCount > 0,
                modifier = modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = PurplePadSurfaceHigh,
                        contentColor = Color.White,
                        disabledContainerColor = PurplePadSurfaceHigh,
                        disabledContentColor = PurplePadMuted,
                    ),
            ) { Text(stringResource(R.string.purplepad_cheats_clear), fontWeight = FontWeight.SemiBold, maxLines = 1) }
        }
        val applyButton: @Composable (Modifier) -> Unit = { modifier ->
            Button(
                onClick = { applyAndClose() },
                modifier = modifier.height(48.dp),
                shape = RoundedCornerShape(24.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePadPurple, contentColor = Color.White),
            ) {
                Text(stringResource(R.string.purplepad_cheats_apply, selectedCount), fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
            }
        }
        if (landscape) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pager()
                Spacer(modifier = Modifier.weight(1f))
                clearButton(Modifier)
                applyButton(Modifier.width(200.dp))
            }
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (pageCount > 1) pager()
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    clearButton(Modifier)
                    applyButton(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PagerButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(if (enabled) PurplePadSurfaceHigh else Color.Transparent)
                .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) Color.White else PurplePadMuted)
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
                .fillMaxSize()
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

