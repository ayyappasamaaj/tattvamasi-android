package com.ayyappasamaaj.tattvamasi.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The website's /community-partners/app.json (website: pages/app_partners.py), as it sends it. */
class PartnersTest {
    @Test
    fun thePartnersInOrder() {
        val json = """{"version": 1, "url": "https://ayyappasamaaj.org/community-partners/", "partners": [
            {"name": "Seva Trust", "logo": "https://ayyappasamaaj.org/media/partners/seva.png", "width": 400, "height": 120,
             "website": "https://seva.example.org/", "description": ""},
            {"name": "Tall", "logo": "https://ayyappasamaaj.org/media/partners/tall.png", "width": 100, "height": 400,
             "website": "javascript:alert(1)", "description": ""},
            {"name": "No size", "logo": "https://ayyappasamaaj.org/media/partners/x.png", "width": null, "height": null,
             "website": "https://x.example.org/", "description": ""},
            {"name": "No logo", "logo": "", "website": "https://y.example.org/"}
        ]}"""
        val partners = parsePartners(json)!!
        assertEquals(listOf("Seva Trust", "Tall", "No size"), partners.map { it.name })  // no logo, left out
        assertEquals(400f / 120f, partners[0].ratio, 0.001f)
        assertEquals(0.8f, partners[1].ratio, 0.001f)  // a tall logo still gets a usable box
        assertEquals("", partners[1].website)  // not followed
        assertEquals(2.5f, partners[2].ratio, 0.001f)
    }

    @Test
    fun anotherVersionOrNotJsonIsntUsed() {
        assertNull(parsePartners("""{"version": 2, "partners": []}"""))
        assertNull(parsePartners("<html>"))
    }
}
