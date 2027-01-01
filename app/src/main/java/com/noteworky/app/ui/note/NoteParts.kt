package com.noteworky.app.ui.note

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.noteworky.app.data.BlockEntity
import com.noteworky.app.data.ScheduleEntity
import com.noteworky.app.ui.Fmt
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.Initials
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.components.Pill
import com.noteworky.app.ui.components.TickBox
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Money
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.format.DateTimeFormatter

@Composable
fun TitleField(initial: String, onChange: (String) -> Unit, autoFocus: Boolean) {
    var text by remember { mutableStateOf(initial) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { fr.requestFocus() } }
    BasicTextField(
        value = text,
        onValueChange = { text = it; onChange(it) },
        modifier = Modifier.fillMaxWidth().focusRequester(fr),
        textStyle = MaterialTheme.typography.headlineMedium.copy(color = NW.Ink),
        cursorBrush = SolidColor(NW.Teal),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        decorationBox = { inner ->
            Box {
                if (text.isEmpty()) Text("Title", style = MaterialTheme.typography.headlineMedium, color = NW.InkSoft.copy(alpha = 0.6f))
                inner()
            }
        },
    )
}

// ------------------------------------------------------------------ blocks

@Composable
fun TextBlock(b: BlockEntity, focusMe: Boolean, vm: NoteViewModel) {
    var text by remember(b.id) { mutableStateOf(b.text) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(focusMe) { if (focusMe) runCatching { fr.requestFocus() }.also { vm.focus.value = null } }
    Row(verticalAlignment = Alignment.Top) {
        BasicTextField(
            value = text,
            onValueChange = { text = it; vm.setText(b.id, it) },
            modifier = Modifier.weight(1f).padding(vertical = 8.dp).focusRequester(fr),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = NW.Ink),
            cursorBrush = SolidColor(NW.Teal),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box { if (text.isEmpty()) Text("Write something", color = NW.InkSoft.copy(alpha = 0.6f)); inner() }
            },
        )
        if (text.isEmpty()) IconButton(onClick = { vm.delete(b.id, "text") }) { Icon(Icons.Outlined.Close, "Delete text block", tint = NW.InkSoft) }
    }
}

@Composable
fun CodeBlock(b: BlockEntity, vm: NoteViewModel) {
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    NWCard {
        Caption("Booking ID")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(b.text, Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable { editing = true }, fontFamily = FontFamily.Monospace, fontSize = 22.sp, color = NW.Ink)
            TextButton(onClick = { clip.setText(AnnotatedString(b.text)); copied = true }) {
                Icon(Icons.Outlined.ContentCopy, null, Modifier.size(16.dp)); Text(if (copied) " Copied" else " Copy")
            }
            IconButton(onClick = { vm.delete(b.id, "booking ID") }) { Icon(Icons.Outlined.Close, "Delete booking ID", tint = NW.InkSoft) }
        }
    }
    if (editing) TextPrompt(
        "Edit booking ID", "Booking ID or ticket number", initial = b.text, capitalization = KeyboardCapitalization.None,
        onDismiss = { editing = false },
    ) { vm.setText(b.id, it); copied = false; editing = false }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeopleRow(people: List<BlockEntity>, vm: NoteViewModel) {
    Column {
        Caption("People · ${people.size}")
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            people.forEach { p ->
                Surface(shape = RoundedCornerShape(24.dp), color = NW.Card, border = BorderStroke(1.dp, NW.Line)) {
                    Row(Modifier.padding(start = 4.dp, end = 0.dp, top = 2.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        Initials(p.text)
                        // weight(fill = false): a long name wraps inside the chip instead of pushing the remove button out of reach.
                        Text(p.text, Modifier.weight(1f, fill = false).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        IconButton(onClick = { vm.delete(p.id, p.text) }) { Icon(Icons.Outlined.Close, "Remove ${p.text}", Modifier.size(18.dp), tint = NW.InkSoft) }
                    }
                }
            }
        }
    }
}

/** Decodes a downscaled bitmap off the main thread. Full-size photos would run out of memory. */
@Composable
fun rememberThumb(file: File, maxPx: Int = 320): ImageBitmap? {
    val state by produceState<ImageBitmap?>(null, file, maxPx) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.path, bounds)
                var sample = 1
                while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
                BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.asImageBitmap()
            }.getOrNull()
        }
    }
    return state
}

@Composable
fun TextPrompt(
    title: String,
    label: String,
    initial: String = "",
    keyboard: KeyboardType = KeyboardType.Text,
    capitalization: KeyboardCapitalization = KeyboardCapitalization.Words,
    validate: (String) -> Boolean = { it.isNotBlank() },
    /** Shown as a third button, for prompts that edit something that can also be removed. */
    onRemove: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onOk: (String) -> Unit,
) {
    // Cursor at the end, so editing a booking ID or file name starts where you would type.
    var field by remember { mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(initial, androidx.compose.ui.text.TextRange(initial.length))) }
    val text = field.text
    val fr = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { fr.requestFocus() } }
    val ok = validate(text)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                field, { field = it }, Modifier.fillMaxWidth().focusRequester(fr),
                label = { Text(label) }, singleLine = true, isError = text.isNotEmpty() && !ok,
                supportingText = if (text.isNotEmpty() && !ok) ({ Text("That doesn't look right") }) else null,
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = capitalization, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (ok) onOk(text.trim()) }),
            )
        },
        confirmButton = { TextButton(onClick = { onOk(text.trim()) }, enabled = ok) { Text("Save") } },
        dismissButton = {
            Row {
                onRemove?.let { TextButton(onClick = it) { Text("Remove", color = NW.Amber) } }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}
