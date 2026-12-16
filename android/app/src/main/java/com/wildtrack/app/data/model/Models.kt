package com.wildtrack.app.data.model

/** The six animal groups of WildTrack, with their GBIF taxon keys (the same as the website). */
enum class AnimalGroup(val label: String, val taxonKeys: List<Int>, val color: Long, val emoji: String) {
    MAMMALS("Mammals", listOf(359), 0xFFF28C1B, "🦌"),
    BIRDS("Birds", listOf(212), 0xFF1D7FE0, "🐦"),
    REPTILES("Reptiles", listOf(11592253, 11418114, 11493978), 0xFF43A047, "🦎"),
    AMPHIBIANS("Amphibians", listOf(131), 0xFF8B3FD9, "🐸"),
    FISH("Fish", listOf(204, 121), 0xFF17A2C6, "🐟"),
    INVERTEBRATES("Invertebrates", listOf(54, 52, 42, 43, 50), 0xFFE03131, "🦋");

    companion object {
        /** The group of a GBIF class name such as "Aves" (or a phylum, for invertebrates). */
        fun fromClassName(name: String?): AnimalGroup = when (name?.lowercase()) {
            "mammalia" -> MAMMALS
            "aves" -> BIRDS
            "reptilia", "squamata", "testudines", "crocodylia" -> REPTILES
            "amphibia" -> AMPHIBIANS
            "actinopterygii", "elasmobranchii", "chondrichthyes", "petromyzonti", "myxini" -> FISH
            else -> INVERTEBRATES
        }
    }
}

/** A place to search around. */
data class Place(val name: String, val lat: Double, val lng: Double)

/** One record of an animal seen at a place and time. */
data class Sighting(
    val id: Long,
    val speciesKey: Long?,
    val name: String,
    val scientificName: String?,
    val group: AnimalGroup,
    val imageUrl: String?,
    val imageCredit: String?,
    val lat: Double?,
    val lng: Double?,
    val date: String?,
    val place: String?,
    val hasCommonName: Boolean = true,   // false: name is still the scientific name
)

/** The result of one sightings search. */
data class SightingsResult(
    val total: Long,
    val sightings: List<Sighting>,
    val isSampleData: Boolean,
)

/** Everything the Species Profile shows about one species. */
data class Species(
    val key: Long,
    val name: String,
    val scientificName: String?,
    val group: AnimalGroup,
    val imageUrl: String?,
    val summary: String?,
    val taxonomy: List<Pair<String, String>>,
    val conservation: ConservationStatus?,
    val wikiUrl: String?,
    val gbifUrl: String,
    val recordsInKorea: Long? = null,
)

/** IUCN Red List status, such as "LC" / "Least Concern". */
data class ConservationStatus(val code: String, val category: String)
