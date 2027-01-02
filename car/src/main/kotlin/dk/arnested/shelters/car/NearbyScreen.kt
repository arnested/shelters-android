package dk.arnested.shelters.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.ItemList
import androidx.car.app.model.PlaceListMapTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.data.NearbySite
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.Site
import dk.arnested.shelters.data.nearest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import dk.arnested.shelters.core.R as CoreR

/**
 * A map and a list of the nearest sites.
 *
 * A car allows five steps in a row, and new rows in the list count as one step.
 * New distances do not. That is why the list keeps the same sites while the car
 * moves. The driver can refresh the list, and that does not count.
 */
class NearbyScreen(
    carContext: CarContext,
    private val state: AppState,
    private val range: RangeState,
) : Screen(carContext) {
    private var sites: List<Site>? = null
    private var listedFrom: Position? = null
    private var measuredFrom: Position? = null

    /** The user comes back to this screen, so the next template is free. It can have new sites. */
    private var isBack = false

    init {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                isBack = true
                combine(state.index, state.position, state.locationAllowed, state.locationTurnedOn) { _, _, _, _ -> }
                    .collect { onChange() }
            }
        }
    }

    private fun onChange() {
        val moved = distanceFrom(measuredFrom)
        when {
            sites == null -> findNearest()
            moved != null && moved > REMEASURE_METERS -> measuredFrom = state.position.value
            else -> return
        }
        invalidate()
    }

    private fun distanceFrom(previous: Position?): Double? = previous?.let { state.position.value?.distanceTo(it) }

    private fun findNearest() {
        val index = state.index.value ?: return
        val position = state.position.value ?: return
        val limit = carContext.rowLimit(ConstraintManager.CONTENT_LIMIT_TYPE_PLACE_LIST, MOST_ROWS)
        sites = index.sites.nearest(limit, carContext.roadDistancesFrom(position)).map { it.site }
        listedFrom = position
        measuredFrom = position
    }

    private fun findNearestAfterDrive() {
        if (!isBack) return
        isBack = false
        val moved = distanceFrom(listedFrom)
        if (moved != null && moved > OUTDATED_METERS) findNearest()
    }

    override fun onGetTemplate(): Template {
        findNearestAfterDrive()
        val builder =
            PlaceListMapTemplate
                .Builder()
                .setHeaderAction(Action.APP_ICON)
                .setActionStrip(actionStrip())
                .setCurrentLocationEnabled(state.locationAllowed.value)
        val sites = sites
        val position = measuredFrom
        return when {
            sites != null && position != null -> {
                builder
                    .setTitle(carContext.getString(CoreR.string.nearby_title))
                    .setItemList(list(sites, position))
                    .setOnContentRefreshListener {
                        findNearest()
                        invalidate()
                    }.build()
            }

            state.locationAllowed.value -> {
                // The title can change here without a new step, because the list is not ready.
                val title = if (state.locationTurnedOn.value) CoreR.string.nearby_loading else R.string.nearby_turned_off
                builder.setTitle(carContext.getString(title)).setLoading(true).build()
            }

            else -> {
                builder
                    .setTitle(carContext.getString(CoreR.string.nearby_title))
                    .setItemList(ItemList.Builder().setNoItemsMessage(carContext.getString(R.string.nearby_not_allowed)).build())
                    .build()
            }
        }
    }

    private fun list(
        sites: List<Site>,
        position: Position,
    ): ItemList {
        val distance = carContext.roadDistancesFrom(position)
        return ItemList
            .Builder()
            .apply {
                sites.forEachIndexed { i, site ->
                    val nearby = NearbySite(site, distance(site.position))
                    addItem(
                        carContext.siteRow(nearby, marker = (i + 1).toString()) {
                            screenManager.push(siteOrShelterScreen(carContext, state, range, site))
                        },
                    )
                }
            }.build()
    }

    private fun actionStrip(): ActionStrip =
        ActionStrip
            .Builder()
            .addAction(
                carContext.iconAction(CoreR.string.search, CoreR.drawable.ic_search) {
                    screenManager.push(SearchScreen(carContext, state, range))
                },
            ).apply {
                if (!state.locationAllowed.value) {
                    addAction(
                        carContext.iconAction(CoreR.string.permission_allow, CoreR.drawable.ic_location) {
                            screenManager.push(LocationPermissionScreen(carContext, state))
                        },
                    )
                } else if (!range.allowed.value) {
                    // With a title, there is no space for the last button on a narrow screen.
                    addAction(
                        Action
                            .Builder()
                            .setIcon(carContext.icon(R.drawable.ic_battery))
                            .setOnClickListener { screenManager.push(RangePermissionScreen(carContext, range)) }
                            .build(),
                    )
                }
            }.addAction(
                carContext.iconAction(CoreR.string.about, CoreR.drawable.ic_info) {
                    screenManager.push(AboutScreen(carContext, state))
                },
            ).build()

    private companion object {
        const val REMEASURE_METERS = 100
        const val OUTDATED_METERS = 1000
        const val MOST_ROWS = 20
    }
}
