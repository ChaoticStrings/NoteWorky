package com.noteworky.alarm

import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noteworky.core.ReminderContract
import com.noteworky.core.ReminderPlanner
import com.noteworky.core.Snooze
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private val Night = Color(0xFF0E2723)
private val Mint = Color(0xFF7FE0C8)
private val Ring = Color(0xFF7E9A93)
private val Soft = Color(0xFFB9CCC6)

/**
 * The optional alarm screen (stories 6, 11). Shows the note's own content and
 * lets you tick items without opening the app. It owns no data: every action
 * goes back to the app as an explicit broadcast.
 */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT < 27) {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        render(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        render(intent)
    }

    private fun render(i: Intent) {
        val ids = i.getStringArrayExtra(ReminderContract.EXTRA_ITEM_IDS).orEmpty()
        val names = i.getStringArrayExtra(ReminderContract.EXTRA_ITEM_NAMES).orEmpty()
        val prices = i.getStringArrayExtra(ReminderContract.EXTRA_ITEM_PRICES).orEmpty()
        val payload = Payload(
            scheduleId = i.getStringExtra(ReminderContract.EXTRA_SCHEDULE_ID) ?: run { finish(); return },
            notificationId = i.getIntExtra(ReminderContract.EXTRA_NOTIFICATION_ID, 0),
            title = i.getStringExtra(ReminderContract.EXTRA_TITLE) ?: "Reminder",
            body = i.getStringExtra(ReminderContract.EXTRA_BODY),
            whenText = i.getStringExtra(ReminderContract.EXTRA_WHEN_TEXT) ?: "",
            items = ids.indices.map { Item(ids[it], names.getOrElse(it) { "" }, prices.getOrElse(it) { "" }) },
        )
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(background = Night, surface = Night, primary = Mint)) {
                AlarmScreen(payload, onToggle = { send(payload, ReminderContract.OP_TOGGLE_ITEM) { putExtra(ReminderContract.EXTRA_BLOCK_ID, it) } },
                    onSnooze = { s -> send(payload, ReminderContract.OP_SNOOZE) { putExtra(ReminderContract.EXTRA_SNOOZE, s.name) }; close(payload) },
                    onDone = { send(payload, ReminderContract.OP_DONE) {}; close(payload) })
            }
        }
    }

    private fun send(p: Payload, op: String, extra: Intent.() -> Unit) {
        sendBroadcast(
            Intent(ReminderContract.ACTION_REMINDER_OP)
                .setClassName(packageName, ReminderContract.ACTION_RECEIVER_CLASS)
                .putExtra(ReminderContract.EXTRA_OP, op)
                .putExtra(ReminderContract.EXTRA_SCHEDULE_ID, p.scheduleId)
                .apply(extra),
        )
    }

    private fun close(p: Payload) {
        // Cancelling the notification is what stops the ringing.
        getSystemService(NotificationManager::class.java).cancel(p.notificationId)
        finish()
    }
}

private data class Item(val id: String, val name: String, val price: String)
private data class Payload(
    val scheduleId: String, val notificationId: Int, val title: String, val body: String?, val whenText: String, val items: List<Item>,
)

@Composable
private fun AlarmScreen(p: Payload, onToggle: (String) -> Unit, onSnooze: (Snooze) -> Unit, onDone: () -> Unit) {
    val got = remember { mutableStateListOf<String>() }
    val now = LocalDateTime.now()
    Column(
        Modifier.fillMaxSize().background(Night).safeDrawingPadding().padding(24.dp),
    ) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Text("Reminder · " + p.whenText, color = Soft, style = MaterialTheme.typography.labelLarge)
            Text(DateTimeFormatter.ofPattern("HH:mm").format(LocalTime.now()), color = Color.White, fontSize = 72.sp, fontWeight = FontWeight.Light)
            Text(p.title, color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            p.body?.let { Text(it, color = Soft, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp)) }
            Spacer(Modifier.height(16.dp))
            p.items.forEach { item ->
                val on = item.id in got
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .clickable(role = Role.Checkbox) { if (on) got.remove(item.id) else got.add(item.id); onToggle(item.id) }
                        .semantics { stateDescription = if (on) "Ticked" else "Not ticked" }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(26.dp).clip(CircleShape).background(if (on) Mint else Color.Transparent).border(2.dp, if (on) Mint else Ring, CircleShape))
                    Spacer(Modifier.width(14.dp))
                    Text(item.name, Modifier.weight(1f), color = if (on) Soft else Color.White, textDecoration = if (on) TextDecoration.LineThrough else null, style = MaterialTheme.typography.bodyLarge)
                    Text(item.price, color = Soft, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (p.items.isNotEmpty()) {
                val left = p.items.size - got.size
                Text(if (left == 0) "All ticked. Tap Done." else "$left still to go. Tick them here, no need to open the app.", color = Soft, style = MaterialTheme.typography.bodySmall)
            }
        }
        val options = ReminderPlanner.snoozeOptions(now)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { s ->
                OutlinedButton(onClick = { onSnooze(s) }, Modifier.weight(1f).height(52.dp)) { Text(s.label.removePrefix("Snooze "), color = Color.White) }
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(onClick = onDone, Modifier.fillMaxWidth().height(60.dp), colors = ButtonDefaults.buttonColors(containerColor = Mint, contentColor = Night)) {
            Text("Done", style = MaterialTheme.typography.titleLarge)
        }
        Text("This keeps ringing until you pick Done or Snooze.", color = Soft, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp).align(Alignment.CenterHorizontally))
    }
}
