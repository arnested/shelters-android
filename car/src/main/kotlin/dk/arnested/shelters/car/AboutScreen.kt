// Header needs Car API level 7. The older functions also work in older cars.
@file:Suppress("DEPRECATION")

package dk.arnested.shelters.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.R as CoreR

/** The source and license of the data. GeoFA requires the credit. */
class AboutScreen(
    carContext: CarContext,
    private val state: AppState,
) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val version = carContext.packageManager.getPackageInfo(carContext.packageName, 0).versionName
        val lines =
            listOfNotNull(
                carContext.getString(CoreR.string.about_source),
                carContext.getString(CoreR.string.about_license),
                state.index.value
                    ?.changedOn
                    ?.let { carContext.getString(CoreR.string.about_changed, it) },
                version?.let { carContext.getString(CoreR.string.about_version, it) },
            )
        // A message shows only two lines while the car moves, but all cars show four rows.
        val pane = Pane.Builder()
        for (line in lines) pane.addRow(Row.Builder().setTitle(line).build())
        return PaneTemplate
            .Builder(pane.build())
            .setTitle(carContext.getString(CoreR.string.about))
            .setHeaderAction(Action.BACK)
            .build()
    }
}
