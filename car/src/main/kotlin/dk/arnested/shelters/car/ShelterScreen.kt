// Header needs Car API level 7. The older functions also work in older cars.
@file:Suppress("DEPRECATION")

package dk.arnested.shelters.car

import android.content.ActivityNotFoundException
import android.content.Intent
import android.util.Log
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.HostException
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.LongMessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.core.net.toUri
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.descriptionOf
import dk.arnested.shelters.core.facilityFacts
import dk.arnested.shelters.core.nameOf
import dk.arnested.shelters.core.stayFacts
import dk.arnested.shelters.core.summaryOf
import dk.arnested.shelters.data.Shelter
import dk.arnested.shelters.core.R as CoreR

/** The most important facts about one shelter. */
class ShelterScreen(
    carContext: CarContext,
    private val state: AppState,
    private val range: RangeState,
    private val shelter: Shelter,
) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val pane = Pane.Builder()
        // All cars show at least four rows.
        pane.addRow(placeRow())
        for (facts in listOf(carContext.stayFacts(shelter), carContext.facilityFacts(shelter))) {
            facts.ifNotEmpty { pane.addRow(Row.Builder().setTitle(it).build()) }
        }
        carContext.summaryOf(shelter)?.let { pane.addRow(Row.Builder().setTitle(it).build()) }

        pane.addAction(
            Action
                .Builder()
                .setTitle(carContext.getString(CoreR.string.navigate))
                .setIcon(carContext.icon(CoreR.drawable.ic_navigate))
                .setFlags(Action.FLAG_PRIMARY)
                .setOnClickListener(::navigate)
                .build(),
        )
        val description = carContext.descriptionOf(shelter)
        if (description != null) {
            pane.addAction(
                Action
                    .Builder()
                    .setTitle(carContext.getString(CoreR.string.more))
                    .setOnClickListener { screenManager.push(DescriptionScreen(carContext, shelter, description)) }
                    .build(),
            )
        }
        return PaneTemplate
            .Builder(pane.build())
            .setTitle(carContext.nameOf(shelter))
            .setHeaderAction(Action.BACK)
            .build()
    }

    private fun placeRow(): Row {
        val row = Row.Builder().setTitle(shelter.municipality ?: carContext.getString(CoreR.string.location))
        val distance = state.position.value?.let { carContext.roadDistancesFrom(it)(shelter.position) }
        joinWithDistance(distance, listOfNotNull(shelter.address)).ifNotEmpty(row::addText)
        // The line keeps its value until the driver opens the screen again. A new value can count as a step.
        range.meters.value?.let { row.addText(carContext.rangeText(it, distance)) }
        return row.build()
    }

    private fun navigate() {
        val uri = "geo:${shelter.position.latitude},${shelter.position.longitude}".toUri()
        try {
            carContext.startCarApp(Intent(CarContext.ACTION_NAVIGATE, uri))
        } catch (e: HostException) {
            showNavigationError(e)
        } catch (e: ActivityNotFoundException) {
            showNavigationError(e)
        }
    }

    private fun showNavigationError(e: Exception) {
        Log.w("Shelters", "Cannot start navigation", e)
        CarToast.makeText(carContext, R.string.navigate_error, CarToast.LENGTH_LONG).show()
    }
}

/** The full description. The car shows it only when it is parked. */
class DescriptionScreen(
    carContext: CarContext,
    private val shelter: Shelter,
    private val description: String,
) : Screen(carContext) {
    override fun onGetTemplate(): Template =
        LongMessageTemplate
            .Builder(description)
            .setTitle(carContext.nameOf(shelter))
            .setHeaderAction(Action.BACK)
            .build()
}
