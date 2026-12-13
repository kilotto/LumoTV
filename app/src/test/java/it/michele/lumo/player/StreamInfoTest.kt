package it.michele.lumo.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamInfoTest {
    @Test fun descriveVideoEAudio() {
        assertEquals("H.264 1280×720", StreamInfo.video("video/avc", 1280, 720))
        assertEquals("HEVC", StreamInfo.video("video/hevc", -1, -1))
        assertEquals(
            "Audio MPEG Layer II stereo (non supportato)",
            StreamInfo.audio(listOf(StreamInfo.Audio("audio/mpeg-L2", 2, false))),
        )
    }

    @Test fun preferisceLaTracciaSupportata() = assertEquals(
        "Audio AAC 5.1",
        StreamInfo.audio(
            listOf(StreamInfo.Audio("audio/ac3", 2, false), StreamInfo.Audio("audio/mp4a-latm", 6, true)),
        ),
    )

    @Test fun avvisaSeMancaUnaTraccia() {
        assertEquals(null, StreamInfo.missing(hasVideo = true, hasAudio = true))
        assertTrue(StreamInfo.missing(hasVideo = true, hasAudio = false)!!.contains("senza audio"))
        assertTrue(StreamInfo.missing(hasVideo = false, hasAudio = true)!!.contains("senza video"))
    }

    @Test fun senzaAudio() = assertEquals("Nessuna traccia audio", StreamInfo.audio(emptyList()))
}
