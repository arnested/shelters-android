package dk.arnested.shelters.car

import dk.arnested.shelters.data.ShelterData
import dk.arnested.shelters.data.ShelterStore
import dk.arnested.shelters.data.Site
import dk.arnested.shelters.data.SiteSearch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shelter data that is ready for the screens. */
class ShelterIndex(
    data: ShelterData,
) {
    val changedOn: String? = data.changedOn
    val sites: List<Site> = data.sites
    val search = SiteSearch(sites)
}

/** Loads the shelters and looks for newer data when the app opens. */
class ShelterRepository(
    private val store: ShelterStore,
    private val installedAt: Long,
    private val scope: CoroutineScope,
    private val background: CoroutineDispatcher = Dispatchers.IO,
) {
    private val mutableIndex = MutableStateFlow<ShelterIndex?>(null)

    /** Null until the first load is complete. */
    val index: StateFlow<ShelterIndex?> = mutableIndex.asStateFlow()

    private var refresh: Job? = null

    fun refresh() {
        if (refresh?.isActive == true) return
        refresh =
            scope.launch {
                if (mutableIndex.value == null) load()
                val result = withContext(background) { store.update() }
                if (result == ShelterStore.Result.UPDATED) load()
            }
    }

    private suspend fun load() {
        mutableIndex.value = withContext(background) { ShelterIndex(store.load(installedAt)) }
    }
}
