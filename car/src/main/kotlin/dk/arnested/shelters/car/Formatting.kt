package dk.arnested.shelters.car

import android.content.Context
import android.text.SpannableString
import android.text.Spanned
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.car.app.CarContext
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.car.app.model.CarLocation
import androidx.car.app.model.Distance
import androidx.car.app.model.DistanceSpan
import androidx.car.app.model.Metadata
import androidx.car.app.model.Place
import androidx.car.app.model.PlaceMarker
import androidx.car.app.model.Row
import androidx.core.graphics.drawable.IconCompat
import dk.arnested.shelters.core.SEPARATOR
import dk.arnested.shelters.core.nameOf
import dk.arnested.shelters.core.stayFacts
import dk.arnested.shelters.data.NearbySite
import kotlin.math.roundToInt
import dk.arnested.shelters.core.R as CoreR

/**
 * The number of rows to show. A parked car can allow thousands of rows, but Android
 * cannot send that many to the screen. That is why the app has its own [maximum].
 */
internal fun CarContext.rowLimit(
    contentLimitType: Int,
    maximum: Int,
): Int = getCarService(ConstraintManager::class.java).getContentLimit(contentLimitType).coerceAtMost(maximum)

internal inline fun CharSequence.ifNotEmpty(action: (CharSequence) -> Unit) {
    if (isNotEmpty()) action(this)
}

/** A row in the list of nearest sites or in the search results. */
internal fun Context.siteRow(
    nearby: NearbySite,
    marker: String? = null,
    onClick: () -> Unit,
): Row {
    val site = nearby.site
    val row =
        Row
            .Builder()
            .setTitle(nameOf(site))
            .setBrowsable(true)
            .setOnClickListener(onClick)
    joinWithDistance(nearby.distance, listOfNotNull(site.municipality)).ifNotEmpty(row::addText)
    val facts =
        site.shelters.singleOrNull()?.let(::stayFacts)
            ?: resources.getQuantityString(CoreR.plurals.shelters, site.shelters.size, site.shelters.size)
    facts.ifNotEmpty(row::addText)
    if (marker != null) {
        val location = CarLocation.create(site.position.latitude, site.position.longitude)
        val place =
            Place
                .Builder(location)
                .setMarker(
                    PlaceMarker
                        .Builder()
                        .setLabel(marker)
                        .setColor(CarColor.GREEN)
                        .build(),
                ).build()
        row.setMetadata(Metadata.Builder().setPlace(place).build())
    }
    return row.build()
}

/** The car writes the distance, so the text only has a place for it. */
internal fun joinWithDistance(
    meters: Double?,
    texts: List<String>,
): CharSequence {
    if (meters == null) return texts.joinToString(SEPARATOR)
    return SpannableString((listOf(" ") + texts).joinToString(SEPARATOR)).apply {
        setSpan(DistanceSpan.create(distanceOf(meters)), 0, 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }
}

/** Tells if the car can reach a place that is [distance] meters away on the road. */
internal fun Context.rangeText(
    range: Double,
    distance: Double?,
): CharSequence {
    val text =
        when {
            distance == null -> R.string.range
            distance > range -> R.string.range_too_far
            distance > range * (1 - RESERVE) -> R.string.range_close
            else -> R.string.range
        }
    // The car writes the distance in place of this character.
    val place = "\u00A0"
    return SpannableString(getString(text, place)).apply {
        val start = lastIndexOf(place)
        setSpan(DistanceSpan.create(distanceOf(range)), start, start + 1, Spanned.SPAN_INCLUSIVE_INCLUSIVE)
    }
}

/** The distance and the range are both estimates, and the driver needs some energy at the shelter. */
private const val RESERVE = 0.2

internal fun distanceOf(meters: Double): Distance =
    when {
        meters < 950 -> Distance.create((meters / 50).roundToInt() * 50.0, Distance.UNIT_METERS)
        meters < 9_950 -> Distance.create((meters / 100).roundToInt() / 10.0, Distance.UNIT_KILOMETERS_P1)
        else -> Distance.create((meters / 1000).roundToInt().toDouble(), Distance.UNIT_KILOMETERS)
    }

internal fun Context.icon(
    @DrawableRes drawable: Int,
): CarIcon = CarIcon.Builder(IconCompat.createWithResource(this, drawable)).build()

/** The car shows the text, the icon, or both, if there is space. */
internal fun Context.iconAction(
    @StringRes title: Int,
    @DrawableRes drawable: Int,
    onClick: () -> Unit,
): Action =
    Action
        .Builder()
        .setTitle(getString(title))
        .setIcon(icon(drawable))
        .setOnClickListener(onClick)
        .build()
