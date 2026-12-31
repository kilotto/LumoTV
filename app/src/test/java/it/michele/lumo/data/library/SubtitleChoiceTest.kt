package it.michele.lumo.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SubtitleChoiceTest {
    private val italian = SubtitleTrack("it", null, false)
    private val forced = SubtitleTrack("it", null, true)
    private val english = SubtitleTrack("en", "SDH", false)
    private val unknown = SubtitleTrack(null, null, false)

    @Test
    fun savedChoiceComesBackTheSame() {
        listOf(
            SubtitleChoice.Off,
            SubtitleChoice.On(forced, 2),
            SubtitleChoice.On(SubtitleTrack(null, "Nome | con barre", false), 0),
            SubtitleChoice.On(unknown, 1),
        ).forEach { assertEquals(it, SubtitleChoice.decode(it.encode())) }
    }

    @Test
    fun unreadableTextIsIgnored() {
        listOf("", "on", "on|x|0|it|", "altro|0|0|it|").forEach { assertNull(SubtitleChoice.decode(it)) }
    }

    @Test
    fun picksTheSameTrack() {
        assertEquals(2, SubtitleChoice.On(forced, 2).pick(listOf(english, italian, forced)))
        assertEquals(1, SubtitleChoice.On(italian, 1).pick(listOf(italian, italian)))
        assertEquals(1, SubtitleChoice.On(unknown, 1).pick(listOf(unknown, unknown)))
    }

    @Test
    fun inAnotherFileKeepsTheLanguage() {
        // Ordine diverso, poi solo la versione forzata.
        assertEquals(0, SubtitleChoice.On(italian, 1).pick(listOf(italian, english)))
        assertEquals(1, SubtitleChoice.On(italian, 0).pick(listOf(english, forced)))
    }

    @Test
    fun withoutAMatchPicksNothing() {
        assertNull(SubtitleChoice.On(italian, 0).pick(listOf(english)))
        assertNull(SubtitleChoice.On(unknown, 0).pick(listOf(english)))
        assertNull(SubtitleChoice.On(italian, 0).pick(emptyList()))
    }
}
