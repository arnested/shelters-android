package dk.arnested.shelters.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.double
import kotlinx.serialization.json.jsonPrimitive

/** All shelters from one file. */
data class ShelterData(
    val shelters: List<Shelter>,
    /** The newest change in GeoFA, for example "2027-01-01". */
    val changedOn: String?,
) {
    val sites: List<Site> by lazy { groupIntoSites(shelters) }
}

/** Reads the file from https://data.shelters.arnested.dk/shelters.geojson. */
object ShelterParser {
    private val json =
        Json {
            ignoreUnknownKeys = true
            // Accepts a number where the app expects text, for example a house number.
            isLenient = true
        }

    /**
     * A shelter that cannot be read is left out, so that one bad record does not
     * hide all the others.
     *
     * @throws IllegalArgumentException if the text is not a GeoJSON feature collection.
     */
    fun parse(text: String): ShelterData {
        val features =
            json.decodeFromString<FeatureCollection>(text).features.mapNotNull { element ->
                try {
                    json.decodeFromJsonElement<Feature>(element)
                } catch (_: SerializationException) {
                    null
                }
            }
        return ShelterData(
            shelters = features.mapNotNull { it.toShelter() },
            changedOn = features.mapNotNull { it.properties.changed?.take(ISO_DATE_LENGTH) }.maxOrNull(),
        )
    }

    private fun Feature.toShelter(): Shelter? {
        val position = geometry.firstPosition() ?: return null
        return Shelter(
            id = id,
            name = properties.name?.trim(),
            position = position,
            municipality = municipalities[properties.municipalityCode],
            address = properties.address(),
            places = properties.places?.takeIf { it > 0 },
            booking = Answer.fromCode(properties.booking),
            payment = Answer.fromCode(properties.payment),
            water = Answer.fromCode(properties.water),
            season = Season.fromCode(properties.season),
            accessibility = Accessibility.fromCode(properties.accessibility),
            summary = Text(properties.summary, properties.summaryEnglish),
            description = Text(properties.description, properties.descriptionEnglish),
            link = properties.bookingLink ?: properties.link,
        )
    }

    private fun Properties.address(): String? {
        val road = listOfNotNull(street, houseNumber?.takeIf { street != null }).joinToString(" ")
        val town = listOfNotNull(postalCode?.toString()?.padStart(POSTAL_CODE_LENGTH, '0'), city).joinToString(" ")
        return listOf(road, town).filter { it.isNotBlank() }.joinToString(", ").ifEmpty { null }
    }

    private fun Geometry.firstPosition(): Position? =
        try {
            val first = if (type == "MultiPoint") coordinates.first() as JsonArray else coordinates
            Position(latitude = first[1].jsonPrimitive.double, longitude = first[0].jsonPrimitive.double)
        } catch (_: RuntimeException) {
            null
        }

    private const val ISO_DATE_LENGTH = 10
    private const val POSTAL_CODE_LENGTH = 4
}

@Serializable
private class FeatureCollection(
    val features: List<JsonElement>,
)

@Serializable
private class Feature(
    val id: String,
    val geometry: Geometry,
    val properties: Properties,
)

@Serializable
private class Geometry(
    val type: String,
    val coordinates: JsonArray,
)

@Serializable
private class Properties(
    @SerialName("navn") val name: String? = null,
    @SerialName("beliggenhedskommune") val municipalityCode: Int? = null,
    @SerialName("vejnavn") val street: String? = null,
    @SerialName("husnr") val houseNumber: String? = null,
    @SerialName("postnr") val postalCode: Int? = null,
    @SerialName("postnr_by") val city: String? = null,
    @SerialName("antal_pl") val places: Int? = null,
    @SerialName("book_k") val booking: Int? = null,
    @SerialName("betaling_k") val payment: Int? = null,
    @SerialName("vandhane_k") val water: Int? = null,
    @SerialName("saeson_k") val season: Int? = null,
    @SerialName("handicap_k") val accessibility: Int? = null,
    @SerialName("beskrivels") val summary: String? = null,
    @SerialName("lang_beskr") val description: String? = null,
    @SerialName("uk_k_beskr") val summaryEnglish: String? = null,
    @SerialName("uk_l_beskr") val descriptionEnglish: String? = null,
    @SerialName("bookinglink") val bookingLink: String? = null,
    @SerialName("link") val link: String? = null,
    @SerialName("systid_fra") val changed: String? = null,
)
