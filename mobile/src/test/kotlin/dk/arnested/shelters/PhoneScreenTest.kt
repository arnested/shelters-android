package dk.arnested.shelters

import android.content.ClipboardManager
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.doubleClick
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performMouseInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.LocationSource
import dk.arnested.shelters.core.ShelterRepository
import dk.arnested.shelters.core.licenses
import dk.arnested.shelters.core.nameOf
import dk.arnested.shelters.core.textOf
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.ShelterStore
import dk.arnested.shelters.data.Site
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The map library cannot run here, so a text replaces the map. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "da-w411dp-h914dp")
class PhoneScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val folder = TemporaryFolder()

    private class FakeLocationSource : LocationSource {
        override var isAllowed = true
        val position = MutableStateFlow<Position?>(Position(56.1697, 9.5451))
        val turnedOn = MutableStateFlow(true)

        override fun isTurnedOn(): Flow<Boolean> = turnedOn

        override fun positions(): Flow<Position> = position.filterNotNull()
    }

    private val locations = FakeLocationSource()
    private var permissionRequests = 0

    private fun start(): PhoneModel {
        val assets = compose.activity.assets
        val repository =
            ShelterRepository(
                // Nothing answers at this address, so the tests use the file in the app.
                store = ShelterStore(folder.root, url = "http://127.0.0.1:1/") { assets.open("shelters.geojson") },
                installedAt = 0,
                scope = CoroutineScope(Dispatchers.Unconfined),
                background = Dispatchers.Unconfined,
            )
        repository.refresh()
        val model = PhoneModel(AppState(repository, locations), background = Dispatchers.Unconfined)
        compose.setContent {
            SheltersTheme { PhoneScreen(model, { permissionRequests++ }) { _, modifier -> Text("map", modifier) } }
            LaunchedEffect(Unit) { model.state.trackPosition() }
        }
        compose.waitForIdle()
        return model
    }

    private fun PhoneModel.siteWith(shelters: (Int) -> Boolean): Site =
        state.index.value!!
            .sites
            .first { shelters(it.shelters.size) && it.name != null }

    private fun goBack() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun search(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.waitForIdle()
    }

    @Test
    fun `shows the nearest sites with their distance`() {
        val model = start()

        compose.onNodeWithText("Sheltere tæt på").assertIsDisplayed()
        val sites = model.sites.value!!
        assertEquals(50, sites.size)
        assertEquals(sites.map { it.distance }, sites.map { it.distance }.sortedBy { it })
        compose.onNodeWithText(compose.activity.nameOf(sites.first().site)).assertIsDisplayed()
        compose.onAllNodesWithText(" km · Silkeborg Kommune", substring = true).onFirst().assertIsDisplayed()
    }

    @Test
    fun `asks for the location but searches without it`() {
        locations.isAllowed = false
        start()

        compose.onNodeWithText("Tillad placering, eller brug søgning").assertIsDisplayed()
        compose.onNodeWithText("Tillad placering").performClick()
        compose.onNodeWithContentDescription("Vis min placering").performClick()
        assertEquals(2, permissionRequests)

        search("nyord")
        compose.onAllNodesWithText("Vordingborg Kommune").onFirst().assertIsDisplayed()
    }

    @Test
    fun `explains that location is turned off`() {
        locations.position.value = null
        locations.turnedOn.value = false
        start()

        compose.onNodeWithText("Slå placering til på telefonen").assertIsDisplayed()

        locations.turnedOn.value = true
        compose.onNodeWithText("Finder sheltere tæt på dig").assertIsDisplayed()
    }

    @Test
    fun `explains that a search found nothing`() {
        start()

        search("xyzxyz")
        compose.onNodeWithText("Ingen sheltere fundet").assertIsDisplayed()

        compose.onNodeWithContentDescription("Ryd søgningen").performClick()
        compose.onNodeWithText("Sheltere tæt på").assertIsDisplayed()
    }

    @Test
    fun `the back button closes one page at a time and then clears the search`() {
        val model = start()
        search("kommune")
        val site = model.siteWith { it > 1 }

        compose.runOnUiThread { model.open(site) }
        compose.runOnUiThread { model.open(site.shelters.first()) }
        compose.onNodeWithText("Navigér").assertIsDisplayed()

        goBack()
        assertIs<Page.OfSite>(model.pages.value.single())
        goBack()
        assertTrue(model.pages.value.isEmpty())
        compose.onNode(hasSetTextAction() and hasText("kommune")).assertExists()
        goBack()
        assertEquals("", model.query.value)
        assertTrue(!compose.activity.isFinishing)
        goBack()
        assertTrue(compose.activity.isFinishing)
    }

    @Test
    fun `a site with one shelter opens the shelter and moves the map`() {
        val model = start()
        val site = model.siteWith { it == 1 }

        compose.runOnUiThread { model.open(site) }

        assertEquals(listOf<Page>(Page.OfShelter(site.shelters.single())), model.pages.value)
        val target = runBlocking { withTimeout(1_000) { model.targets.first() } }
        assertEquals(site.position, assertIs<Target.Place>(target).position)
    }

    @Test
    fun `starts navigation and opens the website in other apps`() {
        val model = start()
        val shelter =
            model.state.index.value!!
                .sites
                .flatMap { it.shelters }
                .first { it.link?.startsWith("https://") == true && it.name != null }
        compose.runOnUiThread { model.open(shelter) }

        compose.onNodeWithText("Navigér").performClick()
        val navigation = assertNotNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals(Intent.ACTION_VIEW, navigation.action)
        val place = "${shelter.position.latitude},${shelter.position.longitude}"
        assertTrue(navigation.dataString!!.startsWith("geo:$place?q=$place("), navigation.dataString)

        compose.onNodeWithText("Hjemmeside").performClick()
        assertEquals(shelter.link!!.trim(), shadowOf(compose.activity).nextStartedActivity.dataString)
    }

    @Test
    fun `writes to an email address and calls a phone number`() {
        val model = start()
        val shelters =
            model.state.index.value!!
                .sites
                .flatMap { it.shelters }
        val withEmail = shelters.first { it.link?.contains(Regex("^[^ /]+@[^ /]+$")) == true }
        compose.runOnUiThread { model.open(withEmail) }
        compose.onNodeWithText(withEmail.link!!.trim()).assertExists()
        compose.onNodeWithText("Hjemmeside").assertDoesNotExist()
        compose.onNodeWithText("Ring op").assertDoesNotExist()
        compose.onNodeWithText("Skriv mail").performClick()
        val email = assertNotNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals(Intent.ACTION_SENDTO, email.action)
        assertEquals("mailto:${withEmail.link!!.trim()}", email.dataString)

        val withPhone = shelters.first { phoneNumberOf(it.link) != null }
        compose.runOnUiThread { model.open(withPhone) }
        compose.onNodeWithText("Ring op").performClick()

        val call = assertNotNull(shadowOf(compose.activity).nextStartedActivity)
        assertEquals(Intent.ACTION_DIAL, call.action)
        assertEquals("tel:${phoneNumberOf(withPhone.link)}", call.dataString)
    }

    /** With a mouse, because the magnifier for a finger cannot run here. */
    private fun copyFirstWord(text: String): String? {
        // A letter is about one pixel wide here.
        compose.onNodeWithText(text).performMouseInput { doubleClick(topLeft + Offset(2f, 10f)) }
        compose.onRoot().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.C) } }
        compose.waitForIdle()
        val clipboard = compose.activity.getSystemService(ClipboardManager::class.java)
        return clipboard.primaryClip
            ?.getItemAt(0)
            ?.text
            ?.toString()
    }

    @Test
    fun `the user can copy the name and the description`() {
        val model = start()
        val firstWord = Regex("""^\p{L}{5,}(?= )""")

        fun wordOf(text: String?) = text?.let(firstWord::find)?.value
        val shelter =
            model.state.index.value!!
                .sites
                .flatMap { it.shelters }
                .first { wordOf(compose.activity.nameOf(it)) != null && wordOf(compose.activity.textOf(it)) != null }
        val name = compose.activity.nameOf(shelter)
        val description = compose.activity.textOf(shelter)!!
        compose.runOnUiThread { model.open(shelter) }
        compose.onNodeWithText("Navigér").performTouchInput { swipeUp(startY = top, endY = top - 600f) }
        compose.waitForIdle()

        assertEquals(wordOf(name), copyFirstWord(name))
        assertEquals(wordOf(description), copyFirstWord(description))
    }

    @Test
    fun `the list keeps its place while a shelter is open`() {
        val model = start()
        val sites = model.sites.value!!.map { it.site }
        val list = compose.onAllNodes(hasScrollToIndexAction()).onFirst()
        list.performScrollToIndex(31)
        val name = compose.activity.nameOf(sites[30])
        compose.onAllNodesWithText(name).onFirst().assertIsDisplayed()

        compose.runOnUiThread { model.open(sites[30]) }
        compose.onNodeWithText("Navigér").assertExists()
        goBack()
        compose.onAllNodesWithText(name).onFirst().assertIsDisplayed()

        search("skov")
        val first =
            compose.activity.nameOf(
                model.sites.value!!
                    .first()
                    .site,
            )
        compose.onAllNodesWithText(first).onFirst().assertIsDisplayed()
    }

    @Test
    fun `opens all kinds of sites and shelters`() {
        val model = start()
        // All sites take too long. Every 25th gives about 100 different pages.
        val sites =
            model.state.index.value!!
                .sites
                .filterIndexed { i, _ -> i % 25 == 0 }

        for (site in sites) {
            compose.runOnUiThread { model.open(site) }
            compose.onNodeWithContentDescription("Tilbage").assertIsDisplayed()
            compose.runOnUiThread { model.open(site.shelters.last()) }
            compose.onNodeWithText("Navigér").assertExists()
        }
    }

    @Test
    fun `shows which license belongs to the app, the data and the map`() {
        start()

        compose.onNodeWithContentDescription("Om").performClick()

        compose.onNodeWithText("Appen").assertExists()
        compose.onNodeWithText("Licens for kildekoden: MIT", substring = true).assertExists()
        compose.onNodeWithText("Shelterdata").assertExists()
        compose.onNodeWithText("Kilde: GeoFA, @geodanmark\nLicens: CC BY 4.0", substring = true).assertExists()
        compose.onNodeWithText("Kortet").assertExists()
        compose.onNodeWithText("OpenStreetMaps bidragydere, licens: ODbL", substring = true).assertExists()
    }

    @Test
    fun `shows the licenses of the libraries and goes back`() {
        val model = start()
        compose.onNodeWithContentDescription("Om").performClick()

        compose.runOnUiThread { model.openLicenses() }

        compose.onNodeWithText("Apache License 2.0").assertExists()
        assertTrue(compose.activity.licenses().any { it.title == "Maplibre Native" })
        compose.onNodeWithContentDescription("Tilbage").performClick()
        compose.onNodeWithText("Shelterdata").assertExists()
    }

    @Test
    fun `shows the privacy policy and goes back`() {
        start()
        compose.onNodeWithContentDescription("Om").performClick()

        compose.onNodeWithText("Privatlivspolitik").performScrollTo().performClick()

        compose.onNodeWithText("Din placering").assertExists()
        compose.onNodeWithContentDescription("Tilbage").performClick()
        compose.onNodeWithText("Shelterdata").assertExists()
    }

    @Test
    @Config(qualifiers = "da-w914dp-h411dp-land")
    fun `shows the panel beside the map on a wide screen`() {
        start()

        compose.onNodeWithText("Sheltere tæt på").assertIsDisplayed()
        val panel = compose.onNodeWithText("Sheltere tæt på").fetchSemanticsNode().boundsInRoot
        val map = compose.onNodeWithText("map").fetchSemanticsNode().boundsInRoot
        assertTrue(panel.right <= map.left)
    }

    @Test
    fun `the map stays visible during a search`() {
        start()
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot

        compose.onNode(hasSetTextAction()).performClick()
        search("skov")

        val field = compose.onNode(hasSetTextAction())
        val top = field.fetchSemanticsNode().boundsInRoot.top
        assertTrue(top in screen.height * 0.45f..screen.height * 0.65f, "$top of ${screen.height}")

        field.performTouchInput { swipeUp(endY = -500f) }
        compose.onAllNodes(hasScrollToIndexAction()).onFirst().performTouchInput { swipeUp() }
        compose.waitForIdle()
        assertEquals(top, field.fetchSemanticsNode().boundsInRoot.top, 2f)
    }

    private fun setKeyboard(height: Dp) {
        val bottom = with(compose.density) { height.roundToPx() }
        val insets = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, bottom)).build()
        compose.runOnUiThread {
            ViewCompat.dispatchApplyWindowInsets(compose.activity.findViewById(android.R.id.content), insets)
        }
        compose.waitForIdle()
    }

    @Test
    fun `the search field stays above the keyboard and the back button closes the keyboard first`() {
        val model = start()
        compose.onNode(hasSetTextAction()).performClick()
        setKeyboard(330.dp)
        search("skov")

        val field = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        val keyboardTop = screen.height - with(compose.density) { 330.dp.toPx() }
        assertTrue(field.bottom < keyboardTop - with(compose.density) { 150.dp.toPx() }, "$field")
        assertTrue(field.top > with(compose.density) { 160.dp.toPx() }, "$field")

        goBack()
        assertEquals("skov", model.query.value)
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        setKeyboard(0.dp)
        goBack()
        assertEquals("", model.query.value)
    }

    @Test
    @Config(qualifiers = "da-w320dp-h470dp")
    fun `the map stays visible on a small screen`() {
        start()
        search("skov")

        val top =
            compose
                .onNode(hasSetTextAction())
                .fetchSemanticsNode()
                .boundsInRoot.top
        assertTrue(top >= with(compose.density) { 120.dp.toPx() }, "$top")
    }

    @Test
    @Config(qualifiers = "de-w411dp-h914dp")
    fun `is in English on phones in other languages`() {
        start()

        compose.onNodeWithText("Nearby shelters").assertIsDisplayed()
        compose.onNodeWithText("Name, town or municipality").assertIsDisplayed()
    }
}
