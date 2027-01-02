package com.noteworky.app.ui.item

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.noteworky.app.app
import com.noteworky.app.data.BrandRule
import com.noteworky.app.data.ItemEntity
import com.noteworky.app.data.ItemStoreEntity
import com.noteworky.app.data.PurchaseEntity
import com.noteworky.app.data.Repository
import com.noteworky.app.data.StoreEntity
import com.noteworky.app.ui.Fmt
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.components.Pill
import com.noteworky.app.ui.note.TextPrompt
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Money
import com.noteworky.core.PriceBook
import com.noteworky.core.Qty
import com.noteworky.core.QtyUnit
import com.noteworky.core.UnitPrice
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ItemUi(
    val item: ItemEntity? = null,
    val purchases: List<PurchaseEntity> = emptyList(),
    val stores: List<StoreEntity> = emptyList(),
    val links: List<ItemStoreEntity> = emptyList(),
)

class ItemViewModel(private val repo: Repository, val itemId: String) : ViewModel() {
    val ui = combine(repo.observeItem(itemId), repo.observePurchasesFor(itemId), repo.observeStores(), repo.observeItemStores()) { i, p, s, l ->
        ItemUi(i, p, s, l.filter { it.itemId == itemId })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ItemUi())

    fun update(f: (ItemEntity) -> ItemEntity) = viewModelScope.launch { ui.value.item?.let { repo.updateItem(f(it)) } }
    fun link(storeName: String) = viewModelScope.launch { repo.linkStore(itemId, repo.storeFor(storeName).id) }
    fun unlink(storeId: String) = viewModelScope.launch { repo.unlinkStore(itemId, storeId) }
    fun addPrice(storeId: String?, paise: Long, qty: Qty) = viewModelScope.launch { repo.addPrice(itemId, storeId, paise, qty) }
    fun deletePurchase(p: PurchaseEntity) = viewModelScope.launch { repo.deletePurchase(p) }
}

/**
 * One item, many stores (story 8), with what you paid where (stories 4, 9).
 * v2: every price is "this much for this amount", so 500 g at one shop and 1 kg at another
 * compare fairly, per kilo. The top card answers "where is it cheapest right now".
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun ItemScreen(itemId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: ItemViewModel = viewModel(key = itemId, factory = viewModelFactory { initializer { ItemViewModel(context.app.repository, itemId) } })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val item = ui.item ?: return
    val names = ui.stores.associate { it.id to it.name }
    val zone = java.time.ZoneId.systemDefault()
    val lastQty = (ui.purchases.firstOrNull { it.noteId != null } ?: ui.purchases.firstOrNull())?.qty ?: Qty.ONE
    val quotes = PriceBook.quotes(com.noteworky.app.data.ShoppingPlan.history(ui.purchases, zone), lastQty)
    var addStore by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf("") }
    var priceUnit by remember(lastQty.unit) { mutableStateOf(lastQty.unit) }
    var priceStore by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back", tint = NW.Ink) } }
        item {
            var name by remember(item.id) { mutableStateOf(item.name) }
            var detail by remember(item.id) { mutableStateOf(item.detail) }
            OutlinedTextField(name, { name = it; if (it.isNotBlank()) vm.update { i -> i.copy(name = it.trim()) } }, Modifier.fillMaxWidth(), label = { Text("Item") }, textStyle = MaterialTheme.typography.titleLarge, singleLine = true)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(detail, { detail = it; vm.update { i -> i.copy(detail = it) } }, Modifier.fillMaxWidth(), label = { Text("Details, e.g. 40 mg, 2 strips of 15") }, singleLine = true)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("This brand only", item.brandRule == BrandRule.THIS_BRAND, { vm.update { it.copy(brandRule = BrandRule.THIS_BRAND) } }, Modifier.weight(1f))
                Pill("Any brand", item.brandRule == BrandRule.ANY_BRAND, { vm.update { it.copy(brandRule = BrandRule.ANY_BRAND) } }, Modifier.weight(1f))
            }
        }
        if (quotes.isNotEmpty()) item {
            NWCard {
                Caption("${lastQty.label().removePrefix("× ")} costs")
                quotes.forEachIndexed { i, q ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(q.store?.let(names::get) ?: "Store not noted", style = MaterialTheme.typography.titleSmall, color = NW.Ink)
                            Text(
                                PriceBook.unitLabel(q.basedOn.totalPaise!!, q.basedOn.qty) + " · " + Fmt.day(Fmt.toMillis(q.basedOn.at)),
                                style = MaterialTheme.typography.bodySmall, color = NW.InkSoft,
                            )
                        }
                        if (i == 0 && quotes.size > 1) Text("Cheapest  ", style = MaterialTheme.typography.labelSmall, color = NW.TealInk)
                        Text(Money.format(q.estimatePaise), style = if (i == 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium, color = NW.Ink)
                    }
                }
            }
        }
        item {
            Caption("Stores", Modifier.padding(top = 4.dp))
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                ui.links.forEach { l ->
                    val n = names[l.storeId] ?: return@forEach
                    Pill("$n  ✕", false, { vm.unlink(l.storeId) })
                }
                Pill("+ Store", false, { addStore = true })
            }
        }
        item {
            NWCard {
                // v2.0 asked for "Amount" as text ("1" meant one piece), so a per-kg price typed as
                // "1" and "240" was saved per piece and never showed on a 2 kg line. Now: pick the unit, type per unit.
                Caption("Update a price")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    listOf(QtyUnit.G to "per kg", QtyUnit.ML to "per litre", QtyUnit.PCS to "per piece").forEach { (u, l) ->
                        Pill(l, priceUnit == u, { priceUnit = u }, Modifier.weight(1f))
                    }
                }
                OutlinedTextField(
                    priceText, { priceText = it.take(14) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("₹ " + UnitPrice.perWord(priceUnit)) }, singleLine = true,
                    isError = priceText.isNotBlank() && (Money.parse(priceText) ?: 0L) <= 0L,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Caption("At", Modifier.padding(top = 8.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.stores.forEach { s -> Pill(s.name, priceStore == s.id, { priceStore = if (priceStore == s.id) null else s.id }) }
                }
                val p = Money.parse(priceText)?.takeIf { it > 0 }
                Button(
                    onClick = { if (p != null) { vm.addPrice(priceStore, p, UnitPrice.base(priceUnit)); priceText = "" } },
                    enabled = p != null,
                    colors = ButtonDefaults.buttonColors(containerColor = NW.Teal, contentColor = NW.OnTeal),
                ) { Text(if (p != null) "Save " + UnitPrice.label(p, priceUnit) + (priceStore?.let(names::get)?.let { " at $it" } ?: "") else "Save price") }
            }
        }
        if (ui.purchases.any { it.pricePaise != null }) item {
            Caption("Per ${if (lastQty.unit == QtyUnit.PCS) "piece" else if (lastQty.unit == QtyUnit.G) "kilo" else "litre"} · last ${minOf(6, ui.purchases.count { it.pricePaise != null && it.unit == lastQty.unit })} buys", Modifier.padding(top = 8.dp))
            PriceBars(ui.purchases.filter { it.pricePaise != null && it.unit == lastQty.unit }.take(6).reversed())
        }
        if (ui.purchases.isNotEmpty()) item { Caption("History", Modifier.padding(top = 8.dp)) }
        items(ui.purchases, key = { it.id }) { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Fmt.day(p.boughtAt) + (p.storeId?.let(names::get)?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium, color = NW.Ink)
                    Text(
                        if (p.noteId == null) "Price check" + (p.pricePaise?.let { " · " + UnitPrice.label(UnitPrice.perBase(it, p.qty), p.unit) } ?: "")
                        else "Bought " + p.qty.label().removePrefix("× ").let { if (p.unit == QtyUnit.PCS) "$it pc" else it },
                        style = MaterialTheme.typography.bodySmall, color = NW.InkSoft,
                    )
                }
                Text(p.pricePaise?.let(Money::format) ?: "no price", style = MaterialTheme.typography.bodyMedium, color = NW.Ink)
                IconButton(onClick = { vm.deletePurchase(p) }) { Icon(Icons.Outlined.Close, "Delete this entry", tint = NW.InkSoft) }
            }
        }
    }
    if (addStore) TextPrompt("Add a store", "Store name", onDismiss = { addStore = false }) { vm.link(it); addStore = false }
}

@Composable
private fun PriceBars(ps: List<PurchaseEntity>) {
    if (ps.isEmpty()) return
    // Compare per unit, so a 2 kg bag and a 500 g pack sit on the same scale.
    val unit = ps.first().qty.let { if (it.unit == QtyUnit.PCS) Qty.ONE else Qty(1000, it.unit) }
    val per = ps.map { PriceBook.scale(it.pricePaise!!, it.qty, unit) ?: 0L }
    val max = per.max().coerceAtLeast(1)
    val min = per.min()
    val desc = ps.indices.joinToString { "${Fmt.day(ps[it].boughtAt)} ${Money.format(per[it])}" }
    val teal = NW.Teal
    val line = NW.Line
    Column {
        Canvas(Modifier.fillMaxWidth().height(96.dp).padding(top = 8.dp).semantics { contentDescription = "Prices: $desc" }) {
            val gap = 12.dp.toPx()
            val w = (size.width - gap * (ps.size - 1)) / ps.size
            per.forEachIndexed { i, v ->
                val h = size.height * (v.toFloat() / max)
                drawRoundRect(
                    color = if (v == min) teal else line,
                    topLeft = Offset(i * (w + gap), size.height - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            per.forEach { v -> Text(Money.format(v), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = NW.InkSoft) }
        }
    }
}
