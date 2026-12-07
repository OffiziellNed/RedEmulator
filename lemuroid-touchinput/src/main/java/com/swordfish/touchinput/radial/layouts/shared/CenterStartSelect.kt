package com.swordfish.touchinput.radial.layouts.shared

import android.view.KeyEvent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.swordfish.touchinput.controller.R
import com.swordfish.touchinput.radial.LocalLemuroidPadTheme
import com.swordfish.touchinput.radial.ui.LemuroidButtonForeground
import com.swordfish.touchinput.radial.ui.LemuroidControlBackground
import gg.padkit.PadKitScope
import gg.padkit.controls.ControlButton
import gg.padkit.ids.Id

/**
 * Red Emulator: SELECT and START side by side, meant to sit at the bottom centre of the screen
 * (like on a real PlayStation pad) instead of on the left and right dials.
 */
@Composable
fun PadKitScope.CenterStartSelect(
    modifier: Modifier = Modifier,
    buttonSize: Dp = 52.dp,
) {
    val theme = LocalLemuroidPadTheme.current
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(28.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ControlButton(
            modifier = Modifier.size(buttonSize).padding(theme.padding),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_SELECT),
            background = { LemuroidControlBackground() },
            foreground = { LemuroidButtonForeground(pressed = it, icon = R.drawable.button_select) },
        )
        ControlButton(
            modifier = Modifier.size(buttonSize).padding(theme.padding),
            id = Id.Key(KeyEvent.KEYCODE_BUTTON_START),
            background = { LemuroidControlBackground() },
            foreground = { LemuroidButtonForeground(pressed = it, icon = R.drawable.button_start) },
        )
    }
}
