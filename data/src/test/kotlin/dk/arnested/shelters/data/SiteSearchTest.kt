package dk.arnested.shelters.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SiteSearchTest {
    private val search =
        SiteSearch(
            groupIntoSites(
                listOf(
                    shelter("1", "Risskov Strand", latitude = 56.20, municipality = "Aarhus Kommune"),
                    shelter("2", "Brabrand Sø", latitude = 56.15, municipality = "Aarhus Kommune"),
                    shelter("3", "Gamle Århusvej", latitude = 56.30, municipality = "Viborg Kommune"),
                    shelter("4", "Århus Bugt", latitude = 57.00, municipality = "Samsø Kommune"),
                    shelter("5", "Køge Å", latitude = 55.45, address = "Åvej 1, 4600 Køge"),
                    shelter("6", null, latitude = 55.00, municipality = "Lolland Kommune"),
                ),
            ),
        )

    private fun ids(
        query: String,
        from: Position? = null,
        limit: Int = 10,
    ) = search.search(query, from, limit).map {
        it.site.shelters
            .single()
            .id
    }

    @Test
    fun `different spellings give the same result`() {
        val expected = ids("Århus")

        assertEquals(4, expected.size)
        for (query in listOf("århus", "Aarhus", "AARHUS", " arhus ", "A\u030Arhus")) assertEquals(expected, ids(query), query)
        assertEquals(listOf("5"), ids("koge"))
        assertEquals(listOf("5"), ids("koege"))
    }

    @Test
    fun `names come before municipalities and then the nearest comes first`() {
        assertEquals(listOf("4", "3", "2", "1"), ids("aarhus", from = Position(56.0, 9.5)))
    }

    @Test
    fun `every word must match`() {
        assertEquals(listOf("2"), ids("sø aarhus"))
        assertEquals(emptyList(), ids("sø lolland"))
    }

    @Test
    fun `postal code and sites without a name`() {
        assertEquals(listOf("5"), ids("4600"))
        assertEquals(listOf("6"), ids("lolland"))
    }

    @Test
    fun `an empty query gives nothing`() {
        assertEquals(emptyList(), ids(""))
        assertEquals(emptyList(), ids(" - "))
    }

    @Test
    fun `limit and unknown position`() {
        assertEquals(2, ids("aarhus", limit = 2).size)
        assertNull(search.search("aarhus", from = null, limit = 1).single().distance)
    }

    @Test
    fun `finds shelters in the real data`() {
        val results = SiteSearch(bundledData().sites).search("silkeborg", Position(56.1697, 9.5451), limit = 6)

        assertEquals(6, results.size)
        assertTrue(results.all { it.distance!! < 60_000 })
    }
}
