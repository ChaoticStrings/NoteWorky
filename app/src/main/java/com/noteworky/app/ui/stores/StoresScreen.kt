package com.noteworky.app.ui.stores

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.data.Repository
import com.noteworky.app.data.StoreEntity
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.note.TextPrompt
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Tag
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ToBuy(val itemId: String, val name: String, val noteId: String, val noteTitle: String)
data class StoreRow(val store: StoreEntity, val toBuy: List<ToBuy>, val itemCount: Int)

class StoresViewModel(private val repo: Repository) : ViewModel() {
    val rows = combine(repo.observeStores(), repo.observeItemStores(), repo.observeAllNotes()) { stores, links, notes ->
        val open = notes.filter { Tag.SHOPPING in it.tags }.flatMap { n ->
            n.checks.filter { !it.checked && it.itemId != null }.map { ToBuy(it.itemId!!, it.text, n.note.id, n.note.title.ifBlank { "Untitled note" }) }
        }
        stores.map { s ->
            val itemIds = links.filter { it.storeId == s.id }.map { it.itemId }.toSet()
            StoreRow(s, open.filter { it.itemId in itemIds }, itemIds.size)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun add(name: String) = viewModelScope.launch { repo.storeFor(name) }
    fun delete(s: StoreEntity) = viewModelScope.launch { repo.deleteStore(s) }
}

/**
 * Story 8: an item is linked to every store that sells it, never copied per
 * store. Standing in a shop, this lists everything on any list you can buy here.
 */
@Composable
fun StoresScreen(onOpenItem: (String) -> Unit, onOpenNote: (String) -> Unit, onPrices: (String?) -> Unit = {}) {
    val context = LocalContext.current
    val vm: StoresViewModel = viewModel(factory = viewModelFactory { initializer { StoresViewModel(context.app.repository) } })
    val rows by vm.rows.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<StoreEntity?>(null) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 100.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Stores", Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                    if (rows.isNotEmpty()) TextButton(onClick = { onPrices(null) }) { Text("Update prices", color = NW.TealInk) }
                }
            }
            if (rows.isEmpty()) item {
                Text(
                    "Add the shops you use. Then link items to them from a #Shopping note, and each shop shows what you can buy there.",
                    color = NW.InkSoft, style = MaterialTheme.typography.bodyMedium,
                )
            }
            items(rows, key = { it.store.id }) { r ->
                var menu by remember { mutableStateOf(false) }
                NWCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(r.store.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (r.toBuy.isEmpty()) "${r.itemCount} items sold here · nothing on your lists" else "${r.toBuy.size} to buy here",
                                style = MaterialTheme.typography.bodySmall, color = if (r.toBuy.isEmpty()) NW.InkSoft else NW.TealInk,
                            )
                        }
                        Box {
                            IconButton(onClick = { menu = true }) { Icon(Icons.Outlined.MoreVert, "More for ${r.store.name}") }
                            DropdownMenu(menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text("Update prices here") }, onClick = { menu = false; onPrices(r.store.id) })
                                DropdownMenuItem(text = { Text("Delete store") }, onClick = { menu = false; deleting = r.store })
                            }
                        }
                    }
                    r.toBuy.forEach { t ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { onOpenItem(t.itemId) }, Modifier.weight(1f)) { Text(t.name, Modifier.fillMaxWidth(), color = NW.Ink) }
                            TextButton(onClick = { onOpenNote(t.noteId) }) { Text(t.noteTitle, style = MaterialTheme.typography.labelSmall, color = NW.InkSoft) }
                        }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { adding = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = NW.Teal, contentColor = NW.OnTeal,
            icon = { Icon(Icons.Outlined.Add, null) }, text = { Text("Add store") },
        )
    }
    if (adding) TextPrompt("Add a store", "Store name", onDismiss = { adding = false }) { vm.add(it); adding = false }
    deleting?.let { s ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${s.name}?") },
            text = { Text("Items and prices stay. Only the store is removed.") },
            confirmButton = { TextButton(onClick = { vm.delete(s); deleting = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Keep") } },
        )
    }
}
