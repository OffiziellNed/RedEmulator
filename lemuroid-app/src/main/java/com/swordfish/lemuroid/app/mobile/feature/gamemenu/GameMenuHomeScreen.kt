package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import com.swordfish.lemuroid.app.purplepad.PurplePadGameApplier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.style.TextOverflow
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurple
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadPurpleDeep
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavenderLight
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.alorma.compose.settings.storage.memory.rememberMemoryBooleanSettingState
import com.alorma.compose.settings.storage.memory.rememberMemoryIntSettingState
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.tilt.TiltConfigurationMenuEntry
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadBackground
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavender
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadMuted
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadSurfaceHigh
import com.swordfish.lemuroid.app.purplepad.CheatRepository
import com.swordfish.lemuroid.app.purplepad.PurplePadGamePrefs
import com.swordfish.lemuroid.app.purplepad.ScreenMode
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsList
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsMenuLink
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import kotlin.reflect.KFunction1

/** PurplePad in-game menu: quick actions, screen mode, then the rest as a list. */
@Composable
fun GameMenuHomeScreen(
    navController: NavController,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    onResult: KFunction1<Intent.() -> Unit, Unit>,
) {
    val context = LocalContext.current
    val game = gameMenuRequest.game

    val configuration = LocalConfiguration.current
    if (configuration.screenWidthDp > configuration.screenHeightDp) {
        GameMenuHomeLandscape(navController, gameMenuRequest, onResult)
        return
    }

    Column(
        modifier =
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Quick actions
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (gameMenuRequest.coreConfig.statesSupported) {
                QuickAction(
                    modifier = Modifier.weight(1f),
                    icon = R.drawable.ic_menu_save,
                    label = stringResource(R.string.game_menu_save),
                ) { navController.navigateToRoute(GameMenuRoute.SAVE) }
                QuickAction(
                    modifier = Modifier.weight(1f),
                    icon = R.drawable.ic_menu_load,
                    label = stringResource(R.string.game_menu_load),
                ) { navController.navigateToRoute(GameMenuRoute.LOAD) }
            }
            QuickAction(
                modifier = Modifier.weight(1f),
                icon = R.drawable.ic_menu_restart,
                label = stringResource(R.string.game_menu_restart),
            ) { onResult { putExtra(GameMenuContract.RESULT_RESET, true) } }
            QuickAction(
                modifier = Modifier.weight(1f),
                icon = R.drawable.ic_menu_quit,
                label = stringResource(R.string.game_menu_quit),
                background = Color(0xFF4A2F3A),
                contentColor = Color(0xFFFFD6DF),
            ) { onResult { putExtra(GameMenuContract.RESULT_QUIT, true) } }
        }

        // Screen mode
        var screenMode by remember { mutableStateOf(PurplePadGamePrefs.screenMode(context, game)) }
        if (PurplePadGameApplier.supportsScreenModes(game)) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.purplepad_screen).uppercase(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
                color = PurplePadLavender,
            )
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(PurplePadBackground)
                        .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    ScreenMode.ORIGINAL to R.string.purplepad_screen_original,
                    ScreenMode.WIDESCREEN to R.string.purplepad_screen_widescreen,
                    ScreenMode.FULLSCREEN to R.string.purplepad_screen_fullscreen,
                ).forEach { (mode, label) ->
                    val selected = mode == screenMode
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (selected) PurplePadLavender else Color.Transparent)
                                .clickable {
                                    screenMode = mode
                                    PurplePadGamePrefs.setScreenMode(context, game, mode)
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(label),
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (selected) PurplePadBackground else Color.White,
                        )
                    }
                }
            }
            Text(
                text =
                    stringResource(
                        when (screenMode) {
                            ScreenMode.ORIGINAL -> R.string.purplepad_screen_hint_original
                            ScreenMode.WIDESCREEN -> R.string.purplepad_screen_hint_widescreen
                            ScreenMode.FULLSCREEN -> R.string.purplepad_screen_hint_fullscreen
                        },
                    ),
                fontSize = 12.sp,
                color = PurplePadMuted,
            )
        }

        Column {
            if (CheatRepository.supports(game)) {
                val activeCheats = remember { PurplePadGamePrefs.enabledCheats(context, game).size }
                LemuroidSettingsMenuLink(
                    title = { Text(text = stringResource(R.string.purplepad_cheats)) },
                    icon = { Icon(Icons.Filled.Star, contentDescription = null, tint = PurplePadLavender) },
                    subtitle =
                        if (activeCheats > 0) {
                            { Text(text = stringResource(R.string.purplepad_cheats_active, activeCheats)) }
                        } else {
                            null
                        },
                    onClick = { navController.navigateToRoute(GameMenuRoute.CHEATS) },
                )
            }

            if (gameMenuRequest.fastForwardSupported) {
                LemuroidSettingsSwitch(
                    title = { Text(text = stringResource(id = R.string.game_menu_fast_forward)) },
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_menu_fast_forward),
                            contentDescription = stringResource(id = R.string.game_menu_fast_forward),
                        )
                    },
                    state = rememberMemoryBooleanSettingState(gameMenuRequest.fastForwardEnabled),
                    onCheckedChange = {
                        onResult { putExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD, it) }
                    },
                )
            }

            LemuroidSettingsSwitch(
                title = { Text(text = stringResource(id = R.string.game_menu_mute_audio)) },
                icon = {
                    Icon(
                        painterResource(R.drawable.ic_menu_mute),
                        contentDescription = stringResource(id = R.string.game_menu_mute_audio),
                    )
                },
                state = rememberMemoryBooleanSettingState(!gameMenuRequest.audioEnabled),
                onCheckedChange = {
                    onResult { putExtra(GameMenuContract.RESULT_ENABLE_AUDIO, !it) }
                },
            )

            if (gameMenuRequest.numDisks > 1) {
                LemuroidSettingsList(
                    title = { Text(text = stringResource(id = R.string.game_menu_change_disk_button)) },
                    items = (1..gameMenuRequest.numDisks).map { stringResource(R.string.game_menu_change_disk_disk, it) },
                    useSelectedValueAsSubtitle = false,
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_menu_disk),
                            contentDescription = stringResource(id = R.string.game_menu_change_disk_button),
                        )
                    },
                    state = rememberMemoryIntSettingState(gameMenuRequest.currentDisk),
                    onItemSelected = { index, _ ->
                        onResult { putExtra(GameMenuContract.RESULT_CHANGE_DISK, index) }
                    },
                )
            }

            LemuroidSettingsMenuLink(
                title = { Text(text = stringResource(id = R.string.game_menu_edit_touch_controls)) },
                icon = {
                    Icon(
                        painterResource(R.drawable.ic_menu_controls),
                        contentDescription = stringResource(id = R.string.game_menu_edit_touch_controls),
                    )
                },
                onClick = {
                    onResult { putExtra(GameMenuContract.RESULT_EDIT_TOUCH_CONTROLS, true) }
                },
            )

            if (gameMenuRequest.advancedCoreOptions.isNotEmpty() || gameMenuRequest.coreOptions.isNotEmpty()) {
                LemuroidSettingsMenuLink(
                    title = { Text(text = stringResource(id = R.string.game_menu_settings)) },
                    icon = {
                        Icon(
                            painterResource(R.drawable.ic_menu_settings),
                            contentDescription = stringResource(id = R.string.game_menu_settings),
                        )
                    },
                    onClick = { navController.navigateToRoute(GameMenuRoute.OPTIONS) },
                )
            }

            if (gameMenuRequest.allTiltConfigurations.isNotEmpty()) {
                val tiltConfigurationEntries =
                    gameMenuRequest.allTiltConfigurations
                        .map { TiltConfigurationMenuEntry.fromTiltConfiguration(it) }

                val selectedIndex =
                    gameMenuRequest.allTiltConfigurations
                        .indexOf(gameMenuRequest.currentTiltConfiguration)

                LemuroidSettingsList(
                    title = { Text(text = stringResource(id = R.string.game_menu_tilt_sensor)) },
                    items = tiltConfigurationEntries.map { stringResource(it.descriptionId) },
                    useSelectedValueAsSubtitle = false,
                    icon = {
                        Icon(
                            imageVector = Icons.Default.Sensors,
                            contentDescription = stringResource(id = R.string.game_menu_tilt_sensor),
                        )
                    },
                    state = rememberMemoryIntSettingState(selectedIndex),
                    onItemSelected = { index, _ ->
                        onResult {
                            putExtra(
                                GameMenuContract.RESULT_CHANGE_TILT_CONFIG,
                                tiltConfigurationEntries[index].configuration,
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickAction(
    modifier: Modifier = Modifier,
    icon: Int,
    label: String,
    background: Color = PurplePadSurfaceHigh,
    contentColor: Color = Color.White,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            modifier
                .height(68.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(background)
                .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (contentColor == Color.White) PurplePadLavender else contentColor,
            modifier = Modifier.size(22.dp),
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(text = label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = contentColor)
    }
}

/**
 * PurplePad, phone or tablet held sideways: three columns, nothing to scroll.
 * Left: game, then Simpan/Muat/Restart/Keluar filling the rest. Middle: screen mode and play options.
 * Right: everything else.
 */
@Composable
private fun GameMenuHomeLandscape(
    navController: NavController,
    gameMenuRequest: GameMenuActivity.GameMenuRequest,
    onResult: KFunction1<Intent.() -> Unit, Unit>,
) {
    val context = LocalContext.current
    val game = gameMenuRequest.game
    val configuration = LocalConfiguration.current
    val isTablet = minOf(configuration.screenWidthDp, configuration.screenHeightDp) >= 600
    val k = if (isTablet) 1.25f else 1f
    val rowHeight = (46 * k).dp
    val gap = (8 * k).dp
    val leftWidth = (configuration.screenWidthDp * 0.28f).coerceIn(170f, 300f).dp

    val systemLabel =
        when (game.systemId) {
            com.swordfish.lemuroid.lib.library.SystemID.PSX.dbname -> "PS1"
            com.swordfish.lemuroid.lib.library.SystemID.PSP.dbname -> "PSP"
            else -> game.systemId.uppercase()
        }
    val title = game.title.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").trim().ifEmpty { game.title }

    // Fixed height from the longest column, so the quick actions fill the left side exactly.
    val middleCount =
        1 + (if (PurplePadGameApplier.supportsScreenModes(game)) 1 else 0) + (if (CheatRepository.supports(game)) 1 else 0) + (if (gameMenuRequest.fastForwardSupported) 1 else 0)
    val rightCount =
        1 +
            (if (gameMenuRequest.numDisks > 1) 1 else 0) +
            (if (gameMenuRequest.advancedCoreOptions.isNotEmpty() || gameMenuRequest.coreOptions.isNotEmpty()) 1 else 0) +
            (if (gameMenuRequest.allTiltConfigurations.isNotEmpty()) 1 else 0)
    val rows = maxOf(middleCount, rightCount, 3)
    val labelHeight = (16 * k).dp
    val columnHeight = labelHeight + (rowHeight + gap) * rows

    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = (16 * k).dp, vertical = (14 * k).dp)
                .height(columnHeight),
        horizontalArrangement = Arrangement.spacedBy((16 * k).dp),
    ) {
        // ---- Left: game + quick actions
        Column(
            modifier = Modifier.width(leftWidth).fillMaxHeight(),
            verticalArrangement = Arrangement.spacedBy((10 * k).dp),
        ) {
            Column {
                Text(
                    text = title,
                    fontSize = (16 * k).sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier.padding(top = (5 * k).dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = systemLabel,
                        fontSize = (10 * k).sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.6.sp,
                        color = PurplePadLavenderLight,
                        modifier =
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(PurplePadPurpleDeep)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(text = stringResource(R.string.purplepad_paused), fontSize = (12 * k).sp, color = PurplePadMuted)
                }
            }

            val actions =
                buildList {
                    if (gameMenuRequest.coreConfig.statesSupported) {
                        add(LandscapeActionSpec(R.drawable.ic_menu_save, R.string.game_menu_save, false) { navController.navigateToRoute(GameMenuRoute.SAVE) })
                        add(LandscapeActionSpec(R.drawable.ic_menu_load, R.string.game_menu_load, false) { navController.navigateToRoute(GameMenuRoute.LOAD) })
                    }
                    add(LandscapeActionSpec(R.drawable.ic_menu_restart, R.string.game_menu_restart, false) { onResult { putExtra(GameMenuContract.RESULT_RESET, true) } })
                    add(LandscapeActionSpec(R.drawable.ic_menu_quit, R.string.game_menu_quit, true) { onResult { putExtra(GameMenuContract.RESULT_QUIT, true) } })
                }
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                actions.chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(gap),
                    ) {
                        pair.forEach { action ->
                            LandscapeAction(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                spec = action,
                                scale = k,
                            )
                        }
                    }
                }
            }
        }

        // ---- Middle: screen mode, cheats, fast forward, mute
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            SectionLabel(if (PurplePadGameApplier.supportsScreenModes(game)) stringResource(R.string.purplepad_section_screen) else "GAME", k)
            var screenMode by remember { mutableStateOf(PurplePadGamePrefs.screenMode(context, game)) }
            if (PurplePadGameApplier.supportsScreenModes(game)) Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .clip(RoundedCornerShape((12 * k).dp))
                        .background(PurplePadBackground)
                        .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(
                    ScreenMode.ORIGINAL to R.string.purplepad_screen_original,
                    ScreenMode.WIDESCREEN to R.string.purplepad_screen_widescreen,
                    ScreenMode.FULLSCREEN to R.string.purplepad_screen_fullscreen,
                ).forEach { (mode, label) ->
                    val selected = mode == screenMode
                    Box(
                        modifier =
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape((10 * k).dp))
                                .background(if (selected) PurplePadPurple else Color.Transparent)
                                .clickable {
                                    screenMode = mode
                                    PurplePadGamePrefs.setScreenMode(context, game, mode)
                                },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(label),
                            fontSize = (12 * k).sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (CheatRepository.supports(game)) {
                val activeCheats = remember { PurplePadGamePrefs.enabledCheats(context, game).size }
                MenuRow(
                    icon = { Icon(Icons.Filled.Star, null, tint = PurplePadLavender, modifier = Modifier.size((19 * k).dp)) },
                    label = stringResource(R.string.purplepad_cheats),
                    height = rowHeight,
                    scale = k,
                    trailing = {
                        if (activeCheats > 0) {
                            Text(
                                text = stringResource(R.string.purplepad_cheats_active, activeCheats),
                                fontSize = (11 * k).sp,
                                color = PurplePadLavenderLight,
                                modifier =
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(PurplePadPurpleDeep)
                                        .padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                        Chevron(k)
                    },
                    onClick = { navController.navigateToRoute(GameMenuRoute.CHEATS) },
                )
            }
            if (gameMenuRequest.fastForwardSupported) {
                var on by remember { mutableStateOf(gameMenuRequest.fastForwardEnabled) }
                ToggleRow(R.drawable.ic_menu_fast_forward, stringResource(R.string.game_menu_fast_forward), on, rowHeight, k) {
                    on = it
                    onResult { putExtra(GameMenuContract.RESULT_ENABLE_FAST_FORWARD, it) }
                }
            }
            var muted by remember { mutableStateOf(!gameMenuRequest.audioEnabled) }
            ToggleRow(R.drawable.ic_menu_mute, stringResource(R.string.game_menu_mute_audio), muted, rowHeight, k) {
                muted = it
                onResult { putExtra(GameMenuContract.RESULT_ENABLE_AUDIO, !it) }
            }
        }

        // ---- Right: the rest
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            SectionLabel(stringResource(R.string.purplepad_section_more), k)
            if (gameMenuRequest.numDisks > 1) {
                var open by remember { mutableStateOf(false) }
                Box {
                    MenuRow(
                        icon = { Icon(painterResource(R.drawable.ic_menu_disk), null, tint = PurplePadLavender, modifier = Modifier.size((19 * k).dp)) },
                        label = stringResource(R.string.game_menu_change_disk_button),
                        height = rowHeight,
                        scale = k,
                        trailing = { Chevron(k) },
                        onClick = { open = true },
                    )
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        (0 until gameMenuRequest.numDisks).forEach { index ->
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.game_menu_change_disk_disk, index + 1)) },
                                onClick = {
                                    open = false
                                    onResult { putExtra(GameMenuContract.RESULT_CHANGE_DISK, index) }
                                },
                            )
                        }
                    }
                }
            }
            MenuRow(
                icon = { Icon(painterResource(R.drawable.ic_menu_controls), null, tint = PurplePadLavender, modifier = Modifier.size((19 * k).dp)) },
                label = stringResource(R.string.game_menu_edit_touch_controls),
                height = rowHeight,
                scale = k,
                trailing = { Chevron(k) },
                onClick = { onResult { putExtra(GameMenuContract.RESULT_EDIT_TOUCH_CONTROLS, true) } },
            )
            if (gameMenuRequest.advancedCoreOptions.isNotEmpty() || gameMenuRequest.coreOptions.isNotEmpty()) {
                MenuRow(
                    icon = { Icon(painterResource(R.drawable.ic_menu_settings), null, tint = PurplePadLavender, modifier = Modifier.size((19 * k).dp)) },
                    label = stringResource(R.string.game_menu_settings),
                    height = rowHeight,
                    scale = k,
                    trailing = { Chevron(k) },
                    onClick = { navController.navigateToRoute(GameMenuRoute.OPTIONS) },
                )
            }
            if (gameMenuRequest.allTiltConfigurations.isNotEmpty()) {
                val entries = gameMenuRequest.allTiltConfigurations.map { TiltConfigurationMenuEntry.fromTiltConfiguration(it) }
                var open by remember { mutableStateOf(false) }
                Box {
                    MenuRow(
                        icon = { Icon(Icons.Default.Sensors, null, tint = PurplePadLavender, modifier = Modifier.size((19 * k).dp)) },
                        label = stringResource(R.string.game_menu_tilt_sensor),
                        height = rowHeight,
                        scale = k,
                        trailing = { Chevron(k) },
                        onClick = { open = true },
                    )
                    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                        entries.forEach { entry ->
                            DropdownMenuItem(
                                text = { Text(stringResource(entry.descriptionId)) },
                                onClick = {
                                    open = false
                                    onResult { putExtra(GameMenuContract.RESULT_CHANGE_TILT_CONFIG, entry.configuration) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

private class LandscapeActionSpec(
    val icon: Int,
    val label: Int,
    val danger: Boolean,
    val onClick: () -> Unit,
)

@Composable
private fun LandscapeAction(
    modifier: Modifier,
    spec: LandscapeActionSpec,
    scale: Float,
) {
    val content = if (spec.danger) Color(0xFFFF9A9A) else Color.White
    Column(
        modifier =
            modifier
                .clip(RoundedCornerShape((14 * scale).dp))
                .background(if (spec.danger) Color(0xFF4A2F35) else PurplePadSurfaceHigh)
                .clickable(onClick = spec.onClick)
                .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painter = painterResource(spec.icon),
            contentDescription = null,
            tint = if (spec.danger) content else PurplePadLavender,
            modifier = Modifier.size((21 * scale).dp),
        )
        Spacer(modifier = Modifier.height((5 * scale).dp))
        Text(text = stringResource(spec.label), fontSize = (12.5f * scale).sp, fontWeight = FontWeight.SemiBold, color = content, maxLines = 1)
    }
}

@Composable
private fun SectionLabel(
    text: String,
    scale: Float,
) {
    Text(
        text = text,
        modifier = Modifier.height((16 * scale).dp),
        fontSize = (11 * scale).sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = PurplePadLavender,
    )
}

@Composable
private fun Chevron(scale: Float) {
    Icon(
        Icons.AutoMirrored.Filled.KeyboardArrowRight,
        contentDescription = null,
        tint = PurplePadMuted,
        modifier = Modifier.size((20 * scale).dp),
    )
}

@Composable
private fun MenuRow(
    icon: @Composable () -> Unit,
    label: String,
    height: androidx.compose.ui.unit.Dp,
    scale: Float,
    trailing: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape((12 * scale).dp))
                .background(PurplePadSurfaceHigh)
                .clickable(onClick = onClick)
                .padding(horizontal = (12 * scale).dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy((10 * scale).dp),
    ) {
        icon()
        Text(
            text = label,
            fontSize = (14 * scale).sp,
            fontWeight = FontWeight.SemiBold,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        trailing()
    }
}

@Composable
private fun ToggleRow(
    icon: Int,
    label: String,
    checked: Boolean,
    height: androidx.compose.ui.unit.Dp,
    scale: Float,
    onChange: (Boolean) -> Unit,
) {
    MenuRow(
        icon = { Icon(painterResource(icon), null, tint = PurplePadLavender, modifier = Modifier.size((19 * scale).dp)) },
        label = label,
        height = height,
        scale = scale,
        trailing = {
            Switch(
                checked = checked,
                onCheckedChange = onChange,
                modifier = Modifier.scale(0.8f * scale),
                colors =
                    SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = PurplePadPurple,
                        uncheckedThumbColor = PurplePadMuted,
                        uncheckedTrackColor = PurplePadBackground,
                        uncheckedBorderColor = Color.Transparent,
                    ),
            )
        },
        onClick = { onChange(!checked) },
    )
}
