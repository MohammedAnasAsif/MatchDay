package com.matchday.tracker.ui.tactics

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import com.matchday.tracker.MatchdayApp
import com.matchday.tracker.data.Lineup
import com.matchday.tracker.data.SavedLineup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class BoardState(
    val lineup: Lineup,
    val history: List<Lineup> = emptyList(),
    val savedId: String? = null,
    val saved: List<SavedLineup> = emptyList(),
    val tool: Tool = Tool.MOVE,
    val selected: Int? = null,
)

class TacticsViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as MatchdayApp
    val codec get() = app.codec
    private val store get() = app.store

    private val _state = MutableStateFlow(BoardState(lineup = store.draft() ?: codec.newLineup(), saved = store.saved()))
    val state: StateFlow<BoardState> = _state.asStateFlow()
    private var gestureStart: Lineup? = null

    private fun set(lineup: Lineup) {
        _state.update { it.copy(lineup = lineup) }
        store.saveDraft(lineup)
    }

    /** Apply a change that can be undone. */
    fun commit(next: Lineup, previous: Lineup = _state.value.lineup) {
        _state.update { it.copy(history = (it.history + previous).takeLast(MAX_HISTORY)) }
        set(next)
    }

    /** Live updates while dragging; one undo step per gesture. */
    fun onPitchChange(next: Lineup, final: Boolean) {
        if (!final) {
            if (gestureStart == null) gestureStart = _state.value.lineup
            set(next)
        } else {
            val start = gestureStart ?: _state.value.lineup
            gestureStart = null
            commit(next, start)
        }
    }

    fun undo() {
        val h = _state.value.history
        if (h.isEmpty()) return
        _state.update { it.copy(history = h.dropLast(1)) }
        set(h.last())
    }

    fun setTool(t: Tool) = _state.update { it.copy(tool = t, selected = if (t == Tool.DRAW) null else it.selected) }
    fun select(i: Int?) = _state.update { it.copy(selected = i) }

    fun rename(name: String) = set(_state.value.lineup.copy(name = name.take(40)))
    fun setKit(hex: String) = set(_state.value.lineup.copy(kit = hex))
    fun setFormation(id: String) = commit(codec.applyFormation(_state.value.lineup, id))
    fun clearArrows() = commit(_state.value.lineup.copy(arrows = emptyList()))

    fun updatePlayer(index: Int, number: Int, name: String) {
        val l = _state.value.lineup
        commit(l.copy(players = l.players.mapIndexed { i, p -> if (i == index) p.copy(n = number.coerceIn(0, 99), name = name.take(24)) else p }))
    }

    fun toggleOpponent() {
        val l = _state.value.lineup
        commit(l.copy(opp = if (l.opp != null) null else codec.opponentFor(if (l.formation == "custom") "4-4-2" else l.formation)))
    }

    fun setOpponentFormation(id: String) {
        val l = _state.value.lineup
        commit(l.copy(opp = codec.opponentFor(id, l.opp?.kit ?: "#1e88e5")))
    }

    fun setOpponentKit(hex: String) {
        val l = _state.value.lineup
        l.opp?.let { set(l.copy(opp = it.copy(kit = hex))) }
    }

    fun newLineup() {
        commit(codec.newLineup())
        _state.update { it.copy(savedId = null, selected = null) }
    }

    /** Opens a lineup from a share link or a match team sheet. */
    fun open(lineup: Lineup, savedId: String? = null) {
        commit(lineup)
        _state.update { it.copy(savedId = savedId, selected = null) }
    }

    fun save(asNew: Boolean) {
        val entry = store.save(_state.value.lineup, if (asNew) null else _state.value.savedId)
        _state.update { it.copy(savedId = entry.id, saved = store.saved()) }
    }

    fun delete(id: String) {
        store.delete(id)
        _state.update { it.copy(saved = store.saved(), savedId = if (it.savedId == id) null else it.savedId) }
    }

    private companion object {
        const val MAX_HISTORY = 50
    }
}
