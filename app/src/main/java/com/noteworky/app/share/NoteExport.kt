package com.noteworky.app.share

import com.noteworky.app.data.BlockKind
import com.noteworky.app.data.NoteFull
import com.noteworky.app.data.isActive
import com.noteworky.app.ui.Fmt
import com.noteworky.core.Money
import com.noteworky.core.QtyUnit

/**
 * A note as plain lines, for Copy and for the shared image. One function for both so the
 * copied text and the picture can never disagree.
 */
object NoteExport {
    enum class Kind { TITLE, TAGS, META, OPEN, TICKED, TEXT, CODE }
    data class Line(val kind: Kind, val text: String, val trailing: String? = null)

    fun lines(n: NoteFull): List<Line> = buildList {
        add(Line(Kind.TITLE, n.note.title.ifBlank { "Untitled note" }))
        if (n.tags.isNotEmpty()) add(Line(Kind.TAGS, n.tags.joinToString("  ") { "#" + it.label }))
        n.schedules.filter { it.isActive() }.sortedBy { it.whenAt }.forEach { s ->
            add(Line(Kind.META, Fmt.whenSlot(s.tag, s.whenAt) + (Fmt.repeat(s)?.let { " · $it" } ?: "")))
        }
        n.note.place?.let { add(Line(Kind.META, "At $it")) }
        val blocks = n.blocks.sortedBy { it.position }
        val (open, ticked) = blocks.partition { !(it.kind == BlockKind.CHECK && it.checked) }
        (open + ticked).forEach { b ->
            when (b.kind) {
                BlockKind.CHECK -> if (b.text.isNotBlank()) {
                    val qty = b.qty.takeIf { it.unit != QtyUnit.PCS || it.amount > 1 }?.label()
                    val price = b.pricePaise?.let(Money::format)
                    add(Line(if (b.checked) Kind.TICKED else Kind.OPEN, b.text + (qty?.let { "  $it" } ?: ""), price))
                }
                BlockKind.TEXT -> if (b.text.isNotBlank()) add(Line(Kind.TEXT, b.text))
                BlockKind.CODE -> add(Line(Kind.CODE, "Booking ID: ${b.text}"))
                BlockKind.PERSON -> {}
                BlockKind.FILE -> {}
            }
        }
        val people = n.blocks.filter { it.kind == BlockKind.PERSON }.map { it.text }
        if (people.isNotEmpty()) add(Line(Kind.META, "With " + people.joinToString(", ")))
        val files = n.blocks.count { it.kind == BlockKind.FILE }
        if (files > 0) add(Line(Kind.META, if (files == 1) "1 file attached" else "$files files attached"))
    }

    fun plainText(n: NoteFull): String = lines(n).joinToString("\n") { l ->
        val body = l.text + (l.trailing?.let { "  $it" } ?: "")
        when (l.kind) {
            Kind.OPEN -> "☐ $body"
            Kind.TICKED -> "☑ $body"
            else -> body
        }
    }

    fun plainText(notes: List<NoteFull>): String = notes.joinToString("\n\n") { plainText(it) }
}
