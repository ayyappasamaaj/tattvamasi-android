package com.ayyappasamaaj.tattvamasi.ui.events

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanchangamTest {
    // As the website publishes Dec 8, 2026 (panchangam/summary.py)
    private val record = mapOf(
        "date" to "2026-12-08", "vasaram" to "Bhauma", "varsham" to "Parabhava", "ayanam" to "Dakshinaayana",
        "rithuSolar" to "Sharad", "rithuLunar" to "Sharad", "masamSolar" to "Vrischika/Karthigai",
        "masamLunar" to "Karthika", "paksham" to "Krishna",
        "thithi" to listOf(mapOf("name" to "Amavasya", "from" to "", "until" to "16:51")),
        "thithiText" to "Amavasya until 16:51, then Prathama from 16:52",
        "nakshatramText" to "Jyeshta all day",
        "rahuKalam" to mapOf("start" to "14:24", "end" to "15:36"),
        "yamaGandam" to mapOf("start" to "09:34", "end" to "10:47"),
    )

    @Test fun `a day with no panchangam is null`() {
        assertNull(parsePanchangam(null))
        assertNull(parsePanchangam("x"))
        assertNull(parsePanchangam(mapOf("date" to "2028-01-01")))
    }

    @Test fun `the rows are the website's, in its order`() {
        val rows = parsePanchangam(record)!!.rows
        assertEquals(listOf("Varsham", "Ayanam", "Rithu", "Masam", "Paksham", "Thithi", "Nakshatram", "Vasaram",
            "Rahu kalam", "Yama Gandam"), rows.map { it.first })
        assertEquals("Sharad", rows[2].second)
        assertEquals("Vrischika/Karthigai (solar), Karthika (lunar)", rows[3].second)
        assertEquals("Amavasya until 16:51, then Prathama from 16:52", rows[5].second)
        assertEquals("14:24 – 15:36", rows[8].second)
    }

    @Test fun `empty fields are left out`() {
        val day = parsePanchangam(record + mapOf("varsham" to "", "rahuKalam" to mapOf("start" to "", "end" to "")))!!
        assertEquals(listOf("Ayanam", "Rithu", "Masam", "Paksham", "Thithi", "Nakshatram", "Vasaram", "Yama Gandam"),
            day.rows.map { it.first })
    }
}
