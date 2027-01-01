package dk.arnested.shelters.core

import android.content.Context
import android.text.Html
import androidx.annotation.StringRes
import dk.arnested.shelters.data.Accessibility
import dk.arnested.shelters.data.Answer
import dk.arnested.shelters.data.Season
import dk.arnested.shelters.data.Shelter
import dk.arnested.shelters.data.Site
import dk.arnested.shelters.data.Text

/** Between two facts on the same line. */
const val SEPARATOR = " · "
private const val SUMMARY_LENGTH = 150

fun Context.nameOf(shelter: Shelter): String = shelter.name ?: nameFrom(shelter.municipality)

fun Context.nameOf(site: Site): String = site.name ?: nameFrom(site.municipality)

private fun Context.nameFrom(municipality: String?): String =
    municipality?.let { getString(R.string.shelter_in, it) } ?: getString(R.string.shelter)

/** For example "6 places · Can be booked · Free". Unknown facts are left out. */
fun Context.stayFacts(shelter: Shelter): String =
    listOfNotNull(
        shelter.places?.let { resources.getQuantityString(R.plurals.places, it, it) },
        textFor(shelter.booking, R.string.booking_yes, R.string.booking_no, R.string.booking_mixed),
        textFor(shelter.payment, R.string.payment_yes, R.string.payment_no, R.string.payment_mixed),
    ).joinToString(SEPARATOR)

fun Context.facilityFacts(shelter: Shelter): String =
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

fun Context.summaryOf(shelter: Shelter): String? {
    val text = plainText(shelter.summary)?.replace(Regex("\\s+"), " ") ?: return null
    if (text.length <= SUMMARY_LENGTH) return text
    return text.take(SUMMARY_LENGTH).substringBeforeLast(' ').trimEnd(',', '.', ' ') + "…"
}

/** The description, or the summary if there is none, and then the link. */
fun Context.descriptionOf(shelter: Shelter): String? = listOfNotNull(textOf(shelter), shelter.link).joinToString("\n\n").ifEmpty { null }

/** The description without the link. */
fun Context.textOf(shelter: Shelter): String? = plainText(shelter.description) ?: plainText(shelter.summary)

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
