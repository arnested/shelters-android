// Header needs Car API level 7. The older functions also work in older cars.
@file:Suppress("DEPRECATION")

package dk.arnested.shelters.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.nameOf
import dk.arnested.shelters.core.stayFacts
import dk.arnested.shelters.data.Site

/** A site with one shelter goes directly to that shelter. */
internal fun siteOrShelterScreen(
    carContext: CarContext,
    state: AppState,
    range: RangeState,
    site: Site,
): Screen =
    site.shelters.singleOrNull()?.let { ShelterScreen(carContext, state, range, it) }
        ?: SiteScreen(carContext, state, range, site)

/** The shelters in one site. */
class SiteScreen(
    carContext: CarContext,
    private val state: AppState,
    private val range: RangeState,
    private val site: Site,
) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val limit = carContext.rowLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST, MOST_ROWS)
        val list = ItemList.Builder()
        for (shelter in site.shelters.take(limit)) {
            val row =
                Row
                    .Builder()
                    .setTitle(carContext.nameOf(shelter))
                    .setBrowsable(true)
                    .setOnClickListener { screenManager.push(ShelterScreen(carContext, state, range, shelter)) }
            carContext.stayFacts(shelter).ifNotEmpty(row::addText)
            list.addItem(row.build())
        }
        return ListTemplate
            .Builder()
            .setTitle(carContext.nameOf(site))
            .setHeaderAction(Action.BACK)
            .setSingleList(list.build())
            .build()
    }

    private companion object {
        const val MOST_ROWS = 50
    }
}
