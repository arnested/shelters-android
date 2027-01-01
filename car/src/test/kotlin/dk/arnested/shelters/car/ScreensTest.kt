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
import dk.arnested.shelters.data.ShelterStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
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

        override fun positions(): Flow<Position> = position.filterNotNull()
    }

    private val carContext = TestCarContext.createCarContext(ApplicationProvider.getApplicationContext())
    private val screens = carContext.getCarService(ScreenManager::class.java) as TestScreenManager
    private val locations = FakeLocationSource()

    private val repository by lazy {
        ShelterRepository(
            // Nothing answers at this address, so the tests use the file in the app.
            store = ShelterStore(folder.root, url = "http://127.0.0.1:1/") { carContext.assets.open("shelters.geojson") },
            installedAt = 0,
            scope = CoroutineScope(Dispatchers.Unconfined),
            background = Dispatchers.Unconfined,
        )
    }

    private val session by lazy { SheltersSession(repository) { locations } }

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
        screens.push(SearchScreen(carContext, loadedState()))
        search("silkeborg")

        carContext.onBackPressedDispatcher.onBackPressed()
        waitForKeyboard()

        assertSame(nearby, screens.top)
    }

    @Test
    fun `goes back when the driver changes their mind about a result`() {
        val nearby = startApp()
        screens.push(SearchScreen(carContext, loadedState()))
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
        val search = SearchScreen(carContext, loadedState())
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

    @Test
    fun `all sites and shelters make valid screens`() = checkAllShelters()

    @Test
    @Config(qualifiers = "en")
    fun `all sites and shelters make valid screens in English`() = checkAllShelters()

    private fun checkAllShelters() {
        val state = loadedState()
        val sites = state.index.value!!.sites
        assertTrue(sites.size > 1000)
        for (site in sites) {
            assertNotNull(SiteScreen(carContext, state, site).onGetTemplate())
            for (shelter in site.shelters) {
                val pane = (ShelterScreen(carContext, state, shelter).onGetTemplate() as PaneTemplate).pane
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
    fun `credits the source`() {
        val rows =
            assertIs<PaneTemplate>(AboutScreen(carContext, loadedState()).onGetTemplate())
                .pane.rows
                .map { it.title.toString() }

        assertEquals(listOf("Data fra GeoFA, @geodanmark", "Licens: CC BY 4.0"), rows.take(2))
        assertTrue(rows[2].startsWith("Seneste ændring: 20"))
        assertTrue(rows.size <= 4)
    }
}
