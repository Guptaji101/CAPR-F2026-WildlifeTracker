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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * The single place where the app gets its data. The ViewModels only know this interface,
 * so they don't depend on Retrofit or on the JSON format (and tests can use a fake).
 */
interface WildTrackRepository {
    suspend fun getSightings(place: Place, radiusKm: Int, groups: Set<AnimalGroup>): SightingsResult
    suspend fun getSpecies(speciesKey: Long): Species
    suspend fun getTopSpecies(group: AnimalGroup, count: Int = 12): List<Species>
    suspend fun findPlace(query: String): Place

    /**
     * English names for species whose records came without one (GBIF records rarely carry it).
     * Species with no English name anywhere are left out of the map.
     */
    suspend fun getCommonNames(speciesKeys: Collection<Long>): Map<Long, String>
}

/** Gets the data from the WildTrack API over the internet. */
class NetworkWildTrackRepository(
    private val api: WildTrackApiService,
) : WildTrackRepository {

    // English names found so far, for the whole time the app runs ("" = has none)
    private val names = ConcurrentHashMap<Long, String>()
    private val listMutex = Mutex()
    private var listLoaded = false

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
            sightings = response.results.mapNotNull { it.toSighting(names) }.distinctBy { it.id },
            isSampleData = response.fallback,
        )
    }

    override suspend fun getSpecies(speciesKey: Long): Species = coroutineScope {
        loadNameList()
        // Both requests run at the same time; a missing IUCN status is not an error
        val details = async { api.getSpecies(speciesKey) }
        val facts = async { runCatching { api.getFacts(speciesKey) }.getOrNull() }
        details.await().also { rememberName(it) }.toSpecies(
            listName = knownName(speciesKey),
            conservation = facts.await()?.iucn?.let { iucn ->
                if (iucn.code != null && iucn.category != null) ConservationStatus(iucn.code, iucn.category) else null
            },
        )
    }

    override suspend fun getTopSpecies(group: AnimalGroup, count: Int): List<Species> = coroutineScope {
        loadNameList()
        val top = api.getTopSpecies(group.taxonKeys.joinToString(",")).species.take(count)
        // The details of every species are loaded at the same time. One that fails is left out.
        top.map { entry ->
            async {
                runCatching {
                    api.getSpecies(entry.speciesKey).also { rememberName(it) }
                        .toSpecies(listName = knownName(entry.speciesKey), recordsInKorea = entry.records)
                }.getOrNull()
            }
        }.awaitAll().filterNotNull()
    }

    override suspend fun findPlace(query: String): Place {
        val place = api.findPlace(query)
        val name = place.displayName?.substringBefore(",")?.trim().orEmpty().ifEmpty { query }
        return Place(name, place.lat, place.lng)
    }

    override suspend fun getCommonNames(speciesKeys: Collection<Long>): Map<Long, String> = coroutineScope {
        // 1. The website's list of 2000 animals answers most of them at once
        loadNameList()
        // 2. The rest are asked from species.php, a few at a time (the same as the website)
        val limit = Semaphore(6)
        speciesKeys.distinct().filter { !names.containsKey(it) }.map { key ->
            async {
                limit.withPermit {
                    runCatching { rememberName(api.getSpecies(key)) }
                        .onFailure { /* no answer now: not remembered, asked again next time */ }
                }
            }
        }.awaitAll()
        speciesKeys.mapNotNull { key -> knownName(key)?.let { key to it } }.toMap()
    }

    /** Loads korea-animals.json once. If it can't be loaded, the names come from species.php. */
    private suspend fun loadNameList() = listMutex.withLock {
        if (listLoaded) return@withLock
        runCatching { api.getAnimalList() }.onSuccess { list ->
            list.forEach { entry ->
                val name = cleanName(entry.n) ?: return@forEach
                if (names[entry.k].isNullOrEmpty()) names[entry.k] = name
            }
            listLoaded = true
        }
    }

    private fun rememberName(dto: SpeciesDto) {
        names.putIfAbsent(dto.speciesKey, cleanName(dto.vernacularName, dto.species ?: dto.scientificName) ?: "")
    }

    private fun knownName(key: Long): String? = names[key]?.takeIf { it.isNotEmpty() }

    companion object {
        const val SIGHTINGS_LIMIT = 100
    }
}

// --- English names, cleaned like the website does (public/js/app.js cleanCommonName) ----------

private val CJK = Regex("[\\u1100-\\u11ff\\u3040-\\u30ff\\u3130-\\u318f\\u3400-\\u9fff\\uac00-\\ud7a3]")
private val SMALL_WORDS = setOf("and", "of", "the", "in", "on", "a", "an", "or", "to", "with")

/**
 * "black-headed gull; Gulls; Birds" → "Black-headed Gull". Null for a Korean, Chinese or
 * Japanese name, or for a "name" that is really the Latin name.
 */
internal fun cleanName(raw: String?, scientific: String? = null): String? {
    val name = raw?.substringBefore(";")?.trim().orEmpty()
    if (name.isEmpty() || CJK.containsMatchIn(name)) return null
    val words = name.lowercase().split(Regex("\\s+"))
    val sci = scientific?.trim()?.lowercase()?.split(Regex("\\s+")).orEmpty()
    if (sci.isNotEmpty() && (words.first() == sci.first() || (words.size == 2 && words[1] == sci.getOrNull(1)))) return null
    return name.split(" ").mapIndexed { i, word ->
        if (i > 0 && word.lowercase() in SMALL_WORDS) word.lowercase()
        else word.replaceFirstChar { it.uppercase() }
    }.joinToString(" ")
}

// --- DTO → model -------------------------------------------------------------------------

private fun SightingDto.toSighting(knownNames: Map<Long, String>): Sighting? {
    val id = key ?: return null
    val latin = species ?: scientificName
    val english = cleanName(commonName, latin) ?: speciesKey?.let { knownNames[it] }?.takeIf { it.isNotEmpty() }
    return Sighting(
        id = id,
        speciesKey = speciesKey,
        name = english ?: latin ?: "Unknown animal",
        scientificName = latin,
        group = AnimalGroup.fromClassName(taxonGroup),
        imageUrl = image,
        imageCredit = imageCredit,
        lat = lat,
        lng = lng,
        date = eventDate?.take(10),   // "2024-05-12T07:30:00" → "2024-05-12"
        place = locality,
        hasCommonName = english != null,
    )
}

private fun SpeciesDto.toSpecies(
    listName: String? = null,
    conservation: ConservationStatus? = null,
    recordsInKorea: Long? = null,
): Species {
    val latin = species ?: scientificName
    return Species(
        key = speciesKey,
        name = listName ?: cleanName(vernacularName, latin) ?: latin ?: "Species $speciesKey",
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
