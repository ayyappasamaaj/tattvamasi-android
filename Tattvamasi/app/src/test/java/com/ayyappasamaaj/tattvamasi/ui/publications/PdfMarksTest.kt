package com.ayyappasamaaj.tattvamasi.ui.publications

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The website's answers for marking mistakes (website: bhajans/pdf_corrections_api.py), as it sends them. */
class PdfMarksTest {
    private val mark = """{"id": 7, "page": 2, "x": 0.4, "y": 0.25, "word": "Saranam", "note": "should be Sharanam?",
        "status": "open", "by": "Editor", "at": "Dec 9, 2026",
        "doc_url": "https://docs.google.com/document/d/DOC/edit?disco=C1", "doc_problem": "", "on_this_file": true}"""

    @Test
    fun userInfoSaysWhoCanMark() {
        assertTrue(parseCanMark("""{"id": 1, "username": "editor", "groups": [], "can_mark_pdfs": true}"""))
        assertFalse(parseCanMark("""{"id": 2, "username": "member", "groups": [], "can_mark_pdfs": false}"""))
        assertFalse(parseCanMark("""{"id": 3, "username": "old-website"}"""))  // before the website had it
        assertFalse(parseCanMark("not json"))
    }

    @Test
    fun aPdfsOpenMarks() {
        val marks = parseMarks("""{"corrections": [$mark]}""")
        assertEquals(1, marks.size)
        with(marks[0]) {
            assertEquals(7, id); assertEquals(2, page); assertEquals(0.4f, x); assertEquals(0.25f, y)
            assertEquals("Saranam", word); assertEquals("Editor", by); assertTrue(onThisFile)
        }
        assertEquals(emptyList<PdfMark>(), parseMarks("""{"error": "Only staff who can edit PDFs can mark mistakes."}"""))
    }

    @Test
    fun savedSaysWhetherTheDocGotAComment() {
        val withDoc = parseMarks("""{"corrections": [$mark]}""")[0]
        assertEquals("Saved, and added as a comment on the Google Doc.", savedMessage(withDoc))
        val noDoc = withDoc.copy(docUrl = "", docProblem = "No Google Doc for this PDF in the Publications tracker.")
        assertEquals("Saved. No Google Doc for this PDF in the Publications tracker.", savedMessage(noDoc))
    }

    @Test
    fun refusalsAreShownInTheWebsitesWords() {
        assertEquals("Say what's wrong (or tap on the word itself).",
            parseMarkError("""{"error": "Say what's wrong (or tap on the word itself)."}"""))
        assertNull(parseMarkError("<html>"))
    }
}
