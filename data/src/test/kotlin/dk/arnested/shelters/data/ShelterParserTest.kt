package dk.arnested.shelters.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ShelterParserTest {
    @Test
    fun `reads the whole bundled file`() {
        val text = bundledFile().readText()
        val data = ShelterParser.parse(text)

        assertEquals(Regex("\"type\":\"Feature\"").findAll(text).count(), data.shelters.size)
        assertTrue(data.shelters.size > 1500)
        assertTrue(data.shelters.all { it.municipality != null }, "a municipality code has no name")
        assertTrue(data.shelters.all { it.position.latitude in 54.0..58.0 && it.position.longitude in 8.0..15.5 })
        assertTrue(data.changedOn!! >= "2027-01-01")
        assertTrue(data.sites.size < data.shelters.size)
        assertEquals(data.shelters.size, data.sites.sumOf { it.shelters.size })
    }

    @Test
    fun `knows all municipalities`() {
        assertEquals(98, municipalities.size)
    }

    @Test
    fun `reads one shelter`() {
        val shelter =
            parse(
                """{"navn": " Skoven ", "beliggenhedskommune": 740, "vejnavn": "Skovvej", "husnr": "3", "postnr": 800,
                "postnr_by": "Høje Taastrup", "antal_pl": 6, "book_k": 1, "betaling_k": 0, "vandhane_k": 3, "saeson_k": 1,
                "handicap_k": 2, "beskrivels": "Kort", "uk_l_beskr": "Long", "link": "https://example.com",
                "bookinglink": "https://example.com/book", "new_field": []}""",
            ).shelters.single()

        assertEquals("Skoven", shelter.name)
        assertEquals("Silkeborg Kommune", shelter.municipality)
        assertEquals("Skovvej 3, 0800 Høje Taastrup", shelter.address)
        assertEquals(6, shelter.places)
        assertEquals(Answer.YES, shelter.booking)
        assertEquals(Answer.NO, shelter.payment)
        assertEquals(null, shelter.water)
        assertEquals(Season.ALL_YEAR, shelter.season)
        assertEquals(Accessibility.PARTIAL, shelter.accessibility)
        assertEquals("https://example.com/book", shelter.link)
        assertEquals("Kort", shelter.summary.forLanguage("en"))
        assertEquals("Long", shelter.description.forLanguage("da"))
    }

    @Test
    fun `uses the first of several points`() {
        val geometry = """{"type": "MultiPoint", "coordinates": [[9.5, 56.1], [9.6, 56.2]]}"""

        assertEquals(Position(56.1, 9.5), parse("{}", geometry).shelters.single().position)
    }

    @Test
    fun `leaves out a shelter that cannot be read`() {
        assertEquals(emptyList(), parse("""{"antal_pl": "six"}""").shelters)
        assertEquals(emptyList(), parse("{}", """{"type": "Point", "coordinates": []}""").shelters)
    }

    @Test
    fun `refuses a file that is not GeoJSON`() {
        assertFailsWith<IllegalArgumentException> { ShelterParser.parse("<html></html>") }
        assertFailsWith<IllegalArgumentException> { ShelterParser.parse("{}") }
        assertFailsWith<IllegalArgumentException> { ShelterParser.parse("") }
    }

    private fun parse(
        properties: String,
        geometry: String = """{"type": "Point", "coordinates": [9.5, 56.1]}""",
    ) = ShelterParser.parse(
        """{"type": "FeatureCollection", "features": [
        {"type": "Feature", "id": "a", "geometry": $geometry, "properties": $properties}]}""",
    )
}
