package com.matchday.tracker.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

// Lineup format v1 – see shared/README.md. Mirrors web/lib/lineup.ts.

@Serializable
data class FormationSlot(val n: Int, val role: String, val x: Double, val y: Double)

@Serializable
data class Formation(val id: String, val players: List<FormationSlot>)

@Serializable
data class FormationsFile(val formations: List<Formation>)

@Serializable
data class LineupPlayer(val n: Int, val name: String, val x: Double, val y: Double)

@Serializable
data class OpponentPlayer(val n: Int, val x: Double, val y: Double)

@Serializable
data class Arrow(val x1: Double, val y1: Double, val x2: Double, val y2: Double)

@Serializable
data class Opponent(val kit: String, val players: List<OpponentPlayer>)

@Serializable
data class Lineup(
    val v: Int = 1,
    val name: String = "My XI",
    val formation: String = "4-3-3",
    val kit: String = KIT_COLORS[0],
    val players: List<LineupPlayer>,
    val arrows: List<Arrow> = emptyList(),
    val opp: Opponent? = null,
)

@Serializable
data class SavedLineup(val id: String, val savedAt: Long, val lineup: Lineup)

val KIT_COLORS = listOf("#d32f2f", "#1e88e5", "#f5f5f5", "#111827", "#fbc02d", "#43a047", "#8e24aa", "#fb8c00", "#00acc1", "#6d4c41")

const val CUSTOM_FORMATION = "custom"

fun clampPct(v: Double): Double = (min(100.0, max(0.0, v)) * 10).roundToInt() / 10.0

/** Pure lineup logic, shared by the UI and unit tests. */
class LineupCodec(val formations: List<Formation>) {
    private val json = Json { encodeDefaults = true; explicitNulls = true }

    fun formation(id: String): Formation = formations.firstOrNull { it.id == id } ?: formations.first()

    fun newLineup(formationId: String = "4-3-3"): Lineup {
        val f = formation(formationId)
        return Lineup(formation = f.id, players = f.players.map { LineupPlayer(it.n, it.role, it.x, it.y) })
    }

    /** Move players into a formation's positions, keeping names and numbers. */
    fun applyFormation(l: Lineup, formationId: String): Lineup {
        val f = formation(formationId)
        return l.copy(formation = f.id, players = l.players.mapIndexed { i, p -> p.copy(x = f.players[i].x, y = f.players[i].y) })
    }

    /** The opponent occupies the other half: mirror the formation (their goal is at y = 100). */
    fun opponentFor(formationId: String, kit: String = KIT_COLORS[1]): Opponent =
        Opponent(kit, formation(formationId).players.map { OpponentPlayer(it.n, clampPct(100 - it.x), clampPct(100 - it.y)) })

    /** Build a lineup from a real team sheet (match screen → "Open in tactics board"). */
    fun fromTeamSheet(teamName: String, sheet: TeamSheet, kit: String = KIT_COLORS[0]): Lineup {
        val f = formations.firstOrNull { it.id == sheet.formation } ?: formation("4-3-3")
        val players = f.players.mapIndexed { i, slot ->
            val p = sheet.players.getOrNull(i)
            LineupPlayer(p?.shirtNumber ?: slot.n, p?.name?.let(::shortName) ?: slot.role, slot.x, slot.y)
        }
        return Lineup(name = teamName.take(40), formation = f.id, kit = kit, players = players)
    }

    fun encode(l: Lineup): String {
        val text = json.encodeToString(Lineup.serializer(), validate(json.encodeToJsonElement(Lineup.serializer(), l)) ?: l)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray(Charsets.UTF_8))
    }

    /** Parses untrusted data (share link). Returns null when it isn't a valid lineup. */
    fun decode(data: String): Lineup? = runCatching {
        val text = String(Base64.getUrlDecoder().decode(data.trim()), Charsets.UTF_8)
        validate(Json.parseToJsonElement(text))
    }.getOrNull()

    /** Finds `l=<data>` in a share URL (or its fragment) and decodes it. */
    fun decodeFromUrl(url: String): Lineup? {
        val match = Regex("[#&?]l=([A-Za-z0-9_-]+)").find(url) ?: return null
        return decode(match.groupValues[1])
    }

    fun shareUrl(webBase: String, l: Lineup) = "${webBase.trimEnd('/')}/tactics/#l=${encode(l)}"

    fun validate(raw: JsonElement): Lineup? {
        val o = raw as? JsonObject ?: return null
        if (o.num("v")?.toInt() != 1) return null
        val rawPlayers = (o["players"] as? JsonArray) ?: return null
        if (rawPlayers.size != 11) return null
        val players = rawPlayers.mapIndexed { i, el ->
            val p = el as? JsonObject ?: JsonObject(emptyMap())
            LineupPlayer(
                n = (p.num("n")?.roundToInt() ?: (i + 1)).coerceIn(0, 99),
                name = p.str("name").orEmpty().take(24),
                x = clampPct(p.num("x") ?: 50.0),
                y = clampPct(p.num("y") ?: 50.0),
            )
        }
        val arrows = ((o["arrows"] as? JsonArray) ?: JsonArray(emptyList())).take(50).mapNotNull { el ->
            val a = el as? JsonObject ?: return@mapNotNull null
            Arrow(clampPct(a.num("x1") ?: 0.0), clampPct(a.num("y1") ?: 0.0), clampPct(a.num("x2") ?: 0.0), clampPct(a.num("y2") ?: 0.0))
        }
        val opp = (o["opp"] as? JsonObject)?.let { oo ->
            val ops = (oo["players"] as? JsonArray)?.takeIf { it.size == 11 } ?: return@let null
            Opponent(
                kit = oo.str("kit")?.takeIf(::isColor) ?: KIT_COLORS[1],
                players = ops.mapIndexed { i, el ->
                    val p = el as? JsonObject ?: JsonObject(emptyMap())
                    OpponentPlayer((p.num("n")?.roundToInt() ?: (i + 1)).coerceIn(0, 99), clampPct(p.num("x") ?: 50.0), clampPct(p.num("y") ?: 50.0))
                },
            )
        }
        val formationId = o.str("formation")
        return Lineup(
            v = 1,
            name = o.str("name")?.take(40)?.ifBlank { null } ?: "My XI",
            formation = if (formations.any { it.id == formationId }) formationId!! else CUSTOM_FORMATION,
            kit = o.str("kit")?.takeIf(::isColor) ?: KIT_COLORS[0],
            players = players,
            arrows = arrows,
            opp = opp,
        )
    }

    fun encodeSaved(list: List<SavedLineup>): String = json.encodeToString(kotlinx.serialization.builtins.ListSerializer(SavedLineup.serializer()), list)

    fun decodeSaved(text: String?): List<SavedLineup> {
        if (text.isNullOrBlank()) return emptyList()
        return runCatching {
            Json.parseToJsonElement(text).jsonArray.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val lineup = o["lineup"]?.let(::validate) ?: return@mapNotNull null
                SavedLineup(o.str("id") ?: return@mapNotNull null, o.num("savedAt")?.toLong() ?: 0L, lineup)
            }.sortedByDescending { it.savedAt }
        }.getOrDefault(emptyList())
    }

    fun encodeLineup(l: Lineup): String = json.encodeToString(Lineup.serializer(), l)
    fun decodeLineup(text: String?): Lineup? = text?.let { runCatching { validate(Json.parseToJsonElement(it)) }.getOrNull() }

    companion object {
        fun parseFormations(text: String): List<Formation> =
            Json { ignoreUnknownKeys = true }.decodeFromString(FormationsFile.serializer(), text).formations

        fun shortName(full: String): String {
            val parts = full.trim().split(Regex("\\s+"))
            return if (parts.size > 1) parts.drop(1).joinToString(" ") else full
        }

        fun isColor(c: String) = Regex("^#[0-9a-fA-F]{6}$").matches(c)
    }
}

private fun JsonObject.num(key: String): Double? {
    val el = this[key] ?: return null
    if (el is JsonNull) return null
    return runCatching { el.jsonPrimitive.doubleOrNull ?: el.jsonPrimitive.intOrNull?.toDouble() }.getOrNull()?.takeIf { it.isFinite() }
}

private fun JsonObject.str(key: String): String? {
    val el = this[key] ?: return null
    if (el is JsonNull) return null
    return runCatching { el.jsonPrimitive.contentOrNull }.getOrNull()
}
