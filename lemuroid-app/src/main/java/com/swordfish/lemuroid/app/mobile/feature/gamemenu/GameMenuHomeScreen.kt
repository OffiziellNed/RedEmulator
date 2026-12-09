package com.swordfish.lemuroid.app.mobile.feature.gamemenu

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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
