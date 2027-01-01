package dk.arnested.shelters

import android.content.Context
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
