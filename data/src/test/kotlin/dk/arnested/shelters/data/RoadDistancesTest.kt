package dk.arnested.shelters.data

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class RoadDistancesTest {
    private val roads = RoadDistances.read(File(System.getProperty("bundledRoads")).readText())

    private val copenhagen = Position(55.6761, 12.5683)
    private val odense = Position(55.4038, 10.4024)
    private val hundested = Position(55.9640, 11.8500)
    private val roenne = Position(55.1009, 14.7066)

    private fun assertRoad(
        kilometers: Double,
        from: Position,
        to: Position,
    ) {
        assertEquals(kilometers, roads.from(from)(to) / 1000, kilometers * 0.1)
        assertEquals(kilometers, roads.from(to)(from) / 1000, kilometers * 0.1)
    }

    private fun assertOnlyLine(
        from: Position,
        to: Position,
    ) = assertEquals(from.distanceTo(to) * 1.3, roads.from(from)(to), 1.0)

    /** The distances are from a route planner that does not use ferries. */
    @Test
    fun `knows the way over the bridges`() {
        assertRoad(322.8, copenhagen, Position(54.9094, 9.7892)) // Sønderborg
        assertRoad(162.3, copenhagen, odense)
        assertRoad(27.6, Position(55.3299, 11.1387), Position(55.3127, 10.7896)) // Korsør and Nyborg
        assertRoad(32.4, Position(56.5665, 9.0270), Position(56.7953, 8.8603)) // Skive and Nykøbing Mors
        assertRoad(29.4, roenne, Position(55.1357, 15.1419)) // Svaneke
    }

    @Test
    fun `knows the way around the fjords`() {
        assertRoad(109.7, hundested, Position(55.9430, 11.7630)) // Rørvig
        assertRoad(103.5, hundested, Position(55.9249, 11.6710)) // Nykøbing Sjælland
        assertRoad(37.5, Position(55.8396, 12.0690), Position(55.7170, 11.7130)) // Frederikssund and Holbæk
        assertRoad(50.0, Position(56.1572, 10.2107), Position(56.1945, 10.6782)) // Aarhus and Ebeltoft
    }

    @Test
    fun `uses the straight line when only a ferry goes there`() {
        assertOnlyLine(copenhagen, roenne)
        assertOnlyLine(Position(56.1572, 10.2107), Position(55.8170, 10.5900)) // Aarhus and Samsø
    }

    @Test
    fun `gives a distance from other countries`() {
        val malmo = Position(55.6050, 13.0038)
        val hamburg = Position(53.5511, 9.9937)
        for (start in listOf(malmo, hamburg, Position(0.0, 0.0))) {
            val distance = roads.from(start)(odense)
            assertTrue(distance.isFinite())
            assertTrue(distance >= start.distanceTo(odense))
        }
    }

    @Test
    fun `no distance is shorter than the straight line`() {
        val sites = groupIntoSites(bundledData().shelters)
        for (start in listOf(copenhagen, hundested, odense, roenne)) {
            val distance = roads.from(start)
            for (site in sites) {
                val line = start.distanceTo(site.position)
                assertTrue(distance(site.position) >= line, "$start ${site.name}")
            }
        }
        assertEquals(0.0, roads.from(odense)(odense))
    }

    @Test
    fun `sorts the sites by road`() {
        val across = groupIntoSites(listOf(shelter("skov across", latitude = 55.943, longitude = 11.763))).single()
        val inland = groupIntoSites(listOf(shelter("skov inland", latitude = 55.90, longitude = 12.00))).single()
        val sites = listOf(inland, across)

        assertEquals(listOf(across, inland), sites.nearestTo(hundested, limit = 2).map { it.site })
        assertEquals(listOf(inland, across), sites.nearest(limit = 2, roads.from(hundested)).map { it.site })
        assertEquals(
            listOf(inland, across),
            SiteSearch(sites).search("skov", limit = 2, distance = roads.from(hundested)).map { it.site },
        )
    }

    @Test
    fun `works without roads`() {
        assertEquals(copenhagen.distanceTo(odense) * 1.3, RoadDistances.NONE.from(copenhagen)(odense), 1.0)
    }

    @Test
    fun `does not accept a damaged file`() {
        for (text in listOf("", "{}", """{"points":[55.0,9.0],"roads":[0,7,10,10]}""", """{"points":[55.0],"roads":[]}""")) {
            assertFailsWith<IllegalArgumentException>(text) { RoadDistances.read(text) }
        }
    }
}
