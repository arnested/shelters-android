package dk.arnested.shelters.car

import android.content.Context
import android.content.Intent
import androidx.car.app.Screen
import androidx.car.app.ScreenManager
import androidx.car.app.Session
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.LocationSource
import dk.arnested.shelters.core.ShelterRepository
import kotlinx.coroutines.launch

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
