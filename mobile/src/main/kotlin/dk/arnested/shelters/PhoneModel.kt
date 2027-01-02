package dk.arnested.shelters

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds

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

    data object Licenses : Page {
        override val position = null
    }

    data object Privacy : Page {
        override val position = null
    }
}

/** What the map moves to. */
sealed interface Target {
    /** The map keeps its zoom if that is closer. */
    data class Place(
        val position: Position,
        val zoom: Double,
    ) : Target

    /** All the positions at the same time. */
    data class Area(
        val positions: List<Position>,
    ) : Target

    /** Exactly what the map showed earlier. */
    data class Earlier(
        val camera: CameraPosition,
    ) : Target
}

/** The query and its sites change at the same time, so the map never shows the sites of an older query. */
private data class Listing(
    val query: String,
    val sites: List<NearbySite>?,
) {
    val isSearch get() = query.isNotEmpty()
}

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

    /** The results that the map shows. Null after the user or the app moves the map to another place. */
    var area: LatLngBounds? by mutableStateOf(null)

    /** What the map shows again when the user clears the search. */
    private var cameraBeforeSearch: CameraPosition? = null

    /** The user chose what the map shows, so the first position must not move it. */
    private var isMapMoved = false

    /** The map moves to each target one time. */
    val targets: Flow<Target> = mutableTargets.receiveAsFlow()

    private val listing: StateFlow<Listing> =
        combine(state.index, state.position, query) { index, position, text ->
            val query = text.trim()
            val sites =
                when {
                    index == null -> null
                    query.isNotEmpty() -> index.search.search(query, position, MAXIMUM_ROWS)
                    position == null -> emptyList()
                    else -> index.sites.nearestTo(position, MAXIMUM_ROWS)
                }
            Listing(query, sites)
        }.flowOn(background).stateIn(viewModelScope, SharingStarted.Eagerly, Listing("", null))

    /** The search results, or the nearest sites if there is no query. Null until the data is ready. */
    val sites: StateFlow<List<NearbySite>?> =
        listing.map { it.sites }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** The only sites on the map during a search. Null if there is no search. */
    val results: StateFlow<List<Site>?> =
        listing
            .map { listing -> if (listing.isSearch) listing.sites?.map { it.site } else null }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    init {
        viewModelScope.launch {
            val position = state.position.filterNotNull().first()
            when {
                isMapMoved -> {}

                query.value.isNotBlank() -> {
                    cameraBeforeSearch = position.toCamera(AREA_ZOOM)
                }

                pages.value.isEmpty() -> {
                    mutableTargets.trySend(Target.Place(position, AREA_ZOOM))
                }
            }
        }
        viewModelScope.launch {
            // A new position changes the distances in the list, but it must not move the map.
            listing.distinctUntilChangedBy { it.query to (it.sites == null) }.collectLatest {
                if (it.isSearch) {
                    delay(TYPING_PAUSE_MILLIS)
                    showResults()
                } else {
                    showMapBeforeSearch()
                }
            }
        }
    }

    fun search(query: String) {
        if (this.query.value.isBlank() && query.isNotBlank() && cameraBeforeSearch == null) cameraBeforeSearch = camera
        mutableQuery.value = query
    }

    private fun showResults() {
        val positions = results.value.orEmpty().map { it.position }
        if (positions.isNotEmpty() && pages.value.isEmpty()) mutableTargets.trySend(Target.Area(positions))
    }

    private fun showMapBeforeSearch() {
        val earlier = cameraBeforeSearch ?: return
        cameraBeforeSearch = null
        // If a new search starts while the map moves, the map must not remember a place on the way.
        camera = earlier
        mutableTargets.trySend(Target.Earlier(earlier))
    }

    fun open(site: Site) {
        mutablePages.value = listOf(site.shelters.singleOrNull()?.let(Page::OfShelter) ?: Page.OfSite(site))
        mutableTargets.trySend(Target.Place(site.position, SITE_ZOOM))
    }

    fun open(shelter: Shelter) {
        mutablePages.update { it + Page.OfShelter(shelter) }
    }

    fun openAbout() {
        mutablePages.value = listOf(Page.About)
    }

    fun openLicenses() {
        mutablePages.value = listOf(Page.About, Page.Licenses)
    }

    fun openPrivacy() {
        mutablePages.value = listOf(Page.About, Page.Privacy)
    }

    /** Closes the page, or clears the search if no page is open. */
    fun goBack() {
        val closed = pages.value.lastOrNull()
        if (closed == null) {
            search("")
            return
        }
        mutablePages.update { it.dropLast(1) }
        if (closed.position != null) showResults()
    }

    /** A move during a search does not count, because the map goes back after it. */
    fun onMapMovedByHand() {
        area = null
        if (query.value.isBlank()) isMapMoved = true
    }

    /** The user asked for their position, so the map shows it when it comes. */
    fun expectPosition() {
        isMapMoved = false
    }

    fun showMyPosition() {
        state.position.value?.let { mutableTargets.trySend(Target.Place(it, AREA_ZOOM)) }
    }

    companion object {
        private const val MAXIMUM_ROWS = 50
        private const val AREA_ZOOM = 10.0
        private const val SITE_ZOOM = 13.0
        private const val TYPING_PAUSE_MILLIS = 500L

        fun create(context: Context) =
            PhoneModel(
                AppState(
                    ShelterRepository.shared(context),
                    AndroidLocationSource(context.applicationContext),
                ),
            )
    }
}

private fun Position.toCamera(zoom: Double): CameraPosition =
    CameraPosition
        .Builder()
        .target(LatLng(latitude, longitude))
        .zoom(zoom)
        .build()
