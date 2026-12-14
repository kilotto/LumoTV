package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Programme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideGridTest {
    private val day = 86_400L
    private fun programme(start: Long, minutes: Long) = Programme(start, start + minutes * 60, "P$start", "")

    private val first = programme(day, 60)
    private val second = programme(day + 3600, 30)
    private val afterGap = programme(day + 7200, 60)
    private val tomorrow = programme(2 * day + 3600, 60)
    private val list = listOf(first, second, afterGap, tomorrow)

    @Test fun programma_a_quell_ora() {
        assertEquals(first, GuideGrid.at(list, day + 10))
        assertEquals(second, GuideGrid.at(list, day + 3600))
        // Nel buco vale il successivo, oltre la fine l'ultimo.
        assertEquals(afterGap, GuideGrid.at(list, day + 6000))
        assertEquals(tomorrow, GuideGrid.at(list, 9 * day))
        assertNull(GuideGrid.at(emptyList(), day))
    }

    @Test fun tra_due_sovrapposti_vale_il_piu_recente() {
        val overlapping = programme(day + 1800, 60)
        assertEquals(overlapping, GuideGrid.at(listOf(first, overlapping), day + 2000))
    }

    @Test fun caselle_senza_accavallamenti() {
        val overlapping = programme(day + 1800, 60)
        val ends = GuideGrid.cells(listOf(first, overlapping, afterGap)).map { it.second }
        assertEquals(listOf(overlapping.start, overlapping.stop, afterGap.stop), ends)
    }

    @Test fun sinistra_e_destra() {
        assertEquals(second, GuideGrid.step(list, first, 1))
        assertEquals(first, GuideGrid.step(list, second, -1))
        assertNull(GuideGrid.step(list, first, -1))
        assertNull(GuideGrid.step(list, tomorrow, 1))
        assertEquals(day + 100, GuideGrid.cursorOn(first, day + 100))
        assertEquals(second.start, GuideGrid.cursorOn(second, day + 100))
    }

    @Test fun finestra() {
        val nineThirty = 21 * 3600 + 35 * 60L
        val start = GuideGrid.window(nineThirty, null)
        assertEquals(21 * 3600L, start)
        // Finché si vede non si sposta nulla.
        assertEquals(start, GuideGrid.window(start + 3600, start))
        // Oltre il bordo destro, o prima del sinistro, si riallinea.
        assertEquals(start + 7200 - 1800, GuideGrid.window(start + 7200 + 60, start))
        assertEquals(start - 3600, GuideGrid.window(start - 1800 + 60, start))
    }

    @Test fun ancora_nel_buco() {
        assertEquals(afterGap.start, GuideGrid.anchor(afterGap, day + 6000))
        assertEquals(day + 10, GuideGrid.anchor(first, day + 10))
    }

    @Test fun salto_di_un_giorno() {
        assertEquals(day + 3600 + day, GuideGrid.jumpDay(list, day + 3600, 1))
        assertEquals(list.first().start, GuideGrid.jumpDay(list, day + 3600, -1))
        assertEquals(tomorrow.start, GuideGrid.jumpDay(list, tomorrow.start, 1))
    }

    @Test fun righe_a_schermo() {
        assertEquals(0, GuideGrid.top(row = 0, current = 0, count = 20, visible = 6))
        assertEquals(1, GuideGrid.top(row = 6, current = 0, count = 20, visible = 6))
        assertEquals(3, GuideGrid.top(row = 3, current = 8, count = 20, visible = 6))
        assertEquals(14, GuideGrid.top(row = 19, current = 0, count = 20, visible = 6))
        assertEquals(0, GuideGrid.top(row = 2, current = 4, count = 3, visible = 6))
    }
}
