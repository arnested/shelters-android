package dk.arnested.shelters.data

import com.sun.net.httpserver.HttpServer
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.zip.GZIPOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShelterStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var time = System.currentTimeMillis()
    private var status = 200
    private var etag: String? = "\"1\""
    private var body = geoJson("online 1", "online 2")
    private var compress = true
    private val requestedEtags = mutableListOf<String?>()

    private val server =
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/") { exchange ->
                requestedEtags += exchange.requestHeaders.getFirst("If-None-Match")
                etag?.let { exchange.responseHeaders.add("ETag", it) }
                if (compress) exchange.responseHeaders.add("Content-Encoding", "gzip")
                val bytes = if (compress) gzip(body) else body.toByteArray()
                if (status == 304) {
                    exchange.sendResponseHeaders(status, -1)
                } else {
                    exchange.sendResponseHeaders(status, bytes.size.toLong())
                    exchange.responseBody.write(bytes)
                }
                exchange.close()
            }
            start()
        }

    private val store by lazy {
        ShelterStore(
            directory = folder.root,
            url = "http://${server.address.hostString}:${server.address.port}/",
            minimumShelters = 2,
            now = { time },
            bundled = { geoJson("bundled").byteInputStream() },
        )
    }

    @AfterTest
    fun stopServer() = server.stop(0)

    private fun names() = store.load().shelters.map { it.name }

    private fun files() =
        folder.root
            .listFiles()
            .orEmpty()
            .map(File::getName)
            .sorted()

    private fun nextDay() {
        time += 25 * 60 * 60 * 1000L
    }

    @Test
    fun `uses the bundled file before the first update`() {
        assertEquals(listOf<String?>("bundled"), names())
    }

    @Test
    fun `downloads a new file`() {
        assertEquals(ShelterStore.Result.UPDATED, store.update())
        assertEquals(listOf<String?>("online 1", "online 2"), names())
        assertEquals(listOf("shelters.checked", "shelters.etag", "shelters.geojson"), files())
    }

    @Test
    fun `reads a response without compression`() {
        compress = false

        assertEquals(ShelterStore.Result.UPDATED, store.update())
        assertEquals(2, names().size)
    }

    @Test
    fun `checks once a day`() {
        store.update()
        assertEquals(ShelterStore.Result.NOT_DUE, store.update())
        assertEquals(1, requestedEtags.size)

        nextDay()
        status = 304
        assertEquals(ShelterStore.Result.UNCHANGED, store.update())
        assertEquals(listOf(null, "\"1\""), requestedEtags)
        assertEquals(2, names().size)
        assertEquals(ShelterStore.Result.NOT_DUE, store.update())
    }

    @Test
    fun `checks again if the clock in the car was ahead`() {
        store.update()
        time -= 365 * 24 * 60 * 60 * 1000L

        assertEquals(ShelterStore.Result.UPDATED, store.update())
    }

    @Test
    fun `does not reuse an old etag`() {
        store.update()
        nextDay()
        etag = null
        body = geoJson("newer 1", "newer 2")
        store.update()
        nextDay()
        store.update()

        assertEquals(listOf(null, "\"1\"", null), requestedEtags)
    }

    @Test
    fun `keeps the old file when something fails`() {
        store.update()
        val before = names()
        val filesBefore = files()

        fun expectFailure(
            reason: String,
            prepare: () -> Unit,
        ) {
            nextDay()
            status = 200
            compress = true
            prepare()
            assertEquals(ShelterStore.Result.FAILED, store.update(), reason)
            assertEquals(before, names(), reason)
            assertEquals(filesBefore, files(), reason)
        }

        expectFailure("server error") { status = 500 }
        expectFailure("not found") { status = 404 }
        expectFailure("not JSON") { body = "<html></html>" }
        expectFailure("half a file") { body = geoJson("a", "b", "c").dropLast(40) }
        expectFailure("too few shelters") { body = geoJson("only one") }
        expectFailure("empty") { body = "" }
        expectFailure("no network") { server.stop(0) }
    }

    @Test
    fun `tries again at once after a failure`() {
        status = 500
        store.update()
        status = 200

        assertEquals(ShelterStore.Result.UPDATED, store.update())
    }

    @Test
    fun `uses the file in the app after an app update`() {
        store.update()

        val shelters = store.load(installedAt = time + 60_000).shelters

        assertEquals("bundled", shelters.single().name)
        assertEquals(ShelterStore.Result.UPDATED, store.update())
        assertNull(requestedEtags.last())
    }

    @Test
    fun `uses the bundled file if the download is damaged`() {
        store.update()
        File(folder.root, "shelters.geojson").writeText("{")

        assertEquals(listOf<String?>("bundled"), names())
        assertTrue(files().isEmpty())
    }

    private fun geoJson(vararg names: String) =
        names.joinToString(",", """{"type":"FeatureCollection","features":[""", "]}") {
            """{"type":"Feature","id":"$it","geometry":{"type":"Point","coordinates":[9.5,56.1]},"properties":{"navn":"$it"}}"""
        }

    private fun gzip(text: String): ByteArray =
        ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(text.toByteArray()) } }.toByteArray()
}
