package com.noteworky.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.noteworky.app.ui.theme.NW
import com.noteworky.core.Tag

@Composable
fun TagChip(tag: Tag, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val m = modifier.clip(RoundedCornerShape(8.dp)).background(NW.tagSoft(tag))
        .let { if (onClick != null) it.clickable(onClick = onClick) else it }
        .padding(horizontal = 10.dp, vertical = 5.dp)
    Text("#" + tag.label, m, color = NW.tagInk(tag), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
}

@Composable
fun NWCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = NW.Card,
        border = BorderStroke(1.dp, NW.Line),
        onClick = onClick ?: {},
        enabled = onClick != null,
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun Caption(text: String, modifier: Modifier = Modifier, color: Color = NW.InkSoft) {
    Text(text.uppercase(), modifier, style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1)
}

/** Round tick used everywhere a checklist appears. 48dp touch target. */
@Composable
fun TickBox(checked: Boolean, label: String, onToggle: () -> Unit, dark: Boolean = false) {
    val ring = if (dark) (if (checked) NW.Mint else Color(0xFF7E9A93)) else (if (checked) NW.Teal else Color(0xFF8A9188))
    val fill = if (checked) ring else Color.Transparent
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(role = Role.Checkbox, onClick = onToggle)
            .semantics {
                contentDescription = label
                stateDescription = if (checked) "Ticked" else "Not ticked"
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(fill).border(2.dp, ring, CircleShape), contentAlignment = Alignment.Center) {
            if (checked) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = if (dark) NW.Night else Color.White)
        }
    }
}

/** One of the three slots: When / Repeat / Alert. Always shown, faded when empty. */
@Composable
fun RowScope.Slot(icon: ImageVector, caption: String, value: String?, empty: String, onClick: () -> Unit, badge: String? = null) {
    Surface(
        onClick = onClick,
        modifier = Modifier.weight(1f).heightIn(min = 64.dp),
        shape = RoundedCornerShape(14.dp),
        color = if (value == null) NW.Faint else NW.Card,
        border = BorderStroke(1.dp, NW.Line),
    ) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, null, Modifier.size(15.dp), tint = if (value == null) NW.InkSoft else NW.Teal)
                Spacer(Modifier.width(5.dp))
                Caption(caption)
                badge?.let {
                    Spacer(Modifier.weight(1f))
                    Text(it, style = MaterialTheme.typography.labelSmall, color = NW.TealInk)
                }
            }
            Spacer(Modifier.padding(top = 3.dp))
            Text(
                value ?: empty,
                style = MaterialTheme.typography.labelLarge,
                color = if (value == null) NW.InkSoft else NW.Ink,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = NW.Ink)
        trailing?.invoke()
    }
}

@Composable
fun Pill(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 40.dp).semantics { stateDescription = if (selected) "Selected" else "" },
        shape = RoundedCornerShape(20.dp),
        color = if (selected) NW.Teal else NW.Card,
        border = BorderStroke(1.dp, if (selected) NW.Teal else NW.Line),
    ) {
        Box(Modifier.padding(horizontal = 14.dp, vertical = 9.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) Color.White else NW.Ink)
        }
    }
}

@Composable
fun Initials(name: String, modifier: Modifier = Modifier) {
    val ini = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
    Box(modifier.size(36.dp).clip(CircleShape).background(NW.IndigoSoft), contentAlignment = Alignment.Center) {
        Text(ini, style = MaterialTheme.typography.labelMedium, color = NW.Indigo)
    }
}

val Gap = Arrangement.spacedBy(8.dp)
