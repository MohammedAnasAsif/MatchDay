package com.matchday.tracker

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.SvgDecoder
import com.matchday.tracker.data.Lineup
import com.matchday.tracker.data.LineupCodec
import com.matchday.tracker.data.SavedLineup
import kotlinx.coroutines.flow.MutableStateFlow
import java.util.UUID

class MatchdayApp : Application(), ImageLoaderFactory {
    lateinit var codec: LineupCodec
        private set
    lateinit var store: LineupStore
        private set

    /** A lineup waiting to be opened on the tactics board (from a share link or a match's team sheet). */
    val pendingLineup = MutableStateFlow<Lineup?>(null)

    override fun onCreate() {
        super.onCreate()
        val formations = assets.open("formations.json").bufferedReader().use { LineupCodec.parseFormations(it.readText()) }
        codec = LineupCodec(formations)
        store = LineupStore(this, codec)
    }

    // Team crests are often SVG files.
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .components { add(SvgDecoder.Factory()) }
        .crossfade(true)
        .build()
}

val Context.app: MatchdayApp get() = applicationContext as MatchdayApp

/** Saved lineups and the current draft, stored on this device only. */
class LineupStore(context: Context, private val codec: LineupCodec) {
    private val prefs = context.getSharedPreferences("lineups", Context.MODE_PRIVATE)

    fun saved(): List<SavedLineup> = codec.decodeSaved(prefs.getString(KEY_SAVED, null))

    fun save(lineup: Lineup, id: String? = null): SavedLineup {
        val entry = SavedLineup(id ?: UUID.randomUUID().toString(), System.currentTimeMillis(), lineup)
        val list = listOf(entry) + saved().filter { it.id != entry.id }
        prefs.edit().putString(KEY_SAVED, codec.encodeSaved(list)).apply()
        return entry
    }

    fun delete(id: String) {
        prefs.edit().putString(KEY_SAVED, codec.encodeSaved(saved().filter { it.id != id })).apply()
    }

    fun draft(): Lineup? = codec.decodeLineup(prefs.getString(KEY_DRAFT, null))
    fun saveDraft(l: Lineup) = prefs.edit().putString(KEY_DRAFT, codec.encodeLineup(l)).apply()

    private companion object {
        const val KEY_SAVED = "saved.v1"
        const val KEY_DRAFT = "draft.v1"
    }
}
