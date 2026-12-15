package com.wildtrack.app.data

import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.data.model.ConservationStatus
import com.wildtrack.app.data.model.Place
import com.wildtrack.app.data.model.SightingsResult
import com.wildtrack.app.data.model.Sighting
import com.wildtrack.app.data.model.Species
import com.wildtrack.app.data.remote.SightingDto
import com.wildtrack.app.data.remote.SpeciesDto
import com.wildtrack.app.data.remote.WildTrackApiService
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * The single place where the app gets its data. The ViewModels only know this interface,
 * so they don't depend on Retrofit or on the JSON format (and tests can use a fake).
 */
interface WildTrackRepository {
    suspend fun getSightings(place: Place, radiusKm: Int, groups: Set<AnimalGroup>): SightingsResult
    suspend fun getSpecies(speciesKey: Long): Species
    suspend fun getTopSpecies(group: AnimalGroup, count: Int = 12): List<Species>
    suspend fun findPlace(query: String): Place
}

/** Gets the data from the WildTrack API over the internet. */
class NetworkWildTrackRepository(
    private val api: WildTrackApiService,
) : WildTrackRepository {

    override suspend fun getSightings(
        place: Place,
        radiusKm: Int,
        groups: Set<AnimalGroup>,
    ): SightingsResult {
        // All groups selected = no filter, which is also what the website sends
        val taxa = if (groups.size == AnimalGroup.entries.size) null
        else groups.flatMap { it.taxonKeys }.joinToString(",")
        val response = api.getSightings(place.lat, place.lng, radiusKm, taxa, limit = SIGHTINGS_LIMIT)
        return SightingsResult(
            total = response.total,
            sightings = response.results.mapNotNull { it.toSighting() }.distinctBy { it.id },
            isSampleData = response.fallback,
        )
    }

    override suspend fun getSpecies(speciesKey: Long): Species = coroutineScope {
        // Both requests run at the same time; a missing IUCN status is not an error
        val details = async { api.getSpecies(speciesKey) }
        val facts = async { runCatching { api.getFacts(speciesKey) }.getOrNull() }
        details.await().toSpecies(
            conservation = facts.await()?.iucn?.let { iucn ->
                if (iucn.code != null && iucn.category != null) ConservationStatus(iucn.code, iucn.category) else null
            }
        )
    }

    override suspend fun getTopSpecies(group: AnimalGroup, count: Int): List<Species> = coroutineScope {
        val top = api.getTopSpecies(group.taxonKeys.joinToString(",")).species.take(count)
        // The details of every species are loaded at the same time. One that fails is left out.
        top.map { entry ->
            async {
                runCatching { api.getSpecies(entry.speciesKey).toSpecies(recordsInKorea = entry.records) }.getOrNull()
            }
        }.awaitAll().filterNotNull()
    }

    override suspend fun findPlace(query: String): Place {
        val place = api.findPlace(query)
        val name = place.displayName?.substringBefore(",")?.trim().orEmpty().ifEmpty { query }
        return Place(name, place.lat, place.lng)
    }

    companion object {
        const val SIGHTINGS_LIMIT = 100
    }
}

// --- DTO → model -------------------------------------------------------------------------

private fun SightingDto.toSighting(): Sighting? {
    val id = key ?: return null
    return Sighting(
        id = id,
        speciesKey = speciesKey,
        name = commonName?.takeIf { it.isNotBlank() } ?: species ?: scientificName ?: "Unknown animal",
        scientificName = species ?: scientificName,
        group = AnimalGroup.fromClassName(taxonGroup),
        imageUrl = image,
        imageCredit = imageCredit,
        lat = lat,
        lng = lng,
        date = eventDate?.take(10),   // "2024-05-12T07:30:00" → "2024-05-12"
        place = locality,
    )
}

private fun SpeciesDto.toSpecies(
    conservation: ConservationStatus? = null,
    recordsInKorea: Long? = null,
): Species {
    val latin = species ?: scientificName
    return Species(
        key = speciesKey,
        name = vernacularName?.takeIf { it.isNotBlank() } ?: latin ?: "Species $speciesKey",
        scientificName = latin,
        group = AnimalGroup.fromClassName(`class` ?: phylum),
        imageUrl = imageUrl,
        summary = summary,
        taxonomy = listOfNotNull(
            kingdom?.let { "Kingdom" to it },
            phylum?.let { "Phylum" to it },
            `class`?.let { "Class" to it },
            order?.let { "Order" to it },
            family?.let { "Family" to it },
            genus?.let { "Genus" to it },
        ),
        conservation = conservation,
        wikiUrl = wikiUrl,
        gbifUrl = gbifUrl ?: "https://www.gbif.org/species/$speciesKey",
        recordsInKorea = recordsInKorea,
    )
}
