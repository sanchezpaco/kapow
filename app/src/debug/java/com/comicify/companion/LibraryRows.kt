package com.comicify.companion

import com.comicify.feature.library.domain.LibraryComic

private const val CONTRACT_VERSION = 1

internal fun aboutRow(comics: List<LibraryComic>): Map<String, Any> = mapOf(
    "v" to CONTRACT_VERSION,
    "comics" to comics.size,
    "read" to comics.count { it.completed },
)

internal fun comicRow(comic: LibraryComic): Map<String, Any> = listOfNotNull(
    "id" to comic.id.toString(),
    "name" to comic.title,
    "series" to comic.series,
    comic.issueNumber?.let { "issue" to it },
    comic.storyTitle?.let { "sub" to it },
    comic.writer?.let { "writer" to it },
    comic.penciller?.let { "artist" to it },
    comic.pageCount?.let { "pages" to it },
    "page" to comic.pageIndex,
    "read" to if (comic.completed) 1 else 0,
    "fav" to if (comic.favorite) 1 else 0,
    comic.rating.takeIf { it > 0 }?.let { "rating" to it },
    comic.lastReadAt?.let { "last" to it },
    "added" to comic.addedAt,
).toMap()
