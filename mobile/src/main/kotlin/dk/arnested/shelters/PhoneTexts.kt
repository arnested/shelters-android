package dk.arnested.shelters

import android.content.Context
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import kotlin.math.roundToInt

/** For example "450 m", "1.2 km" and "13 km". */
internal fun Context.distanceText(meters: Double): String =
    when {
        meters < 950 -> {
            getString(R.string.distance_meters, (meters / 50).roundToInt() * 50)
        }

        meters < 9_950 -> {
            val locale = resources.configuration.locales[0]
            getString(R.string.distance_kilometers, String.format(locale, "%.1f", meters / 1000))
        }

        else -> {
            getString(R.string.distance_kilometers, (meters / 1000).roundToInt().toString())
        }
    }

private val webAddress = Regex("""https?://\S+""", RegexOption.IGNORE_CASE)
private val addressWithoutScheme = Regex("""(?://)?([\w-]+(?:\.[\w-]+)+(?:[/?#]\S*)?)""")

/** Some links in the data have no "https://", and a few are not links. */
internal fun webAddressOf(link: String?): String? {
    val text = link?.trim() ?: return null
    if (webAddress.matches(text)) return text
    return addressWithoutScheme.matchEntire(text)?.let { "https://${it.groupValues[1]}" }
}

private val emptyAddress = Regex("""(?:https?://)?""", RegexOption.IGNORE_CASE)

/** For example an email address, or how to pay. Null if the link is a web address. */
internal fun linkTextOf(link: String?): String? = link?.trim()?.takeIf { webAddressOf(it) == null && !emptyAddress.matches(it) }

private const val NUMBER = """((?:\+45 ?)?\d{2}(?: ?\d{2}){3})(?!\d)"""
private val onlyNumber = Regex("""$NUMBER\.?""")
private val numberToCall = Regex("""\b(?:ring|ring til|telefon|tlf|tel|phone|call)\b[\s.:]*$NUMBER""", RegexOption.IGNORE_CASE)
private val mobileNumber = Regex("""\bmobil\b[\s.:]*$NUMBER""", RegexOption.IGNORE_CASE)
private val payment = Regex("""betal|pay""", RegexOption.IGNORE_CASE)

/**
 * The phone number in a text such as "Ring til 12 34 56 78", without spaces.
 * Other numbers can be for a payment with MobilePay, also after the word "mobil".
 */
internal fun phoneNumberOf(link: String?): String? {
    val text = linkTextOf(link) ?: return null
    val match =
        onlyNumber.matchEntire(text)
            ?: numberToCall.find(text)
            ?: mobileNumber.find(text)?.takeIf { payment !in text }
    return match?.let { it.groupValues[1].replace(" ", "") }
}

private val emailAddress = Regex("""[\w.+-]+@[\w-]+(?:\.[\w-]+)+""")

/** The email address in a text such as "Booking via mail: info@example.com". */
internal fun emailAddressOf(link: String?): String? = linkTextOf(link)?.let(emailAddress::find)?.value

/** The last sign cannot be a punctuation mark, because that belongs to the sentence. */
private val linkInText = Regex("""https?://[^\s<>()]*[^\s<>().,:;]""")

/** Makes the web addresses in a text open when the user taps them. */
internal fun withLinks(
    text: String,
    styles: TextLinkStyles?,
): AnnotatedString =
    buildAnnotatedString {
        append(text)
        for (link in linkInText.findAll(text)) {
            addLink(LinkAnnotation.Url(link.value, styles), link.range.first, link.range.last + 1)
        }
    }
