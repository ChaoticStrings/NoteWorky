package com.noteworky.app.ui.buyagain

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.Repository
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.TickBox
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.BuyAgainRanker
import com.noteworky.core.Money
import com.noteworky.core.Tag
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

data class BuyAgainUi(
    val target: NoteFull? = null,
    val lists: List<NoteFull> = emptyList(),
    val result: BuyAgainRanker.Result = BuyAgainRanker.Result(emptyList(), emptyList()),
    /** Last price with its amount, e.g. "₹120 · 500 g". */
    val prices: Map<String, String> = emptyMap(),
    val stores: Map<String, String> = emptyMap(),
    val selected: Set<String> = emptySet(),
    val query: String = "",
    val hasHistory: Boolean = false,
)

class BuyAgainViewModel(private val repo: Repository, initialTarget: String?) : ViewModel() {
    private val target = MutableStateFlow(initialTarget)
    val query = MutableStateFlow("")
    private val selected = MutableStateFlow<Set<String>?>(null) // null until due items are preselected

    private val base = combine(repo.observeAllNotes(), repo.observeItems(), repo.observePurchases(), repo.observeStores()) { n, i, p, s -> Base(n, i, p, s) }

    private data class Base(
        val notes: List<NoteFull>, val items: List<com.noteworky.app.data.ItemEntity>,
        val purchases: List<com.noteworky.app.data.PurchaseEntity>, val stores: List<com.noteworky.app.data.StoreEntity>,
    )

    val ui = combine(base, target, query, selected) { b, t, q, sel ->
        val lists = b.notes.filter { Tag.SHOPPING in it.tags }
        val tgt = lists.firstOrNull { it.note.id == t } ?: b.notes.firstOrNull { it.note.id == t } ?: lists.firstOrNull()
        val onList = tgt?.checks?.filter { !it.checked }?.mapNotNull { it.itemId }?.toSet().orEmpty()
        // Price checks (no note) are prices, not trips to the shop: they must not make an item look "bought today".
        val byItem = b.purchases.filter { it.noteId != null }.groupBy { it.itemId }
        val zone = java.time.ZoneId.systemDefault()
        val histories = b.items.mapNotNull { item ->
            val ps = byItem[item.id] ?: return@mapNotNull null
            BuyAgainRanker.History(item.id, item.name, ps.map { java.time.Instant.ofEpochMilli(it.boughtAt).atZone(zone).toLocalDate() })
        }
        val result = BuyAgainRanker.rank(histories, LocalDate.now(zone), exclude = onList, query = q)
        // Prices do use price checks: the newest price wins, however it was noted.
        val prices = b.purchases.groupBy { it.itemId }.mapNotNull { (id, v) ->
            v.filter { it.pricePaise != null }.maxByOrNull { it.boughtAt }?.let { p ->
                id to (Money.format(p.pricePaise!!) + if (p.unit != com.noteworky.core.QtyUnit.PCS || p.amount > 1) " · " + p.qty.label() else "")
            }
        }.toMap()
        val storeNames = b.stores.associate { it.id to it.name }
        val lastStore = byItem.mapValues { (_, v) -> v.firstNotNullOfOrNull { it.storeId?.let(storeNames::get) } }.filterValues { it != null }.mapValues { it.value!! }
        if (sel == null && histories.isNotEmpty()) selected.value = result.due.map { it.id }.toSet()
        BuyAgainUi(tgt, lists, result, prices, lastStore, sel ?: result.due.map { it.id }.toSet(), q, histories.isNotEmpty())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BuyAgainUi())

    fun toggle(id: String) = selected.update { s -> val cur = s ?: emptySet(); if (id in cur) cur - id else cur + id }
    fun setTarget(id: String) { target.value = id }

    fun add(onDone: (String) -> Unit) = viewModelScope.launch {
        val ids = ui.value.selected.toList()
        val noteId = ui.value.target?.note?.id ?: repo.createNote(listOf(Tag.SHOPPING), autoTag = false, title = "Shopping list")
        repo.addItemsToNote(noteId, ids)
        selected.value = emptySet()
        onDone(noteId)
    }
}

/** Story 7, from the DMart idea: tick past items, add them all in one tap. */
@Composable
fun BuyAgainScreen(targetNoteId: String?, onDone: (String) -> Unit, onBack: (() -> Unit)?) {
    val context = LocalContext.current
    val vm: BuyAgainViewModel = viewModel(
        key = "buyagain-$targetNoteId",
        factory = viewModelFactory { initializer { BuyAgainViewModel(context.app.repository, targetNoteId) } },
    )
    val ui by vm.ui.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    onBack?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } }
                    Text("Buy again", style = MaterialTheme.typography.headlineLarge)
                }
            }
            item { TargetPicker(ui, vm) }
            item {
                OutlinedTextField(
                    ui.query, { vm.query.value = it }, Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    placeholder = { Text("Search past items") }, leadingIcon = { Icon(Icons.Outlined.Search, null) },
                    singleLine = true, shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = NW.Card, focusedContainerColor = NW.Card, unfocusedBorderColor = NW.Line),
                )
            }
            if (!ui.hasHistory) item {
                Text(
                    "Nothing here yet. Tick items in a #Shopping note and they appear here next time, with the most due first.",
                    color = NW.InkSoft, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 24.dp),
                )
            }
            if (ui.result.due.isNotEmpty()) {
                item { Caption("Due now", Modifier.padding(top = 8.dp), color = NW.Amber) }
                items(ui.result.due, key = { "d" + it.id }) { r ->
                    PastItemRow(r, "Last bought ${r.daysSinceLast} days ago · usually every ${r.usualGapDays} days", ui, vm)
                }
            }
            if (ui.result.often.isNotEmpty()) {
                item { Caption("You buy these often", Modifier.padding(top = 12.dp)) }
                items(ui.result.often, key = { "o" + it.id }) { r ->
                    PastItemRow(r, "Bought ${r.timesBought} time${if (r.timesBought == 1) "" else "s"}" + (ui.stores[r.id]?.let { " · $it" } ?: ""), ui, vm)
                }
            }
        }
        val n = ui.selected.size
        Button(
            onClick = { vm.add(onDone) },
            enabled = n > 0,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp).height(56.dp),
            colors = ButtonDefaults.buttonColors(containerColor = NW.Teal, contentColor = NW.OnTeal),
        ) { Text(if (n == 0) "Tick items to add" else if (n == 1) "Add 1 item to list" else "Add $n items to list") }
    }
}

@Composable
private fun PastItemRow(r: BuyAgainRanker.Ranked, meta: String, ui: BuyAgainUi, vm: BuyAgainViewModel) {
    val on = r.id in ui.selected
    Surface(
        color = NW.Card, shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { vm.toggle(r.id) },
    ) {
        Row(Modifier.padding(end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            TickBox(on, r.name, onToggle = { vm.toggle(r.id) })
            Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                Text(r.name, style = MaterialTheme.typography.bodyLarge)
                Text(meta, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
            }
            ui.prices[r.id]?.let { Text(it, style = MaterialTheme.typography.labelLarge, color = NW.Ink) }
        }
    }
}

@Composable
private fun TargetPicker(ui: BuyAgainUi, vm: BuyAgainViewModel) {
    var open by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Adding to ", style = MaterialTheme.typography.bodyMedium, color = NW.InkSoft)
        Box {
            TextButton(onClick = { open = true }) { Text(ui.target?.note?.title?.ifBlank { "Untitled note" } ?: "A new shopping list") }
            DropdownMenu(open, onDismissRequest = { open = false }) {
                ui.lists.forEach { l ->
                    DropdownMenuItem(text = { Text(l.note.title.ifBlank { "Untitled note" }) }, onClick = { open = false; vm.setTarget(l.note.id) })
                }
            }
        }
    }
}
