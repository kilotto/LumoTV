package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Channel
import it.michele.lumo.data.xtream.Programme
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val day = 86_400L

    private fun programme(start: Long) = Programme(start, start + 3600, "P$start", "")

    private val list = listOf(
        programme(day + 3600),
        programme(day + 72_000),
        programme(2 * day + 3600),
        programme(2 * day + 70_000),
    )

    @Test fun ora_e_dopo() {
        val now = day + 4000
        assertEquals(list[0], Guide.now(list, now))
        assertEquals(list[1], Guide.next(list, now))
        assertEquals(list[0], Guide.initial(list, now))
        assertEquals(list[1], Guide.initial(list, day + 10_000))
        assertEquals(list.last(), Guide.initial(list, 10 * day))
    }

    @Test fun replay_solo_in_archivio() {
        val archive = Channel(1, 1, "Prova", null, "0", archiveDays = 2)
        val now = 5 * day
        assertTrue(Guide.canReplay(archive, programme(now - day), now))
        assertFalse(Guide.canReplay(archive, programme(now - 3 * day), now))
        assertFalse(Guide.canReplay(archive, programme(now + 60), now))
        assertFalse(Guide.canReplay(archive.copy(archiveDays = 0), programme(now - day), now))
    }

    @Test fun cambio_giorno_alla_stessa_ora() {
        assertEquals(listOf(day, 2 * day), Guide.days(list, utc))
        assertEquals(list[3], Guide.moveDay(list, list[1], 1, utc))
        assertEquals(list[0], Guide.moveDay(list, list[2], -1, utc))
        assertNull(Guide.moveDay(list, list[0], -1, utc))
        assertNull(Guide.moveDay(list, list[3], 1, utc))
    }
}
