package dk.arnested.shelters.core

import android.content.Context

private const val FOLDER = "licenses"
private const val TITLE = "# "

/** A shorter line is not full. The line after it starts on a new line on the screen too. */
private const val FULL_LINE = 50

private val startOfItem = Regex("""^([*-]|\(?\w{1,3}[.)])\s.*""")

/** The licenses of some of the libraries in the app. */
data class License(
    val title: String,
    val paragraphs: List<String>,
)

/** The phone app has more libraries than the car app, and for that reason more files. */
fun Context.licenses(): List<License> =
    assets
        .list(FOLDER)
        .orEmpty()
        .sorted()
        .flatMap { file -> licensesIn(assets.open("$FOLDER/$file").bufferedReader().use { it.readText() }) }

internal fun licensesIn(text: String): List<License> =
    "\n$text".split("\n$TITLE").drop(1).map { license ->
        val paragraphs = license.split("\n\n").map(::withoutLineBreaks).filter(String::isNotEmpty)
        License(paragraphs.first(), paragraphs.drop(1))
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
