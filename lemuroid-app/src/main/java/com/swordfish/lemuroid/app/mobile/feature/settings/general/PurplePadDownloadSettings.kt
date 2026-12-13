package com.swordfish.lemuroid.app.mobile.feature.settings.general

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidCardSettingsGroup
import com.swordfish.lemuroid.app.utils.android.settings.LemuroidSettingsSwitch
import com.swordfish.lemuroid.app.utils.android.settings.booleanPreferenceState

const val PREF_AUTO_CHEATS = "purplepad_auto_cheats"

/** PurplePad: cheat option in Settings (downloads moved to their own page). */
@Composable
fun PurplePadCheatSettings() {
    LemuroidCardSettingsGroup(title = { Text(text = "Cheat") }) {
        LemuroidSettingsSwitch(
            state = booleanPreferenceState(PREF_AUTO_CHEATS, true),
            title = { Text("Unduh cheat otomatis") },
            subtitle = { Text("Daftar cheat diambil saat menu Cheat pertama kali dibuka") },
        )
    }
}
