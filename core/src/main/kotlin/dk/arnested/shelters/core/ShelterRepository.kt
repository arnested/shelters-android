package dk.arnested.shelters.core

import android.content.Context
import androidx.annotation.MainThread
import dk.arnested.shelters.data.ShelterData
import dk.arnested.shelters.data.ShelterStore
import dk.arnested.shelters.data.Site
import dk.arnested.shelters.data.SiteSearch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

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

    companion object {
        private var shared: ShelterRepository? = null

        /**
         * The screen of a phone and the screen of a car can run at the same time in one
         * app. They share the data, so the app reads and downloads the file only once.
         */
        @MainThread
        fun shared(context: Context): ShelterRepository = shared ?: create(context.applicationContext).also { shared = it }

        private fun create(context: Context) =
            ShelterRepository(
                store = ShelterStore(File(context.filesDir, "shelters")) { context.assets.open("shelters.geojson") },
                installedAt = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime,
                scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
            )
    }
}
