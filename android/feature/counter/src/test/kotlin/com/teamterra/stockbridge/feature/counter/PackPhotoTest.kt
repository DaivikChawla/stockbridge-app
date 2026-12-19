package com.teamterra.stockbridge.feature.counter

import com.teamterra.stockbridge.feature.counter.ui.packPhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Every item in the 31-item live demo catalogue maps to its own pack thumbnail (p73). */
class PackPhotoTest {
    private val allLiveIds =
        listOf(
            "parle_g_10",
            "parle_g_50",
            "goodday_10",
            "goodday_20",
            "surf_10",
            "surf_20",
            "maggi_14",
            "maggi_56",
            "horlicks_500",
            "bournvita_500",
            "bread_400",
            "tata_salt_1kg",
            "dettol_75",
            "colgate_100",
            "lays_10",
            "kurkure_10",
            "dairymilk_10",
            "kissan_jam_200",
            "amul_butter_100",
            "amul_taaza_500",
            "md_dahi_400",
            "aashirvaad_atta_5kg",
            "fortune_soya_1l",
            "tata_sampann_toor_1kg",
            "india_gate_basmati_1kg",
            "everest_garam_masala_100",
            "mdh_chana_masala_100",
            "haldiram_bhujia_200",
            "parachute_100",
            "vim_bar_10",
            "harpic_500"
        )

    @Test
    fun allThirtyOneLiveCatalogueItemsHaveUniquePackPhotos() {
        val drawables = allLiveIds.map { id ->
            val res = packPhoto(id)
            assertNotNull("Missing pack photo for $id", res)
            res
        }
        assertEquals(31, drawables.toSet().size)
    }

    @Test
    fun unknownItemReturnsNull() {
        assertNull(packPhoto("unknown_item_id"))
    }
}
