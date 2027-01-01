package com.noteworky.app.ui.note

import android.content.ActivityNotFoundException
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.noteworky.app.data.BlockEntity
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.theme.NW

/**
 * Files as square tiles that share the width: 3 across on a phone, more on a tablet or
 * in landscape (v1 used fixed 104 dp tiles, which left a ragged gap on the right).
 * Tap opens. Tap the caption to write one. Long-press selects; then tap more and Delete.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FilesGrid(files: List<BlockEntity>, vm: NoteViewModel) {
    val context = LocalContext.current
    var showing by remember { mutableStateOf<BlockEntity?>(null) }
    var captioning by remember { mutableStateOf<BlockEntity?>(null) }
    var picked by remember { mutableStateOf(setOf<String>()) }
    val selecting = picked.isNotEmpty()

    Column {
        if (selecting) {
            Surface(shape = RoundedCornerShape(14.dp), color = NW.TealSoft) {
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { picked = emptySet() }) { Icon(Icons.Outlined.Close, "Clear selection", tint = NW.TealInk) }
                    Text("${picked.size} selected", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = NW.TealInk)
                    TextButton(onClick = {
                        vm.deleteMany(picked, if (picked.size == 1) "file" else "${picked.size} files")
                        picked = emptySet()
                    }) { Icon(Icons.Outlined.Delete, null, tint = NW.Rose); Text(" Delete", color = NW.Rose) }
                }
            }
            Spacer(Modifier.height(8.dp))
        } else {
            Caption("Files · ${files.size}")
            Spacer(Modifier.height(6.dp))
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 8.dp
            val cols = maxOf(3, (maxWidth / 120.dp).toInt())
            val cell = (maxWidth - gap * (cols - 1)) / cols
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                files.chunked(cols).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        row.forEach { f ->
                            val isImage = f.mimeType?.startsWith("image/") == true
                            val on = f.id in picked
                            Column(Modifier.width(cell)) {
                                Box(
                                    Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(NW.Faint)
                                        .combinedClickable(
                                            onClick = {
                                                when {
                                                    selecting -> picked = if (on) picked - f.id else picked + f.id
                                                    isImage -> showing = f
                                                    else -> try { context.startActivity(vm.viewIntent(f.filePath!!, f.mimeType)) } catch (_: ActivityNotFoundException) {
                                                        Toast.makeText(context, "No app on this phone can open this file.", Toast.LENGTH_SHORT).show()
                                                    }
                                                }
                                            },
                                            onLongClick = { picked = if (on) picked - f.id else picked + f.id },
                                            onLongClickLabel = "Select",
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    val thumb = if (isImage && f.filePath != null) rememberThumb(vm.file(f.filePath)) else null
                                    if (thumb != null) Image(thumb, f.caption.ifBlank { f.text }, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                                    else Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
                                        Icon(Icons.Outlined.Description, null, tint = NW.InkSoft)
                                        Text(f.text, style = MaterialTheme.typography.labelSmall, color = NW.InkSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (on) Box(Modifier.fillMaxSize().background(NW.Teal.copy(alpha = 0.35f)))
                                    if (selecting) Icon(
                                        Icons.Outlined.CheckCircle, null,
                                        Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape).background(if (on) NW.Teal else NW.Card.copy(alpha = 0.8f)),
                                        tint = if (on) NW.OnTeal else NW.InkSoft,
                                    )
                                }
                                Text(
                                    f.caption.ifBlank { if (isImage) "Add caption" else "" },
                                    Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(enabled = !selecting) { captioning = f }.padding(vertical = 6.dp, horizontal = 2.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (f.caption.isBlank()) NW.InkSoft.copy(alpha = 0.7f) else NW.Ink,
                                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    captioning?.let { f ->
        TextPrompt(
            "Caption", "e.g. Aadhaar, front", initial = f.caption, capitalization = KeyboardCapitalization.Sentences,
            validate = { true }, onDismiss = { captioning = null },
        ) { vm.setCaption(f.id, it); captioning = null }
    }
    showing?.let { f ->
        Dialog(onDismissRequest = { showing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { showing = null }, contentAlignment = Alignment.Center) {
                val big = rememberThumb(vm.file(f.filePath!!), maxPx = 2048)
                if (big != null) Image(big, f.caption.ifBlank { f.text }, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                IconButton(onClick = { showing = null }, Modifier.align(Alignment.TopEnd).padding(12.dp)) { Icon(Icons.Outlined.Close, "Close", tint = Color.White) }
                if (f.caption.isNotBlank()) Text(
                    f.caption, Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(alpha = 0.6f)).padding(16.dp),
                    color = Color.White, style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}
