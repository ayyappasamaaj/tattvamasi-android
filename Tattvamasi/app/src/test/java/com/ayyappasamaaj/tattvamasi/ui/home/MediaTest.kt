package com.ayyappasamaaj.tattvamasi.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** The website's /videos/app.json (website: pages/app_media.py), as it sends it. */
class MediaTest {
    private val feed = """
        {"version": 1, "url": "https://ayyappasamaaj.org/videos/", "years": [
          {"year": 2026, "videos": [
            {"title": "Mandala Pooja", "date": "2026-12-07", "url": "https://www.youtube.com/watch?v=abc123DEF45",
             "platform": "YouTube", "thumbnail": "https://i.ytimg.com/vi/abc123DEF45/hqdefault.jpg",
             "facebook_url": "https://www.facebook.com/ayyappa.samaaj.us/videos/1/",
             "event": {"name": "Mandala Pooja", "url": "https://ayyappasamaaj.org/events/mandala-pooja/2026-12-07/"}},
            {"title": "Vishu", "date": "2026-04-14", "url": "https://www.facebook.com/ayyappa.samaaj.us/videos/2/",
             "platform": "Facebook", "thumbnail": "", "facebook_url": "", "event": null},
            {"title": "Broken", "date": "2026-01-01", "url": "javascript:alert(1)"}
          ]},
          {"year": 2025, "videos": []}
        ]}
    """

    @Test
    fun theVideosByYear() {
        val years = parseMedia(feed)!!
        assertEquals(listOf(2026), years.map { it.year })  // a year with no videos is left out
        val (mandala, vishu) = years[0].videos
        assertEquals(2, years[0].videos.size)  // a link that isn't https is left out
        assertEquals(LocalDate.of(2026, 12, 7), mandala.date)
        assertEquals("Dec 7, 2026 · YouTube", mandala.meta)
        assertEquals("Mandala Pooja", mandala.eventName)
        assertEquals("https://www.facebook.com/ayyappa.samaaj.us/videos/1/", mandala.facebookUrl)
        assertEquals("", vishu.thumbnail)
        assertEquals("", vishu.eventUrl)
        assertEquals("Apr 14, 2026 · Facebook", vishu.meta)
    }

    @Test
    fun anotherVersionOrNotJsonIsntUsed() {
        assertNull(parseMedia("""{"version": 2, "years": []}"""))
        assertNull(parseMedia("<html>"))
        assertEquals(emptyList<MediaYear>(), parseMedia("""{"version": 1, "years": []}"""))
    }
}
