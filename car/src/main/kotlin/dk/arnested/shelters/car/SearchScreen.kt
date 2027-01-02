package dk.arnested.shelters.car

import androidx.activity.OnBackPressedCallback
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.ShelterIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import dk.arnested.shelters.core.R as CoreR

/** New results do not count as a step, so the list can change for every letter. */
class SearchScreen(
    carContext: CarContext,
    private val state: AppState,
    private val range: RangeState,
) : Screen(carContext) {
    private var query = ""

    /** Shows the next screen. Null until the driver leaves the search. */
    private var showNext: (() -> Unit)? = null
    private val leaving get() = showNext != null

    private val back =
        object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = leave(::finish)
        }

    init {
        carContext.onBackPressedDispatcher.addCallback(this, back)
        lifecycleScope.launch {
            if (state.index.value == null) {
                state.index.filterNotNull().first()
                invalidate()
            }
        }
    }

    private val callback =
        object : SearchTemplate.SearchCallback {
            override fun onSearchTextChanged(searchText: String) {
                if (searchText == query) return
                query = searchText
                invalidate()
            }

            override fun onSearchSubmitted(searchText: String) = onSearchTextChanged(searchText)
        }

    override fun onGetTemplate(): Template {
        val builder =
            SearchTemplate
                .Builder(callback)
                .setHeaderAction(Action.BACK)
                .setShowKeyboardByDefault(query.isEmpty() && !leaving)
                .setInitialSearchText(query)
                .setSearchHint(carContext.getString(CoreR.string.search_hint))
        val index = state.index.value
        if (index == null || leaving) return builder.setLoading(true).build()
        return builder.setItemList(results(index)).build()
    }

    /**
     * Closes the keyboard, and then shows another screen.
     *
     * The car removes the search field before it closes the keyboard, and then it cannot
     * close it. The keyboard stays open on the next screen. But the car also closes the
     * keyboard when the search screen loads, and then the search field is still there.
     *
     * If the driver goes back while a result opens, the last call wins.
     */
    private fun leave(showScreen: () -> Unit) {
        val alreadyLeaving = leaving
        showNext = showScreen
        if (alreadyLeaving) return
        invalidate()
        lifecycleScope.launch {
            delay(KEYBOARD_CLOSES_MILLIS)
            val show = showNext
            showNext = null
            show?.invoke()
        }
    }

    private fun results(index: ShelterIndex): ItemList {
        val limit = carContext.rowLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST, MOST_ROWS)
        val distance = state.position.value?.let(carContext::roadDistancesFrom)
        val message = if (query.isBlank()) CoreR.string.search_help else CoreR.string.search_nothing
        return ItemList
            .Builder()
            .setNoItemsMessage(carContext.getString(message))
            .apply {
                for (nearby in index.search.search(query, limit, distance)) {
                    addItem(
                        carContext.siteRow(nearby) {
                            // A late tap must not replace the way back.
                            if (!leaving) leave { screenManager.push(siteOrShelterScreen(carContext, state, range, nearby.site)) }
                        },
                    )
                }
            }.build()
    }

    private companion object {
        const val MOST_ROWS = 50
        const val KEYBOARD_CLOSES_MILLIS = 300L
    }
}
