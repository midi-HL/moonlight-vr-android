package com.limelight.handbook

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HandbookDocumentUrlTest {
    @Test
    fun initialDocumentKeepsRequestedEncodedFragment() {
        val page = page("https://www.alkaidlab.com/docs/guide/start.html#controller%20setup")

        assertEquals(
            "https://www.alkaidlab.com/docs/guide/start.html#controller%20setup",
            HandbookUrlPolicy.documentUrl("https://www.alkaidlab.com/docs/guide/start.html", page)
        )
        assertNull(HandbookUrlPolicy.originCandidates(page).first().encodedFragment)
    }

    @Test
    fun displayAnchorPreservesFallbackResponseAndRedirectDestination() {
        val page = page("https://www.alkaidlab.com/docs/old.html?source=menu#section")

        assertEquals(
            "https://www.alkaidlab.cn/docs/guide/new.html?mode=compact#section",
            HandbookUrlPolicy.documentUrl(
                "https://www.alkaidlab.cn/docs/guide/new.html?mode=compact",
                page
            )
        )
    }

    @Test
    fun cachedDocumentUsesEachRequestedHistoryAnchorIndependently() {
        val baseUrl = "https://www.alkaidlab.com/docs/guide.html"
        val first = page("$baseUrl#first")
        val second = page("$baseUrl#second")

        assertEquals("$baseUrl#first", HandbookUrlPolicy.documentUrl(baseUrl, first))
        assertEquals("$baseUrl#second", HandbookUrlPolicy.documentUrl(baseUrl, second))
        assertEquals("$baseUrl#first", HandbookUrlPolicy.documentUrl(baseUrl, first))
        assertEquals(baseUrl, HandbookUrlPolicy.documentUrl(baseUrl, first.copy(encodedFragment = null)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun displayRejectsResponseOutsideTheExistingHandbookOrigins() {
        HandbookUrlPolicy.documentUrl("https://example.org/docs/guide.html", HandbookUrlPolicy.index)
    }

    private fun page(url: String) = requireNotNull(HandbookUrlPolicy.parse(url))
}
