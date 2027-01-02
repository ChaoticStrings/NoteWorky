package com.noteworky.app.ui.note

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noteworky.app.data.BlockEntity
import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.ShoppingPlan
import com.noteworky.app.ui.components.Caption
import com.noteworky.app.ui.components.NWCard
import com.noteworky.app.ui.components.TickBox
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Checklist
import com.noteworky.core.Money
import com.noteworky.core.PriceBook
import com.noteworky.core.Qty
import com.noteworky.core.QtyUnit
import com.noteworky.core.UnitPrice

/** Total for what's left. Per-store subtotals sit on the store headers below it. */
@Composable
fun ShoppingSummary(plan: ShoppingPlan.Plan) {
    NWCard {
        Caption("Estimated for what's left")
        Text(Money.format(plan.totalPaise), style = MaterialTheme.typography.headlineLarge, color = NW.Ink)
        Text(
            buildString {
                append(if (plan.open == 0) "Nothing left to buy" else "${plan.open} left")
                if (plan.unpriced > 0) append(" · ${plan.unpriced} without a price")
            },
            style = MaterialTheme.typography.bodySmall, color = NW.InkSoft,
        )
    }
}

@Composable
fun StoreHeader(name: String?, count: Int, subtotal: Long) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.Storefront, null, Modifier.size(16.dp), tint = if (name != null) NW.TealInk else NW.InkSoft)
        Spacer(Modifier.width(6.dp))
        Caption((name ?: "Anywhere") + " · $count", color = if (name != null) NW.TealInk else NW.InkSoft)
        Spacer(Modifier.weight(1f))
        if (subtotal > 0) Text(Money.format(subtotal), style = MaterialTheme.typography.labelMedium, color = NW.InkSoft)
    }
}

/**
 * One shopping line. Tapping its text opens the panel under it: past items as you type,
 * an amount counter (pieces or by weight), the price, and every store's price for this amount.
 * v1 hid the amount in a "⋮" menu; here it is in the panel, one tap away.
 */
@Composable
fun ShoppingLine(
    line: ShoppingPlan.LinePlan?,
    b: BlockEntity,
    active: Boolean,
    focusMe: Boolean,
    storeNames: Map<String, String>,
    vm: NoteViewModel,
    onOpenItem: (String) -> Unit,
    /** The store header this line sits under; ticking records the purchase there. */
    groupStore: String?,
) {
    var text by remember(b.id) { mutableStateOf(b.text) }
    var hadFocus by remember { mutableStateOf(false) }
    var askQty by remember { mutableStateOf(false) }
    var askStore by remember { mutableStateOf(false) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(focusMe) { if (focusMe) runCatching { fr.requestFocus() }.also { vm.focus.value = null } }
    LaunchedEffect(b.text) { if (b.text != text && !hadFocus) text = b.text }
    val qty = b.qty
    val showQty = qty.unit != QtyUnit.PCS || qty.amount > 1

    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TickBox(b.checked, text.ifBlank { "item" }, onToggle = { vm.toggle(b.id, groupStore) })
            BasicTextField(
                value = text,
                onValueChange = { v ->
                    val lines = Checklist.splitOnEnter(v)
                    if (lines[0] != text) { text = lines[0]; vm.setText(b.id, lines[0]) }
                    if (lines.size > 1) vm.commitLine(b.id)
                    lines.drop(1).forEach { vm.add(BlockKind.CHECK, it) }
                },
                modifier = Modifier.weight(1f).padding(vertical = 10.dp).focusRequester(fr).onFocusChanged { f ->
                    if (f.isFocused) { hadFocus = true; vm.active.value = b.id }
                    else if (hadFocus) { hadFocus = false; vm.commitLine(b.id) }
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = if (b.checked) NW.InkSoft else NW.Ink,
                    textDecoration = if (b.checked) TextDecoration.LineThrough else null,
                ),
                cursorBrush = SolidColor(NW.Teal),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                decorationBox = { inner -> Box { if (text.isEmpty()) Text("Item, e.g. Tur dal 1kg", color = NW.InkSoft.copy(alpha = 0.6f)); inner() } },
            )
            if (showQty) Text(qty.label(), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.labelMedium, color = NW.InkSoft)
            val est = line?.estimatePaise ?: b.pricePaise
            Text(
                est?.let(Money::format) ?: "",
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { vm.active.value = b.id }.padding(horizontal = 8.dp, vertical = 10.dp),
                style = MaterialTheme.typography.labelLarge,
                // A typed price reads solid; a guess from history reads soft.
                color = if (line?.typed == true || b.checked) NW.Ink else NW.InkSoft,
            )
        }
        AnimatedVisibility(active && !b.checked) {
            LinePanel(line, b, text, storeNames, vm, onOpenItem, onQty = { askQty = true }, onStore = { askStore = true })
        }
    }
    if (askQty) TextPrompt(
        "How much?", "e.g. 3, 750 g, 1.5 kg, 2 L", initial = if (qty.unit == QtyUnit.PCS) qty.amount.toString() else qty.label(),
        capitalization = KeyboardCapitalization.None,
        validate = { Qty.parse(it) != null },
        onDismiss = { askQty = false },
    ) { t -> Qty.parse(t)?.let { vm.setQty(b.id, it) }; askQty = false }
    if (askStore) TextPrompt("Add a store", "Store name", onDismiss = { askStore = false }) { vm.addStoreTo(b.id, it); askStore = false }
}

@Composable
private fun LinePanel(
    line: ShoppingPlan.LinePlan?,
    b: BlockEntity,
    typed: String,
    storeNames: Map<String, String>,
    vm: NoteViewModel,
    onOpenItem: (String) -> Unit,
    onQty: () -> Unit,
    onStore: () -> Unit,
) {
    val qty = b.qty
    val suggestions = remember(typed, b.itemId) { vm.suggestions(b.id, typed) }
    Surface(
        Modifier.fillMaxWidth().padding(start = 12.dp, bottom = 8.dp),
        shape = RoundedCornerShape(14.dp), color = NW.Faint, border = BorderStroke(1.dp, NW.Line),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // Past items as you type.
            suggestions.forEach { s ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { vm.pick(b.id, s) }.padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.History, null, Modifier.size(18.dp), tint = NW.InkSoft)
                    Spacer(Modifier.width(8.dp))
                    Text(s.item.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = NW.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (s.hint.isNotBlank()) Text(s.hint, style = MaterialTheme.typography.labelSmall, color = NW.InkSoft)
                }
            }
            // Amount: pieces or weight or volume, then − value +.
            Row(verticalAlignment = Alignment.CenterVertically) {
                val units = listOf(QtyUnit.PCS to "pcs", QtyUnit.G to "kg/g", QtyUnit.ML to "L/ml")
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    units.forEachIndexed { i, (u, label) ->
                        SegmentedButton(
                            selected = qty.unit == u, onClick = { vm.setQty(b.id, qty.withUnit(u)) },
                            shape = SegmentedButtonDefaults.itemShape(i, units.size),
                            colors = SegmentedButtonDefaults.colors(activeContainerColor = NW.TealSoft, activeContentColor = NW.TealInk, inactiveContainerColor = NW.Card),
                            icon = {}, label = { Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1) },
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                IconButton(onClick = { vm.setQty(b.id, qty.down()) }, enabled = qty.down() != qty) { Icon(Icons.Outlined.Remove, "Less", tint = NW.Ink) }
                Text(
                    if (qty.unit == QtyUnit.PCS) "${qty.amount}" else qty.label(),
                    Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onQty).padding(horizontal = 6.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium, color = NW.Ink,
                )
                IconButton(onClick = { vm.setQty(b.id, qty.up()) }) { Icon(Icons.Outlined.Add, "More", tint = NW.Ink) }
            }
            // Price, right under the amount: type it per kg (as the shelf tag says) or for the whole line.
            LinePrice(line, b, storeNames) { vm.setPrice(b.id, it) }
            val quotes = line?.quotes.orEmpty().filter { it.store != null }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                quotes.forEach { q ->
                    val on = line?.storeId == q.store
                    StoreChip("${storeNames[q.store] ?: "?"} ${Money.format(q.estimatePaise)}", on) {
                        // Tap to buy it there; tap the picked one again to go back to "cheapest".
                        vm.setLineStore(b.id, if (on && b.storeId == q.store) null else q.store)
                    }
                }
                // Stores with no price for this item yet can still be picked.
                storeNames.filterKeys { id -> quotes.none { it.store == id } }.forEach { (id, name) ->
                    StoreChip(name, line?.storeId == id) { vm.setLineStore(b.id, if (b.storeId == id) null else id) }
                }
                StoreChip("+ Store", false, onStore)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                b.itemId?.let { id ->
                    Text(
                        "Price history", Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenItem(id) }.padding(8.dp),
                        style = MaterialTheme.typography.labelLarge, color = NW.TealInk,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { vm.delete(b.id, b.text.ifBlank { "item" }) }) { Icon(Icons.Outlined.Delete, "Delete ${b.text}", tint = NW.InkSoft) }
            }
        }
    }
}

/**
 * The line's price as two linked boxes: "₹ per kg" and "₹ for 2 kg". Typing in either fills
 * the other, so nobody has to do the division in a shop aisle. One piece needs one box.
 * Until something is typed, the boxes show the estimate (from the store's last price) as a
 * hint, never as a value: an estimate is not what you will pay, and nothing here is "paid"
 * until the line is ticked off.
 */
@Composable
internal fun LinePrice(line: ShoppingPlan.LinePlan?, b: BlockEntity, storeNames: Map<String, String>, onTotal: (Long?) -> Unit) {
    val qty = b.qty
    val single = qty.unit == QtyUnit.PCS && qty.amount == 1L
    // Re-seeded when the amount changes (the repository rescales the price in the same write).
    var perText by remember(b.id, qty) { mutableStateOf(UnitPrice.field(b.pricePaise?.let { UnitPrice.perBase(it, qty) })) }
    var totalText by remember(b.id, qty) { mutableStateOf(UnitPrice.field(b.pricePaise)) }
    val estimate = if (b.pricePaise == null) line?.estimatePaise else null
    val hintStore = line?.quotes?.firstOrNull { it.store == line.storeId }?.store ?: line?.quotes?.firstOrNull()?.store
    val amountWord = qty.label().removePrefix("× ").let { if (qty.unit == QtyUnit.PCS) "$it pcs" else it }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PriceBox(
                value = perText,
                label = "₹ " + UnitPrice.perWord(qty.unit),
                hint = estimate?.let { UnitPrice.field(UnitPrice.perBase(it, qty)) },
                bad = perText.isNotBlank() && UnitPrice.fromPerBase(perText, qty) == null,
                modifier = Modifier.weight(1f),
            ) { t ->
                perText = t
                val d = UnitPrice.fromPerBase(t, qty)
                if (t.isBlank()) { totalText = ""; onTotal(null) }
                else if (d != null) { totalText = UnitPrice.field(d.totalPaise); onTotal(d.totalPaise) }
            }
            if (!single) {
                Text("=", style = MaterialTheme.typography.titleMedium, color = NW.InkSoft)
                PriceBox(
                    value = totalText,
                    label = "₹ for $amountWord",
                    hint = estimate?.let(UnitPrice::field),
                    bad = totalText.isNotBlank() && UnitPrice.fromTotal(totalText, qty) == null,
                    modifier = Modifier.weight(1f),
                ) { t ->
                    totalText = t
                    val d = UnitPrice.fromTotal(t, qty)
                    if (t.isBlank()) { perText = ""; onTotal(null) }
                    else if (d != null) { perText = UnitPrice.field(d.perBasePaise); onTotal(d.totalPaise) }
                }
            }
            if (b.pricePaise != null) IconButton(onClick = { perText = ""; totalText = ""; onTotal(null) }) { Icon(Icons.Outlined.Close, "Clear price", tint = NW.InkSoft) }
        }
        Text(
            when {
                b.pricePaise != null -> "Your price" + if (!single) " · " + UnitPrice.label(UnitPrice.perBase(b.pricePaise, qty), qty.unit) else ""
                estimate != null -> "About " + Money.format(estimate) + (hintStore?.let(storeNames::get)?.let { " at $it" } ?: "") + " · type to change"
                else -> "No price yet · optional"
            },
            style = MaterialTheme.typography.bodySmall, color = NW.InkSoft,
        )
    }
}

@Composable
private fun PriceBox(value: String, label: String, hint: String?, bad: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    androidx.compose.material3.OutlinedTextField(
        value = value, onValueChange = { onChange(it.take(14)) }, modifier = modifier,
        label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = hint?.let { h -> { Text(h, color = NW.InkSoft.copy(alpha = 0.6f)) } },
        singleLine = true, isError = bad,
        textStyle = MaterialTheme.typography.titleMedium,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = androidx.compose.ui.text.input.ImeAction.Done),
    )
}

@Composable
private fun StoreChip(text: String, on: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick, modifier = Modifier.heightIn(min = 36.dp), shape = RoundedCornerShape(18.dp),
        color = if (on) NW.Teal else NW.Card, border = BorderStroke(1.dp, if (on) NW.Teal else NW.Line),
    ) {
        Text(text, Modifier.padding(horizontal = 12.dp, vertical = 8.dp), style = MaterialTheme.typography.labelMedium, color = if (on) NW.OnTeal else NW.Ink)
    }
}

/** A checklist line outside #Shopping: tick, text, and a delete that appears once it's empty. */
@Composable
fun CheckRow(b: BlockEntity, focusMe: Boolean, vm: NoteViewModel) {
    var text by remember(b.id) { mutableStateOf(b.text) }
    val fr = remember { FocusRequester() }
    LaunchedEffect(focusMe) { if (focusMe) runCatching { fr.requestFocus() }.also { vm.focus.value = null } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TickBox(b.checked, text.ifBlank { "item" }, onToggle = { vm.toggle(b.id) })
        BasicTextField(
            value = text,
            onValueChange = { v ->
                val lines = Checklist.splitOnEnter(v)
                if (lines[0] != text) { text = lines[0]; vm.setText(b.id, lines[0]) }
                lines.drop(1).forEach { vm.add(BlockKind.CHECK, it) }
            },
            modifier = Modifier.weight(1f).padding(vertical = 10.dp).focusRequester(fr),
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                color = if (b.checked) NW.InkSoft else NW.Ink,
                textDecoration = if (b.checked) TextDecoration.LineThrough else null,
            ),
            cursorBrush = SolidColor(NW.Teal),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner -> Box { if (text.isEmpty()) Text("Item", color = NW.InkSoft.copy(alpha = 0.6f)); inner() } },
        )
        IconButton(onClick = { vm.delete(b.id, text.ifBlank { "item" }) }) { Icon(Icons.Outlined.Close, "Delete ${text.ifBlank { "item" }}", tint = NW.InkSoft.copy(alpha = 0.7f)) }
    }
}

