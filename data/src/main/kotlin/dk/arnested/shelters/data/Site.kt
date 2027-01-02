package dk.arnested.shelters.data

import kotlin.math.floor

/**
 * One or more shelters close to each other.
 *
 * A car can show as few as six rows in a list. Without grouping, one campsite
 * with several shelters often fills most of them.
 */
data class Site(
    val shelters: List<Shelter>,
) {
    val position: Position =
        Position(
            latitude = shelters.map { it.position.latitude }.average(),
            longitude = shelters.map { it.position.longitude }.average(),
        )

    val municipality: String? = shelters.firstNotNullOfOrNull { it.municipality }

    /** The part of the name that all shelters share, or else the first name. */
    val name: String? = commonName(shelters.mapNotNull { it.name })
}

/** A site with its distance from the car. The distance is null if the position is unknown. */
data class NearbySite(
    val site: Site,
    val distance: Double?,
)

fun List<Site>.nearestTo(
    position: Position,
    limit: Int,
): List<NearbySite> = nearest(limit, position::distanceTo)

/** The sites with the shortest [distance]. */
fun List<Site>.nearest(
    limit: Int,
    distance: (Position) -> Double,
): List<NearbySite> =
    map { NearbySite(it, distance(it.position)) }
        .sortedBy { it.distance }
        .take(limit)

private const val SITE_DISTANCE_METERS = 150.0

// A cell is about 220 meters from north to south and 120 meters from east to west
// in Denmark. Two cells in each direction always cover the site distance.
private const val CELL_DEGREES = 0.002
private const val NEIGHBOR_CELLS = 2

/** Puts shelters in the same site if a chain of short distances connects them. */
internal fun groupIntoSites(shelters: List<Shelter>): List<Site> {
    fun cell(degrees: Double) = floor(degrees / CELL_DEGREES).toInt()

    val cells = shelters.groupBy { cell(it.position.latitude) to cell(it.position.longitude) }
    val offsets = (-NEIGHBOR_CELLS..NEIGHBOR_CELLS).flatMap { row -> (-NEIGHBOR_CELLS..NEIGHBOR_CELLS).map { row to it } }

    fun neighbors(shelter: Shelter): List<Shelter> {
        val row = cell(shelter.position.latitude)
        val column = cell(shelter.position.longitude)
        return offsets
            .flatMap { (rows, columns) -> cells[row + rows to column + columns].orEmpty() }
            .filter { it.position.distanceTo(shelter.position) <= SITE_DISTANCE_METERS }
    }

    val visited = mutableSetOf<String>()
    return shelters.mapNotNull { start ->
        if (!visited.add(start.id)) return@mapNotNull null
        val members = mutableListOf(start)
        var next = 0
        while (next < members.size) {
            members += neighbors(members[next++]).filter { visited.add(it.id) }
        }
        Site(members.sortedBy { sortKey(it.name.orEmpty()) })
    }
}

private const val LONGEST_NUMBER = 10
private val number = Regex("\\d+")

/** Sorts "Shelter 2" before "Shelter 10". */
private fun sortKey(name: String): String = name.lowercase().replace(number) { it.value.padStart(LONGEST_NUMBER, '0') }

private const val SHORTEST_COMMON_START = 5

/** All the names end with the same words, so a short name such as "Lyø" is a real one. */
private const val SHORTEST_COMMON_END = 3

private val trailingNoise =
    Regex("""(?:[\s\-–,.:(/]+|\b(?:shelter|shelters|sheltere|nr|no)\b)+$""", RegexOption.IGNORE_CASE)
private val leadingNoise =
    Regex("""^(?:lejrplads med\b)?(?:[\s\-–,.:()/\d]+|\b(?:shelter|shelters|sheltere|nr|no)\b)+""", RegexOption.IGNORE_CASE)
private val genericName =
    Regex("""(?:shelter|shelters|sheltere|shelterplads|shelterpladsen|lejrplads)(?: (?:i|ved|på|v|med))?""", RegexOption.IGNORE_CASE)

/** For example "Nyord - shelter 1" and "Nyord - shelter 4" give "Nyord". */
internal fun commonName(names: List<String>): String? {
    val first = names.firstOrNull() ?: return null
    if (names.all { it == first }) return first
    return commonStart(names).takeIf { it.length >= SHORTEST_COMMON_START && !genericName.matches(it) }
        ?: commonEnd(names).takeIf { it.length >= SHORTEST_COMMON_END && !genericName.matches(it) }
        ?: first
}

private fun commonStart(names: List<String>): String {
    val prefix = names.reduce { a, b -> a.commonPrefixWith(b, ignoreCase = true) }

    // A part of a word, of a number or of a text in parentheses or quotation marks is not a name.
    fun cuts(isPart: (Char) -> Boolean) =
        prefix.isNotEmpty() && isPart(prefix.last()) && names.any { it.length > prefix.length && isPart(it[prefix.length]) }
    val whole =
        when {
            cuts(Char::isLetter) -> prefix.dropLastWhile(Char::isLetter)
            cuts(Char::isDigit) -> prefix.dropLastWhile(Char::isDigit)
            else -> prefix
        }
    val closed = if (whole.lastIndexOf('(') > whole.lastIndexOf(')')) whole.substringBeforeLast('(') else whole
    val quoted = if (closed.count { it == '"' } % 2 == 1) closed.substringBeforeLast('"') else closed
    return quoted.replace(trailingNoise, "")
}

/** For example "Shelter (1) - Skelhøj" and "Shelter (2) - Skelhøj" give "Skelhøj". */
private fun commonEnd(names: List<String>): String =
    names
        .map { it.replace(leadingNoise, "") }
        .distinct()
        .singleOrNull()
        .orEmpty()
