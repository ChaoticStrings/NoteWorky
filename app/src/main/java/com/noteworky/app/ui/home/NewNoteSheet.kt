package com.noteworky.app.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.selection.toggleable
import com.noteworky.app.ui.components.TagChip
import com.noteworky.app.ui.components.TickBox
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Tag

private fun desc(t: Tag) = when (t) {
    Tag.SHOPPING -> "Price total, stores, buy again"
    Tag.TASK -> "Due date and a Done button"
    Tag.APPOINTMENT -> "Time, place, tickets, people"
}

/** Tags are picked at creation, any number. None gives a plain note (story 14). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewNoteSheet(onDismiss: () -> Unit, onCreate: (List<Tag>, Boolean) -> Unit) {
    val picked = remember { mutableStateListOf<Tag>() }
    var auto by remember { mutableStateOf(false) } // Off by default in v1.
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = NW.Ground) {
        Column(Modifier.padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("New note", style = MaterialTheme.typography.headlineSmall)
            Text("Pick one or more tags. Each tag adds its own card to the top of the note.", color = NW.InkSoft, style = MaterialTheme.typography.bodyMedium)
            Tag.entries.forEach { t ->
                val on = t in picked
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (on) NW.TealSoft.copy(alpha = 0.5f) else NW.Card,
                    border = BorderStroke(if (on) 2.dp else 1.dp, if (on) NW.Teal else NW.Line),
                    modifier = Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { if (on) picked.remove(t) else picked.add(t) },
                ) {
                    Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                            TagChip(t)
                            Spacer(Modifier.height(4.dp))
                            Text(desc(t), style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
                        }
                        TickBox(on, "#${t.label}", onToggle = { if (on) picked.remove(t) else picked.add(t) })
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(16.dp), color = NW.Card, border = BorderStroke(1.dp, NW.Line),
                modifier = Modifier.fillMaxWidth().toggleable(auto, role = Role.Switch) { auto = it },
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto", style = MaterialTheme.typography.titleSmall)
                        Text("Adds tags from what you write. A price adds #Shopping, a start time adds #Appointment. Tap a tag to remove it.", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
                    }
                    Spacer(Modifier.width(8.dp))
                    Switch(checked = auto, onCheckedChange = null)
                }
            }
            val preview = when {
                picked.isEmpty() -> if (auto) "Starts blank. Tags appear as you write." else "No tags: a plain note."
                picked.size == 1 -> "Opens with the #${picked[0].label} card" + if (auto) ", and Auto may add more." else "."
                else -> "Opens with " + picked.joinToString(" + ") { "#" + it.label } + " cards, in that order" + if (auto) ", and Auto may add more." else "."
            }
            Text(preview, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                Button(
                    onClick = { onCreate(picked.toList(), auto) },
                    modifier = Modifier.weight(2f).height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NW.Teal),
                ) { Text(if (picked.isEmpty()) "Create note" else "Create with ${picked.size} tag" + if (picked.size > 1) "s" else "") }
            }
        }
    }
}
