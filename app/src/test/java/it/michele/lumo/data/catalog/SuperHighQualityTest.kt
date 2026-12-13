package it.michele.lumo.data.catalog

import it.michele.lumo.data.xtream.Category
import it.michele.lumo.data.xtream.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Solo nomi inventati. */
class SuperHighQualityTest {
    @Test fun marcatoriComeParoleIntere() {
        listOf("Canale 4K HEVC", "Canale UHD", "IT | Canale ᴿᴬᵂ", "Canale (2160p)", "Film REMUX", "Canale ⁴ᴷ")
            .forEach { assertTrue(it, SuperHighQuality.matches(it)) }
        listOf("Canale FHD", "Canale HD", "Rawhide TV", "Canale 4Kids", "Canale H265")
            .forEach { assertFalse(it, SuperHighQuality.matches(it)) }
    }
}
