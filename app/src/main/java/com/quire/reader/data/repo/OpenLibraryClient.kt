package com.quire.reader.data.repo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.quire.reader.data.entity.Book
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Optional metadata lookup against OpenLibrary. Always fails gracefully — if
 * the network is unavailable or the lookup misses, the book simply keeps its
 * filename-derived title.
 */
class OpenLibraryClient(
    private val context: Context
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val coversDir: File by lazy {
        File(context.cacheDir, "covers").apply { mkdirs() }
    }

    /**
     * Look up by ISBN, falling back to a title search. Returns the path to a
     * locally cached cover file (or null) plus title / author.
     */
    suspend fun lookup(
        isbn: String? = null,
        title: String? = null,
        author: String? = null
    ): Result = withContext(Dispatchers.IO) {
        val byIsbn = isbn?.takeIf { it.isNotBlank() }?.let { tryLookupByIsbn(it) }
        if (byIsbn != null) return@withContext byIsbn

        val byTitle = title?.takeIf { it.isNotBlank() }?.let { trySearchByTitle(it) }
        if (byTitle != null) return@withContext byTitle

        Result()
    }

    private fun tryLookupByIsbn(isbn: String): Result? {
        return runCatching {
            val cleaned = isbn.replace(Regex("[^0-9Xx]"), "")
            val url = URL("https://openlibrary.org/api/books?bibkeys=ISBN:$cleaned&format=json&jscmd=data")
            val conn = (url.openConnection() as HttpURLConnection)
            try {
                conn.connectTimeout = 6_000
                conn.readTimeout = 6_000
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val parsed = json.parseToJsonElement(body).jsonObjectOrNull() ?: return@runCatching null
                val entry = parsed["ISBN:$cleaned"]?.jsonObjectOrNull() ?: return@runCatching null
                val title = entry["title"]?.jsonStringOrNull()
                val author = entry["authors"]?.jsonArrayOrNull()?.firstOrNull()
                    ?.jsonObjectOrNull()?.get("name")?.jsonStringOrNull()
                val coverUrl = entry["cover"]?.jsonObjectOrNull()?.get("large")?.jsonStringOrNull()
                    ?: entry["cover"]?.jsonObjectOrNull()?.get("medium")?.jsonStringOrNull()
                val coverPath = coverUrl?.let { downloadCover(it, "isbn_${cleaned}") }
                Result(title = title, author = author, coverPath = coverPath, isbn = cleaned)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun trySearchByTitle(title: String): Result? {
        return runCatching {
            val q = URLEncoder.encode(title, "UTF-8")
            val url = URL("https://openlibrary.org/search.json?title=$q&limit=1")
            val conn = (url.openConnection() as HttpURLConnection)
            try {
                conn.connectTimeout = 6_000
                conn.readTimeout = 6_000
                if (conn.responseCode != 200) return@runCatching null
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val root = json.parseToJsonElement(body).jsonObjectOrNull() ?: return@runCatching null
                val docs = root["docs"]?.jsonArrayOrNull() ?: return@runCatching null
                val first = docs.firstOrNull()?.jsonObjectOrNull() ?: return@runCatching null
                val resTitle = first["title"]?.jsonStringOrNull() ?: title
                val resAuthor = first["author_name"]?.jsonArrayOrNull()?.firstOrNull()?.jsonStringOrNull()
                val coverId = first["cover_i"]?.jsonStringOrNull()
                val coverUrl = coverId?.let { "https://covers.openlibrary.org/b/id/$it-L.jpg" }
                val coverPath = coverUrl?.let { downloadCover(it, "title_${title.hashCode()}") }
                Result(title = resTitle, author = resAuthor, coverPath = coverPath)
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun downloadCover(url: String, key: String): String? {
        return runCatching {
            val target = File(coversDir, "$key.jpg")
            if (target.exists() && target.length() > 0) return target.absolutePath
            val u = URL(url)
            val conn = (u.openConnection() as HttpURLConnection)
            try {
                conn.connectTimeout = 6_000
                conn.readTimeout = 8_000
                if (conn.responseCode != 200) return null
                val bitmap: Bitmap? = conn.inputStream.use { input ->
                    BitmapFactory.decodeStream(input)
                }
                if (bitmap == null) return null
                FileOutputStream(target).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
                }
                target.absolutePath
            } finally {
                conn.disconnect()
            }
        }.onFailure { Log.w(TAG, "cover download failed: ${it.message}") }.getOrNull()
    }

    data class Result(
        val title: String? = null,
        val author: String? = null,
        val coverPath: String? = null,
        val isbn: String? = null
    )

    // ---- tiny JSON helpers (no external JSON parser dependency needed) ----

    private fun kotlinx.serialization.json.JsonElement.jsonObjectOrNull():
        kotlinx.serialization.json.JsonObject? = runCatching {
        this as kotlinx.serialization.json.JsonObject
    }.getOrNull()

    private fun kotlinx.serialization.json.JsonElement.jsonArrayOrNull():
        kotlinx.serialization.json.JsonArray? = runCatching {
        this as kotlinx.serialization.json.JsonArray
    }.getOrNull()

    private fun kotlinx.serialization.json.JsonElement.jsonStringOrNull(): String? = runCatching {
        (this as kotlinx.serialization.json.JsonPrimitive).content
    }.getOrNull()

    companion object { private const val TAG = "OpenLibraryClient" }
}
