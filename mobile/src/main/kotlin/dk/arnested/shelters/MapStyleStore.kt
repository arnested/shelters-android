package dk.arnested.shelters

import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.net.URLConnection

/**
 * Keeps a copy of the map style, which describes the colors and lines of the map.
 * Without a network connection, the map library waits for the style and shows nothing.
 */
internal class MapStyleStore(
    private val directory: File,
    private val now: () -> Long = System::currentTimeMillis,
) {
    /** Returns null if the style is not on the phone and the download fails. */
    fun load(address: String): String? {
        val file = File(directory, "map-${address.substringAfterLast('/')}.json")
        val isNew = now() - file.lastModified() in 0 until MAXIMUM_AGE_MILLIS
        if (!isNew || read(file) == null) download(address, file)
        return read(file)
    }

    private fun read(file: File): String? = if (file.exists()) file.readText().takeIf(::isStyle) else null

    private fun download(
        address: String,
        file: File,
    ) {
        try {
            val connection: URLConnection = URI(address).toURL().openConnection()
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            val style = connection.getInputStream().use { it.reader().readText() }
            if (!isStyle(style)) return
            val temporary = File.createTempFile("map", ".tmp", directory)
            temporary.writeText(style)
            if (!temporary.renameTo(file)) temporary.delete()
        } catch (_: IOException) {
            // The app uses the old copy.
        }
    }

    /** The answer can be something else, for example the sign-in page of a wireless network. */
    private fun isStyle(text: String): Boolean =
        try {
            val layers = JSONObject(text).getJSONArray("layers")
            (0 until layers.length()).all { layers.get(it) is JSONObject }
        } catch (_: JSONException) {
            false
        }

    private companion object {
        const val MAXIMUM_AGE_MILLIS = 24 * 60 * 60 * 1000L
        const val TIMEOUT_MILLIS = 10_000
    }
}
