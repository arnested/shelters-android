package dk.arnested.shelters

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dk.arnested.shelters.core.AndroidLocationSource
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.ShelterRepository
import dk.arnested.shelters.data.NearbySite
import dk.arnested.shelters.data.Position
import dk.arnested.shelters.data.Shelter
import dk.arnested.shelters.data.Site
import dk.arnested.shelters.data.nearestTo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraPosition

/** What the panel shows on top of the list. */
sealed interface Page {
    /** The place that the map marks. */
    val position: Position?

    data class OfSite(
        val site: Site,
    ) : Page {
        override val position = site.position
    }

    data class OfShelter(
        val shelter: Shelter,
    ) : Page {
        override val position = shelter.position
    }

    data object About : Page {
        override val position = null
    }
}

/** A place that the map moves to. */
data class Target(
    val position: Position,
    val zoom: Double,
)

/** The state of the screen. It stays when the user turns the phone. */
class PhoneModel(
    val state: AppState,
    background: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {
    private val mutableQuery = MutableStateFlow("")
    private val mutablePages = MutableStateFlow<List<Page>>(emptyList())
    private val mutableTargets = Channel<Target>(Channel.CONFLATED)

    val query: StateFlow<String> = mutableQuery.asStateFlow()
    val pages: StateFlow<List<Page>> = mutablePages.asStateFlow()

    /** What the map shows. It is null until the map is ready for the first time. */
    var camera: CameraPosition? = null

    /** The map moves to each target one time. */
    val targets: Flow<Target> = mutableTargets.receiveAsFlow()

    /** The search results, or the nearest sites if there is no query. Null until the data is ready. */
    val sites: StateFlow<List<NearbySite>?> =
        combine(state.index, state.position, query) { index, position, query ->
            when {
                index == null -> null
                query.isNotBlank() -> index.search.search(query, position, MAXIMUM_ROWS)
                position == null -> emptyList()
                else -> index.sites.nearestTo(position, MAXIMUM_ROWS)
            }
        }.flowOn(background).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            val position = state.position.filterNotNull().first()
            if (pages.value.isEmpty()) mutableTargets.trySend(Target(position, AREA_ZOOM))
        }
    }

    fun search(query: String) {
        mutableQuery.value = query
    }

    fun open(site: Site) {
        mutablePages.value = listOf(site.shelters.singleOrNull()?.let(Page::OfShelter) ?: Page.OfSite(site))
        mutableTargets.trySend(Target(site.position, SITE_ZOOM))
    }

    fun open(shelter: Shelter) {
        mutablePages.update { it + Page.OfShelter(shelter) }
    }

    fun openAbout() {
        mutablePages.value = listOf(Page.About)
    }

    /** Closes the page, or clears the search if no page is open. */
    fun goBack() {
        if (pages.value.isEmpty()) search("") else mutablePages.update { it.dropLast(1) }
    }

    fun showMyPosition() {
        state.position.value?.let { mutableTargets.trySend(Target(it, AREA_ZOOM)) }
    }

    companion object {
        private const val MAXIMUM_ROWS = 50
        private const val AREA_ZOOM = 10.0
        private const val SITE_ZOOM = 13.0

        fun create(context: Context) =
            PhoneModel(
                AppState(
                    ShelterRepository.shared(context),
                    AndroidLocationSource(context.applicationContext),
                ),
            )
    }
}
