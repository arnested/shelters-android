package dk.arnested.shelters.car

import androidx.car.app.model.Distance
import androidx.test.core.app.ApplicationProvider
import dk.arnested.shelters.data.Accessibility
import dk.arnested.shelters.data.Answer
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.Season
import dk.arnested.shelters.data.Shelter
import dk.arnested.shelters.data.Text
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "da")
class FormattingTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private val shelter =
        Shelter(
            id = "a",
            name = "Skoven",
            position = Position(56.0, 9.0),
            municipality = "Silkeborg Kommune",
            address = null,
            places = 6,
            booking = Answer.YES,
            payment = Answer.NO,
            water = Answer.MIXED,
            season = Season.ALL_YEAR,
            accessibility = Accessibility.PARTIAL,
            summary = Text("Kort", null),
            description = Text("<p>Første&nbsp;linje</p><p>Anden <strong>linje</strong><img src=\"x\"></p>", "English"),
            link = "https://example.com",
        )

    @Test
    fun `distances have fewer digits when they are long`() {
        fun check(
            meters: Double,
            expected: Double,
            unit: Int,
        ) = distanceOf(meters).let {
            assertEquals(expected, it.displayDistance)
            assertEquals(unit, it.displayUnit)
        }

        check(0.0, 0.0, Distance.UNIT_METERS)
        check(449.0, 450.0, Distance.UNIT_METERS)
        check(960.0, 1.0, Distance.UNIT_KILOMETERS_P1)
        check(1_240.0, 1.2, Distance.UNIT_KILOMETERS_P1)
        check(9_960.0, 10.0, Distance.UNIT_KILOMETERS)
        check(12_600.0, 13.0, Distance.UNIT_KILOMETERS)
    }

    @Test
    fun `facts in Danish`() {
        assertEquals("6 pladser · Kan bookes · Gratis", context.stayFacts(shelter))
        assertEquals("Vandhane til tider · Åbent hele året · Delvist handicapegnet", context.facilityFacts(shelter))
        assertEquals("1 plads", context.stayFacts(shelter.copy(places = 1, booking = null, payment = null)))
    }

    @Test
    @Config(qualifiers = "en")
    fun `facts in English`() {
        assertEquals("6 places · Can be booked · Free", context.stayFacts(shelter))
        assertEquals("English\n\nhttps://example.com", context.descriptionOf(shelter))
        assertEquals("Kort", context.summaryOf(shelter))
    }

    @Test
    fun `descriptions have no HTML`() {
        assertEquals("Første\u00A0linje\nAnden linje\n\nhttps://example.com", context.descriptionOf(shelter))
        assertEquals("Kort", context.descriptionOf(shelter.copy(description = Text("<p> </p>", null), link = null)))
        assertNull(context.descriptionOf(shelter.copy(description = Text(null, null), summary = Text(null, null), link = null)))
    }

    @Test
    fun `a long summary ends after a whole word`() {
        val summary = context.summaryOf(shelter.copy(summary = Text("ordet ".repeat(50), null)))!!

        assertTrue(summary.length <= 151)
        assertTrue(summary.endsWith("ordet…"))
    }
}
