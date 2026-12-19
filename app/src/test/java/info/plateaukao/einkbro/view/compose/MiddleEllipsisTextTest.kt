package info.plateaukao.einkbro.view.compose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MiddleEllipsisTextTest {

    @Test
    fun returnsOriginalWhenFits() {
        val result = ellipsizeMiddle("https://example.com") { it.length <= 30 }
        assertEquals("https://example.com", result)
    }

    @Test
    fun truncatesMiddleToMaxFittingLength() {
        val result = ellipsizeMiddle("https://example.com/very/long/path/article.html") { it.length <= 15 }
        assertEquals(15, result.length)
        assertTrue(result.contains("\u2026"))
        assertTrue(result.startsWith("https:/"))
        assertTrue(result.endsWith("le.html"))
    }

    @Test
    fun returnsEmptyWhenNotEvenEllipsisFits() {
        assertEquals("", ellipsizeMiddle("abcdef") { false })
    }

    @Test
    fun returnsEllipsisWhenOnlyOneCharFits() {
        assertEquals("\u2026", ellipsizeMiddle("abcdef") { it.length <= 1 })
    }

    @Test
    fun doesNotSplitSurrogatePairs() {
        // Each emoji is a UTF-16 surrogate pair (2 chars)
        val text = "\uD83D\uDE00\uD83D\uDE01\uD83D\uDE02\uD83D\uDE03\uD83D\uDE04\uD83D\uDE05"
        for (limit in 2..10) {
            val result = ellipsizeMiddle(text) { it.length <= limit }
            for (i in result.indices) {
                val c = result[i]
                if (Character.isHighSurrogate(c)) {
                    assertTrue(
                        "Unpaired high surrogate at $i in '$result'",
                        i + 1 < result.length && Character.isLowSurrogate(result[i + 1])
                    )
                }
                if (Character.isLowSurrogate(c)) {
                    assertFalse(
                        "Unpaired low surrogate at $i in '$result'",
                        i == 0 || !Character.isHighSurrogate(result[i - 1])
                    )
                }
            }
        }
    }
}
