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

// ------------------------------------------------------------------ primary cards

@Composable
fun ShoppingCard(ui: NoteUi, vm: NoteViewModel) {
    val note = ui.note ?: return
    val est = ui.estimate ?: return
    var addStore by remember { mutableStateOf(false) }
    val open = note.checks.count { !it.checked && it.text.isNotBlank() }
    val itemIds = note.checks.mapNotNull { it.itemId }.toSet()
    // Stores that sell something on this list first, then the rest.
    val linked = ui.itemStores.filter { it.itemId in itemIds }.map { it.storeId }.toSet()
    val stores = ui.stores.sortedByDescending { it.id in linked }
    NWCard {
        Caption("Estimated for what's left")
        Text(Money.format(est.totalPaise), style = MaterialTheme.typography.headlineLarge, color = NW.Ink)
        Text(
            buildString {
                append(if (open == 0) "Nothing left to buy" else "$open left")
                if (est.unpricedLines > 0) append(" · ${est.unpricedLines} without a price")
            },
            style = MaterialTheme.typography.bodySmall, color = NW.InkSoft,
        )
        Spacer(Modifier.height(12.dp))
        Caption("Shopping at")
        Spacer(Modifier.height(6.dp))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            stores.forEach { s ->
                val on = note.note.shopStoreId == s.id
                Pill(s.name, on, { vm.setShopStore(if (on) null else s.id) })
            }
            Pill("+ Store", false, { addStore = true })
        }
        if (note.note.shopStoreId != null) {
            Text("Ticked items are saved as bought here.", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (addStore) TextPrompt("Add a store", "Store name, e.g. MedPlus, Kothrud", onDismiss = { addStore = false }) { vm.addStore(it); addStore = false }
}

@Composable
fun TaskCard(s: ScheduleEntity?, onSet: () -> Unit, onDone: () -> Unit, onReopen: () -> Unit) {
    NWCard {
        Caption("Due", color = NW.Amber)
        if (s == null) {
            Text("No due date yet", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onSet) { Text("Set a due date") }
            return@NWCard
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Fmt.dayLong(s.whenAt), style = MaterialTheme.typography.headlineSmall)
                Text(
                    if (s.completedAt != null) "Done " + Fmt.dayInline(s.completedAt) else Fmt.inDays(s.whenAt).replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (s.completedAt == null && s.whenAt < System.currentTimeMillis()) NW.Amber else NW.InkSoft,
                )
            }
            if (s.completedAt == null) {
                Button(onClick = onDone, colors = ButtonDefaults.buttonColors(containerColor = NW.Teal), modifier = Modifier.heightIn(min = 48.dp)) { Text("Done") }
            } else {
                OutlinedButton(onClick = onReopen) { Text("Reopen") }
            }
        }
        s.lastDoneAt?.let { last ->
            Text(
                "Last done ${Fmt.dayInline(last)}." + when (s.repeatMode) {
                    com.noteworky.core.RepeatMode.FIXED -> " Repeats on fixed dates, so lateness does not move it."
                    com.noteworky.core.RepeatMode.FROM_DONE -> " The next date counts from then."
                    null -> ""
                },
                style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Composable
fun AppointmentCard(s: ScheduleEntity?, onSet: () -> Unit, onAddCode: () -> Unit) {
    NWCard {
        if (s == null) {
            Caption("Starts at", color = NW.Indigo)
            Text("No time yet", style = MaterialTheme.typography.titleLarge)
            TextButton(onClick = onSet) { Text("Set the time") }
            return@NWCard
        }
        val start = Fmt.local(s.whenAt)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(
                Modifier.clip(RoundedCornerShape(14.dp)).background(NW.IndigoSoft).padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(DateTimeFormatter.ofPattern("EEE").format(start).uppercase(), style = MaterialTheme.typography.labelSmall, color = NW.Indigo)
                Text(start.dayOfMonth.toString(), style = MaterialTheme.typography.headlineMedium, color = NW.Indigo)
                Text(DateTimeFormatter.ofPattern("MMM").format(start), style = MaterialTheme.typography.labelSmall, color = NW.Indigo)
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(Fmt.time(s.whenAt) + (s.endAt?.let { " to " + Fmt.time(it) } ?: ""), style = MaterialTheme.typography.titleLarge)
                s.place?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Outlined.Place, null, Modifier.size(16.dp), tint = NW.InkSoft)
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = NW.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                Text(Fmt.inDays(s.whenAt).replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
            }
        }
        TextButton(onClick = onAddCode, modifier = Modifier.padding(top = 4.dp)) {
            Icon(Icons.Outlined.Add, null, Modifier.size(18.dp)); Text(" Booking ID")
        }
    }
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
fun CheckRow(
    b: BlockEntity,
    shopping: Boolean,
    lastPrices: Map<String, Long>,
    focusMe: Boolean,
    vm: NoteViewModel,
    onOpenItem: (String) -> Unit,
) {
    var text by remember(b.id) { mutableStateOf(b.text) }
    var menu by remember { mutableStateOf(false) }
    var askPrice by remember { mutableStateOf(false) }
    var askQty by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(focusMe) { if (focusMe) runCatching { fr.requestFocus() }.also { vm.focus.value = null } }
    val price = b.pricePaise ?: b.itemId?.let(lastPrices::get)
    Row(verticalAlignment = Alignment.CenterVertically) {
        TickBox(b.checked, text.ifBlank { "item" }, onToggle = { vm.toggle(b.id) })
        Column(Modifier.weight(1f)) {
            BasicTextField(
                value = text,
                onValueChange = { v ->
                    // Lines wrap now (field bug: long items were cut off), so Enter is caught here.
                    val lines = com.noteworky.core.Checklist.splitOnEnter(v)
                    if (lines[0] != text) { text = lines[0]; vm.setText(b.id, lines[0]) }
                    lines.drop(1).forEach { vm.add(com.noteworky.app.data.BlockKind.CHECK, it) }
                },
                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp).focusRequester(fr),
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = if (b.checked) NW.InkSoft else NW.Ink,
                    textDecoration = if (b.checked) TextDecoration.LineThrough else null,
                ),
                cursorBrush = SolidColor(NW.Teal),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { inner -> Box { if (text.isEmpty()) Text("Item", color = NW.InkSoft.copy(alpha = 0.6f)); inner() } },
            )
            if (shopping && b.quantity > 1) Text("× ${b.quantity}", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
        }
        if (shopping) {
            Text(
                price?.let { Money.format(it * b.quantity) } ?: "+ price",
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { askPrice = true }.padding(horizontal = 8.dp, vertical = 10.dp),
                style = MaterialTheme.typography.labelLarge,
                color = when {
                    price == null -> NW.InkSoft
                    b.pricePaise == null -> NW.InkSoft // last time's price, an estimate
                    else -> NW.Ink
                },
            )
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More for ${text.ifBlank { "item" }}", tint = NW.InkSoft) }
            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                if (shopping) {
                    DropdownMenuItem(text = { Text("Price paid") }, onClick = { menu = false; askPrice = true })
                    DropdownMenuItem(text = { Text("Quantity") }, onClick = { menu = false; askQty = true })
                    b.itemId?.let { id -> DropdownMenuItem(text = { Text("Stores and price history") }, onClick = { menu = false; onOpenItem(id) }) }
                }
                DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; vm.delete(b.id, text.ifBlank { "item" }) })
            }
        }
    }
    if (askPrice) TextPrompt(
        "Price for ${text.ifBlank { "this item" }}", "₹ per item (optional)",
        initial = b.pricePaise?.let { Money.format(it).removePrefix("₹") } ?: "",
        keyboard = KeyboardType.Decimal,
        validate = { it.isBlank() || Money.parse(it) != null },
        onDismiss = { askPrice = false },
    ) { vm.setPrice(b.id, Money.parse(it)); askPrice = false }
    if (askQty) TextPrompt(
        "How many?", "Quantity", initial = b.quantity.toString(), keyboard = KeyboardType.Number,
        validate = { it.toIntOrNull()?.let { n -> n in 1..999 } == true },
        onDismiss = { askQty = false },
    ) { vm.setQuantity(b.id, it.toInt()); askQty = false }
}

@Composable
fun CodeBlock(b: BlockEntity, vm: NoteViewModel) {
    val clip = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    NWCard {
        Caption("Booking ID · tap to edit")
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

/** Attach always opens the multi-select picker: one file or six land in the same grid. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FilesGrid(files: List<BlockEntity>, vm: NoteViewModel, onAdd: () -> Unit) {
    val context = LocalContext.current
    var showing by remember { mutableStateOf<BlockEntity?>(null) }
    var renaming by remember { mutableStateOf<BlockEntity?>(null) }
    Column {
        Caption("Files · ${files.size}")
        Spacer(Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            files.forEach { f ->
                val isImage = f.mimeType?.startsWith("image/") == true
                Surface(
                    onClick = {
                        if (isImage) showing = f
                        else try { context.startActivity(vm.viewIntent(f.filePath!!, f.mimeType)) } catch (_: ActivityNotFoundException) {
                            Toast.makeText(context, "No app on this phone can open this file.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    shape = RoundedCornerShape(12.dp), color = NW.Card, border = BorderStroke(1.dp, NW.Line),
                    modifier = Modifier.size(width = 104.dp, height = 112.dp),
                ) {
                    Column {
                        Box(Modifier.fillMaxWidth().height(74.dp).background(NW.Faint), contentAlignment = Alignment.Center) {
                            val thumb = if (isImage && f.filePath != null) rememberThumb(vm.file(f.filePath)) else null
                            if (thumb != null) Image(thumb, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            else Icon(Icons.Outlined.Description, null, tint = NW.InkSoft)
                        }
                        Text(
                            f.text, Modifier.fillMaxSize().clickable { renaming = f }.padding(6.dp),
                            style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Surface(onClick = onAdd, shape = RoundedCornerShape(12.dp), color = NW.Faint, modifier = Modifier.size(width = 104.dp, height = 112.dp)) {
                Box(contentAlignment = Alignment.Center) { Text("+ Add files", color = NW.InkSoft, style = MaterialTheme.typography.labelMedium) }
            }
        }
        Text("Tap a file to open it. Tap its name to rename or remove it.", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, modifier = Modifier.padding(top = 6.dp))
    }
    renaming?.let { f ->
        // Only pictures had a Delete (in full screen), so other files could never leave a note.
        TextPrompt(
            "Rename file", "Name", initial = f.text, capitalization = KeyboardCapitalization.None,
            onRemove = { vm.delete(f.id, f.text); renaming = null },
            onDismiss = { renaming = null },
        ) {
            vm.setText(f.id, it); renaming = null
        }
    }
    showing?.let { f ->
        Dialog(onDismissRequest = { showing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { showing = null }, contentAlignment = Alignment.Center) {
                val big = rememberThumb(vm.file(f.filePath!!), maxPx = 2048)
                if (big != null) Image(big, f.text, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                Row(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                    TextButton(onClick = { vm.delete(f.id, f.text); showing = null }) { Text("Delete", color = Color.White) }
                    IconButton(onClick = { showing = null }) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
                }
            }
        }
    }
}

/** Decodes a downscaled bitmap off the main thread. Full-size photos would run out of memory. */
@Composable
private fun rememberThumb(file: File, maxPx: Int = 320): ImageBitmap? {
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
