package dk.arnested.shelters

import com.sun.net.httpserver.HttpServer
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MapStyleStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    private var answer = """{"layers":[]}"""
    private var requests = 0

    // One minute ahead, so the files are never from the future.
    private var time = System.currentTimeMillis() + 60_000

    private val server =
        HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
            createContext("/") {
                requests++
                it.sendResponseHeaders(200, answer.length.toLong())
                it.responseBody.use { body -> body.write(answer.toByteArray()) }
            }
            start()
        }
    private val address = "http://127.0.0.1:${server.address.port}/styles/light"
    private val store by lazy { MapStyleStore(folder.root) { time } }

    @AfterTest
    fun stop() = server.stop(0)

    @Test
    fun `downloads the style one time a day`() {
        assertEquals(answer, store.load(address))
        assertEquals(answer, store.load(address))
        assertEquals(1, requests)

        time += 25 * 60 * 60 * 1000L
        store.load(address)
        assertEquals(2, requests)
    }

    @Test
    fun `keeps the old style if the download fails`() {
        val style = answer
        store.load(address)
        time += 25 * 60 * 60 * 1000L

        answer = "<html>Sign in</html>"
        assertEquals(style, store.load(address))
        server.stop(0)
        assertEquals(style, store.load(address))
    }

    @Test
    fun `refuses a style with layers in another form`() {
        val style = answer
        store.load(address)

        for (layers in listOf("null", "{}", "[1]", "[null]")) {
            time += 25 * 60 * 60 * 1000L
            answer = """{"layers":$layers}"""
            assertEquals(style, store.load(address), layers)
        }
    }

    @Test
    fun `downloads the style again if the copy is damaged`() {
        store.load(address)
        folder.root
            .listFiles()!!
            .single()
            .writeText("""{"layers":""")

        assertEquals(answer, store.load(address))
        assertEquals(2, requests)
    }

    @Test
    fun `has no style if the first download fails`() {
        answer = "{}"
        assertNull(store.load(address))
        assertEquals(emptyList(), folder.root.list()!!.toList())
    }
}
