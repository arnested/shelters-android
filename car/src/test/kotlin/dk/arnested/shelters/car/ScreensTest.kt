@file:Suppress("DEPRECATION")

package dk.arnested.shelters.car

import android.content.Intent
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.HostDispatcher
import androidx.car.app.ICarHost
import androidx.car.app.OnDoneCallback
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.constraints.IConstraintHost
import androidx.car.app.model.Action
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.LongMessageTemplate
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SearchTemplate
import androidx.car.app.testing.SessionController
import androidx.car.app.testing.TestCarContext
import androidx.car.app.testing.TestScreenManager
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import dk.arnested.shelters.core.AndroidLocationSource
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.LocationSource
import dk.arnested.shelters.core.ShelterRepository
import dk.arnested.shelters.core.descriptionOf
import dk.arnested.shelters.core.nameOf
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.RoadDistances
import dk.arnested.shelters.data.ShelterStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** The library throws an exception if a screen breaks the rules for its template. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "da")
class ScreensTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val silkeborg = Position(56.1697, 9.5451)
    private val copenhagen = Position(55.6761, 12.5683)

    private class FakeLocationSource(
        override var isAllowed: Boolean = true,
        val position: MutableStateFlow<Position?> = MutableStateFlow(null),
        val turnedOn: MutableStateFlow<Boolean> = MutableStateFlow(true),
    ) : LocationSource {
        override fun isTurnedOn(): Flow<Boolean> = turnedOn

        /** A channel, as in the real source, so that a position takes the same way to the screens. */
        override fun positions(): Flow<Position> = callbackFlow { position.filterNotNull().collect { trySend(it) } }
    }

    private class FakeRangeSource(
        override var isAllowed: Boolean = true,
        val meters: MutableStateFlow<Double?> = MutableStateFlow(null),
    ) : RangeSource {
        override val permission = "range"

        override fun ranges(): Flow<Double?> = meters
    }

    private val carContext = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
    private val screens = carContext.getCarService(ScreenManager::class.java) as TestScreenManager
    private val locations = FakeLocationSource()
    private val ranges = FakeRangeSource()

    private val repository by lazy {
        ShelterRepository(
            // Nothing answers at this address, so the tests use the file in the app.
            store = ShelterStore(folder.root, url = "http://127.0.0.1:1/") { carContext.assets.open("shelters.geojson") },
            installedAt = 0,
            scope = CoroutineScope(Dispatchers.Unconfined),
            background = Dispatchers.Unconfined,
        )
    }

    private val session by lazy { SheltersSession(repository, { locations }, { ranges }) }

    private fun startApp(): Screen {
        // The controller only connects the session to the test context. Its moveToState
        // does not reach the screens, so the test moves the life cycle of the app itself.
        SessionController(session, carContext, Intent())
        val lifecycle = carContext.lifecycleOwner.registry
        lifecycle.currentState = Lifecycle.State.CREATED
        screens.push(session.onCreateScreen(Intent()))
        lifecycle.currentState = Lifecycle.State.RESUMED
        idle()
        return screens.top
    }

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun loadedState(position: Position? = silkeborg): AppState {
        repository.refresh()
        locations.position.value = position
        return AppState(repository, locations)
    }

    private fun ItemList.rows() = items.map { it as Row }

    private fun Row.click() = onClickDelegate!!.sendClick(ignored)

    private fun Action.click() = onClickDelegate!!.sendClick(ignored)

    private fun Row.title() = title.toString()

    private fun Row.lines() = texts.map { it.toString() }

    private fun Row.hasDistance() =
        texts.any { text ->
            text.toCharSequence().let {
                it is android.text.Spanned &&
                    it.getSpans(0, 1, DistanceSpan::class.java).any()
            }
        }

    private val ignored = object : OnDoneCallback {}

    private fun nearbyTemplate(screen: Screen = screens.top) = assertIs<PlaceListMapTemplate>(screen.onGetTemplate())

    @Test
    fun `waits for the position and then shows the nearest sites`() {
        val screen = startApp()

        assertTrue(nearbyTemplate(screen).isLoading)

        locations.position.value = silkeborg
        idle()

        val template = nearbyTemplate(screen)
        assertEquals("Sheltere tæt på", template.title.toString())
        val rows = template.itemList!!.rows()
        assertEquals(6, rows.size)
        assertTrue(rows.all { it.hasDistance() })
        assertEquals(
            listOf("1", "2", "3", "4", "5", "6"),
            rows.map {
                it.metadata!!
                    .place!!
                    .marker!!
                    .label
                    .toString()
            },
        )
        assertTrue(rows.any { "Silkeborg Kommune" in it.lines().first() })
    }

    @Test
    fun `explains that location is turned off`() {
        locations.turnedOn.value = false
        val screen = startApp()

        assertTrue(nearbyTemplate(screen).isLoading)
        assertEquals("Slå placering til i bilen", nearbyTemplate(screen).title.toString())

        locations.turnedOn.value = true
        idle()
        assertEquals("Finder sheltere tæt på dig", nearbyTemplate(screen).title.toString())
    }

    @Test
    fun `keeps the same sites while the car moves until the driver refreshes`() {
        locations.position.value = silkeborg
        val screen = startApp()
        val before = nearbyTemplate(screen)

        locations.position.value = copenhagen
        idle()

        val moved = nearbyTemplate(screen)
        assertEquals(before.itemList!!.rows().map { it.title() }, moved.itemList!!.rows().map { it.title() })
        assertNotEquals(before.itemList, moved.itemList)

        moved.onContentRefreshDelegate!!.sendContentRefreshRequested(ignored)
        idle()

        assertNotEquals(before.itemList!!.rows().map { it.title() }, nearbyTemplate(screen).itemList!!.rows().map { it.title() })
    }

    @Test
    fun `finds new sites when the user comes back after a drive`() {
        locations.position.value = silkeborg
        val screen = startApp()
        val before = nearbyTemplate(screen)
        nearbyTemplate()
            .actionStrip!!
            .actions
            .last()
            .click()
        assertIs<AboutScreen>(screens.top)

        locations.position.value = copenhagen
        idle()
        screens.pop()
        idle()

        assertNotEquals(before.itemList!!.rows().map { it.title() }, nearbyTemplate(screen).itemList!!.rows().map { it.title() })
    }

    @Test
    fun `the first list after a drive has the new sites`() {
        locations.position.value = silkeborg
        val screen = startApp()
        val before = nearbyTemplate(screen)
        before.actionStrip!!
            .actions
            .last()
            .click()
        locations.position.value = copenhagen
        idle()

        screens.pop()

        // The car can ask for the list before the app does anything else.
        val first = nearbyTemplate(screen)
        assertNotEquals(before.itemList!!.rows().map { it.title() }, first.itemList!!.rows().map { it.title() })
        // A second new list takes one more of the five steps.
        idle()
        assertEquals(first.itemList, nearbyTemplate(screen).itemList)
    }

    @Test
    fun `finds new sites when the app comes back after a drive`() {
        locations.position.value = silkeborg
        val screen = startApp()
        val before = nearbyTemplate(screen)

        val lifecycle = carContext.lifecycleOwner.registry
        lifecycle.currentState = Lifecycle.State.CREATED
        locations.position.value = copenhagen
        idle()
        lifecycle.currentState = Lifecycle.State.RESUMED
        idle()

        assertNotEquals(before.itemList!!.rows().map { it.title() }, nearbyTemplate(screen).itemList!!.rows().map { it.title() })
    }

    @Test
    fun `asks for the position first`() {
        locations.isAllowed = false

        val template = assertIs<MessageTemplate>(startApp().onGetTemplate())

        assertEquals(listOf("Tillad placering", "Søg"), template.actions.map { it.title.toString() })
        assertTrue(
            template.actions
                .first()
                .onClickDelegate!!
                .isParkedOnly,
        )
        template.actions.first().click()
        assertEquals(AndroidLocationSource.PERMISSIONS, carContext.lastPermissionRequestInfo!!.permissionsRequested)

        locations.isAllowed = true
        locations.position.value = silkeborg
        carContext.lastPermissionRequestInfo!!.listener.onRequestPermissionsResult(AndroidLocationSource.PERMISSIONS, emptyList())
        idle()

        assertEquals(6, nearbyTemplate().itemList!!.rows().size)
    }

    @Test
    fun `works without the position`() {
        locations.isAllowed = false
        startApp()
        screens.pop()

        val template = nearbyTemplate()

        assertEquals(0, template.itemList!!.items.size)
        assertEquals(listOf("Søg", "Tillad placering", "Om"), template.actionStrip!!.actions.map { it.title.toString() })
        template.actionStrip!!
            .actions
            .first()
            .click()
        val rows = search("silkeborg")
        assertEquals(6, rows.size)
        assertTrue(rows.none { it.hasDistance() })
    }

    /** The car allows five steps in a row. The list, the permission, search, site, shelter and description are six. */
    @Test
    fun `the permission screen has no search when the list is below it`() {
        locations.isAllowed = false
        startApp()
        screens.pop()
        nearbyTemplate().actionStrip!!.actions[1].click()

        val template = assertIs<MessageTemplate>(assertIs<LocationPermissionScreen>(screens.top).onGetTemplate())

        assertEquals(listOf("Tillad placering"), template.actions.map { it.title.toString() })
    }

    @Test
    fun `searches from the first permission screen`() {
        locations.isAllowed = false
        val template = assertIs<MessageTemplate>(startApp().onGetTemplate())

        template.actions.last().click()

        assertEquals(6, search("silkeborg").size)
    }

    @Test
    fun `sends few enough rows when a parked car has no limit`() {
        val dispatcher =
            HostDispatcher().apply {
                setCarHost(
                    object : ICarHost.Stub() {
                        override fun getInterfaceVersion() = ICarHost.VERSION

                        override fun startCarApp(intent: Intent) = Unit

                        override fun finish() = Unit

                        override fun getHost(type: String) =
                            object : IConstraintHost.Stub() {
                                override fun getInterfaceVersion() = IConstraintHost.VERSION

                                override fun getContentLimit(contentType: Int) = Int.MAX_VALUE

                                override fun isAppDrivenRefreshEnabled() = false
                            }
                    },
                )
            }
        carContext.overrideCarService(ConstraintManager::class.java, ConstraintManager.create(carContext, dispatcher))
        locations.position.value = silkeborg

        val nearby = nearbyTemplate(startApp())
        nearby.actionStrip!!
            .actions
            .first()
            .click()

        assertEquals(20, nearby.itemList!!.items.size)
        assertEquals(50, search("shelter").size)
    }

    /** A loading screen makes the car close the keyboard. */
    private fun waitForKeyboard() {
        assertTrue(assertIs<SearchTemplate>(assertIs<SearchScreen>(screens.top).onGetTemplate()).isLoading)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
    }

    @Test
    fun `closes the keyboard before it goes back`() {
        val nearby = startApp()
        screens.push(SearchScreen(carContext, loadedState(), RangeState(ranges)))
        search("silkeborg")

        carContext.onBackPressedDispatcher.onBackPressed()
        waitForKeyboard()

        assertSame(nearby, screens.top)
    }

    @Test
    fun `goes back when the driver changes their mind about a result`() {
        val nearby = startApp()
        screens.push(SearchScreen(carContext, loadedState(), RangeState(ranges)))
        val result = search("silkeborg").first()

        result.click()
        carContext.onBackPressedDispatcher.onBackPressed()
        result.click()
        waitForKeyboard()

        assertSame(nearby, screens.top)
    }

    @Test
    fun `shows the results again after a visit to a shelter`() {
        startApp()
        val search = SearchScreen(carContext, loadedState(), RangeState(ranges))
        screens.push(search)
        val before = search("silkeborg").map { it.title() }
        search("silkeborg").first().click()
        waitForKeyboard()
        assertNotEquals<Screen>(search, screens.top)

        // The search screen handles the back button only while it is on top.
        carContext.onBackPressedDispatcher.onBackPressed()
        assertSame<Screen>(search, screens.top)
        assertEquals(before, search("silkeborg").map { it.title() })
    }

    private fun search(text: String): List<Row> {
        val screen = assertIs<SearchScreen>(screens.top)
        val template = assertIs<SearchTemplate>(screen.onGetTemplate())
        template.searchCallbackDelegate.sendSearchTextChanged(text, ignored)
        return assertIs<SearchTemplate>(screen.onGetTemplate()).itemList!!.rows()
    }

    @Test
    fun `goes from search to navigation`() {
        locations.position.value = silkeborg
        startApp()
        nearbyTemplate()
            .actionStrip!!
            .actions
            .first()
            .click()

        assertEquals(emptyList(), search("no such shelter"))
        assertEquals(emptyList(), search(""))
        val site =
            repository.index.value!!
                .sites
                .first { it.shelters.size in 2..6 && it.name != null }
        search(site.name!!).first { it.title() == site.name }.click()
        waitForKeyboard()

        val list = assertIs<ListTemplate>(assertIs<SiteScreen>(screens.top).onGetTemplate())
        assertEquals(site.shelters.size, list.singleList!!.items.size)
        list.singleList!!
            .rows()
            .first()
            .click()

        val pane = assertIs<PaneTemplate>(assertIs<ShelterScreen>(screens.top).onGetTemplate())
        assertTrue(
            pane.pane.rows
                .first()
                .hasDistance(),
        )
        pane.pane.actions
            .first()
            .click()

        val intent = carContext.startCarAppIntents.single()
        val position = site.shelters.first().position
        assertEquals(CarContext.ACTION_NAVIGATE, intent.action)
        assertEquals("geo:${position.latitude},${position.longitude}", intent.dataString)

        // The car allows five steps in a row: nearby, search, site, shelter and description.
        assertEquals(4, screens.stackSize)
    }

    private fun nearbyActions() = nearbyTemplate().actionStrip!!.actions

    /** The first row of the first shelter that the list shows. */
    private fun openShelter(): Row {
        nearbyTemplate()
            .itemList!!
            .rows()
            .first()
            .click()
        (screens.top as? SiteScreen)?.let { site ->
            assertIs<ListTemplate>(site.onGetTemplate())
                .singleList!!
                .rows()
                .first()
                .click()
        }
        return placeRow()
    }

    private fun placeRow() =
        assertIs<PaneTemplate>(assertIs<ShelterScreen>(screens.top).onGetTemplate())
            .pane.rows
            .first()

    @Test
    fun `shows the range of the car on a shelter`() {
        locations.position.value = silkeborg
        ranges.meters.value = 210_000.0
        startApp()

        val row = openShelter()

        assertEquals(2, row.texts.size)
        assertEquals("Rækkevidde: \u00A0", row.lines().last())
    }

    @Test
    fun `tells that the car cannot reach the other end of the country`() {
        // It is 196 kilometers in a straight line to Sønderborg, and 323 kilometers on the road.
        val state = loadedState(copenhagen)
        val sonderborg = Position(54.9094, 9.7892)
        val site =
            state.index.value!!
                .sites
                .minBy { it.position.distanceTo(sonderborg) }
        val range = RangeState(ranges)
        val job =
            CoroutineScope(Dispatchers.Unconfined).launch {
                launch { range.track() }
                state.trackPosition()
            }

        fun rangeAt(meters: Double): String {
            ranges.meters.value = meters
            val screen = ShelterScreen(carContext, state, range, site.shelters.first())
            return assertIs<PaneTemplate>(screen.onGetTemplate())
                .pane.rows
                .first()
                .lines()
                .last()
        }

        assertEquals("Uden for bilens rækkevidde: \u00A0", rangeAt(280_000.0))
        assertEquals("Tæt på bilens rækkevidde: \u00A0", rangeAt(380_000.0))
        assertEquals("Rækkevidde: \u00A0", rangeAt(500_000.0))
        job.cancel()
    }

    @Test
    fun `lists no sites on the other side of a fjord`() {
        // Hundested. The ferry to the other side takes cars, but the road is more than 100 kilometers.
        locations.position.value = Position(55.9640, 11.8500)
        val rows = nearbyTemplate(startApp()).itemList!!.rows()

        val places = rows.map { it.metadata!!.place!!.location }
        assertEquals(6, places.size)
        assertTrue(places.none { it.longitude < 11.80 && it.latitude > 55.85 }, places.toString())
    }

    @Test
    fun `tells where the road distances come from`() {
        val rows = assertIs<PaneTemplate>(AboutScreen(carContext, loadedState()).onGetTemplate()).pane.rows

        // All cars show four rows.
        assertTrue(rows.size <= 4)
        assertEquals("Vejafstande", rows.last().title())
        assertEquals(listOf("Kilde: OpenStreetMaps bidragydere. Licens: ODbL"), rows.last().lines())
    }

    @Test
    fun `can read the road distances in the app`() {
        assertNotSame(RoadDistances.NONE, Roads.of(carContext))
    }

    @Test
    fun `shows no range when the car does not tell it`() {
        locations.position.value = silkeborg
        startApp()

        assertEquals(1, openShelter().texts.size)
    }

    @Test
    fun `asks for the range and then shows it`() {
        locations.position.value = silkeborg
        ranges.isAllowed = false
        ranges.meters.value = 210_000.0
        startApp()
        assertEquals(listOf("Søg", null, "Om"), nearbyActions().map { it.title?.toString() })
        assertNotNull(nearbyActions()[1].icon)

        nearbyActions()[1].click()
        val question = assertIs<MessageTemplate>(assertIs<RangePermissionScreen>(screens.top).onGetTemplate())
        assertEquals(listOf("Tillad rækkevidde"), question.actions.map { it.title.toString() })
        assertTrue(
            question.actions
                .single()
                .onClickDelegate!!
                .isParkedOnly,
        )
        question.actions.single().click()
        val request = carContext.lastPermissionRequestInfo!!
        assertEquals(listOf("range"), request.permissionsRequested)

        // A refusal keeps the question on the screen.
        request.listener.onRequestPermissionsResult(emptyList(), listOf("range"))
        assertIs<RangePermissionScreen>(screens.top)

        ranges.isAllowed = true
        request.listener.onRequestPermissionsResult(listOf("range"), emptyList())
        idle()

        assertEquals(listOf("Søg", "Om"), nearbyActions().map { it.title.toString() })
        assertEquals(1, screens.stackSize)
        assertEquals(2, openShelter().texts.size)
    }

    @Test
    fun `asks for the position before the range`() {
        locations.isAllowed = false
        ranges.isAllowed = false
        startApp()
        screens.pop()

        assertEquals(listOf("Søg", "Tillad placering", "Om"), nearbyActions().map { it.title.toString() })
    }

    @Test
    fun `all sites and shelters make valid screens`() = checkAllShelters()

    @Test
    @Config(qualifiers = "en")
    fun `all sites and shelters make valid screens in English`() = checkAllShelters()

    private fun checkAllShelters() {
        val state = loadedState()
        val sites = state.index.value!!.sites
        assertTrue(sites.size > 1000)
        val range = RangeState(ranges)
        for (site in sites) {
            assertNotNull(SiteScreen(carContext, state, range, site).onGetTemplate())
            for (shelter in site.shelters) {
                val pane = (ShelterScreen(carContext, state, range, shelter).onGetTemplate() as PaneTemplate).pane
                assertTrue(pane.rows.size in 1..4, shelter.id)
                val texts = pane.rows.map { it.title.toString() } + carContext.descriptionOf(shelter).orEmpty()
                assertTrue(texts.none { Regex("</?(p|span|br|strong)\\b") in it }, shelter.id)
                carContext.descriptionOf(shelter)?.let {
                    assertIs<LongMessageTemplate>(DescriptionScreen(carContext, shelter, it).onGetTemplate())
                }
            }
        }
    }

    @Test
    fun `names a shelter without a name by its municipality`() {
        val shelter =
            loadedState()
                .index.value!!
                .sites
                .flatMap { it.shelters }
                .first { it.name == null }

        assertEquals("Shelter i ${shelter.municipality}", carContext.nameOf(shelter))
    }

    @Test
    fun `shows which license belongs to the app and to the data`() {
        val rows = assertIs<PaneTemplate>(AboutScreen(carContext, loadedState()).onGetTemplate()).pane.rows
        val texts = rows.associate { row -> row.title.toString() to row.texts.map { it.toString() } }

        assertEquals("Licens for kildekoden: MIT", texts["Appen"]?.last())
        assertEquals(
            listOf("Kilde: GeoFA, @geodanmark", "Licens: CC BY 4.0. Appen har tilpasset data."),
            texts["Shelterdata"],
        )
        assertTrue(rows[2].title.toString().startsWith("Seneste ændring i data: 20"))
        assertTrue(rows.size <= 4)
    }

    @Test
    fun `shows the licenses of the libraries`() {
        assertTrue(longTextBehind("Licenser").startsWith("Apache License 2.0"))
    }

    @Test
    fun `shows the privacy policy`() {
        val text = longTextBehind("Privatlivspolitik")

        assertTrue(text.startsWith("Privatlivspolitik for appen Sheltere\n\nArne"))
        assertTrue("\n\nBilens rækkevidde\n\n" in text)
    }

    private fun longTextBehind(button: String): String {
        val about = AboutScreen(carContext, loadedState())
        val actions = assertIs<PaneTemplate>(about.onGetTemplate()).pane.actions
        actions.single { it.title.toString() == button }.click()
        return assertIs<LongMessageTemplate>(screens.top.onGetTemplate()).message.toString()
    }
}
