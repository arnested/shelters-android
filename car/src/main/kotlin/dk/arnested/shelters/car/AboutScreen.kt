// Header needs Car API level 7. The older functions also work in older cars.
@file:Suppress("DEPRECATION")

package dk.arnested.shelters.car

import androidx.annotation.StringRes
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.LongMessageTemplate
import androidx.car.app.model.Pane
import androidx.car.app.model.PaneTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import dk.arnested.shelters.core.AppState
import dk.arnested.shelters.core.Section
import dk.arnested.shelters.core.licenses
import dk.arnested.shelters.core.privacyPolicy
import dk.arnested.shelters.core.R as CoreR

/** The licenses of the app, the shelters and the roads, each in its own row. The licenses require the credit. */
class AboutScreen(
    carContext: CarContext,
    private val state: AppState,
) : Screen(carContext) {
    override fun onGetTemplate(): Template {
        val version = carContext.packageManager.getPackageInfo(carContext.packageName, 0).versionName
        val app =
            listOfNotNull(
                version?.let { carContext.getString(CoreR.string.about_version, it) },
                carContext.getString(CoreR.string.about_app_license),
            )
        val data =
            listOf(
                carContext.getString(CoreR.string.about_source),
                carContext.getString(CoreR.string.about_data_license),
            )
        // A message shows only two lines while the car moves, but all cars show four rows with two texts.
        val pane =
            Pane
                .Builder()
                .addRow(row(CoreR.string.about_app, app))
                .addRow(row(CoreR.string.about_data, data))
        state.index.value?.changedOn?.let {
            pane.addRow(Row.Builder().setTitle(carContext.getString(CoreR.string.about_changed, it)).build())
        }
        pane.addRow(row(R.string.about_roads, listOf(carContext.getString(R.string.about_roads_source))))
        // A car shows two buttons at most.
        pane.addAction(longText(CoreR.string.privacy) { carContext.privacyPolicy() })
        pane.addAction(longText(CoreR.string.licenses) { carContext.licenses() })
        return PaneTemplate
            .Builder(pane.build())
            .setTitle(carContext.getString(CoreR.string.about))
            .setHeaderAction(Action.BACK)
            .build()
    }

    private fun longText(
        @StringRes title: Int,
        sections: () -> List<Section>,
    ): Action =
        Action
            .Builder()
            .setTitle(carContext.getString(title))
            .setOnClickListener { screenManager.push(LongTextScreen(carContext, title, sections())) }
            .build()

    private fun row(
        @StringRes title: Int,
        texts: List<String>,
    ): Row =
        Row
            .Builder()
            .setTitle(carContext.getString(title))
            .apply { texts.forEach(::addText) }
            .build()
}

/** The licenses and the privacy policy must be in the app. The car shows the text only when it is parked. */
class LongTextScreen(
    carContext: CarContext,
    @param:StringRes private val title: Int,
    sections: List<Section>,
) : Screen(carContext) {
    private val text = sections.joinToString("\n\n") { (listOf(it.title) + it.paragraphs).joinToString("\n\n") }

    override fun onGetTemplate(): Template =
        LongMessageTemplate
            .Builder(text)
            .setTitle(carContext.getString(title))
            .setHeaderAction(Action.BACK)
            .build()
}
