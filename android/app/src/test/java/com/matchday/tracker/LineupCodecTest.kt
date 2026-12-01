package com.matchday.tracker

import com.matchday.tracker.data.Arrow
import com.matchday.tracker.data.LineupCodec
import com.matchday.tracker.data.SheetPlayer
import com.matchday.tracker.data.TeamSheet
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LineupCodecTest {
    private val codec = LineupCodec(LineupCodec.parseFormations(File("../../shared/formations.json").readText()))

    /** Produced by the website's encoder (web/lib/lineup.ts) for a 3-5-2 named "Ünïcode XI ⚽". */
    private val webLink =
        "eyJ2IjoxLCJuYW1lIjoiw5xuw69jb2RlIFhJIOKavSIsImZvcm1hdGlvbiI6IjMtNS0yIiwia2l0IjoiI2QzMmYyZiIsInBsYXllcnMiOlt7Im4iOjEsIm5hbWUiOiJLZWVwZXIiLCJ4Ijo1MCwieSI6Nn0seyJuIjo1LCJuYW1lIjoiQ0IiLCJ4Ijo3MiwieSI6MjJ9LHsibiI6NCwibmFtZSI6IkNCIiwieCI6NTAsInkiOjIwfSx7Im4iOjMsIm5hbWUiOiJDQiIsIngiOjI4LCJ5IjoyMn0seyJuIjoyLCJuYW1lIjoiUldCIiwieCI6ODgsInkiOjQ4fSx7Im4iOjgsIm5hbWUiOiJDTSIsIngiOjY2LCJ5Ijo0OH0seyJuIjo2LCJuYW1lIjoiRE0iLCJ4Ijo1MCwieSI6NDB9LHsibiI6MTAsIm5hbWUiOiJDTSIsIngiOjM0LCJ5Ijo0OH0seyJuIjoxMSwibmFtZSI6IkxXQiIsIngiOjEyLCJ5Ijo0OH0seyJuIjo5LCJuYW1lIjoiU1QiLCJ4Ijo2MCwieSI6NzR9LHsibiI6NywibmFtZSI6IlNUIiwieCI6NDAsInkiOjc0fV0sImFycm93cyI6W3sieDEiOjUwLCJ5MSI6NDAsIngyIjo3MC41LCJ5MiI6NjB9XSwib3BwIjpudWxsfQ"

    @Test fun formationsHaveElevenPlayers() {
        assertTrue(codec.formations.size >= 5)
        codec.formations.forEach { assertEquals(it.id, 11, it.players.size) }
    }

    @Test fun roundTrip() {
        val l = codec.newLineup("4-2-3-1").copy(name = "Test ⚽", arrows = listOf(Arrow(10.0, 20.0, 30.0, 40.0)), opp = codec.opponentFor("4-4-2"))
        assertEquals(l, codec.decode(codec.encode(l)))
    }

    @Test fun decodesLinkMadeByTheWebsite() {
        val l = codec.decodeFromUrl("https://example.com/tactics/#l=$webLink")
        assertNotNull(l)
        assertEquals("Ünïcode XI ⚽", l!!.name)
        assertEquals("3-5-2", l.formation)
        assertEquals("Keeper", l.players[0].name)
        assertEquals(70.5, l.arrows[0].x2, 0.0)
        assertNull(l.opp)
    }

    @Test fun rejectsBrokenData() {
        assertNull(codec.decode("not-base64!!"))
        assertNull(codec.decode("eyJ2IjoyfQ")) // {"v":2}
        assertNull(codec.decodeFromUrl("https://example.com/tactics/"))
    }

    @Test fun clampsUntrustedValues() {
        val player = """{"n":150,"name":"x","x":-20,"y":180}"""
        val json = """{"v":1,"name":"","kit":"red","formation":"9-9-9","players":[${List(11) { player }.joinToString(",")}]}"""
        val l = codec.validate(Json.parseToJsonElement(json))!!
        assertEquals("My XI", l.name)
        assertEquals("#d32f2f", l.kit)
        assertEquals("custom", l.formation)
        assertEquals(99, l.players[0].n)
        assertEquals(0.0, l.players[0].x, 0.0)
        assertEquals(100.0, l.players[0].y, 0.0)
    }

    @Test fun teamSheetFillsFormation() {
        val sheet = TeamSheet("4-4-2", (1..11).map { SheetPlayer("First Last$it", null, it + 10) })
        val l = codec.fromTeamSheet("Arsenal", sheet)
        assertEquals("4-4-2", l.formation)
        assertEquals(11, l.players[0].n)
        assertEquals("Last1", l.players[0].name)
    }

    @Test fun opponentIsMirrored() {
        assertEquals(94.0, codec.opponentFor("4-3-3").players[0].y, 0.0) // keeper at the far end
    }

    /** Writes a link for the reverse check (website decoding an Android-made link). */
    @Test fun writesLinkForWebCheck() {
        File("build").mkdirs()
        File("build/android-link.txt").writeText(codec.encode(codec.newLineup("5-3-2").copy(name = "From Android")))
    }
}
