package com.noteworky.app.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noteworky.app.app
import com.noteworky.app.settings.Palette
import com.noteworky.app.settings.ThemeMode
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.theme.NW
import com.noteworky.app.ui.theme.monetAvailable

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val store = LocalContext.current.app.settings
    val s by store.settings.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = NW.Ink) }
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = NW.Ink)
        }
        Caption("Appearance")
        NWCard {
            Text("Theme", style = MaterialTheme.typography.titleSmall, color = NW.Ink)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                ThemeMode.entries.forEachIndexed { i, m ->
                    SegmentedButton(
                        selected = s.mode == m, onClick = { store.update { it.copy(mode = m) } },
                        shape = SegmentedButtonDefaults.itemShape(i, ThemeMode.entries.size),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = NW.TealSoft, activeContentColor = NW.TealInk, inactiveContainerColor = NW.Card),
                        label = { Text(m.label) },
                    )
                }
            }
            Text("Colours", style = MaterialTheme.typography.titleSmall, color = NW.Ink, modifier = Modifier.padding(top = 16.dp))
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Palette.entries.forEachIndexed { i, p ->
                    SegmentedButton(
                        selected = s.palette == p, enabled = p != Palette.MONET || monetAvailable(),
                        onClick = { store.update { it.copy(palette = p) } },
                        shape = SegmentedButtonDefaults.itemShape(i, Palette.entries.size),
                        colors = SegmentedButtonDefaults.colors(activeContainerColor = NW.TealSoft, activeContentColor = NW.TealInk, inactiveContainerColor = NW.Card),
                        label = { Text(p.label) },
                    )
                }
            }
            Text(
                if (monetAvailable()) "Monet takes its colours from your wallpaper." else "Monet needs Android 12 or newer.",
                style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, modifier = Modifier.padding(top = 6.dp),
            )
        }
        Caption("Time")
        NWCard {
            Row(
                Modifier.fillMaxWidth().toggleable(s.use24h, role = Role.Switch) { v -> store.update { it.copy(use24h = v) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("24-hour clock", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = NW.Ink)
                Switch(checked = s.use24h, onCheckedChange = null, colors = SwitchDefaults.colors(checkedTrackColor = NW.Teal, checkedThumbColor = NW.OnTeal))
            }
        }
    }
}
