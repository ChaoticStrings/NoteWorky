package com.noteworky.app.ui.prices

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.data.PriceTable
import com.noteworky.app.data.Repository
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.components.Pill
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.BulkPrices
import com.noteworky.core.UnitPrice
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PricesUi(
    val rows: List<BulkPrices.Row> = emptyList(),
    val itemNames: Map<String, String> = emptyMap(),
    val storeNames: Map<String, String> = emptyMap(),
    val storeOrder: List<String> = emptyList(),
)

class PricesViewModel(private val repo: Repository) : ViewModel() {
    val ui = combine(repo.observeItems(), repo.observeStores(), repo.observePurchases(), repo.observeItemStores()) { i, s, p, l ->
        PricesUi(PriceTable.rows(i, s, p, l), i.associate { it.id to it.name }, s.associate { it.id to it.name }, s.map { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PricesUi())

    fun save(changes: List<BulkPrices.Change>, then: (Int) -> Unit) = viewModelScope.launch { then(repo.savePrices(changes)) }
}

/**
 * Bug 4 (2.0.2): one screen to update many prices at once, e.g. after a DMart trip or
 * when everything went up 5%. Each box is the price per piece/kg/L at that store, prefilled
 * with the latest one. Only boxes you change are saved, as price checks (not purchases).
 */
@Composable
fun PricesScreen(startStore: String?, onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: PricesViewModel = viewModel(factory = viewModelFactory { initializer { PricesViewModel(context.app.repository) } })
    val ui by vm.ui.collectAsStateWithLifecycle()
    var store by remember { mutableStateOf(startStore) }
    val edits = remember { mutableStateMapOf<String, String>() }
    var percentText by remember { mutableStateOf("") }
    var savedNote by remember { mutableStateOf<String?>(null) }

    val shown = ui.rows.filter { store == null || it.storeId == store }
    val result = BulkPrices.changes(shown, edits)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = NW.Ink) } }
            item { Text("Update prices", style = MaterialTheme.typography.headlineLarge, color = NW.Ink) }
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill("All stores", store == null, { store = null })
                    ui.storeOrder.filter { id -> ui.rows.any { it.storeId == id } }.forEach { id ->
                        Pill(ui.storeNames[id] ?: "?", store == id, { store = id })
                    }
                }
            }
            if (shown.isEmpty()) item {
                Text(
                    "No prices to update yet. Prices appear here once an item has been bought at, or linked to, a store.",
                    style = MaterialTheme.typography.bodyMedium, color = NW.InkSoft,
                )
            } else item {
                NWCard {
                    Caption("Change every price shown by")
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            percentText, { percentText = it.take(4) }, Modifier.weight(1f), singleLine = true,
                            label = { Text("% e.g. 5 or -10") },
                            isError = percentText.isNotBlank() && percentOf(percentText) == null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        )
                        TextButton(
                            onClick = { percentOf(percentText)?.let { edits.putAll(BulkPrices.percentEdits(shown, it)) } },
                            enabled = percentOf(percentText) != null,
                        ) { Text("Fill in") }
                    }
                    Text("Fills the boxes below, rounded to the rupee. Nothing is saved until you press Save.", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
                }
            }
            shown.groupBy { it.storeId }.forEach { (storeId, group) ->
                if (store == null) item(key = "h-$storeId") { Caption(ui.storeNames[storeId] ?: "?", Modifier.padding(top = 12.dp), color = NW.TealInk) }
                items(group, key = { BulkPrices.key(it.itemId, it.storeId) }) { r -> PriceRow(r, ui.itemNames[r.itemId] ?: "?", edits, result) }
            }
        }
        androidx.compose.material3.Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = NW.Ground, shadowElevation = 8.dp) { Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            savedNote?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = NW.InkSoft) }
            Button(
                onClick = {
                    val c = result.changes
                    vm.save(c) { n -> edits.clear(); percentText = ""; savedNote = "Saved $n ${if (n == 1) "price" else "prices"}" }
                },
                enabled = result.changes.isNotEmpty() && result.invalid.isEmpty(),
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = NW.Teal, contentColor = NW.OnTeal),
            ) {
                Text(
                    when {
                        result.invalid.isNotEmpty() -> "Fix ${result.invalid.size} ${if (result.invalid.size == 1) "box" else "boxes"} first"
                        result.changes.isEmpty() -> "Save"
                        else -> "Save ${result.changes.size} ${if (result.changes.size == 1) "price" else "prices"}"
                    },
                )
            }
        } }
    }
}

/** -90..500 %; anything past that is a typo, not a price change. */
private fun percentOf(t: String): Int? = t.trim().toIntOrNull()?.takeIf { it in -90..500 && it != 0 }

@Composable
private fun PriceRow(r: BulkPrices.Row, name: String, edits: MutableMap<String, String>, result: BulkPrices.Result) {
    val k = BulkPrices.key(r.itemId, r.storeId)
    val text = edits[k] ?: UnitPrice.field(r.perBasePaise)
    val changed = result.changes.any { BulkPrices.key(it.itemId, it.storeId) == k }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = NW.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val sub = when {
                changed -> "was " + (r.perBasePaise?.let { UnitPrice.label(it, r.unit) } ?: "no price")
                r.perBasePaise == null -> "no price yet"
                else -> null
            }
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = if (changed) NW.TealInk else NW.InkSoft)
        }
        Spacer(Modifier.width(8.dp))
        OutlinedTextField(
            text, { edits[k] = it.take(14) }, Modifier.width(150.dp), singleLine = true,
            label = { Text("₹" + UnitPrice.suffix(r.unit)) },
            isError = k in result.invalid,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    }
}
