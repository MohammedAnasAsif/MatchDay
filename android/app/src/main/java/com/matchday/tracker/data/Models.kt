package com.matchday.tracker.data

import kotlinx.serialization.Serializable

// API response shapes. See shared/README.md for the contract.

@Serializable
data class Competition(val code: String, val name: String, val area: String = "", val emblem: String? = null)

@Serializable
data class Team(val id: Long, val name: String, val shortName: String, val tla: String, val crest: String? = null)

@Serializable
data class CompetitionRef(val code: String, val name: String, val emblem: String? = null)

@Serializable
data class ScorePair(val home: Int? = null, val away: Int? = null)

@Serializable
data class Score(val home: Int? = null, val away: Int? = null, val halfTime: ScorePair = ScorePair())

@Serializable
data class Match(
    val id: Long,
    val utcDate: String,
    val status: String,
    val minute: Int? = null,
    val competition: CompetitionRef,
    val matchday: Int? = null,
    val stage: String? = null,
    val home: Team,
    val away: Team,
    val score: Score = Score(),
)

@Serializable
data class MatchEvent(
    val type: String, // GOAL | CARD | SUB
    val minute: Int? = null,
    val team: String, // home | away
    val player: String? = null,
    val assist: String? = null,
    val detail: String? = null,
    val card: String? = null,
    val playerIn: String? = null,
    val playerOut: String? = null,
)

@Serializable
data class SheetPlayer(val name: String, val position: String? = null, val shirtNumber: Int? = null)

@Serializable
data class TeamSheet(val formation: String? = null, val players: List<SheetPlayer> = emptyList(), val bench: List<SheetPlayer> = emptyList())

@Serializable
data class Lineups(val home: TeamSheet? = null, val away: TeamSheet? = null)

@Serializable
data class MatchDetail(
    val id: Long,
    val utcDate: String,
    val status: String,
    val minute: Int? = null,
    val competition: CompetitionRef,
    val matchday: Int? = null,
    val stage: String? = null,
    val home: Team,
    val away: Team,
    val score: Score = Score(),
    val venue: String? = null,
    val referee: String? = null,
    val events: List<MatchEvent> = emptyList(),
    val lineups: Lineups = Lineups(),
) {
    fun asMatch() = Match(id, utcDate, status, minute, competition, matchday, stage, home, away, score)
}

@Serializable
data class StandingRow(
    val position: Int,
    val team: Team,
    val played: Int,
    val won: Int,
    val draw: Int,
    val lost: Int,
    val goalsFor: Int,
    val goalsAgainst: Int,
    val goalDifference: Int,
    val points: Int,
    val form: String? = null,
)

@Serializable
data class StandingTable(val group: String? = null, val rows: List<StandingRow> = emptyList())

@Serializable
data class MatchesResponse(val date: String, val mode: String = "live", val matches: List<Match> = emptyList())

@Serializable
data class LiveResponse(val mode: String = "live", val matches: List<Match> = emptyList())

@Serializable
data class MatchResponse(val mode: String = "live", val match: MatchDetail)

@Serializable
data class StandingsResponse(
    val mode: String = "live",
    val competition: Competition,
    val season: String? = null,
    val tables: List<StandingTable> = emptyList(),
)

@Serializable
data class CompetitionsResponse(val competitions: List<Competition> = emptyList())

val LIVE_STATUSES = setOf("IN_PLAY", "PAUSED")
val Match.isLive get() = status in LIVE_STATUSES
