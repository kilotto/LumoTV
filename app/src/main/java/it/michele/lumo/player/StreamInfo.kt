package it.michele.lumo.player

/** Descrizione leggibile di ciò che si sta riproducendo, per la barra informazioni. */
object StreamInfo {
    data class Audio(val mimeType: String?, val channels: Int, val supported: Boolean)

    /** Avviso quando il server manda il canale incompleto; null se ci sono video e audio. */
    fun missing(hasVideo: Boolean, hasAudio: Boolean): String? = when {
        hasVideo && hasAudio -> null
        hasVideo -> "Il server trasmette questo canale senza audio."
        hasAudio -> "Il server trasmette solo l'audio di questo canale, senza video."
        else -> null
    }?.plus(" Prova un'altra versione dello stesso canale.")

    fun video(mimeType: String?, width: Int, height: Int): String {
        val codec = when (mimeType) {
            "video/avc" -> "H.264"
            "video/hevc" -> "HEVC"
            "video/mpeg2" -> "MPEG-2"
            else -> mimeType?.substringAfter('/') ?: "sconosciuto"
        }
        return if (width > 0 && height > 0) "$codec ${width}×$height" else codec
    }

    fun audio(tracks: List<Audio>): String {
        if (tracks.isEmpty()) return "Nessuna traccia audio"
        val track = tracks.firstOrNull { it.supported } ?: tracks.first()
        val codec = when (track.mimeType) {
            "audio/mp4a-latm" -> "AAC"
            "audio/ac3" -> "Dolby Digital"
            "audio/eac3", "audio/eac3-joc" -> "Dolby Digital Plus"
            "audio/mpeg" -> "MP3"
            "audio/mpeg-L2" -> "MPEG Layer II"
            else -> track.mimeType?.substringAfter('/') ?: "sconosciuto"
        }
        val layout = when (track.channels) {
            1 -> " mono"
            2 -> " stereo"
            6 -> " 5.1"
            else -> ""
        }
        return "Audio $codec$layout" + if (track.supported) "" else " (non supportato)"
    }
}
