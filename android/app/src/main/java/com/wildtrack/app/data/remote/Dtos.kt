package com.wildtrack.app.data.remote

import kotlinx.serialization.Serializable

// DTOs (data transfer objects): the JSON exactly as the WildTrack API sends it.
// Fields the app doesn't use are ignored (see ignoreUnknownKeys in AppContainer).

@Serializable
data class SightingsResponseDto(
    val count: Int = 0,
    val total: Long = 0,
    val results: List<SightingDto> = emptyList(),
    val fallback: Boolean = false,   // true: GBIF was down and these are sample records
)

@Serializable
data class SightingDto(
    val key: Long? = null,
    val speciesKey: Long? = null,
    val scientificName: String? = null,
    val commonName: String? = null,
    val species: String? = null,
    val taxonGroup: String? = null,
    val image: String? = null,
    val imageCredit: String? = null,
    val lat: Double? = null,
    val lng: Double? = null,
    val eventDate: String? = null,
    val locality: String? = null,
)

@Serializable
data class SpeciesDto(
    val speciesKey: Long,
    val scientificName: String? = null,
    val vernacularName: String? = null,
    val kingdom: String? = null,
    val phylum: String? = null,
    val `class`: String? = null,
    val order: String? = null,
    val family: String? = null,
    val genus: String? = null,
    val species: String? = null,
    val imageUrl: String? = null,
    val summary: String? = null,
    val wikiUrl: String? = null,
    val gbifUrl: String? = null,
)

@Serializable
data class TopSpeciesResponseDto(
    val total: Long = 0,
    val species: List<TopSpeciesDto> = emptyList(),
)

@Serializable
data class TopSpeciesDto(val speciesKey: Long, val records: Long)

@Serializable
data class FactsResponseDto(val iucn: IucnDto? = null)

@Serializable
data class IucnDto(val code: String? = null, val category: String? = null)

@Serializable
data class PlaceDto(val lat: Double, val lng: Double, val displayName: String? = null)

/** One animal of korea-animals.json: k = GBIF species key, n = English name (may be missing). */
@Serializable
data class AnimalListEntryDto(val k: Long, val n: String? = null)
