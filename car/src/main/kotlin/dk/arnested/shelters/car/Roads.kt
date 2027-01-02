package dk.arnested.shelters.car

import android.content.Context
import android.util.Log
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.RoadDistances
import java.io.IOException

/** The file is a part of the app and does not change while the app runs, so all screens share one copy. */
internal object Roads {
    private var distances: RoadDistances? = null
    private var latest: Pair<Position, (Position) -> Double>? = null

    @Synchronized
    fun of(context: Context): RoadDistances =
        distances
            ?: read(context).also { distances = it }

    /** The screens often ask again from the same position, for example for each letter in a search. */
    @Synchronized
    fun from(
        context: Context,
        start: Position,
    ): (Position) -> Double =
        latest?.takeIf { it.first == start }?.second
            ?: of(context).from(start).also { latest = start to it }

    /** An estimate from the straight line is better than an app that stops while the user drives. */
    private fun read(context: Context): RoadDistances =
        try {
            RoadDistances.read(context.assets.open("roads.json").use { it.reader().readText() })
        } catch (e: IOException) {
            withoutRoads(e)
        } catch (e: IllegalArgumentException) {
            withoutRoads(e)
        }

    private fun withoutRoads(e: Exception): RoadDistances {
        Log.e("Shelters", "Cannot read the road distances", e)
        return RoadDistances.NONE
    }
}

/** Gives a function that estimates the road distance from [start] in meters. */
internal fun Context.roadDistancesFrom(start: Position): (Position) -> Double = Roads.from(this, start)
