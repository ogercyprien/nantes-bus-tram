package com.bustramnantes.app.presentation.common.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.ui.graphics.toArgb
import com.bustramnantes.app.domain.model.TransportMode
import com.bustramnantes.app.presentation.common.components.ensureAccessibleTextColor
import com.bustramnantes.app.presentation.common.components.parseHexColor
import kotlin.math.ceil
import kotlin.math.max

/**
 * Draws a [MapBubble] as a bitmap for a MapLibre symbol icon: a white rounded box with a tail pointing
 * at the bubble's point (on the side [MapBubble.side] says), an optional title, and rows of line
 * badges shaped like the app's `LineBadge` (bus = circle/pill, tram = rounded rectangle, train =
 * square-cornered plate, boats = the hull) followed by a label. Bitmap pixels are device pixels and
 * the bitmap keeps the device density, which MapLibre reads as the icon's pixel ratio: sizes below
 * are in dp on screen.
 *
 * Symbol *text* could carry the labels, but not several coloured badges side by side nor a callout
 * shape; an icon drawn here can, and MapLibre still does the collision handling.
 */
object MapBubbleIcons {
    /** Outline of an emphasised bubble: the Plan tab's selected-stop ring colour. */
    const val EMPHASIS_COLOR = "#00658F"
    private const val BORDER_COLOR = "#9E9E9E"
    private const val TEXT_COLOR = "#212121"

    private const val PAD_H = 7f
    private const val PAD_V = 5f
    private const val ROW_GAP = 3f
    private const val BADGE_H = 18f
    private const val BADGE_GAP = 3f
    private const val LABEL_GAP = 5f
    private const val CORNER = 8f
    private const val TAIL_LEN = 8f
    private const val TAIL_HALF = 6f
    private const val BORDER = 1f
    private const val EMPHASIS_BORDER = 2.5f
    private const val BADGE_TEXT = 11f
    private const val LABEL_TEXT = 12f
    private const val TITLE_TEXT = 11.5f
    /** Labels are cut ("…") past this width, so a long headsign never makes a huge bubble. */
    private const val MAX_LABEL_W = 170f

    /** The bubble as a bitmap: full, or [compact] (one line: compact title + distinct badges). */
    fun draw(bubble: MapBubble, compact: Boolean, density: Float): Bitmap {
        val d = density
        val badgePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = BADGE_TEXT * d; typeface = Typeface.DEFAULT_BOLD }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = LABEL_TEXT * d; color = color(TEXT_COLOR) }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = TITLE_TEXT * d; typeface = Typeface.DEFAULT_BOLD; color = color(bubble.titleColor)
        }

        // What to draw, line by line: (badges, label, label paint).
        class Line(val badges: List<BubbleBadge>, val label: String?, val paint: TextPaint)
        val lines = ArrayList<Line>()
        if (compact) {
            val all = bubble.rows.flatMap { it.badges }.distinctBy { it.text }
            val shown = all.take(MapBubbles.MAX_BADGES)
            val more = all.size - shown.size
            val title = bubble.compactTitle
            // The title, then the badges on the same line ("Montez [C6]"); a "+n" when there are too many.
            if (title != null) lines += Line(emptyList(), title, titlePaint)
            lines += Line(shown, if (more > 0) "+$more" else null, labelPaint)
        } else {
            bubble.title?.let { lines += Line(emptyList(), it, titlePaint) }
            for (row in bubble.rows) lines += Line(row.badges, row.label, labelPaint)
        }
        // Compact with a title: title and badges on one line.
        val oneLine = compact && bubble.compactTitle != null

        fun badgeWidth(b: BubbleBadge): Float {
            val text = badgePaint.measureText(b.text)
            return when (b.mode) {
                TransportMode.BUS -> max(BADGE_H * d, text + 2 * 4f * d)
                TransportMode.TRAM -> max(BADGE_H * d, text + 2 * 7f * d)
                TransportMode.TRAIN -> max(BADGE_H * d, text + 2 * 5f * d)
                TransportMode.FERRY, TransportMode.BAC -> max(BADGE_H * d * 1.65f, text + 5f * d + BADGE_H * d * 0.35f + 4f * d)
            }
        }
        fun labelText(line: Line): String? = line.label?.let {
            TextUtils.ellipsize(it, line.paint, MAX_LABEL_W * d, TextUtils.TruncateAt.END).toString()
        }
        fun lineWidth(line: Line): Float {
            var w = 0f
            line.badges.forEachIndexed { i, b -> w += badgeWidth(b) + if (i > 0) BADGE_GAP * d else 0f }
            labelText(line)?.let { w += (if (line.badges.isNotEmpty()) LABEL_GAP * d else 0f) + line.paint.measureText(it) }
            return w
        }
        fun lineHeight(line: Line): Float =
            if (line.badges.isNotEmpty()) BADGE_H * d else line.paint.fontMetrics.let { it.descent - it.ascent }

        val contentW: Float
        val contentH: Float
        if (oneLine) {
            contentW = lineWidth(lines[0]) + (if (lines[1].badges.isNotEmpty() || lines[1].label != null) LABEL_GAP * d + lineWidth(lines[1]) else 0f)
            contentH = BADGE_H * d
        } else {
            contentW = lines.maxOfOrNull(::lineWidth) ?: 0f
            contentH = lines.sumOf { lineHeight(it).toDouble() }.toFloat() + ROW_GAP * d * (lines.size - 1)
        }

        val stroke = (if (bubble.emphasised) EMPHASIS_BORDER else BORDER) * d
        val boxW = contentW + 2 * PAD_H * d
        val boxH = contentH + 2 * PAD_V * d
        val tail = TAIL_LEN * d
        val vertical = bubble.side == BubbleSide.ABOVE || bubble.side == BubbleSide.BELOW
        val bw = ceil(boxW + stroke + if (vertical) 0f else tail).toInt()
        val bh = ceil(boxH + stroke + if (vertical) tail else 0f).toInt()
        val bitmap = Bitmap.createBitmap(max(bw, 1), max(bh, 1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        // The box, offset by the tail on the side facing the point.
        val left = stroke / 2 + if (bubble.side == BubbleSide.RIGHT) tail else 0f
        val top = stroke / 2 + if (bubble.side == BubbleSide.BELOW) tail else 0f
        val box = RectF(left, top, left + boxW, top + boxH)
        val shape = Path().apply { addRoundRect(box, CORNER * d, CORNER * d, Path.Direction.CW) }
        val h = TAIL_HALF * d
        val tailPath = Path().apply {
            when (bubble.side) {
                BubbleSide.ABOVE -> { moveTo(box.centerX() - h, box.bottom - 1); lineTo(box.centerX(), box.bottom + tail - stroke / 2); lineTo(box.centerX() + h, box.bottom - 1) }
                BubbleSide.BELOW -> { moveTo(box.centerX() - h, box.top + 1); lineTo(box.centerX(), box.top - tail + stroke / 2); lineTo(box.centerX() + h, box.top + 1) }
                BubbleSide.LEFT -> { moveTo(box.right - 1, box.centerY() - h); lineTo(box.right + tail - stroke / 2, box.centerY()); lineTo(box.right - 1, box.centerY() + h) }
                BubbleSide.RIGHT -> { moveTo(box.left + 1, box.centerY() - h); lineTo(box.left - tail + stroke / 2, box.centerY()); lineTo(box.left + 1, box.centerY() + h) }
            }
            close()
        }
        shape.op(tailPath, Path.Op.UNION)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = android.graphics.Color.WHITE
        canvas.drawPath(shape, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = stroke
        paint.strokeJoin = Paint.Join.ROUND
        paint.color = color(if (bubble.emphasised) EMPHASIS_COLOR else BORDER_COLOR)
        canvas.drawPath(shape, paint)

        // Content.
        val x0 = box.left + PAD_H * d
        var y = box.top + PAD_V * d
        fun drawLine(line: Line, startX: Float, top: Float, height: Float): Float {
            var x = startX
            val cy = top + height / 2
            line.badges.forEachIndexed { i, b ->
                if (i > 0) x += BADGE_GAP * d
                val w = badgeWidth(b)
                drawBadge(canvas, b, RectF(x, cy - BADGE_H * d / 2, x + w, cy + BADGE_H * d / 2), badgePaint, d)
                x += w
            }
            labelText(line)?.let { text ->
                if (line.badges.isNotEmpty()) x += LABEL_GAP * d
                val fm = line.paint.fontMetrics
                canvas.drawText(text, x, cy - (fm.ascent + fm.descent) / 2, line.paint)
                x += line.paint.measureText(text)
            }
            return x
        }
        if (oneLine) {
            val end = drawLine(lines[0], x0, y, contentH)
            drawLine(lines[1], end + LABEL_GAP * d, y, contentH)
        } else {
            for (line in lines) {
                val lh = lineHeight(line)
                drawLine(line, x0, y, lh)
                y += lh + ROW_GAP * d
            }
        }
        return bitmap
    }

    /** One line badge in [r], shaped by its mode like `LineBadge`, its number centred in it. */
    private fun drawBadge(canvas: Canvas, b: BubbleBadge, r: RectF, textPaint: TextPaint, d: Float) {
        val bg = parseHexColor(b.color) ?: androidx.compose.ui.graphics.Color(0xFF5C6BC0)
        val fg = ensureAccessibleTextColor(bg, parseHexColor(b.textColor) ?: androidx.compose.ui.graphics.Color.White)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg.toArgb() }
        val isBoat = b.mode == TransportMode.FERRY || b.mode == TransportMode.BAC
        when (b.mode) {
            TransportMode.BUS -> canvas.drawRoundRect(r, r.height() / 2, r.height() / 2, paint)
            TransportMode.TRAM -> canvas.drawRoundRect(r, r.height() * 0.4f, r.height() * 0.4f, paint)
            TransportMode.TRAIN -> canvas.drawRoundRect(r, r.height() * 0.12f, r.height() * 0.12f, paint)
            TransportMode.FERRY, TransportMode.BAC -> canvas.drawPath(hull(r), paint)
        }
        textPaint.color = fg.toArgb()
        val fm = textPaint.fontMetrics
        // Boats: the number in the hull's body, clear of the bow on the right and a touch below the deck.
        val textRight = if (isBoat) r.right - r.height() * 0.35f else r.right
        val cx = if (isBoat) (r.left + 5f * d + textRight) / 2 - 2.5f * d else r.centerX()
        val cy = r.centerY() + if (isBoat) r.height() * 0.05f else 0f
        textPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(b.text, cx, cy - (fm.ascent + fm.descent) / 2, textPaint)
        textPaint.textAlign = Paint.Align.LEFT
    }

    /** `LineBadge`'s `BoatHullShape` in [r]: flat deck, stern on the left, bow sweeping up to the right. */
    private fun hull(r: RectF): Path {
        val w = r.width()
        val h = r.height()
        fun px(f: Float) = r.left + w * f
        fun py(f: Float) = r.top + h * f
        return Path().apply {
            moveTo(px(0f), py(0.10f))
            lineTo(px(0.80f), py(0.10f))
            cubicTo(px(0.90f), py(0.06f), px(0.96f), py(0.02f), px(1f), py(0f))
            cubicTo(px(0.93f), py(0.55f), px(0.82f), py(1f), px(0.68f), py(1f))
            lineTo(px(0.10f), py(1f))
            cubicTo(px(0.05f), py(1f), px(0.02f), py(0.60f), px(0f), py(0.10f))
            close()
        }
    }

    private fun color(hex: String): Int = android.graphics.Color.parseColor(hex)
}
