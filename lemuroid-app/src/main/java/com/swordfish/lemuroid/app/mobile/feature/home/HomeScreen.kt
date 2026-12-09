package com.swordfish.lemuroid.app.mobile.feature.home

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.GameCoverImage
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadBackground
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavender
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavenderLight
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadMuted
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurple
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurpleDeep
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadSurface
import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.LemuroidGameCard
import com.swordfish.lemuroid.app.utils.android.ComposableLifecycle
import com.swordfish.lemuroid.common.displayDetailsSettingsScreen
import com.swordfish.lemuroid.lib.library.GameSystem
import com.swordfish.lemuroid.lib.library.SystemID
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.storage.local.AllFilesAccess

/**
 * Red Emulator home: one page with a "Scan phone" button and every game as a cover grid.
 */
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    viewModel: HomeViewModel,
    onGameClick: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenCoreSelection: () -> Unit,
) {
    val context = LocalContext.current
    val applicationContext = context.applicationContext
    val pendingScan = rememberSaveable { mutableStateOf(false) }

    val storagePermissionLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
            if (isGranted) {
                viewModel.scanLibrary(applicationContext)
            } else {
                context.displayDetailsSettingsScreen()
            }
        }

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            viewModel.updatePermissions(applicationContext)
            // Back from the "All files access" screen: start the scan we were waiting for.
            if (pendingScan.value && AllFilesAccess.isGranted(applicationContext)) {
                pendingScan.value = false
                viewModel.scanLibrary(applicationContext)
            }
        }
    }

    val onScanClicked: () -> Unit = {
        when {
            AllFilesAccess.isGranted(applicationContext) -> viewModel.scanLibrary(applicationContext)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                pendingScan.value = true
                openAllFilesAccessSettings(context)
            }
            else -> storagePermissionLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    val state by viewModel.getViewStates().collectAsState(HomeViewModel.UIState())
    val games by viewModel.allGames.collectAsState(initial = null)

    HomeContent(
        modifier = modifier,
        games = games,
        scanInProgress = state.indexInProgress && games != null,
        onScanClicked = onScanClicked,
        onGameClicked = onGameClick,
        onGameLongClick = onGameLongClick,
    )
}

private fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val appSpecific =
        Intent(
            Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
            Uri.parse("package:${context.packageName}"),
        )
    runCatching { context.startActivity(appSpecific) }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) }
}

/** Red Emulator: how the home grid is filtered. */
private enum class GameFilter { ALL, PS1, PSP }

private fun GameFilter.matches(game: Game): Boolean =
    when (this) {
        GameFilter.ALL -> true
        GameFilter.PS1 -> game.systemId == SystemID.PSX.dbname
        GameFilter.PSP -> game.systemId == SystemID.PSP.dbname
    }

@Composable
private fun sectionTitle(systemId: String): String =
    when (systemId) {
        SystemID.PSX.dbname -> stringResource(R.string.red_section_ps1)
        SystemID.PSP.dbname -> stringResource(R.string.red_section_psp)
        else -> {
            // No try/catch around composable calls: resolve the resource id first.
            val titleResId = runCatching { GameSystem.findById(systemId).titleResId }.getOrNull()
            if (titleResId != null) stringResource(titleResId) else systemId
        }
    }

/** PS1 first, then PSP, then anything else the scan found. */
private fun systemOrder(systemId: String): Int =
    when (systemId) {
        SystemID.PSX.dbname -> 0
        SystemID.PSP.dbname -> 1
        else -> 2
    }

@Composable
private fun HomeContent(
    modifier: Modifier,
    games: List<Game>?,
    scanInProgress: Boolean,
    onScanClicked: () -> Unit,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    var filterName by rememberSaveable { mutableStateOf(GameFilter.ALL.name) }
    val filter = GameFilter.valueOf(filterName)
    val allGames = games.orEmpty()
    val visibleGames = allGames.filter { filter.matches(it) }
    val counts =
        GameFilter.entries.associateWith { f -> allGames.count { f.matches(it) } }

    LazyVerticalGrid(
        modifier = modifier.fillMaxSize(),
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            ScanHeader(
                gameCount = allGames.size,
                scanInProgress = scanInProgress,
                onScanClicked = onScanClicked,
            )
        }

        if (allGames.isNotEmpty()) {
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                FilterRow(
                    selected = filter,
                    counts = counts,
                    onSelected = { filterName = it.name },
                )
            }
        }

        if (games != null && games.isEmpty() && !scanInProgress) {
            item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    text = stringResource(R.string.red_home_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 48.dp, start = 16.dp, end = 16.dp),
                )
            }
        }

        if (filter == GameFilter.ALL) {
            // Grouped by system, each with its own title.
            visibleGames
                .groupBy { it.systemId }
                .toSortedMap(compareBy<String>({ systemOrder(it) }, { it }))
                .forEach { (systemId, systemGames) ->
                    item(key = "section-$systemId", span = { GridItemSpan(maxLineSpan) }) {
                        SectionTitle(title = sectionTitle(systemId), count = systemGames.size)
                    }
                    gameItems(systemGames, onGameClicked, onGameLongClick)
                }
        } else {
            gameItems(visibleGames, onGameClicked, onGameLongClick)
        }
    }
}

private fun LazyGridScope.gameItems(
    games: List<Game>,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    items(games, key = { it.id }) { game ->
        PurpleGameCard(
            game = game,
            onClick = { onGameClicked(game) },
            onLongClick = { onGameLongClick(game) },
        )
    }
}

private val REGION_TAGS = Regex("\\s*[(\\[][^)\\]]*[)\\]]")

/** PurplePad card: system strip, 3:4 cover, title in caps. No white borders. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PurpleGameCard(
    game: Game,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val systemLabel =
        when (game.systemId) {
            SystemID.PSX.dbname -> stringResource(R.string.red_filter_ps1)
            SystemID.PSP.dbname -> stringResource(R.string.red_filter_psp)
            else -> {
                val resId = runCatching { GameSystem.findById(game.systemId).shortTitleResId }.getOrNull()
                if (resId != null) stringResource(resId) else game.systemId.uppercase()
            }
        }
    val displayTitle = game.title.replace(REGION_TAGS, "").trim().ifEmpty { game.title }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(PurplePadSurface)
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = systemLabel,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                color = PurplePadLavenderLight,
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(PurplePadPurpleDeep)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (game.isFavorite) {
                Icon(
                    imageVector = Icons.Filled.Star,
                    contentDescription = stringResource(R.string.favorites),
                    tint = PurplePadLavender,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
        GameCoverImage(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(PurplePadPurpleDeep),
            game = game,
            placeholder = { CoverPlaceholder(displayTitle) },
        )
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 40.dp)
                    .padding(6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = displayTitle.uppercase(),
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                textAlign = TextAlign.Center,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CoverPlaceholder(title: String) {
    val initials =
        title.split(' ', '-', ':')
            .filter { it.isNotBlank() && it.first().isLetterOrDigit() }
            .take(3)
            .joinToString("") { it.first().uppercase() }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(PurplePadPurpleDeep),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold,
            color = PurplePadLavender,
        )
    }
}

@Composable
private fun FilterRow(
    selected: GameFilter,
    counts: Map<GameFilter, Int>,
    onSelected: (GameFilter) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GameFilter.entries.forEach { f ->
            val label =
                when (f) {
                    GameFilter.ALL -> stringResource(R.string.red_filter_all)
                    GameFilter.PS1 -> stringResource(R.string.red_filter_ps1)
                    GameFilter.PSP -> stringResource(R.string.red_filter_psp)
                }
            val isSelected = f == selected
            Box(
                modifier =
                    Modifier
                        .height(36.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(if (isSelected) PurplePadLavender else Color(0xFF333038))
                        .clickable { onSelected(f) }
                        .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$label ${counts[f] ?: 0}",
                    fontSize = 13.sp,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isSelected) PurplePadBackground else Color.White,
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(
    title: String,
    count: Int,
) {
    Text(
        text = "$title · $count",
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = PurplePadLavender,
        modifier = Modifier.padding(top = 6.dp, start = 4.dp),
    )
}

@Composable
private fun ScanHeader(
    gameCount: Int,
    scanInProgress: Boolean,
    onScanClicked: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.red_home_game_count, gameCount),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
                Text(
                    text = stringResource(R.string.red_home_scan_hint),
                    fontSize = 12.sp,
                    color = PurplePadMuted,
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Button(
                onClick = onScanClicked,
                enabled = !scanInProgress,
                shape = RoundedCornerShape(22.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PurplePadPurple, contentColor = Color.White),
                modifier = Modifier.height(44.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text =
                        stringResource(
                            if (scanInProgress) R.string.red_home_scanning else R.string.red_home_scan,
                        ),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (scanInProgress) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = PurplePadLavender,
                trackColor = Color(0xFF333038),
            )
        }
    }
}
