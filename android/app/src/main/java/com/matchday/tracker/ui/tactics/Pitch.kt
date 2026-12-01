package com.matchday.tracker.ui.tactics

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotateRad
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import com.matchday.tracker.data.Arrow
import com.matchday.tracker.data.Lineup
import com.matchday.tracker.data.clampPct
import com.matchday.tracker.ui.common.contentColorFor
import com.matchday.tracker.ui.common.hexColor
import kotlin.math.atan2
import kotlin.math.hypot

// The pitch is drawn in metres (68 x 105) inside a 3 m margin, vertical, own goal at the bottom.
private const val W = 68f
private const val H = 105f
private const val M = 3f
const val PITCH_ASPECT = (W + 2 * M) / (H + 2 * M)

private val GRASS = Color(0xFF1F7A3E)
private val GRASS_STRIPE = Color(0xFF228444)
private val LINES = Color.White.copy(alpha = 0.85f)
private val ARROW = Color(0xFFFFD54F)

enum class Tool { MOVE, DRAW }

private class Geometry(size: Size) {
    val scale = size.width / (W + 2 * M) // pixels per metre
    fun toPx(x: Double, y: Double) = Offset(((x / 100 * W) + M).toFloat() * scale, (((100 - y) / 100 * H) + M).toFloat() * scale)
    fun toPct(o: Offset) = Pair(clampPct(((o.x / scale - M) / W * 100).toDouble()), clampPct((100 - (o.y / scale - M) / H * 100).toDouble()))
    fun m(metres: Float) = metres * scale
}

private data class Hit(val opponent: Boolean, val index: Int)

/** Interactive pitch. [onChange]'s `final` is true when a gesture ends (for undo history). */
@Composable
fun Pitch(
    lineup: Lineup,
    tool: Tool,
    selected: Int?,
    onSelect: (Int?) -> Unit,
    onChange: (Lineup, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val current by rememberUpdatedState(lineup)
    val currentSelected by rememberUpdatedState(selected)
    val change by rememberUpdatedState(onChange)
    val select by rememberUpdatedState(onSelect)
    var draft by remember { mutableStateOf<Arrow?>(null) }

    Canvas(
        modifier
            .semantics { contentDescription = "Tactics board for ${lineup.name}" }
            .pointerInput(tool) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val g = Geometry(Size(size.width.toFloat(), size.height.toFloat()))
                    val (sx, sy) = g.toPct(down.position)

                    if (tool == Tool.DRAW) {
                        down.consume()
                        draft = Arrow(sx, sy, sx, sy)
                        while (true) {
                            val event = awaitPointerEvent()
                            val c = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!c.pressed) break
                            val (x, y) = g.toPct(c.position)
                            draft = Arrow(sx, sy, x, y)
                            c.consume()
                        }
                        val a = draft
                        draft = null
                        if (a != null && hypot(a.x2 - a.x1, a.y2 - a.y1) > 3) change(current.copy(arrows = current.arrows + a), true)
                        return@awaitEachGesture
                    }

                    // Move tool: find the player under the finger (generous touch target).
                    val l = current
                    val touch = g.m(4.2f)
                    fun near(x: Double, y: Double) = (g.toPx(x, y) - down.position).getDistance()
                    val mine = l.players.indices.minByOrNull { near(l.players[it].x, l.players[it].y) }
                        ?.takeIf { near(l.players[it].x, l.players[it].y) < touch }
                    val oppPlayers = l.opp?.players.orEmpty()
                    val theirs = oppPlayers.indices.minByOrNull { near(oppPlayers[it].x, oppPlayers[it].y) }
                        ?.takeIf { near(oppPlayers[it].x, oppPlayers[it].y) < touch * 0.85f }
                    val hit = mine?.let { Hit(false, it) } ?: theirs?.let { Hit(true, it) }
                    if (hit == null) {
                        select(null)
                        return@awaitEachGesture
                    }
                    down.consume()
                    val origin = if (hit.opponent) oppPlayers[hit.index].let { it.x to it.y } else l.players[hit.index].let { it.x to it.y }
                    val dx = origin.first - sx
                    val dy = origin.second - sy
                    var moved = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val c = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) break
                        val (px, py) = g.toPct(c.position)
                        val x = clampPct(px + dx)
                        val y = clampPct(py + dy)
                        if (!moved && hypot(x - origin.first, y - origin.second) < 0.8) continue
                        moved = true
                        c.consume()
                        val now = current
                        val nowOpp = now.opp
                        val next = if (hit.opponent && nowOpp != null) {
                            now.copy(opp = nowOpp.copy(players = nowOpp.players.mapIndexed { i, p -> if (i == hit.index) p.copy(x = x, y = y) else p }))
                        } else {
                            now.copy(formation = "custom", players = now.players.mapIndexed { i, p -> if (i == hit.index) p.copy(x = x, y = y) else p })
                        }
                        change(next, false)
                    }
                    when {
                        moved -> change(current, true)
                        !hit.opponent -> select(if (currentSelected == hit.index) null else hit.index) // tap = edit player
                    }
                }
            },
    ) {
        drawPitch(lineup, selected, draft, measurer)
    }
}

/** Draws the whole board into the current DrawScope (used on screen and for image export). */
fun DrawScope.drawPitch(lineup: Lineup, selected: Int?, draft: Arrow?, measurer: TextMeasurer) {
    val g = Geometry(size)
    val line = Stroke(width = g.m(0.3f))
    fun r(x: Float, y: Float, w: Float, h: Float) = Rect(Offset(g.m(x + M), g.m(y + M)), Size(g.m(w), g.m(h)))

    drawRect(GRASS)
    for (i in 0 until 12) {
        val rect = r(0f, i * H / 12, W, H / 12)
        drawRect(if (i % 2 == 1) GRASS_STRIPE else GRASS, rect.topLeft, rect.size)
    }
    fun box(rect: Rect) = drawRect(LINES, rect.topLeft, rect.size, style = line)
    box(r(0f, 0f, W, H))
    drawLine(LINES, Offset(g.m(M), g.m(M + H / 2)), Offset(g.m(M + W), g.m(M + H / 2)), line.width)
    drawCircle(LINES, g.m(9.15f), Offset(g.m(M + W / 2), g.m(M + H / 2)), style = line)
    drawCircle(LINES, g.m(0.4f), Offset(g.m(M + W / 2), g.m(M + H / 2)))
    for (top in listOf(true, false)) {
        box(r((W - 40.32f) / 2, if (top) 0f else H - 16.5f, 40.32f, 16.5f))
        box(r((W - 18.32f) / 2, if (top) 0f else H - 5.5f, 18.32f, 5.5f))
        box(r((W - 7.32f) / 2, if (top) -2f else H, 7.32f, 2f))
        val spot = if (top) 11f else H - 11f
        drawCircle(LINES, g.m(0.4f), Offset(g.m(M + W / 2), g.m(M + spot)))
        // Penalty arc: the part of the 9.15 m circle around the spot that lies outside the box.
        val arcRect = r(W / 2 - 9.15f, spot - 9.15f, 18.3f, 18.3f)
        val sweep = 106.26f
        drawArc(LINES, if (top) 90f - sweep / 2 else 270f - sweep / 2, sweep, false, arcRect.topLeft, arcRect.size, style = line)
    }

    // Arrows (runs / passes)
    val arrows = if (draft != null) lineup.arrows + draft else lineup.arrows
    arrows.forEach { a ->
        val s = g.toPx(a.x1, a.y1)
        val t = g.toPx(a.x2, a.y2)
        drawLine(ARROW, s, t, g.m(0.6f), StrokeCap.Round, PathEffect.dashPathEffect(floatArrayOf(g.m(1.6f), g.m(1f))))
        val angle = atan2(t.y - s.y, t.x - s.x)
        rotateRad(angle, pivot = t) {
            val head = Path().apply {
                moveTo(t.x + g.m(0.6f), t.y)
                lineTo(t.x - g.m(1.6f), t.y - g.m(1.1f))
                lineTo(t.x - g.m(1.6f), t.y + g.m(1.1f))
                close()
            }
            drawPath(head, ARROW)
        }
    }

    fun label(text: String, center: Offset, sizeM: Float, color: Color, bold: FontWeight, shadow: Boolean = false) {
        val style = TextStyle(color = color, fontSize = (g.m(sizeM)).toSp(), fontWeight = bold)
        val layout = measurer.measure(text, style, maxLines = 1, overflow = TextOverflow.Clip)
        val topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f)
        if (shadow) drawText(measurer, text, topLeft + Offset(g.m(0.15f), g.m(0.15f)), style.copy(color = Color.Black.copy(alpha = 0.6f)))
        drawText(layout, topLeft = topLeft)
    }

    lineup.opp?.let { opp ->
        val kit = hexColor(opp.kit)
        val ink = contentColorFor(opp.kit)
        opp.players.forEach { p ->
            val c = g.toPx(p.x, p.y)
            drawCircle(kit, g.m(2.3f), c)
            drawCircle(Color.Black.copy(alpha = 0.45f), g.m(2.3f), c, style = Stroke(g.m(0.3f)))
            label(p.n.toString(), c, 2.1f, ink, FontWeight.Bold)
        }
    }

    val kit = hexColor(lineup.kit)
    val ink = contentColorFor(lineup.kit)
    lineup.players.forEachIndexed { i, p ->
        val c = g.toPx(p.x, p.y)
        if (i == selected) drawCircle(ARROW, g.m(3.9f), c, style = Stroke(g.m(0.45f)))
        drawCircle(kit, g.m(2.9f), c)
        drawCircle(Color.White, g.m(2.9f), c, style = Stroke(g.m(0.4f)))
        label(p.n.toString(), c, 2.6f, ink, FontWeight.ExtraBold)
        if (p.name.isNotBlank()) {
            val name = if (p.name.length > 14) p.name.take(13) + "…" else p.name
            label(name, c + Offset(0f, g.m(4.7f)), 2.05f, Color.White, FontWeight.SemiBold, shadow = true)
        }
    }
}
