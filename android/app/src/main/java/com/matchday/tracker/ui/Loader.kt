package com.matchday.tracker.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

data class Load<T>(val data: T? = null, val error: String? = null, val loading: Boolean = true, val refreshing: Boolean = false)

/**
 * Loads data and keeps it fresh. [refreshMs] decides the next poll from the latest data
 * (e.g. faster while a match is live); return null to stop. Call [start] when the screen
 * becomes visible and [stop] when it's hidden, so nothing polls in the background.
 */
abstract class PollingViewModel<T> : ViewModel() {
    protected abstract suspend fun fetch(): T

    /** Delay before the next refresh, or null to stop polling. */
    protected open fun refreshMs(data: T): Long? = null

    private val _state = MutableStateFlow(Load<T>())
    val state: StateFlow<Load<T>> = _state.asStateFlow()
    private var job: Job? = null

    fun start() {
        if (job?.isActive == true) return
        job = viewModelScope.launch {
            while (isActive) {
                val next = try {
                    val data = fetch()
                    _state.value = Load(data = data, loading = false)
                    refreshMs(data)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.value = _state.value.copy(error = e.message ?: "Something went wrong", loading = false, refreshing = false)
                    30_000L
                }
                if (next == null) break
                delay(next)
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Pull-to-refresh / retry. With [clear], drops the old data first (e.g. another day was picked). */
    fun refresh(clear: Boolean = false) {
        _state.value = if (clear) Load() else _state.value.copy(refreshing = _state.value.data != null, loading = _state.value.data == null, error = null)
        stop()
        start()
    }
}
