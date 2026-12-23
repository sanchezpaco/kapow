package com.comicify.companion

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.comicify.feature.library.data.LibraryRepository
import com.comicify.feature.library.domain.LibraryComic
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException

private const val ABOUT = 1
private const val COMICS = 2
private const val COVER = 3
private const val JSON_COLUMN = "json"
private const val READ_MODE = "r"

class LibraryProvider : ContentProvider() {

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Dependencies {
        fun library(): LibraryRepository
    }

    private val appContext: Context by lazy { requireNotNull(context).applicationContext }

    private val repository: LibraryRepository by lazy {
        EntryPointAccessors.fromApplication(appContext, Dependencies::class.java).library()
    }

    private val routes: UriMatcher by lazy {
        val authority = "${appContext.packageName}.library"
        UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(authority, "about", ABOUT)
            addURI(authority, "comics", COMICS)
            addURI(authority, "cover/#", COVER)
        }
    }

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?,
    ): Cursor? = when (routes.match(uri)) {
        ABOUT -> cursorOf(listOf(aboutRow(comics())))
        COMICS -> cursorOf(comics().map(::comicRow))
        else -> null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != READ_MODE || routes.match(uri) != COVER) throw FileNotFoundException("No such cover")
        val cover = comics().firstOrNull { it.id.toString() == uri.lastPathSegment }?.coverPath
            ?: throw FileNotFoundException("No such cover")
        return ParcelFileDescriptor.open(File(cover), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException(READ_ONLY)

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<String>?): Int =
        throw UnsupportedOperationException(READ_ONLY)

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int =
        throw UnsupportedOperationException(READ_ONLY)

    private fun comics(): List<LibraryComic> = runBlocking { repository.library.first() }

    private fun cursorOf(rows: List<Map<String, Any>>): Cursor =
        MatrixCursor(arrayOf(JSON_COLUMN), rows.size).apply {
            rows.forEach { addRow(arrayOf(JSONObject(it).toString())) }
        }

    private companion object {
        const val READ_ONLY = "This provider is read-only"
    }
}
