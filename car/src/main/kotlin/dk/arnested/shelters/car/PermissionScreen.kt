// Header needs Car API level 7. The older functions also work in older cars.
@file:Suppress("DEPRECATION")

package dk.arnested.shelters.car

import androidx.annotation.StringRes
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

/** Explains why the app needs a permission, and asks for it. */
abstract class PermissionScreen(
    carContext: CarContext,
    @param:StringRes private val title: Int,
    @param:StringRes private val message: Int,
    @param:StringRes private val allow: Int,
    @param:StringRes private val denied: Int,
    private val permissions: List<String>,
) : Screen(carContext) {
    /** Looks at the answer of the user. True if the app has the permission now. */
    protected abstract fun checkPermission(): Boolean

    /** What the user can do without the permission. */
    protected open fun otherAction(): Action? = null

    override fun onGetTemplate(): Template =
        MessageTemplate
            .Builder(carContext.getString(message))
            .setTitle(carContext.getString(title))
            .setHeaderAction(Action.BACK)
            .addAction(
                Action
                    .Builder()
                    .setTitle(carContext.getString(allow))
                    .setFlags(Action.FLAG_PRIMARY)
                    // The car does not show a permission dialog while it moves.
                    .setOnClickListener(ParkedOnlyOnClickListener.create(::requestPermission))
                    .build(),
            ).apply { otherAction()?.let(::addAction) }
            .build()

    private fun requestPermission() {
        carContext.requestPermissions(permissions) { _, _ ->
            if (checkPermission()) {
                finish()
            } else {
                // After two refusals, Android does not show the dialog again.
                CarToast.makeText(carContext, denied, CarToast.LENGTH_LONG).show()
            }
        }
    }
}

class LocationPermissionScreen(
    carContext: CarContext,
    private val state: AppState,
    /** Null if the driver comes from a screen that has the search. The search from here takes one more of the five steps. */
    private val createSearch: (() -> Screen)? = null,
) : PermissionScreen(
        carContext,
        title = CoreR.string.nearby_title,
        message = R.string.permission_message,
        allow = CoreR.string.permission_allow,
        denied = R.string.permission_denied,
        permissions = AndroidLocationSource.PERMISSIONS,
    ) {
    override fun checkPermission(): Boolean {
        state.checkLocationPermission()
        return state.locationAllowed.value
    }

    override fun otherAction(): Action? =
        createSearch?.let { create ->
            Action
                .Builder()
                .setTitle(carContext.getString(CoreR.string.search))
                .setOnClickListener { screenManager.push(create()) }
                .build()
        }
}

class RangePermissionScreen(
    carContext: CarContext,
    private val range: RangeState,
) : PermissionScreen(
        carContext,
        title = R.string.range_title,
        message = R.string.range_message,
        allow = R.string.range_allow,
        denied = R.string.range_denied,
        permissions = listOf(range.permission),
    ) {
    override fun checkPermission(): Boolean {
        range.checkPermission()
        return range.allowed.value
    }
}
