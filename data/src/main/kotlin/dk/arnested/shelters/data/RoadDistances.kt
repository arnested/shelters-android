package dk.arnested.shelters.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.PriorityQueue
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.cos

/** A road is longer than the straight line. */
private const val ROAD_FACTOR = 1.3

/** The nearest point can be in the wrong direction, so the route can also start at the next ones. */
private const val NEAR_POINTS = 3

/** The speed between a place and the points next to it. About 50 kilometers per hour. */
private const val METERS_PER_SECOND = 14.0

/** The points are too far apart for distances that are much shorter than this. */
private const val LONG_METERS = 20_000.0

/** A road that is this much longer than expected goes around something, for example a fjord. */
private const val DETOUR_METERS = 10_000.0

/**
 * Road distances in Denmark without a network connection.
 *
 * The file has points on the roads, and the fastest roads between neighbors. Navigation
 * selects the fastest route, so the distance is the length of that route.
 * tools/road-distances makes the file and measures the error, with the same calculation.
 */
class RoadDistances private constructor(
    private val points: List<Position>,
    private val roads: List<List<Road>>,
) {
    /** Shelters do not move, and this is the slow part. */
    private val waysToPlaces = ConcurrentHashMap<Position, List<Way>>()

    private class Road(
        val to: Int,
        val meters: Double,
        val seconds: Double,
    )

    private class Way(
        val point: Int,
        val meters: Double,
        val seconds: Double,
    ) : Comparable<Way> {
        /** The fastest way comes first. Of two ways that take the same time, it is the shortest. */
        override fun compareTo(other: Way): Int = compareValuesBy(this, other, { it.seconds }, { it.meters })

        fun extend(
            to: Int,
            meters: Double,
            seconds: Double,
        ) = Way(to, this.meters + meters, this.seconds + seconds)
    }

    /**
     * Gives a function that estimates the road distance from [start] in meters. Ferries are not roads.
     * If only a ferry goes to a place, the estimate comes from the straight line.
     */
    fun from(start: Position): (Position) -> Double {
        val fastest = fastestWays(start)
        return { place ->
            val end =
                waysToPlaces
                    .getOrPut(place) { waysTo(place) }
                    .mapNotNull { end -> fastest[end.point]?.let { it.extend(end.point, end.meters, end.seconds) } }
                    .minOrNull()
            estimate(start.distanceTo(place), end?.meters)
        }
    }

    private fun estimate(
        line: Double,
        way: Double?,
    ): Double {
        val guess = line * ROAD_FACTOR
        if (way == null) return guess
        val road = maxOf(line, way)
        if (line >= LONG_METERS || road > guess + DETOUR_METERS) return road
        return guess + (road - guess) * line / LONG_METERS
    }

    /** The fastest way to each point. Null if there is no road. */
    private fun fastestWays(start: Position): Array<Way?> {
        val fastest = arrayOfNulls<Way>(points.size)
        val queue = PriorityQueue<Way>()

        fun offer(way: Way) {
            val known = fastest[way.point]
            if (known != null && known <= way) return
            fastest[way.point] = way
            queue += way
        }
        waysTo(start).forEach(::offer)
        while (true) {
            val way = queue.poll() ?: return fastest
            // A faster way came after this one.
            if (fastest[way.point] !== way) continue
            for (road in roads[way.point]) offer(way.extend(road.to, road.meters, road.seconds))
        }
    }

    /** The ways between a place and the points next to it. */
    private fun waysTo(place: Position): List<Way> {
        // Enough to compare short distances, and much faster than the exact distance.
        val width = cos(Math.toRadians(place.latitude))
        val near = IntArray(NEAR_POINTS) { -1 }
        val squares = DoubleArray(NEAR_POINTS) { Double.POSITIVE_INFINITY }

        /** Returns false if this point, and all points farther north or south, are too far away. */
        fun offer(i: Int): Boolean {
            val north = points[i].latitude - place.latitude
            if (north * north >= squares.last()) return false
            val east = (points[i].longitude - place.longitude) * width
            val square = north * north + east * east
            var rank = NEAR_POINTS
            while (rank > 0 && square < squares[rank - 1]) rank--
            if (rank == NEAR_POINTS) return true
            squares.copyInto(squares, rank + 1, rank, NEAR_POINTS - 1)
            near.copyInto(near, rank + 1, rank, NEAR_POINTS - 1)
            squares[rank] = square
            near[rank] = i
            return true
        }

        // The points are in order from south to north.
        val middle = points.binarySearchBy(place.latitude) { it.latitude }.let { if (it < 0) -it - 1 else it }
        var south = middle - 1
        while (south >= 0 && offer(south)) south--
        var north = middle
        while (north < points.size && offer(north)) north++
        return near.filter { it >= 0 && isSameSide(near.first(), it) }.map {
            val meters = points[it].distanceTo(place) * ROAD_FACTOR
            Way(it, meters, meters / METERS_PER_SECOND)
        }
    }

    /** A point can be near in a straight line, but on the other side of a fjord. */
    private fun isSameSide(
        a: Int,
        b: Int,
    ): Boolean {
        val limit = points[a].distanceTo(points[b]) * ROAD_FACTOR + DETOUR_METERS
        // This is the answer for most points, so there is no need to search.
        if (a == b || roads[a].any { it.to == b && it.meters <= limit }) return true
        val done = HashSet<Int>()
        val queue = PriorityQueue<Way>(compareBy { it.meters })
        queue += Way(a, 0.0, 0.0)
        while (true) {
            val way = queue.poll() ?: return false
            if (way.point == b) return true
            if (!done.add(way.point)) continue
            for (road in roads[way.point]) {
                val meters = way.meters + road.meters
                if (meters <= limit) queue += Way(road.to, meters, 0.0)
            }
        }
    }

    @Serializable
    private class RoadFile(
        /** Latitude, longitude, latitude, longitude and so on, from south to north. */
        val points: List<Double>,
        /** For each road the numbers of two points, units of 100 meters, and units of 10 seconds. */
        val roads: List<Int>,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        /** Estimates all distances from the straight line. */
        val NONE = RoadDistances(emptyList(), emptyList())

        /** Throws an [IllegalArgumentException] if the file is damaged. */
        fun read(text: String): RoadDistances {
            val file = json.decodeFromString<RoadFile>(text)
            require(file.points.size % 2 == 0 && file.roads.size % 4 == 0) { "A point or a road is not complete" }
            val points = file.points.chunked(2) { (latitude, longitude) -> Position(latitude, longitude) }
            require(points.zipWithNext().all { (a, b) -> a.latitude <= b.latitude }) { "The points are not in order" }
            val roads = List(points.size) { mutableListOf<Road>() }
            for ((a, b, distance, time) in file.roads.chunked(4)) {
                require(a in points.indices && b in points.indices) { "A road goes to an unknown point" }
                roads[a] += Road(b, distance * 100.0, time * 10.0)
                roads[b] += Road(a, distance * 100.0, time * 10.0)
            }
            return RoadDistances(points, roads)
        }
    }
}
