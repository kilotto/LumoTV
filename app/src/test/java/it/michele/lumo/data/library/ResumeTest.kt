package it.michele.lumo.data.library

import it.michele.lumo.data.xtream.Episode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResumeTest {
    private val episodes = listOf(episode("a", 1, 1), episode("b", 1, 2), episode("c", 2, 1))
    private val seen = WatchProgress.WATCHED
    private val half = WatchProgress(120_000, 600_000)

    private fun episode(id: String, season: Int, number: Int) = Episode(id, season, number, id, "mp4")

    private fun resume(progress: Map<String, WatchProgress>, last: String?) =
        Resume.of(episodes, progress, last)!!.let { Triple(it.episode.id, it.kind, it.startMillis) }

    @Test fun maiCominciata() {
        assertEquals(Triple("a", Resume.Kind.START, 0L), resume(emptyMap(), null))
        assertNull(Resume.of(emptyList(), emptyMap(), null))
    }

    @Test fun aMeta() {
        assertEquals(Triple("b", Resume.Kind.CONTINUE, 120_000L), resume(mapOf("b" to half), "b"))
    }

    @Test fun finitoPassaAlSeguenteAncheDiStagione() {
        assertEquals(Triple("c", Resume.Kind.NEXT, 0L), resume(mapOf("b" to seen), "b"))
    }

    @Test fun saltaQuelliGiaVisti() {
        assertEquals(Triple("c", Resume.Kind.NEXT, 0L), resume(mapOf("a" to seen, "b" to seen), "a"))
    }

    @Test fun vistoTuttoSiRicomincia() {
        assertEquals(Triple("a", Resume.Kind.AGAIN, 0L), resume(mapOf("c" to seen), "c"))
    }

    @Test fun segnatoComeNonVisto() {
        assertEquals(Triple("b", Resume.Kind.START, 0L), resume(emptyMap(), "b"))
    }
}
