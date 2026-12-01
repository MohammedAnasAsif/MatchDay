package com.matchday.tracker.ui.leagues

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matchday.tracker.data.Api
import com.matchday.tracker.data.CompetitionsResponse
import com.matchday.tracker.data.StandingRow
import com.matchday.tracker.data.StandingsResponse
import com.matchday.tracker.ui.PollingViewModel
import com.matchday.tracker.ui.common.Card
import com.matchday.tracker.ui.common.Crest
import com.matchday.tracker.ui.common.Divider
import com.matchday.tracker.ui.common.Emblem
import com.matchday.tracker.ui.common.EmptyView
import com.matchday.tracker.ui.common.ErrorView
import com.matchday.tracker.ui.common.LoadingView
import com.matchday.tracker.ui.common.SampleBanner
import com.matchday.tracker.ui.matches.PollWhileVisible
import com.matchday.tracker.ui.theme.Accent
import com.matchday.tracker.ui.theme.LiveRed
import com.matchday.tracker.ui.theme.Muted
import com.matchday.tracker.ui.theme.Surface2

class LeaguesViewModel : PollingViewModel<CompetitionsResponse>() {
    override suspend fun fetch() = Api.competitions()
}

class StandingsViewModel(private val code: String) : PollingViewModel<StandingsResponse>() {
    override suspend fun fetch() = Api.standings(code)
}

@Composable
fun LeaguesScreen(onLeague: (String) -> Unit) {
    val vm: LeaguesViewModel = viewModel()
    PollWhileVisible(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val data = state.data
        when {
            data == null && state.error != null -> item { ErrorView(state.error!!) { vm.refresh() } }
            data == null -> item { LoadingView() }
            else -> items(data.competitions, key = { it.code }) { c ->
                Card(Modifier.fillMaxWidth().clickable { onLeague(c.code) }) {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Emblem(c.emblem, 36.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name, fontWeight = FontWeight.Bold)
                            Text(c.area, color = Muted, fontSize = 13.sp)
                        }
                        Text("›", color = Muted, fontSize = 20.sp)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StandingsScreen(code: String, onBack: () -> Unit) {
    val vm: StandingsViewModel = viewModel(key = "standings-$code") { StandingsViewModel(code) }
    PollWhileVisible(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    val data = state.data
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(data?.competition?.name ?: "Table", fontSize = 17.sp)
                        data?.season?.let { Text("Season $it", fontSize = 12.sp, color = Muted) }
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
            )
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when {
                data == null && state.error != null -> item { ErrorView(state.error!!) { vm.refresh() } }
                data == null -> item { LoadingView() }
                data.tables.isEmpty() -> item { EmptyView("No table available", "This competition has no standings right now (knockout stage or between seasons).") }
                else -> {
                    item { SampleBanner(data.mode) }
                    items(data.tables) { table ->
                        Card(Modifier.fillMaxWidth()) {
                            Column {
                                table.group?.let {
                                    Text(it, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth().background(Surface2).padding(12.dp))
                                }
                                HeaderRow()
                                table.rows.forEach { r ->
                                    Divider()
                                    TableRow(r)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val COLS = listOf("P" to 30.dp, "GD" to 38.dp, "Pts" to 38.dp)

@Composable
private fun HeaderRow() {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Cell("#", 26.dp, Muted)
        Text("Team", color = Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        COLS.forEach { (label, w) -> Cell(label, w, Muted) }
        Cell("Form", 80.dp, Muted)
    }
}

@Composable
private fun TableRow(r: StandingRow) {
    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
        Cell(r.position.toString(), 26.dp)
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            Crest(r.team.crest, r.team.tla, 20.dp)
            Spacer(Modifier.width(8.dp))
            Text(r.team.shortName, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Cell(r.played.toString(), 30.dp)
        Cell(if (r.goalDifference > 0) "+${r.goalDifference}" else r.goalDifference.toString(), 38.dp)
        Cell(r.points.toString(), 38.dp, bold = true)
        Row(Modifier.width(80.dp), horizontalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterHorizontally)) {
            r.form.orEmpty().split(',').filter { it.isNotBlank() }.takeLast(5).forEach { f ->
                val bg = when (f) { "W" -> Accent; "L" -> LiveRed; else -> Color(0xFF9AA6B2) }
                Box(Modifier.size(14.dp).clip(RoundedCornerShape(4.dp)).background(bg), contentAlignment = Alignment.Center) {
                    Text(f, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, color = if (f == "L") Color.White else Color(0xFF08130C))
                }
            }
        }
    }
}

@Composable
private fun Cell(text: String, width: Dp, color: Color = Color.Unspecified, bold: Boolean = false) {
    Text(
        text,
        modifier = Modifier.width(width),
        textAlign = TextAlign.Center,
        fontSize = if (color == Muted) 12.sp else 14.sp,
        color = color,
        fontWeight = if (bold) FontWeight.ExtraBold else FontWeight.Normal,
    )
}
