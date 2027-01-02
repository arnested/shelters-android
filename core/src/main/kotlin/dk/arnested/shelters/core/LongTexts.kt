package dk.arnested.shelters.core

import android.content.Context

private const val FOLDER = "licenses"

private val startOfSection = Regex("\\n##? ")

/** Markdown puts an address between these signs. */
private val address = Regex("<(https://[^>]+)>")

/** A shorter line is not full. The line after it starts on a new line on the screen too. */
private const val FULL_LINE = 50

private val startOfItem = Regex("""^([*-]|\(?\w{1,3}[.)])\s.*""")

/** A part of a long text, such as the license of one library. */
data class Section(
    val title: String,
    val paragraphs: List<String>,
)

/** The phone app has more libraries than the car app, and for that reason more files. */
fun Context.licenses(): List<Section> =
    assets
        .list(FOLDER)
        .orEmpty()
        .sorted()
        .flatMap { file -> sectionsIn(assets.open("$FOLDER/$file").bufferedReader().use { it.readText() }) }

/** Google Play requires the policy in the app. PRIVACY.md and PRIVACY.da.md have the same text. */
fun Context.privacyPolicy(): List<Section> =
    sectionsIn(
        resources
            .openRawResource(R.raw.privacy)
            .bufferedReader()
            .use { it.readText() }
            .replace(address, "$1"),
    )

internal fun sectionsIn(text: String): List<Section> =
    "\n$text".split(startOfSection).drop(1).map { section ->
        val paragraphs = section.split("\n\n").map(::withoutLineBreaks).filter(String::isNotEmpty)
        Section(paragraphs.first(), paragraphs.drop(1))
    }

/** The lines in the files are for a wide screen. */
private fun withoutLineBreaks(paragraph: String): String {
    val lines = paragraph.lines().map(String::trim).filter(String::isNotEmpty)
    return lines
        .foldIndexed(StringBuilder()) { i, text, line ->
            when {
                i == 0 -> text
                lines[i - 1].length < FULL_LINE || startOfItem.matches(line) -> text.append('\n')
                else -> text.append(' ')
            }.append(line)
        }.toString()
}
