package dk.arnested.shelters.car

import android.content.Context
import android.content.Intent
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dk.arnested.shelters.data.Position
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch

/** What all screens share. */
class AppState(
    private val repository: ShelterRepository,
    private val locations: LocationSource,
) {
    private val mutablePosition = MutableStateFlow<Position?>(null)
    private val mutableLocationAllowed = MutableStateFlow(locations.isAllowed)
    private val mutableLocationTurnedOn = MutableStateFlow(true)

    val index: StateFlow<ShelterIndex?> = repository.index
    val position: StateFlow<Position?> = mutablePosition.asStateFlow()
    val locationAllowed: StateFlow<Boolean> = mutableLocationAllowed.asStateFlow()
    val locationTurnedOn: StateFlow<Boolean> = mutableLocationTurnedOn.asStateFlow()

    fun refreshShelters() = repository.refresh()

    /** Call this after the user answers a permission request, and when the app comes back. */
    fun checkLocationPermission() {
        mutableLocationAllowed.value = locations.isAllowed
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun trackPosition() =
        coroutineScope {
            launch { locations.isTurnedOn().collect { mutableLocationTurnedOn.value = it } }
            locationAllowed
                .flatMapLatest { allowed -> if (allowed) locations.positions() else emptyFlow() }
                .collect { mutablePosition.value = it }
        }
}

class SheltersSession(
    private val repository: ShelterRepository,
    private val createLocationSource: (Context) -> LocationSource,
) : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        val state = AppState(repository, createLocationSource(carContext))
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                state.checkLocationPermission()
                state.refreshShelters()
                state.trackPosition()
            }
        }

        val nearby = NearbyScreen(carContext, state)
        if (state.locationAllowed.value) return nearby

        // The car allows five steps in a row. The permission screen goes on top of the
        // first real screen, so that closing it gives the step back.
        carContext.getCarService(ScreenManager::class.java).push(nearby)
        return PermissionScreen(carContext, state)
    }
}
