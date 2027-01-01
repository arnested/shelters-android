package dk.arnested.shelters.data

data class Shelter(
    val id: String,
    /** About one in a hundred shelters has no name. */
    val name: String?,
    val position: Position,
    /** For example "Silkeborg Kommune". */
    val municipality: String?,
    /** For example "Skovvej 3, 8600 Silkeborg". Most shelters have no address. */
    val address: String?,
    val places: Int?,
    val booking: Answer?,
    val payment: Answer?,
    val water: Answer?,
    val season: Season?,
    val accessibility: Accessibility?,
    /** Short text, sometimes with HTML. */
    val summary: Text,
    /** Long text, usually with HTML. */
    val description: Text,
    val link: String?,
)

/** A text that GeoFA usually has in Danish and sometimes in English. */
data class Text(
    val danish: String?,
    val english: String?,
) {
    fun forLanguage(language: String): String? = if (language == "da") danish ?: english else english ?: danish
}

enum class Answer {
    NO,
    YES,
    MIXED,
    ;

    companion object {
        /** Code 3 is "unknown", and the app shows that as no answer. */
        fun fromCode(code: Int?): Answer? =
            when (code) {
                0 -> NO
                1 -> YES
                2 -> MIXED
                else -> null
            }
    }
}

enum class Season {
    ALL_YEAR,
    PART_OF_YEAR,
    ;

    companion object {
        fun fromCode(code: Int?): Season? =
            when (code) {
                1 -> ALL_YEAR
                2 -> PART_OF_YEAR
                else -> null
            }
    }
}

enum class Accessibility {
    FULL,
    PARTIAL,
    NONE,
    ;

    companion object {
        fun fromCode(code: Int?): Accessibility? =
            when (code) {
                1 -> FULL
                2 -> PARTIAL
                3 -> NONE
                else -> null
            }
    }
}
