package dk.arnested.shelters

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.LocationSource
import dk.arnested.shelters.core.ShelterRepository
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.ShelterStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What the map shows and where it moves during a search. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PhoneModelTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val silkeborg = Position(56.1697, 9.5451)
    private val position = MutableStateFlow<Position?>(silkeborg)
    private val camera =
        CameraPosition
            .Builder()
            .target(LatLng(55.0, 9.0))
            .zoom(8.0)
            .build()

    private val locations =
        object : LocationSource {
            override val isAllowed = true

            override fun isTurnedOn(): Flow<Boolean> = flowOf(true)

            override fun positions(): Flow<Position> = position.filterNotNull()
        }

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private val moves = mutableListOf<Target>()
    private lateinit var model: PhoneModel

    private fun start() {
        val assets = ApplicationProvider.getApplicationContext<Context>().assets
        val repository =
            ShelterRepository(
                // Nothing answers at this address, so the tests use the file in the app.
                store = ShelterStore(folder.root, url = "http://127.0.0.1:1/") { assets.open("shelters.geojson") },
                installedAt = 0,
                scope = CoroutineScope(Dispatchers.Unconfined),
                background = Dispatchers.Unconfined,
            )
        repository.refresh()
        model = PhoneModel(AppState(repository, locations), background = Dispatchers.Unconfined)
        scope.launch { model.state.trackPosition() }
        scope.launch { model.targets.collect(moves::add) }
        pass(0)
    }

    @BeforeTest
    fun startWithPosition() {
        start()
        moves.clear()
        model.camera = camera
    }

    @AfterTest
    fun stop() = scope.cancel()

    private fun pass(millis: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(millis))

    private fun search(text: String) {
        model.search(text)
        pass(1_000)
    }

    @Test
    fun `the map shows the same sites as the list during a search`() {
        assertNull(model.results.value)

        search("skov")
        val results = model.results.value!!
        assertEquals(50, results.size)
        assertEquals(model.sites.value!!.map { it.site }, results)

        search("")
        assertNull(model.results.value)
    }

    @Test
    fun `the map moves one time when the user stops typing`() {
        for (length in 1..9) {
            model.search("silkeborg".take(length))
            pass(200)
        }
        assertEquals(emptyList(), moves)

        pass(1_000)
        assertEquals(model.results.value!!.map { it.position }, assertIs<Target.Area>(moves.single()).positions)
    }

    @Test
    fun `a new position does not move the map`() {
        search("skov")
        val results = model.results.value
        moves.clear()

        position.value = Position(55.0, 12.0)
        pass(1_000)

        assertNotEquals(results, model.results.value)
        assertEquals(emptyList(), moves)
    }

    @Test
    fun `a space after the query does not move the map`() {
        search("nyord")
        search("nyord ")

        assertEquals(1, moves.size)
    }

    @Test
    fun `the map stays if the search finds nothing`() {
        search("xyzxyz")

        assertEquals(emptyList(), model.results.value)
        assertEquals(emptyList(), moves)
    }

    @Test
    fun `the map goes back when the user clears the search`() {
        search("nyord")
        model.camera = CameraPosition.DEFAULT
        search("samsø")
        moves.clear()

        search("")
        assertEquals(listOf<Target>(Target.Earlier(camera)), moves)

        // The map did not stop yet, so it did not tell the model where it is.
        search("nyord")
        moves.clear()
        search("")
        assertEquals(listOf<Target>(Target.Earlier(camera)), moves)
    }

    @Test
    fun `the map shows the results again after the user closes one`() {
        search("nyord")
        val site = model.results.value!!.first()
        model.open(site)
        pass(0)
        assertEquals(site.position, assertIs<Target.Place>(moves.last()).position)

        model.goBack()
        pass(0)
        assertIs<Target.Area>(moves.last())

        moves.clear()
        model.openAbout()
        model.goBack()
        pass(1_000)
        assertEquals(emptyList(), moves)
    }

    @Test
    fun `a result that the user opens quickly stays on the map`() {
        model.search("nyord")
        pass(100)
        model.open(model.results.value!!.first())
        pass(1_000)

        assertIs<Target.Place>(moves.single())
    }

    @Test
    fun `the first position does not move the map during a search`() {
        position.value = null
        start()
        search("nyord")
        moves.clear()

        position.value = silkeborg
        pass(1_000)
        assertEquals(emptyList(), moves)

        search("")
        val target = assertIs<Target.Earlier>(moves.single()).camera.target!!
        assertEquals(silkeborg, Position(target.latitude, target.longitude))
    }

    @Test
    fun `the first position does not move a map that the user moved`() {
        position.value = null
        start()
        moves.clear()
        model.onMapMovedByHand()

        position.value = silkeborg
        pass(1_000)

        assertEquals(emptyList(), moves)
    }

    @Test
    fun `the first position moves the map when the user asks for it`() {
        position.value = null
        start()
        moves.clear()
        model.onMapMovedByHand()
        model.expectPosition()

        position.value = silkeborg
        pass(1_000)

        assertEquals(silkeborg, assertIs<Target.Place>(moves.single()).position)
    }

    @Test
    fun `the map goes back to the place of the user after a search`() {
        position.value = null
        start()
        model.camera = camera
        model.onMapMovedByHand()
        search("nyord")
        position.value = silkeborg
        pass(1_000)
        moves.clear()

        search("")

        assertEquals(listOf<Target>(Target.Earlier(camera)), moves)
    }

    @Test
    fun `one result gives an area of a few kilometers`() {
        val area = areaOf(listOf(silkeborg))

        assertTrue(area.contains(LatLng(silkeborg.latitude, silkeborg.longitude)))
        assertEquals(0.02, area.latitudeSpan, 1e-6)
        assertEquals(0.035, area.longitudeSpan, 1e-6)
    }

    @Test
    fun `an area holds all results`() {
        val area = areaOf(listOf(silkeborg, Position(55.1, 14.9), Position(57.7, 10.6)))

        assertEquals(57.7, area.latitudeNorth)
        assertEquals(55.1, area.latitudeSouth)
        assertEquals(14.9, area.longitudeEast)
        assertEquals(9.5451, area.longitudeWest)
    }
}
