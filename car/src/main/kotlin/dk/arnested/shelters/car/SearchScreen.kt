package dk.arnested.shelters.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.SearchTemplate
import androidx.car.app.model.Template
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** New results do not count as a step, so the list can change for every letter. */
class SearchScreen(
    carContext: CarContext,
    private val state: AppState,
) : Screen(carContext) {
    private var query = ""

    init {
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
                .setShowKeyboardByDefault(query.isEmpty())
                .setInitialSearchText(query)
                .setSearchHint(carContext.getString(R.string.search_hint))
        val index = state.index.value ?: return builder.setLoading(true).build()
        return builder.setItemList(results(index)).build()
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
                            screenManager.push(siteOrShelterScreen(carContext, state, nearby.site))
                        },
                    )
                }
            }.build()
    }

    private companion object {
        const val MOST_ROWS = 50
    }
}
