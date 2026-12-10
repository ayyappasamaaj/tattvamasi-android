package com.ayyappasamaaj.tattvamasi.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The website's /api/core/site-messages/ (website: core/api/views.py SiteMessagesAPI), as it sends it. */
class SiteMessagesTest {
    private val site = "https://ayyappasamaaj.org"

    @Test
    fun messagesWithTheirLinksMadeWhole() {
        val json = """{"messages": [
            {"text": "Donate by Dec 31 for a 2026 tax deduction. 🙏", "link": "/donate/", "link_text": "Donate now"},
            {"text": "Special event", "link": "https://ayyappasamaaj.org/events/x/2026-12-12/", "link_text": "Register now"},
            {"text": "No link", "link": "", "link_text": ""},
            {"text": "Odd link", "link": "javascript:alert(1)", "link_text": "Click"},
            {"text": "  ", "link": "/x/", "link_text": "Empty"}
        ], "live": null}"""
        val messages = parseSiteMessages(json, site)!!
        assertEquals(4, messages.size)  // a message with no words is left out
        assertEquals(SiteMessage("Donate by Dec 31 for a 2026 tax deduction. 🙏", "https://ayyappasamaaj.org/donate/", "Donate now"), messages[0])
        assertEquals("https://ayyappasamaaj.org/events/x/2026-12-12/", messages[1].link)
        assertEquals(SiteMessage("No link", "", ""), messages[2])
        assertEquals(SiteMessage("Odd link", "", ""), messages[3])  // not followed, and no link words
    }

    @Test
    fun notThatJson() {
        assertNull(parseSiteMessages("<html>", site))
        assertEquals(emptyList<SiteMessage>(), parseSiteMessages("""{"messages": [], "live": null}""", site))
    }
}
