package io.github.ito2takumi.lexiconquest.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Fetches word photos from the network (SPEC 5.8). Same as the Web version: a fixed URL if there is one,
 * otherwise the image of the Wikipedia article (pageimages, 480px).
 * Not saved on the device (only kept in memory, so it is gone when the app closes).
 * Returns null if there is no network or it cannot be fetched.
 */
class PhotoRepository {
    // In memory only: about 24MB. Results of "no image" are also remembered to avoid repeated requests
    private val images = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }
    private val misses = HashSet<String>()
    private val mutex = Mutex()

    suspend fun load(topic: String, url: String?): Bitmap? {
        val key = url ?: "wiki:$topic"
        mutex.withLock {
            images.get(key)?.let { return it }
            if (key in misses) return null
        }
        // Network errors are not remembered (it can be fetched once back online). Only "the article has no image" is remembered
        var noImage = false
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val imageUrl = url ?: wikipediaThumbnail(topic) ?: run { noImage = true; return@runCatching null }
                download(imageUrl)?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
            }.getOrNull()
        }
        mutex.withLock {
            if (bmp != null) images.put(key, bmp) else if (noImage) misses += key
        }
        return bmp
    }

    private fun wikipediaThumbnail(topic: String): String? {
        val api = "https://en.wikipedia.org/w/api.php?action=query&format=json&formatversion=2" +
            "&prop=pageimages&pithumbsize=480&redirects=1&titles=" + URLEncoder.encode(topic, "UTF-8")
        val body = download(api)?.toString(Charsets.UTF_8) ?: throw java.io.IOException("Wikipedia API failed")
        val pages = Json.parseToJsonElement(body).jsonObject["query"]?.jsonObject?.get("pages")?.jsonArray ?: return null
        return pages.firstOrNull()?.jsonObject?.get("thumbnail")?.jsonObject?.get("source")?.jsonPrimitive?.contentOrNull
    }

    private fun download(url: String): ByteArray? {
        val c = URL(url).openConnection() as HttpURLConnection
        return try {
            c.connectTimeout = 8_000
            c.readTimeout = 15_000
            // Wikipedia asks clients to identify themselves. Only a generic app name (no personal information)
            c.setRequestProperty("User-Agent", "LexiconQuestAndroid/0.1 (personal study app)")
            if (c.responseCode !in 200..299) null else c.inputStream.use { it.readBytes() }
        } finally {
            c.disconnect()
        }
    }
}
