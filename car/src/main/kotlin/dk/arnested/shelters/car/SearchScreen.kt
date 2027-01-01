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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** New results do not count as a step, so the list can change for every letter. */
class SearchScreen(
    carContext: CarContext,
    private val state: AppState,
) : Screen(carContext) {
    private var query = ""
    private var leaving = false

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
                .setSearchHint(carContext.getString(R.string.search_hint))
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
     */
    private fun leave(showScreen: () -> Unit) {
        if (leaving) return
        leaving = true
        invalidate()
        lifecycleScope.launch {
            delay(KEYBOARD_CLOSES_MILLIS)
            leaving = false
            showScreen()
        }
    }

    private fun results(index: ShelterIndex): ItemList {
        val limit = carContext.rowLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST, MOST_ROWS)
        val message = if (query.isBlank()) R.string.search_help else R.string.search_nothing
        return ItemList
            .Builder()
            .setNoItemsMessage(carContext.getString(message))
            .apply {
                for (nearby in index.search.search(query, state.position.value, limit)) {
                    addItem(
                        carContext.siteRow(nearby) {
                            leave { screenManager.push(siteOrShelterScreen(carContext, state, nearby.site)) }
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
