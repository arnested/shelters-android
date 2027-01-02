package dk.arnested.shelters.data

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream

/**
 * Keeps the newest usable shelter file.
 *
 * The app comes with a file, so the store always has data. An update replaces
 * the data only if the new file is complete and readable.
 *
 * The functions read files and use the network. Do not call them on the main thread.
 */
class ShelterStore(
    private val directory: File,
    private val url: String = DEFAULT_URL,
    private val minimumShelters: Int = MINIMUM_SHELTERS,
    private val now: () -> Long = System::currentTimeMillis,
    private val bundled: () -> InputStream,
) {
    private val dataFile = File(directory, "shelters.geojson")
    private val etagFile = File(directory, "shelters.etag")
    private val checkedFile = File(directory, "shelters.checked")

    enum class Result { UPDATED, UNCHANGED, NOT_DUE, FAILED }

    /**
     * Returns the downloaded data, or the data that came with the app.
     *
     * @param installedAt when the app was installed or updated. A download from before
     * that time is not used, because the file in the app can be newer.
     */
    fun load(installedAt: Long = 0): ShelterData {
        if (dataFile.exists() && dataFile.lastModified() >= installedAt) {
            read(dataFile.inputStream())?.let { return it }
        }
        forgetDownload()
        return ShelterParser.parse(bundled().use { it.reader().readText() })
    }

    /** Downloads a new file if the last check is more than a day old. */
    fun update(): Result {
        val checkedAt = checkedFile.takeIf { it.exists() }?.lastModified() ?: 0
        // A time in the future means that the clock in the car changed.
        if (now() - checkedAt in 0 until CHECK_INTERVAL_MILLIS) return Result.NOT_DUE
        return try {
            download()
        } catch (_: IOException) {
            Result.FAILED
        }
    }

    private fun download(): Result {
        val connection = URI(url).toURL().openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MILLIS
            connection.readTimeout = TIMEOUT_MILLIS
            connection.setRequestProperty("Accept-Encoding", "gzip")
            if (dataFile.exists() && etagFile.exists()) {
                connection.setRequestProperty("If-None-Match", etagFile.readText())
            }
            return when (connection.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    markChecked()
                    Result.UNCHANGED
                }

                HttpURLConnection.HTTP_OK -> {
                    save(connection)
                }

                else -> {
                    Result.FAILED
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun save(connection: HttpURLConnection): Result {
        directory.mkdirs()
        val temporary = File.createTempFile("shelters", ".tmp", directory)
        try {
            val isCompressed = connection.contentEncoding.equals("gzip", ignoreCase = true)
            val body = connection.inputStream.let { if (isCompressed) GZIPInputStream(it) else it }
            body.use { input -> temporary.outputStream().use { input.copyTo(it) } }
            if (read(temporary.inputStream()) == null) return Result.FAILED

            // Without an etag the next check downloads the file again. That is safer
            // than an etag that does not belong to the file.
            etagFile.delete()
            Files.move(
                temporary.toPath(),
                dataFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
            connection.getHeaderField("ETag")?.let(etagFile::writeText)
            markChecked()
            return Result.UPDATED
        } finally {
            temporary.delete()
        }
    }

    /** Returns null if the file cannot be read or has too few shelters. */
    private fun read(input: InputStream): ShelterData? =
        try {
            ShelterParser.parse(input.use { it.reader().readText() }).takeIf { it.shelters.size >= minimumShelters }
        } catch (_: IllegalArgumentException) {
            null
        }

    private fun markChecked() {
        checkedFile.writeText("")
        checkedFile.setLastModified(now())
    }

    private fun forgetDownload() {
        listOf(dataFile, etagFile, checkedFile).forEach { it.delete() }
    }

    companion object {
        const val DEFAULT_URL = "https://data.shelters.arnested.dk/shelters.geojson"
        private const val MINIMUM_SHELTERS = 1000
        private const val CHECK_INTERVAL_MILLIS = 24 * 60 * 60 * 1000L
        private const val TIMEOUT_MILLIS = 30_000
    }
}
