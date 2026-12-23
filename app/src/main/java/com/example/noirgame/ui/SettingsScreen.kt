package com.noirgame.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun SettingsScreen(vm: NoirViewModel) {
    val s = vm.settings
    Column(
        Modifier
            .fillMaxSize()
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium, color = NoirPalette.Text)

        ToggleRow("Sound effects", "Slides, kills, stamps and the verdict", s.sound) {
            vm.updateSettings(s.copy(sound = it))
            if (it) vm.tapSound()
        }
        ToggleRow("Vibration", "A buzz on kills, arrests and exonerations", s.haptics) {
            vm.updateSettings(s.copy(haptics = it))
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Bot speed")
            ChoiceRow(
                options = BotSpeed.entries,
                selected = s.botSpeed,
                label = { it.label },
                onSelect = { vm.updateSettings(s.copy(botSpeed = it)) },
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel("Kills the Killer needs to win")
            ChoiceRow(
                options = listOf(14, 16),
                selected = s.killsToWin,
                label = { if (it == 14) "14 · Black Box" else "16 · Classic" },
                onSelect = { vm.updateSettings(s.copy(killsToWin = it)) },
            )
            Text(
                "Applies to new games. A game in progress keeps the number it started with.",
                style = MaterialTheme.typography.bodySmall, color = NoirPalette.Muted,
            )
        }

        Spacer(Modifier.padding(4.dp))
        BrassButton("Done", { vm.go(Screen.Menu) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = NoirPalette.Text)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = NoirPalette.Muted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NoirPalette.OnBrass,
                checkedTrackColor = NoirPalette.Brass,
            ),
        )
    }
}
