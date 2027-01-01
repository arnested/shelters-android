package dk.arnested.shelters.core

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
