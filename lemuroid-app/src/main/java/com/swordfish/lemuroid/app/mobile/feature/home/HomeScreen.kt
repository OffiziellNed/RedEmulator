package com.swordfish.lemuroid.app.mobile.feature.home

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import com.swordfish.lemuroid.lib.library.ScanProgress
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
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

    var launching by remember { mutableStateOf(false) }

    ComposableLifecycle { _, event ->
        if (event == Lifecycle.Event.ON_RESUME) {
            launching = false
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
        onGameClicked = { game ->
            launching = true
            onGameClick(game)
        },
        onGameLongClick = onGameLongClick,
    )

    if (launching) {
        // PurplePad: dark screen and a spinner until the game is up.
        LaunchedEffect(Unit) {
            kotlinx.coroutines.delay(15_000)
            launching = false
        }
        Dialog(
            onDismissRequest = {},
            properties =
                DialogProperties(
                    usePlatformDefaultWidth = false,
                    dismissOnBackPress = false,
                    dismissOnClickOutside = false,
                ),
        ) {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF121212)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = PurplePadLavender, strokeWidth = 3.dp)
            }
        }
    }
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

/** Home filter value that shows every game; any other value is a system id. */
private const val FILTER_ALL = "all"

/** Fixed order of the systems on the home page. */
private val SYSTEM_ORDER =
    listOf(
        SystemID.PSX, SystemID.PSP, SystemID.NES, SystemID.SNES, SystemID.GB,
        SystemID.GBC, SystemID.GBA, SystemID.N64, SystemID.NDS,
    ).map { it.dbname }

/** Short name for badges and filters: PS1, PSP, NES, GBA... */
@Composable
private fun systemLabel(systemId: String): String =
    when (systemId) {
        SystemID.PSX.dbname -> stringResource(R.string.red_filter_ps1)
        SystemID.PSP.dbname -> stringResource(R.string.red_filter_psp)
        else -> {
            val resId = runCatching { GameSystem.findById(systemId).shortTitleResId }.getOrNull()
            if (resId != null) stringResource(resId) else systemId.uppercase()
        }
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

/** PS1 and PSP first, then Nintendo from old to new, then anything else the scan found. */
private fun systemOrder(systemId: String): Int = SYSTEM_ORDER.indexOf(systemId).let { if (it < 0) SYSTEM_ORDER.size else it }

@Composable
private fun HomeContent(
    modifier: Modifier,
    games: List<Game>?,
    scanInProgress: Boolean,
    onScanClicked: () -> Unit,
    onGameClicked: (Game) -> Unit,
    onGameLongClick: (Game) -> Unit,
) {
    var filterName by rememberSaveable { mutableStateOf(FILTER_ALL) }
    val allGames = games.orEmpty()
    // One filter per system that actually has games, in the same order as the sections.
    val counts =
        allGames
            .groupingBy { it.systemId }
            .eachCount()
            .toSortedMap(compareBy<String>({ systemOrder(it) }, { it }))
    val filter = if (filterName in counts) filterName else FILTER_ALL
    val visibleGames = if (filter == FILTER_ALL) allGames else allGames.filter { it.systemId == filter }

    // Rows filled left to right; each cover keeps its own shape, aligned to the top of its row.
    LazyVerticalGrid(
        modifier = modifier.fillMaxSize(),
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
            val percent by ScanProgress.percent.collectAsState()
            ScanHeader(
                gameCount = allGames.size,
                scanInProgress = scanInProgress,
                percent = percent ?: 0,
                onScanClicked = onScanClicked,
            )
        }

        if (allGames.isNotEmpty()) {
            item(key = "filters", span = { GridItemSpan(maxLineSpan) }) {
                FilterRow(
                    selected = filter,
                    total = allGames.size,
                    counts = counts,
                    onSelected = { filterName = it },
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

        // Always grouped by system, each with its own title, in a fixed order.
        visibleGames
            .groupBy { it.systemId }
            .toSortedMap(compareBy<String>({ systemOrder(it) }, { it }))
            .forEach { (systemId, systemGames) ->
                item(key = "section-$systemId", span = { GridItemSpan(maxLineSpan) }) {
                    SectionTitle(title = sectionTitle(systemId), count = systemGames.size)
                }
                gameItems(systemGames, onGameClicked, onGameLongClick)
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

/** Box shape a system's covers usually have (width / height), used until the real cover loads. */
private fun defaultCoverAspect(systemId: String): Float =
    when (systemId) {
        SystemID.PSX.dbname -> 1f
        SystemID.PSP.dbname -> 0.58f
        SystemID.NES.dbname -> 0.73f
        SystemID.SNES.dbname, SystemID.N64.dbname -> 1.4f
        SystemID.GB.dbname, SystemID.GBC.dbname, SystemID.GBA.dbname -> 1f
        SystemID.NDS.dbname -> 1.1f
        else -> 0.75f
    }

/** PurplePad tile: just the cover, in its own shape, rounded; system badge on it, title below. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PurpleGameCard(
    game: Game,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val badge = systemLabel(game.systemId)
    val displayTitle = game.title.replace(REGION_TAGS, "").trim().ifEmpty { game.title }
    var aspect by remember(game.id) { mutableFloatStateOf(defaultCoverAspect(game.systemId)) }

    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .combinedClickable(onClick = onClick, onLongClick = onLongClick),
    ) {
        Box(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(14.dp))
                    .background(PurplePadPurpleDeep),
        ) {
            GameCoverImage(
                modifier = Modifier.fillMaxSize(),
                game = game,
                onAspectRatio = { aspect = it.coerceIn(0.5f, 1.5f) },
                placeholder = { CoverPlaceholder(displayTitle) },
            )
            Text(
                text = badge,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.6.sp,
                color = PurplePadLavenderLight,
                modifier =
                    Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xBF242424))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
            )
            if (game.isFavorite) {
                Box(
                    modifier =
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                            .size(22.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(Color(0xB3242424)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = stringResource(R.string.favorites),
                        tint = PurplePadLavender,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }
        Text(
            text = displayTitle,
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = PurplePadLavenderLight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 6.dp, start = 2.dp, end = 2.dp),
        )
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
    selected: String,
    total: Int,
    counts: Map<String, Int>,
    onSelected: (String) -> Unit,
) {
    // Slides sideways when there are more systems than fit.
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        (listOf(FILTER_ALL) + counts.keys).forEach { f ->
            val label = if (f == FILTER_ALL) stringResource(R.string.red_filter_all) else systemLabel(f)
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
                    text = "$label ${if (f == FILTER_ALL) total else counts[f] ?: 0}",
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
    percent: Int,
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
                    text = if (scanInProgress) "$percent%" else stringResource(R.string.red_home_scan),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        if (scanInProgress) {
            // One indicator only: a bar with the percentage.
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LinearProgressIndicator(
                    progress = { percent / 100f },
                    modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    color = PurplePadLavender,
                    trackColor = Color(0xFF333038),
                )
                Text(
                    text = stringResource(R.string.red_home_scanning) + " $percent%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = PurplePadLavender,
                )
            }
        }
    }
}
