@file:Suppress("UNUSED", "INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package com.swordfish.lemuroid.app.mobile.feature.gamemenu

import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadBackground
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadLavender
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadOutline
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.PurplePadSurface
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.swordfish.lemuroid.R
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.GameMenuCoreOptionsScreen
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.coreoptions.GameMenuCoreOptionsViewModel
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.states.GameMenuStatesScreen
import com.swordfish.lemuroid.app.mobile.feature.gamemenu.states.GameMenuStatesViewModel
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppTheme
import com.swordfish.lemuroid.app.mobile.shared.compose.ui.AppThemeType
import com.swordfish.lemuroid.app.utils.android.settings.indexPreferenceState
import com.swordfish.lemuroid.app.utils.android.stringListResource
import com.swordfish.lemuroid.app.shared.GameMenuContract
import com.swordfish.lemuroid.app.shared.coreoptions.LemuroidCoreOption
import com.swordfish.lemuroid.app.shared.input.InputDeviceManager
import com.swordfish.lemuroid.common.kotlin.serializable
import com.swordfish.lemuroid.lib.android.RetrogradeComponentActivity
import com.swordfish.lemuroid.lib.library.SystemCoreConfig
import com.swordfish.lemuroid.lib.library.db.entity.Game
import com.swordfish.lemuroid.lib.saves.StatesManager
import com.swordfish.lemuroid.lib.saves.StatesPreviewManager
import com.swordfish.touchinput.radial.sensors.TiltConfiguration
import java.security.InvalidParameterException
import javax.inject.Inject

class GameMenuActivity : RetrogradeComponentActivity() {
    @Inject
    lateinit var inputDeviceManager: InputDeviceManager

    @Inject
    lateinit var statesManager: StatesManager

    @Inject
    lateinit var statesPreviewManager: StatesPreviewManager

    data class GameMenuRequest(
        val coreOptions: List<LemuroidCoreOption>,
        val advancedCoreOptions: List<LemuroidCoreOption>,
        val game: Game,
        val coreConfig: SystemCoreConfig,
        val audioEnabled: Boolean,
        val fastForwardSupported: Boolean,
        val fastForwardEnabled: Boolean,
        val numDisks: Int,
        val currentDisk: Int,
        val currentTiltConfiguration: TiltConfiguration,
        val allTiltConfigurations: List<TiltConfiguration>,
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            SystemBarStyle.dark(Color.TRANSPARENT),
            SystemBarStyle.dark(Color.TRANSPARENT),
        )

        // PurplePad: hide the status/navigation bars like the game does, so the menu is centred on the full screen.
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }

        val extras = intent.extras

        val gameMenuRequest =
            GameMenuRequest(
                coreOptions =
                    intent.serializable<Array<LemuroidCoreOption>>(GameMenuContract.EXTRA_CORE_OPTIONS)
                        ?.toList()
                        ?: throw InvalidParameterException("Missing EXTRA_CORE_OPTIONS"),
                advancedCoreOptions =
                    intent.serializable<Array<LemuroidCoreOption>>(GameMenuContract.EXTRA_ADVANCED_CORE_OPTIONS)
                        ?.toList()
                        ?: throw InvalidParameterException("Missing EXTRA_ADVANCED_CORE_OPTIONS"),
                game =
                    intent.serializable<Game>(GameMenuContract.EXTRA_GAME)
                        ?: throw InvalidParameterException("Missing EXTRA_GAME"),
                coreConfig =
                    intent.serializable<SystemCoreConfig>(GameMenuContract.EXTRA_SYSTEM_CORE_CONFIG)
                        ?: throw InvalidParameterException("Missing EXTRA_SYSTEM_CORE_CONFIG"),
                audioEnabled =
                    extras?.getBoolean(GameMenuContract.EXTRA_AUDIO_ENABLED, false) ?: false,
                fastForwardSupported =
                    extras?.getBoolean(GameMenuContract.EXTRA_FAST_FORWARD_SUPPORTED, false) ?: false,
                fastForwardEnabled =
                    extras?.getBoolean(GameMenuContract.EXTRA_FAST_FORWARD, false) ?: false,
                numDisks =
                    extras?.getInt(GameMenuContract.EXTRA_DISKS, 0) ?: 0,
                currentDisk =
                    extras?.getInt(GameMenuContract.EXTRA_CURRENT_DISK, 0) ?: 0,
                currentTiltConfiguration =
                    intent.serializable<TiltConfiguration>(GameMenuContract.EXTRA_CURRENT_TILT_CONFIG)
                        ?: TiltConfiguration.Disabled,
                allTiltConfigurations =
                    intent.serializable<Array<TiltConfiguration>>(GameMenuContract.EXTRA_TILT_ALL_CONFIGS)
                        ?.toList()
                        ?: emptyList(),
            )

        setContent {
            GameMenuScreen(gameMenuRequest)
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Composable
    private fun GameMenuScreen(gameMenuRequest: GameMenuRequest) {
        val themeValues = stringListResource(R.array.theme_selection_values)
        val themeSelection = indexPreferenceState(R.string.pref_key_theme_selection, "nothing", themeValues).value
        val themeType = AppThemeType.fromString(themeValues.getOrNull(themeSelection))

        AppTheme(themeType = themeType) {
            val navController = rememberNavController()
            val navBackStackEntry = navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry.value?.destination

            val currentRoute =
                currentDestination?.route
                    ?.let { GameMenuRoute.findByRoute(it) }
                    ?: GameMenuRoute.HOME

            SideMenu(
                homePanel = currentRoute == GameMenuRoute.HOME,
                onClose = { onResult { } },
                topBar = {
                TopAppBar(
                        title = {
                            // PurplePad: the menu's home shows which game is paused.
                            val title =
                                if (currentRoute == GameMenuRoute.HOME) {
                                    gameMenuRequest.game.title.replace(Regex("\\s*[(\\[][^)\\]]*[)\\]]"), "").trim()
                                } else {
                                    stringResource(currentRoute.titleId)
                                }
                            Text(text = title, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        },
                        windowInsets = WindowInsets(0.dp),
                        colors =
                            TopAppBarDefaults.topAppBarColors(
                                containerColor = androidx.compose.ui.graphics.Color.Transparent,
                            ),
                        navigationIcon = {
                            AnimatedContent(targetState = currentRoute.canGoBack(), label = "Back") { canGoBack ->
                                if (canGoBack) {
                                    IconButton(onClick = { navController.popBackStack() }) {
                                        Icon(
                                            Icons.AutoMirrored.Filled.ArrowBack,
                                            stringResource(R.string.back),
                                        )
                                    }
                                } else {
                                    IconButton(onClick = { onResult { } }) {
                                        Icon(
                                            Icons.Filled.Close,
                                            stringResource(R.string.close),
                                        )
                                    }
                                }
                            }
                        },
                    )
                    Divider(modifier = Modifier.fillMaxWidth())
                },
            ) { navModifier ->
                NavHost(
                    modifier = navModifier,
                    navController = navController,
                    startDestination = GameMenuRoute.HOME.route,
                    enterTransition = { fadeIn() },
                    exitTransition = { fadeOut() },
                ) {
                    composable(GameMenuRoute.HOME) {
                        GameMenuHomeScreen(navController, gameMenuRequest, ::onResult)
                    }
                    composable(GameMenuRoute.SAVE) {
                        GameMenuStatesScreen(
                            viewModel(
                                factory =
                                    GameMenuStatesViewModel.Factory(
                                        application,
                                        gameMenuRequest,
                                        statesManager,
                                        false,
                                        statesPreviewManager,
                                    ),
                            ),
                            onStateClicked = {
                                onResult { putExtra(GameMenuContract.RESULT_SAVE, it) }
                            },
                        )
                    }
                    composable(GameMenuRoute.LOAD) {
                        GameMenuStatesScreen(
                            viewModel(
                                factory =
                                    GameMenuStatesViewModel.Factory(
                                        application,
                                        gameMenuRequest,
                                        statesManager,
                                        true,
                                        statesPreviewManager,
                                    ),
                            ),
                            onStateClicked = {
                                onResult { putExtra(GameMenuContract.RESULT_LOAD, it) }
                            },
                        )
                    }
                    composable(GameMenuRoute.CHEATS) {
                        GameMenuCheatsScreen(
                            gameMenuRequest.game,
                            onApply = { onResult { putExtra(com.swordfish.lemuroid.app.purplepad.PurplePadGameApplier.RESULT_CHEATS_APPLIED, true) } },
                        )
                    }
                    composable(GameMenuRoute.OPTIONS) {
                        GameMenuCoreOptionsScreen(
                            viewModel(
                                factory = GameMenuCoreOptionsViewModel.Factory(inputDeviceManager),
                            ),
                            gameMenuRequest,
                        )
                    }
                }
            }
        }
    }

    @Composable
    private fun SideMenu(
        homePanel: Boolean,
        onClose: () -> Unit,
        topBar: @Composable () -> Unit,
        content: @Composable (Modifier) -> Unit,
    ) {
        // PurplePad: solid grey behind the menu (the game is hidden while it is open).
        BoxWithConstraints(modifier = Modifier.fillMaxSize().background(PurplePadBackground)) {
            // PurplePad: upright phone -> sheet from the bottom. Sideways -> the menu's home is a
            // centred panel with everything visible and X on its corner; sub-pages use a side panel.
            // The panel, top bar and NavHost keep the same place in the tree so navigation state survives.
            val isPortrait = maxHeight > maxWidth
            // Sideways every page is a centred panel; the menu's home wraps its height, sub-pages fill it.
            val panel = !isPortrait
            val wrapHeight = panel && homePanel
            val sidePanelWidth = minOf(maxWidth * 0.8f, 400f.dp)
            val isTablet = minOf(maxWidth, maxHeight) >= 600.dp

            val wrapperModifier =
                when {
                    panel ->
                        Modifier
                            .align(Alignment.Center)
                            // Only side insets (camera cut-out), so the panel stays truly centred vertically.
                            .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
                            .padding(horizontal = if (isTablet) 40.dp else 24.dp, vertical = 16.dp)
                            .widthIn(max = 1000.dp)
                            .fillMaxWidth()
                            .then(if (homePanel) Modifier.wrapContentHeight() else Modifier.fillMaxHeight())
                    isPortrait ->
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .fillMaxHeight(0.72f)
                    else ->
                        Modifier
                            .align(Alignment.CenterEnd)
                            .fillMaxHeight()
                            .width(sidePanelWidth)
                }
            val shape =
                when {
                    panel -> RoundedCornerShape(if (isTablet) 28.dp else 22.dp)
                    isPortrait -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
                    else -> MaterialTheme.shapes.large
                }

            Box(modifier = wrapperModifier) {
                Surface(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .then(if (wrapHeight) Modifier.wrapContentHeight() else Modifier.fillMaxHeight())
                            .clip(shape),
                    color = PurplePadSurface,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        if (isPortrait) {
                            Box(
                                modifier =
                                    Modifier
                                        .padding(top = 10.dp)
                                        .size(width = 40.dp, height = 4.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(PurplePadOutline)
                                        .align(Alignment.CenterHorizontally),
                            )
                        }
                        if (!wrapHeight) topBar()
                        content(if (wrapHeight) Modifier.fillMaxWidth().wrapContentHeight() else Modifier.fillMaxSize())
                    }
                }
                if (panel) {
                    val closeSize = if (isTablet) 50.dp else 40.dp
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = 6.dp, y = (-14).dp)
                                .size(closeSize)
                                .clip(CircleShape)
                                .background(PurplePadSurface)
                                .border(2.dp, PurplePadLavender, CircleShape)
                                .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = stringResource(R.string.close),
                            tint = androidx.compose.ui.graphics.Color.White,
                            modifier = Modifier.size(if (isTablet) 22.dp else 18.dp),
                        )
                    }
                }
            }
        }
    }

    private fun onResult(block: Intent.() -> Unit) {
        val resultIntent = Intent()
        resultIntent.block()
        setResult(RESULT_OK, resultIntent)
        finish()
    }

    @dagger.Module
    abstract class Module
}
