package dk.arnested.shelters.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class SiteTest {
    private val silkeborg = Position(56.1697, 9.5451)
    private val aarhus = Position(56.1629, 10.2039)

    @Test
    fun `distance between two towns`() {
        assertEquals(40_800.0, silkeborg.distanceTo(aarhus), 300.0)
        assertEquals(0.0, silkeborg.distanceTo(silkeborg))
    }

    @Test
    fun `shelters in a chain become one site`() {
        // About 111 meters between each, so the first and the last are 222 meters apart.
        val sites =
            groupIntoSites(
                listOf(
                    shelter("a", "Skoven - shelter 10", latitude = 56.000),
                    shelter("b", "Skoven - shelter 2", latitude = 56.001),
                    shelter("c", "Skoven - shelter 1", latitude = 56.002),
                    shelter("d", "Stranden", latitude = 56.010),
                ),
            )

        assertEquals(listOf("Skoven", "Stranden"), sites.map { it.name })
        assertEquals(listOf("c", "b", "a"), sites.first().shelters.map { it.id })
        assertEquals(56.001, sites.first().position.latitude, 0.00001)
    }

    @Test
    fun `grouping gives the same result as comparing all pairs`() {
        val shelters = bundledData().shelters.filter { it.position.latitude < 55.2 }
        val siteOf = groupIntoSites(shelters).flatMapIndexed { i, site -> site.shelters.map { it.id to i } }.toMap()

        assertEquals(shelters.size, siteOf.size)
        for (a in shelters) {
            for (b in shelters) {
                if (a.position.distanceTo(b.position) <= 150) assertEquals(siteOf[a.id], siteOf[b.id])
            }
        }
    }

    @Test
    fun `nearest sites come first`() {
        val sites = groupIntoSites(listOf(shelter("far", latitude = 57.0), shelter("near", latitude = 56.2)))

        val nearest = sites.nearestTo(silkeborg, limit = 1).single()

        assertEquals(
            "near",
            nearest.site.shelters
                .single()
                .id,
        )
        assertTrue(nearest.distance!! > 0)
    }

    @Test
    fun `common names`() {
        assertEquals(null, commonName(emptyList()))
        assertEquals("Ahl Plantage", commonName(listOf("Ahl Plantage")))
        assertEquals("Ahl Plantage", commonName(listOf("Ahl Plantage", "Ahl Plantage")))
        assertEquals("Hyldevang, Nyord", commonName(listOf("Hyldevang, Nyord - shelter 1", "Hyldevang, Nyord - shelter 4")))
        assertEquals("Boserup Skov", commonName(listOf("Boserup Skov nr. 1", "Boserup Skov nr. 2")))
        // Nothing useful in common.
        assertEquals("Shelter 1", commonName(listOf("Shelter 1", "Shelter 2")))
        assertEquals("Skoven", commonName(listOf("Skoven", "Stranden")))
        // A shared start of a word is not a name.
        assertEquals("Strandby Nord", commonName(listOf("Strandby Nord", "Strandbakken")))
        // A shared start of a number or of a text in parentheses is not a name.
        assertEquals("Ahl Plantage", commonName(listOf("Ahl Plantage 441", "Ahl Plantage 442")))
        assertEquals("Hvidbjerg", commonName(listOf("Hvidbjerg Shelter(kan bookes)", "Hvidbjerg shelter(kan ikke bookes)")))
    }

    @Test
    fun `the name of a site can be at the end`() {
        assertEquals(
            "Shelterplads ved Skelhøj",
            commonName(listOf("Shelter (44458) - Shelterplads ved Skelhøj", "Shelter (44511) - Shelterplads ved Skelhøj")),
        )
        assertEquals("Nordre Plads", commonName(listOf("Nordre Plads", "Søndre Plads")))
        assertEquals(
            "Vestre Stigtehave",
            commonName(listOf("Lejrplads med shelter 1 -  Vestre Stigtehave", "Lejrplads med Shelter 2 -  Vestre Stigtehave")),
        )
    }

    @Test
    fun `the name of a site tells where it is`() {
        assertEquals("Lyø", commonName(listOf("Lejrplads med shelter 1 - Lyø", "Lejrplads med shelter 2 - Lyø")))
        assertEquals("Lejrplads Nørreå - shelter 1", commonName(listOf("Lejrplads Nørreå - shelter 1", "Lejrplads ved Nørreå - shelter 2")))
        assertEquals("Lejrplads Sjørup Skov", commonName(listOf("Lejrplads Sjørup Skov - shelter 1", "Lejrplads Sjørup Skov - shelter 2")))
    }

    @Test
    fun `the name of a site has no half quotation`() {
        assertEquals("Store Okseø", commonName(listOf("Store Okseø \"Mejsen\"", "Store Okseø \"Mågen\"")))
        assertEquals("Skoven \"Uglen\"", commonName(listOf("Skoven \"Uglen\" - shelter 1", "Skoven \"Uglen\" - shelter 2")))
    }
}
