package dk.arnested.shelters.car

import android.content.Context
import android.text.Html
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
import dk.arnested.shelters.data.Accessibility
import dk.arnested.shelters.data.Answer
import dk.arnested.shelters.data.NearbySite
import dk.arnested.shelters.data.Season
import dk.arnested.shelters.data.Shelter
import dk.arnested.shelters.data.Site
import dk.arnested.shelters.data.Text
import kotlin.math.roundToInt

private const val SEPARATOR = " · "
private const val SUMMARY_LENGTH = 150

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

internal fun Context.nameOf(shelter: Shelter): String = shelter.name ?: nameFrom(shelter.municipality)

internal fun Context.nameOf(site: Site): String = site.name ?: nameFrom(site.municipality)

private fun Context.nameFrom(municipality: String?): String =
    municipality?.let { getString(R.string.shelter_in, it) } ?: getString(R.string.shelter)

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
            ?: resources.getQuantityString(R.plurals.shelters, site.shelters.size, site.shelters.size)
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

internal fun distanceOf(meters: Double): Distance =
    when {
        meters < 950 -> Distance.create((meters / 50).roundToInt() * 50.0, Distance.UNIT_METERS)
        meters < 9_950 -> Distance.create((meters / 100).roundToInt() / 10.0, Distance.UNIT_KILOMETERS_P1)
        else -> Distance.create((meters / 1000).roundToInt().toDouble(), Distance.UNIT_KILOMETERS)
    }

/** For example "6 places · Can be booked · Free". Unknown facts are left out. */
internal fun Context.stayFacts(shelter: Shelter): String =
    listOfNotNull(
        shelter.places?.let { resources.getQuantityString(R.plurals.places, it, it) },
        textFor(shelter.booking, R.string.booking_yes, R.string.booking_no, R.string.booking_mixed),
        textFor(shelter.payment, R.string.payment_yes, R.string.payment_no, R.string.payment_mixed),
    ).joinToString(SEPARATOR)

internal fun Context.facilityFacts(shelter: Shelter): String =
    listOfNotNull(
        textFor(shelter.water, R.string.water_yes, R.string.water_no, R.string.water_mixed),
        when (shelter.season) {
            Season.ALL_YEAR -> getString(R.string.season_all_year)
            Season.PART_OF_YEAR -> getString(R.string.season_part_of_year)
            null -> null
        },
        when (shelter.accessibility) {
            Accessibility.FULL -> getString(R.string.accessibility_full)
            Accessibility.PARTIAL -> getString(R.string.accessibility_partial)
            Accessibility.NONE -> getString(R.string.accessibility_none)
            null -> null
        },
    ).joinToString(SEPARATOR)

private fun Context.textFor(
    answer: Answer?,
    @StringRes yes: Int,
    @StringRes no: Int,
    @StringRes mixed: Int,
): String? =
    when (answer) {
        Answer.YES -> getString(yes)
        Answer.NO -> getString(no)
        Answer.MIXED -> getString(mixed)
        null -> null
    }

internal fun Context.summaryOf(shelter: Shelter): String? {
    val text = plainText(shelter.summary)?.replace(Regex("\\s+"), " ") ?: return null
    if (text.length <= SUMMARY_LENGTH) return text
    return text.take(SUMMARY_LENGTH).substringBeforeLast(' ').trimEnd(',', '.', ' ') + "…"
}

/** The description, or the summary if there is none, and then the link. */
internal fun Context.descriptionOf(shelter: Shelter): String? =
    listOfNotNull(
        plainText(shelter.description) ?: plainText(shelter.summary),
        shelter.link,
    ).joinToString("\n\n").ifEmpty { null }

private fun Context.plainText(text: Text): String? =
    text.forLanguage(resources.configuration.locales[0].language)?.let {
        Html
            .fromHtml(it, Html.FROM_HTML_MODE_COMPACT)
            .toString()
            // An image becomes this character.
            .replace("\uFFFC", "")
            .trim()
            .ifEmpty { null }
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
