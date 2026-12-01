package com.matchday.tracker.ui.matches

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.matchday.tracker.data.Api
import com.matchday.tracker.data.LiveResponse
import com.matchday.tracker.data.Match
import com.matchday.tracker.data.MatchesResponse
import com.matchday.tracker.data.isLive
import com.matchday.tracker.ui.Load
import com.matchday.tracker.ui.PollingViewModel
import com.matchday.tracker.ui.common.Card
import com.matchday.tracker.ui.common.CompetitionHeader
import com.matchday.tracker.ui.common.Divider
import com.matchday.tracker.ui.common.EmptyView
import com.matchday.tracker.ui.common.ErrorView
import com.matchday.tracker.ui.common.LoadingView
import com.matchday.tracker.ui.common.MatchRow
import com.matchday.tracker.ui.common.SampleBanner
import com.matchday.tracker.ui.common.groupByCompetition
import com.matchday.tracker.ui.theme.Accent
import com.matchday.tracker.ui.theme.AccentInk
import com.matchday.tracker.ui.theme.Border
import com.matchday.tracker.ui.theme.LiveRed
import com.matchday.tracker.ui.theme.Muted
import com.matchday.tracker.ui.theme.Surface
import com.matchday.tracker.ui.theme.TextMain
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/** Starts polling while the screen is visible and stops when it isn't. */
@Composable
fun PollWhileVisible(vm: PollingViewModel<*>) {
    LifecycleStartEffect(vm) {
        vm.start()
        onStopOrDispose { vm.stop() }
    }
}

class MatchesViewModel : PollingViewModel<MatchesResponse>() {
    @Volatile var selected: LocalDate = LocalDate.now()
        private set

    override suspend fun fetch() = Api.matches(selected)
    override fun refreshMs(data: MatchesResponse) =
        if (data.matches.any { it.isLive }) 30_000L else if (data.date == LocalDate.now().toString()) 60_000L else null

    fun select(date: LocalDate) {
        if (date == selected) return
        selected = date
        refresh(clear = true)
    }
}

class LiveViewModel : PollingViewModel<LiveResponse>() {
    override suspend fun fetch() = Api.live()
    override fun refreshMs(data: LiveResponse) = 20_000L
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchesScreen(onMatch: (Long) -> Unit, onStandings: (String) -> Unit) {
    val vm: MatchesViewModel = viewModel()
    PollWhileVisible(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }
    val days = remember(today) { (-3..7).map { today.plusDays(it.toLong()) } }
    var selected by rememberSaveable { mutableStateOf(vm.selected.toString()) }
    var comp by rememberSaveable { mutableStateOf("ALL") }
    val dateList = rememberLazyListState()

    LaunchedEffect(Unit) { dateList.scrollToItem((days.indexOfFirst { it.toString() == selected } - 1).coerceAtLeast(0)) }

    Column(Modifier.fillMaxSize()) {
        LazyRow(
            state = dateList,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(days) { d ->
                val active = d.toString() == selected
                val top = when (d) {
                    today -> "Today"
                    today.minusDays(1) -> "Yesterday"
                    today.plusDays(1) -> "Tomorrow"
                    else -> d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
                }
                Column(
                    Modifier.width(78.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (active) Accent else Surface)
                        .border(1.dp, if (active) Accent else Border, RoundedCornerShape(12.dp))
                        .clickable {
                            selected = d.toString()
                            comp = "ALL"
                            vm.select(d)
                        }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(top, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = if (active) AccentInk else TextMain)
                    Text(
                        "${d.dayOfMonth} ${d.month.getDisplayName(TextStyle.SHORT, Locale.getDefault())}",
                        fontSize = 12.sp,
                        color = if (active) AccentInk.copy(alpha = 0.75f) else Muted,
                    )
                }
            }
        }

        val matches = state.data?.matches.orEmpty()
        val comps = matches.map { it.competition.code to it.competition.name }.distinct()
        if (comps.size > 1) {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("ALL" to "All") + comps) { (code, name) ->
                    FilterChip(
                        selected = comp == code,
                        onClick = { comp = code },
                        label = { Text(name) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = TextMain, selectedLabelColor = Surface),
                    )
                }
            }
        }

        PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
            MatchListContent(
                state = state,
                matches = matches.filter { comp == "ALL" || it.competition.code == comp },
                mode = state.data?.mode,
                emptyTitle = "No matches on this day",
                emptyBody = "Try another date, or check the Leagues tab for tables.",
                onRetry = { vm.refresh() },
                onMatch = onMatch,
                onStandings = onStandings,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiveScreen(onMatch: (Long) -> Unit, onStandings: (String) -> Unit) {
    val vm: LiveViewModel = viewModel()
    PollWhileVisible(vm)
    val state by vm.state.collectAsStateWithLifecycle()
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = { vm.refresh() }, modifier = Modifier.fillMaxSize()) {
        MatchListContent(
            state = state,
            matches = state.data?.matches.orEmpty(),
            mode = state.data?.mode,
            emptyTitle = "No matches in play right now",
            emptyBody = "Check the Matches tab for upcoming kick-offs.",
            onRetry = { vm.refresh() },
            onMatch = onMatch,
            onStandings = onStandings,
            header = "Updates automatically while open",
        )
    }
}

@Composable
private fun MatchListContent(
    state: Load<*>,
    matches: List<Match>,
    mode: String?,
    emptyTitle: String,
    emptyBody: String,
    onRetry: () -> Unit,
    onMatch: (Long) -> Unit,
    onStandings: (String) -> Unit,
    header: String? = null,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (header != null) item { Text(header, color = Muted, fontSize = 13.sp) }
        item { SampleBanner(mode) }
        when {
            state.data == null && state.error != null -> item { ErrorView(state.error, onRetry) }
            state.data == null -> item { LoadingView() }
            matches.isEmpty() -> item { EmptyView(emptyTitle, emptyBody) }
            else -> {
                val live = matches.count { it.isLive }
                if (live > 0 && header == null) item { Text("$live live now", color = LiveRed, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
                items(groupByCompetition(matches), key = { it.first.competition.code }) { (first, group) ->
                    Card(Modifier.fillMaxWidth()) {
                        Column {
                            CompetitionHeader(first.competition.name, first.competition.emblem) { onStandings(first.competition.code) }
                            group.forEachIndexed { i, m ->
                                if (i > 0) Divider()
                                MatchRow(m) { onMatch(m.id) }
                            }
                        }
                    }
                }
                if (state.error != null) item { Box(Modifier.fillMaxWidth().padding(8.dp)) { Text("Couldn't refresh: ${state.error}", color = Muted, fontSize = 12.sp) } }
            }
        }
    }
}
