package com.matchday.tracker.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.matchday.tracker.data.Match
import com.matchday.tracker.ui.theme.Border
import com.matchday.tracker.ui.theme.LiveRed
import com.matchday.tracker.ui.theme.Muted
import com.matchday.tracker.ui.theme.Surface
import com.matchday.tracker.ui.theme.Surface2
import com.matchday.tracker.ui.theme.TextMain
import com.matchday.tracker.ui.theme.Warn
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/* ---------- formatting ---------- */

fun kickoffTime(utc: String): String = runCatching {
    Instant.parse(utc).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
}.getOrDefault("")

fun longKickoff(utc: String): String = runCatching {
    Instant.parse(utc).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.SHORT))
}.getOrDefault(utc)

enum class StatusKind { LIVE, HT, FT, UPCOMING, OFF }

data class StatusInfo(val label: String, val kind: StatusKind)

fun statusOf(status: String, minute: Int?, utcDate: String): StatusInfo = when (status) {
    "IN_PLAY" -> StatusInfo(minute?.let { "$it'" } ?: "Live", StatusKind.LIVE)
    "PAUSED" -> StatusInfo("HT", StatusKind.HT)
    "FINISHED", "AWARDED" -> StatusInfo("FT", StatusKind.FT)
    "POSTPONED" -> StatusInfo("Postp.", StatusKind.OFF)
    "SUSPENDED" -> StatusInfo("Susp.", StatusKind.OFF)
    "CANCELLED" -> StatusInfo("Canc.", StatusKind.OFF)
    else -> StatusInfo(kickoffTime(utcDate), StatusKind.UPCOMING)
}

fun stageLabel(stage: String?, matchday: Int?): String = when {
    matchday != null && (stage == null || stage == "REGULAR_SEASON") -> "Matchday $matchday"
    stage == null -> ""
    else -> stage.replace('_', ' ').lowercase().split(' ').joinToString(" ") { w -> w.replaceFirstChar { it.uppercase() } }
}

fun hexColor(hex: String): Color = runCatching { Color(0xFF000000 or hex.removePrefix("#").toLong(16)) }.getOrDefault(Color.Red)

fun contentColorFor(hex: String): Color {
    val n = hex.removePrefix("#").toLongOrNull(16) ?: 0
    val lum = (0.299 * ((n shr 16) and 255) + 0.587 * ((n shr 8) and 255) + 0.114 * (n and 255)) / 255
    return if (lum > 0.6) Color(0xFF111827) else Color.White
}

/* ---------- crests ---------- */

private fun badgeColor(tla: String): Color {
    var h = 0
    tla.forEach { h = (h * 31 + it.code) % 360 }
    return Color.hsl(h.toFloat(), 0.55f, 0.38f)
}

@Composable
fun Crest(url: String?, tla: String, size: Dp = 22.dp) {
    val fallback = @Composable {
        Box(Modifier.size(size).clip(CircleShape).background(badgeColor(tla)), contentAlignment = Alignment.Center) {
            Text(tla.take(3), color = Color.White, fontSize = (size.value * 0.32f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
        }
    }
    if (url == null) fallback() else SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        modifier = Modifier.size(size),
        contentScale = ContentScale.Fit,
        error = { fallback() },
        loading = { Box(Modifier.size(size).clip(CircleShape).background(Surface2)) },
    )
}

@Composable
fun Emblem(url: String?, size: Dp = 20.dp) {
    if (url == null) return
    SubcomposeAsyncImage(
        model = url,
        contentDescription = null,
        modifier = Modifier.size(size).clip(RoundedCornerShape(5.dp)).background(Color.White).padding(2.dp),
        contentScale = ContentScale.Fit,
        error = {},
    )
}

/* ---------- match list ---------- */

@Composable
fun CompetitionHeader(name: String, emblem: String?, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().background(Surface2).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Emblem(emblem)
        Text(name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = TextMain, modifier = Modifier.weight(1f))
        if (onClick != null) Text("Table ›", color = Muted, fontSize = 12.sp)
    }
}

@Composable
fun MatchRow(m: Match, onClick: () -> Unit) {
    val s = statusOf(m.status, m.minute, m.utcDate)
    val live = s.kind == StatusKind.LIVE || s.kind == StatusKind.HT
    val done = s.kind == StatusKind.FT
    val h = m.score.home
    val a = m.score.away
    fun weight(side: String): FontWeight =
        if (done && h != null && a != null && h != a && ((side == "home") == (h > a))) FontWeight.Bold else FontWeight.Normal
    fun dim(side: String): Boolean = done && h != null && a != null && h != a && ((side == "home") != (h > a))

    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(60.dp), contentAlignment = Alignment.Center) {
            Text(
                s.label,
                color = when (s.kind) { StatusKind.LIVE -> LiveRed; StatusKind.HT -> Warn; else -> Muted },
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamLine(m.home.crest, m.home.tla, m.home.shortName, weight("home"), dim("home"))
            TeamLine(m.away.crest, m.away.tla, m.away.shortName, weight("away"), dim("away"))
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val color = if (live) LiveRed else MaterialTheme.colorScheme.onSurface
            Text(h?.toString() ?: "", fontWeight = FontWeight.ExtraBold, color = color, modifier = Modifier.height(22.dp))
            Text(a?.toString() ?: "", fontWeight = FontWeight.ExtraBold, color = color, modifier = Modifier.height(22.dp))
        }
    }
}

@Composable
private fun TeamLine(crest: String?, tla: String, name: String, weight: FontWeight, dim: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.height(22.dp)) {
        Crest(crest, tla)
        Text(name, fontWeight = weight, color = if (dim) Muted else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Matches grouped by competition, in API order. */
fun groupByCompetition(matches: List<Match>): List<Pair<Match, List<Match>>> =
    matches.groupBy { it.competition.code }.values.map { it.first() to it }

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).background(Surface).border(1.dp, Border, RoundedCornerShape(14.dp)),
    ) { CompositionLocalProvider(LocalContentColor provides TextMain) { content() } }
}

@Composable
fun Divider() = HorizontalDivider(color = Border, thickness = 1.dp)

/* ---------- states ---------- */

@Composable
fun LoadingView() {
    Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.TopCenter) { CircularProgressIndicator() }
}

@Composable
fun ErrorView(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Couldn't load this", fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(message, color = Muted, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        Button(onClick = onRetry) { Text("Try again") }
    }
}

@Composable
fun EmptyView(title: String, body: String) {
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(body, color = Muted, textAlign = TextAlign.Center)
    }
}

@Composable
fun SampleBanner(mode: String?) {
    if (mode != "sample") return
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFF2A2205))
            .border(1.dp, Color(0xFF4A3B07), RoundedCornerShape(12.dp)).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Icons.Outlined.Info, null, tint = Color(0xFFF8DD8B), modifier = Modifier.size(18.dp))
        Text("Showing sample data. Add a free football-data.org key to the API for real matches.", color = Color(0xFFF8DD8B), fontSize = 13.sp)
    }
}
