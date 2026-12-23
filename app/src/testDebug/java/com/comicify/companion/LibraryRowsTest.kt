package com.comicify.companion

import com.comicify.feature.library.domain.LibraryComic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LibraryRowsTest {

    private val comic = LibraryComic(
        id = 7,
        documentUri = "content://secret/folder/comic.cbz",
        displayName = "comic.cbz",
        title = "Saga #3",
        series = "Saga",
        issueNumber = 3,
        coverPath = "/data/covers/7_0.jpg",
        coverAmbient = null,
        pageCount = 24,
        pageIndex = 23,
        completed = true,
        favorite = false,
        lastReadAt = null,
        shelved = true,
    )

    @Test
    fun `a comic says what it is and how far it was read`() {
        val row = comicRow(comic)
        assertEquals("7", row["id"])
        assertEquals(3, row["issue"])
        assertEquals(1, row["read"])
        assertEquals(23, row["page"])
    }

    @Test
    fun `what is not known is left out`() {
        assertFalse(comicRow(comic).keys.any { it in setOf("rating", "last", "writer", "artist", "sub") })
    }

    @Test
    fun `where the file is never leaves the app`() {
        assertFalse(comicRow(comic).values.any { it.toString().contains("/") })
    }

    @Test
    fun `the summary counts what was read`() {
        assertEquals(mapOf("v" to 1, "comics" to 2, "read" to 1), aboutRow(listOf(comic, comic.copy(completed = false))))
    }
}
