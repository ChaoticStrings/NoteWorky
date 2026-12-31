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
import com.noteworky.core.PriceMath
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
    fun addPrice(storeId: String?, paise: Long) = viewModelScope.launch { repo.addPrice(itemId, storeId, paise) }
    fun deletePurchase(p: PurchaseEntity) = viewModelScope.launch { repo.deletePurchase(p) }
}

/** One item, many stores (story 8), with what you paid where, to bargain with (stories 4, 9). */
@Composable
fun ItemScreen(itemId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val vm: ItemViewModel = viewModel(key = itemId, factory = viewModelFactory { initializer { ItemViewModel(context.app.repository, itemId) } })
    val ui by vm.ui.collectAsStateWithLifecycle()
    val item = ui.item ?: return
    val names = ui.stores.associate { it.id to it.name }
    val history = ui.purchases.map { PriceMath.Paid(Fmt.local(it.boughtAt), it.storeId?.let(names::get), it.pricePaise) }
    val summary = PriceMath.summary(history)
    val lowest = PriceMath.lowestByStore(history)
    var addStore by remember { mutableStateOf(false) }
    var priceText by remember { mutableStateOf("") }
    var priceStore by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        Modifier.fillMaxSize().statusBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 40.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Back") } }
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
                Pill("Any brand, same thing", item.brandRule == BrandRule.ANY_BRAND, { vm.update { it.copy(brandRule = BrandRule.ANY_BRAND) } }, Modifier.weight(1f))
            }
            Text(
                if (item.brandRule == BrandRule.THIS_BRAND) "Only this exact product will do." else "Any brand with the same contents is fine.",
                style = MaterialTheme.typography.bodySmall, color = NW.InkSoft, modifier = Modifier.padding(top = 4.dp),
            )
        }
        summary?.let { s ->
            item {
                NWCard {
                    Caption("Ask for")
                    Text(Money.format(s.askForPaise) + " or less", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "That is what ${s.askForStore ?: "you paid"} charged ${Fmt.dayInline(Fmt.toMillis(s.askForAt))}. Last time: ${Money.format(s.lastPaise)}" + (s.lastStore?.let { " at $it" } ?: "") + ".",
                        style = MaterialTheme.typography.bodySmall, color = NW.InkSoft,
                    )
                }
            }
        }
        item { Caption("Where I buy it", Modifier.padding(top = 8.dp)) }
        items(ui.links, key = { it.id }) { l ->
            val storeName = names[l.storeId] ?: return@items
            val last = ui.purchases.firstOrNull { it.storeId == l.storeId && it.pricePaise != null }
            NWCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(storeName, style = MaterialTheme.typography.titleSmall)
                        Text(last?.let { "Paid ${Fmt.dayInline(it.boughtAt)}" } ?: "No price yet", style = MaterialTheme.typography.bodySmall, color = NW.InkSoft)
                    }
                    last?.pricePaise?.let { Text(Money.format(it), style = MaterialTheme.typography.titleMedium) }
                    if (lowest.isNotEmpty() && lowest[storeName] == lowest.values.min()) {
                        Text(" Lowest", style = MaterialTheme.typography.labelSmall, color = NW.TealInk)
                    }
                    IconButton(onClick = { vm.unlink(l.storeId) }) { Icon(Icons.Outlined.Close, "Remove $storeName", tint = NW.InkSoft) }
                }
            }
        }
        item { Pill("+ Add a store", false, { addStore = true }) }

        if (history.any { it.pricePaise != null }) item {
            Caption("What I paid · last ${minOf(6, ui.purchases.count { it.pricePaise != null })} buys", Modifier.padding(top = 8.dp))
            PriceBars(ui.purchases.filter { it.pricePaise != null }.take(6).reversed())
        }
        item {
            NWCard {
                Caption("Add today's price (optional)")
                OutlinedTextField(
                    priceText, { priceText = it }, Modifier.fillMaxWidth().padding(top = 6.dp),
                    placeholder = { Text("₹") }, singleLine = true,
                    isError = priceText.isNotBlank() && Money.parse(priceText) == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.stores.forEach { s -> Pill(s.name, priceStore == s.id, { priceStore = if (priceStore == s.id) null else s.id }) }
                }
                Button(
                    onClick = { Money.parse(priceText)?.let { vm.addPrice(priceStore, it); priceText = "" } },
                    enabled = Money.parse(priceText) != null,
                    colors = ButtonDefaults.buttonColors(containerColor = NW.Teal),
                ) { Text("Save price") }
            }
        }
        if (ui.purchases.isNotEmpty()) item { Caption("History", Modifier.padding(top = 8.dp)) }
        items(ui.purchases, key = { it.id }) { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.day(p.boughtAt), Modifier.width(96.dp), style = MaterialTheme.typography.bodyMedium)
                Text(p.storeId?.let(names::get) ?: "", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = NW.InkSoft)
                Text(p.pricePaise?.let(Money::format) ?: "no price", style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { vm.deletePurchase(p) }) { Icon(Icons.Outlined.Close, "Delete this entry", tint = NW.InkSoft) }
            }
        }
    }
    if (addStore) TextPrompt("Add a store", "Store name", onDismiss = { addStore = false }) { vm.link(it); addStore = false }
}

@Composable
private fun PriceBars(ps: List<PurchaseEntity>) {
    if (ps.isEmpty()) return
    val max = ps.maxOf { it.pricePaise!! }.coerceAtLeast(1)
    val min = ps.minOf { it.pricePaise!! }
    val desc = ps.joinToString { "${Fmt.day(it.boughtAt)} ${Money.format(it.pricePaise!!)}" }
    Column {
        Canvas(Modifier.fillMaxWidth().height(96.dp).padding(top = 8.dp).semantics { contentDescription = "Prices paid: $desc" }) {
            val gap = 12.dp.toPx()
            val w = (size.width - gap * (ps.size - 1)) / ps.size
            ps.forEachIndexed { i, p ->
                val h = size.height * (p.pricePaise!!.toFloat() / max)
                drawRoundRect(
                    color = if (p.pricePaise == min) NW.Teal else NW.Line,
                    topLeft = Offset(i * (w + gap), size.height - h),
                    size = Size(w, h),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ps.forEach { p -> Text(Money.format(p.pricePaise!!), Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = NW.InkSoft) }
        }
    }
}
