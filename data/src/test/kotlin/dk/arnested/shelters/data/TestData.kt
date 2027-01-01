package dk.arnested.shelters.data

import java.io.File

internal fun bundledFile() = File(System.getProperty("bundledShelters"))

internal fun bundledData(): ShelterData = ShelterParser.parse(bundledFile().readText())

internal fun shelter(
    id: String,
    name: String? = id,
    latitude: Double = 56.0,
    longitude: Double = 9.5,
    municipality: String? = null,
    address: String? = null,
) = Shelter(
    id = id,
    name = name,
    position = Position(latitude, longitude),
    municipality = municipality,
    address = address,
    places = null,
    booking = null,
    payment = null,
    water = null,
    season = null,
    accessibility = null,
    summary = Text(null, null),
    description = Text(null, null),
    link = null,
)
