// Header needs Car API level 7. The older functions also work in older cars.
@file:Suppress("DEPRECATION")

package dk.arnested.shelters.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.MessageTemplate
import androidx.car.app.model.ParkedOnlyOnClickListener
import androidx.car.app.model.Template
import dk.arnested.shelters.core.AndroidLocationSource
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.R as CoreR

/** Explains why the app needs the position, and asks for it. */
class PermissionScreen(
    carContext: CarContext,
    private val state: AppState,
) : Screen(carContext) {
    override fun onGetTemplate(): Template =
        MessageTemplate
            .Builder(carContext.getString(R.string.permission_message))
            .setTitle(carContext.getString(CoreR.string.nearby_title))
            .setHeaderAction(Action.BACK)
            .addAction(
                Action
                    .Builder()
                    .setTitle(carContext.getString(CoreR.string.permission_allow))
                    .setFlags(Action.FLAG_PRIMARY)
                    // The car does not show a permission dialog while it moves.
                    .setOnClickListener(ParkedOnlyOnClickListener.create(::requestPermission))
                    .build(),
            ).addAction(
                Action
                    .Builder()
                    .setTitle(carContext.getString(CoreR.string.search))
                    .setOnClickListener { screenManager.push(SearchScreen(carContext, state)) }
                    .build(),
            ).build()

    private fun requestPermission() {
        carContext.requestPermissions(AndroidLocationSource.PERMISSIONS) { _, _ ->
            state.checkLocationPermission()
            if (state.locationAllowed.value) {
                finish()
            } else {
                // After two refusals, Android does not show the dialog again.
                CarToast.makeText(carContext, R.string.permission_denied, CarToast.LENGTH_LONG).show()
            }
        }
    }
}
