package com.noteworky.app.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.noteworky.app.R
import com.noteworky.app.data.NoteFull
import java.io.File

/**
 * Draws a note as a PNG card and hands it to the Android share sheet.
 *
 * Drawn with android.graphics rather than by screenshotting the Compose screen: a
 * screenshot only holds what is on screen (long lists get cut), needs the screen to be
 * laid out, and would show the keyboard or selection marks. Drawing from the data gives
 * the whole note at a fixed width, in the light palette, every time.
 */
object NoteImage {
    private const val WIDTH = 1080
    private const val PAD = 72f
    private const val MAX_HEIGHT = 12_000 // a very long note is cut with "…" rather than running out of memory

    private val ground = 0xFFF4F5F2.toInt()
    private val card = 0xFFFFFFFF.toInt()
    private val ink = 0xFF1B1D1A.toInt()
    private val soft = 0xFF50564F.toInt()
    private val teal = 0xFF0B6B5D.toInt()
    private val line = 0xFFE3E6E0.toInt()

    fun render(context: Context, n: NoteFull): Bitmap {
        val head = ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.DEFAULT_BOLD
        val body = ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.DEFAULT
        val textWidth = (WIDTH - PAD * 4).toInt()
        fun paint(size: Float, color: Int, face: Typeface, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color; typeface = if (bold) Typeface.create(face, Typeface.BOLD) else face
        }
        fun layout(text: String, p: TextPaint, width: Int = textWidth) =
            StaticLayout.Builder.obtain(text, 0, text.length, p, width).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.15f).build()

        data class Row(val layout: StaticLayout, val box: Int?, val trailing: StaticLayout?, val gapBefore: Float)
        val rows = NoteExport.lines(n).map { l ->
            when (l.kind) {
                NoteExport.Kind.TITLE -> Row(layout(l.text, paint(64f, ink, head, bold = true)), null, null, 0f)
                NoteExport.Kind.TAGS -> Row(layout(l.text, paint(34f, teal, body, bold = true)), null, null, 12f)
                NoteExport.Kind.META -> Row(layout(l.text, paint(36f, soft, body)), null, null, 10f)
                NoteExport.Kind.OPEN, NoteExport.Kind.TICKED -> {
                    val tr = l.trailing?.let { layout(it, paint(38f, ink, body, bold = true), 260) }
                    val p = paint(40f, if (l.kind == NoteExport.Kind.TICKED) soft else ink, body).apply { isStrikeThruText = l.kind == NoteExport.Kind.TICKED }
                    Row(layout(l.text, p, textWidth - 80 - (if (tr != null) 280 else 0)), if (l.kind == NoteExport.Kind.TICKED) 1 else 0, tr, 18f)
                }
                NoteExport.Kind.TEXT -> Row(layout(l.text, paint(40f, ink, body)), null, null, 22f)
                NoteExport.Kind.CODE -> Row(layout(l.text, paint(40f, ink, Typeface.MONOSPACE, bold = true)), null, null, 22f)
            }
        }
        val footer = layout("Shared from NoteWorky", paint(28f, soft, body))
        var h = PAD * 2 + PAD // outer + card top padding
        rows.forEachIndexed { i, r -> h += (if (i == 0) 0f else r.gapBefore) + r.layout.height }
        h += PAD + footer.height + PAD
        val height = h.toInt().coerceAtMost(MAX_HEIGHT)

        val bmp = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(ground)
        val cardRect = RectF(PAD, PAD, WIDTH - PAD, height - PAD - footer.height - 24f)
        c.drawRoundRect(cardRect, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = card })
        c.drawRoundRect(cardRect, 48f, 48f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = line; style = Paint.Style.STROKE; strokeWidth = 3f })
        var y = PAD * 2
        val x = PAD * 2
        for ((i, r) in rows.withIndex()) {
            if (i > 0) y += r.gapBefore
            if (y + r.layout.height > cardRect.bottom - PAD / 2) {
                layout("…", paint(40f, soft, body)).also { c.save(); c.translate(x, y); it.draw(c); c.restore() }
                break
            }
            var tx = x
            if (r.box != null) {
                val cy = y + r.layout.getLineBaseline(0) - 14f
                val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (r.box == 1) teal else soft; style = if (r.box == 1) Paint.Style.FILL else Paint.Style.STROKE; strokeWidth = 4f }
                c.drawCircle(x + 22f, cy, 20f, ring)
                tx += 80f
            }
            c.save(); c.translate(tx, y); r.layout.draw(c); c.restore()
            r.trailing?.let { t ->
                c.save(); c.translate(WIDTH - PAD * 2 - t.getLineWidth(0), y); t.draw(c); c.restore()
            }
            y += r.layout.height
        }
        c.save(); c.translate(PAD, height - PAD - footer.height); footer.draw(c); c.restore()
        return bmp
    }

    /** Writes one PNG per note into cache/shared and opens the share sheet for all of them. */
    fun share(context: Context, notes: List<NoteFull>) {
        if (notes.isEmpty()) return
        val dir = File(context.cacheDir, "shared").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val uris = notes.map { n ->
            val f = File(dir, safeName(n.note.title.ifBlank { "note" }) + "-" + n.note.id.take(6) + ".png")
            f.outputStream().use { render(context, n).compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileProvider.getUriForFile(context, context.packageName + ".files", f)
        }
        val send = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
        }.apply {
            type = "image/png"
            // Pitfall: without ClipData, some apps on Android 10+ get the Uri but no read permission.
            clipData = ClipData.newUri(context.contentResolver, "note", uris[0]).also { cd -> uris.drop(1).forEach { cd.addItem(ClipData.Item(it)) } }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun safeName(s: String) = s.replace(Regex("[^A-Za-z0-9]+"), "-").trim('-').take(40).ifEmpty { "note" }
}
