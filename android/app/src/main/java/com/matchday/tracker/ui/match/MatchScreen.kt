package com.matchday.tracker.ui.match

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SportsSoccer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matchday.tracker.data.Api
import com.matchday.tracker.data.KIT_COLORS
import com.matchday.tracker.data.MatchDetail
import com.matchday.tracker.data.MatchEvent
import com.matchday.tracker.data.MatchResponse
import com.matchday.tracker.data.TeamSheet
import com.matchday.tracker.data.isLive
import com.matchday.tracker.ui.PollingViewModel
import com.matchday.tracker.ui.common.Card
import com.matchday.tracker.ui.common.Crest
import com.matchday.tracker.ui.common.Divider
import com.matchday.tracker.ui.common.Emblem
import com.matchday.tracker.ui.common.ErrorView
import com.matchday.tracker.ui.common.LoadingView
import com.matchday.tracker.ui.common.SampleBanner
import com.matchday.tracker.ui.common.StatusKind
import com.matchday.tracker.ui.common.longKickoff
import com.matchday.tracker.ui.common.stageLabel
import com.matchday.tracker.ui.common.statusOf
import com.matchday.tracker.ui.matches.PollWhileVisible
import com.matchday.tracker.ui.theme.Accent
import com.matchday.tracker.ui.theme.LiveRed
import com.matchday.tracker.ui.theme.Muted
import com.matchday.tracker.ui.theme.Surface2
import com.matchday.tracker.ui.theme.Warn
import java.time.Instant

class MatchViewModel(private val id: Long) : PollingViewModel<MatchResponse>() {
    override suspend fun fetch() = Api.match(id)
    override fun refreshMs(data: MatchResponse): Long? {
        val m = data.match
        if (m.asMatch().isLive) return 20_000L
        val kickoff = runCatching { Instant.parse(m.utcDate).toEpochMilli() }.getOrDefault(0L)
        return if (m.status != "FINISHED" && kickoff - System.currentTimeMillis() < 30 * 60_000) 60_000L else null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchScreen(id: Long, onBack: () -> Unit, onOpenLineup: (String, TeamSheet, String) -> Unit) {
    val vm: MatchViewModel = viewModel(key = "match-$id") { MatchViewModel(id) }
    PollWhileVisible(vm)
    val state by vm.state.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(state.data?.match?.competition?.name ?: "Match", fontSize = 17.sp) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { pad ->
        PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize().padding(pad)) {
            val data = state.data
            when {
                data == null && state.error != null -> ErrorView(state.error!!) { vm.refresh() }
                data == null -> LoadingView()
                else -> MatchContent(data.match, data.mode, onOpenLineup)
            }
        }
    }
}

@Composable
private fun MatchContent(m: MatchDetail, mode: String, onOpenLineup: (String, TeamSheet, String) -> Unit) {
    val status = statusOf(m.status, m.minute, m.utcDate)
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { SampleBanner(mode) }
        item { Hero(m) }
        if (m.score.home != null) {
            item { SectionTitle("Timeline") }
            item {
                Card(Modifier.fillMaxWidth()) {
                    if (m.events.isEmpty()) {
                        Text("No events yet.", color = Muted, modifier = Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
                    } else {
                        Column(Modifier.padding(vertical = 6.dp)) { m.events.forEach { EventRow(it) } }
                    }
                }
            }
        }
        if (m.lineups.home != null || m.lineups.away != null) {
            item { SectionTitle("Lineups") }
            item { LineupCard(m.home.shortName, m.lineups.home, KIT_COLORS[0], onOpenLineup) }
            item { LineupCard(m.away.shortName, m.lineups.away, KIT_COLORS[1], onOpenLineup) }
        }
        item { SectionTitle("Match info") }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Info("Kick-off", longKickoff(m.utcDate))
                    m.venue?.let { Info("Venue", it) }
                    m.referee?.let { Info("Referee", it) }
                    Info("Competition", listOf(m.competition.name, stageLabel(m.stage, m.matchday)).filter { it.isNotBlank() }.joinToString(" · "))
                    if (status.kind == StatusKind.FT && m.score.halfTime.home != null) Info("Half-time", "${m.score.halfTime.home} – ${m.score.halfTime.away}")
                }
            }
        }
    }
}

@Composable
private fun Hero(m: MatchDetail) {
    val s = statusOf(m.status, m.minute, m.utcDate)
    val live = s.kind == StatusKind.LIVE || s.kind == StatusKind.HT
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(vertical = 20.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Emblem(m.competition.emblem)
                Text(listOf(m.competition.name, stageLabel(m.stage, m.matchday)).filter { it.isNotBlank() }.joinToString(" · "), color = Muted, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeroTeam(m.home.crest, m.home.tla, m.home.shortName, Modifier.weight(1f))
                Text(
                    if (m.score.home != null) "${m.score.home} – ${m.score.away}" else "vs",
                    fontSize = 40.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (live) LiveRed else Color.Unspecified,
                )
                HeroTeam(m.away.crest, m.away.tla, m.away.shortName, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            val (label, color, bg) = when (s.kind) {
                StatusKind.LIVE -> Triple("Live · ${s.label}", LiveRed, Color(0xFF3A1214))
                StatusKind.HT -> Triple("Half-time", Warn, Color(0xFF3A2D05))
                StatusKind.FT -> Triple("Full-time", Color.Unspecified, Surface2)
                StatusKind.UPCOMING -> Triple("Kick-off ${s.label}", Color.Unspecified, Surface2)
                StatusKind.OFF -> Triple(s.label, Color.Unspecified, Surface2)
            }
            Text(label, color = color, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 4.dp))
            if (live && m.score.halfTime.home != null && s.kind != StatusKind.HT) {
                Spacer(Modifier.height(6.dp))
                Text("HT ${m.score.halfTime.home} – ${m.score.halfTime.away}", color = Muted, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun HeroTeam(crest: String?, tla: String, name: String, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Crest(crest, tla, 56.dp)
        Text(name, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2)
    }
}

@Composable
private fun EventRow(e: MatchEvent) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) { if (e.team == "home") EventText(e, Alignment.End) }
        Text(e.minute?.let { "$it'" } ?: "", color = Muted, fontWeight = FontWeight.ExtraBold, modifier = Modifier.width(52.dp), textAlign = TextAlign.Center)
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (e.team == "away") EventText(e, Alignment.Start) }
    }
}

@Composable
private fun EventText(e: MatchEvent, align: Alignment.Horizontal) {
    Column(horizontalAlignment = align) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            when (e.type) {
                "GOAL" -> Icon(Icons.Filled.SportsSoccer, "Goal", Modifier.size(16.dp))
                "CARD" -> Box(Modifier.size(width = 10.dp, height = 14.dp).clip(RoundedCornerShape(2.dp)).background(if (e.card == "YELLOW") Color(0xFFF5C518) else Color(0xFFE53935)))
                else -> Icon(Icons.Filled.SwapHoriz, "Substitution", Modifier.size(16.dp), tint = Accent)
            }
            Text(if (e.type == "SUB") e.playerIn.orEmpty() else e.player.orEmpty(), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
        val sub = when (e.type) {
            "GOAL" -> listOfNotNull(e.detail, e.assist?.let { "Assist: $it" }).joinToString(" · ")
            "SUB" -> "Off: ${e.playerOut.orEmpty()}"
            else -> ""
        }
        if (sub.isNotBlank()) Text(sub, color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun LineupCard(name: String, sheet: TeamSheet?, kit: String, onOpenLineup: (String, TeamSheet, String) -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                sheet?.formation?.let { Text(it, color = Muted, fontSize = 13.sp) }
            }
            if (sheet == null) {
                Text("Not announced yet", color = Muted, modifier = Modifier.padding(top = 6.dp))
                return@Column
            }
            Spacer(Modifier.height(8.dp))
            sheet.players.forEach { p ->
                Row(Modifier.padding(vertical = 2.dp)) {
                    Text(p.shirtNumber?.toString() ?: "", color = Muted, modifier = Modifier.width(28.dp), textAlign = TextAlign.End)
                    Spacer(Modifier.width(10.dp))
                    Text(p.name, fontSize = 14.sp)
                }
            }
            if (sheet.players.size >= 11) {
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { onOpenLineup(name, sheet, kit) }) { Text("Open in tactics board") }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text.uppercase(), color = Muted, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp, modifier = Modifier.padding(top = 8.dp))
}

@Composable
private fun Info(label: String, value: String) {
    Column {
        Text(label, color = Muted, fontSize = 12.sp)
        Text(value)
    }
    Divider()
}
