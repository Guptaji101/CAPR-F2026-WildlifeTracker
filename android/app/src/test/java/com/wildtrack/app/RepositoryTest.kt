package com.wildtrack.app

import com.wildtrack.app.data.NetworkWildTrackRepository
import com.wildtrack.app.data.cleanName
import com.wildtrack.app.data.remote.AnimalListEntryDto
import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.data.model.Place
import com.wildtrack.app.data.remote.FactsResponseDto
import com.wildtrack.app.data.remote.IucnDto
import com.wildtrack.app.data.remote.PlaceDto
import com.wildtrack.app.data.remote.SightingDto
import com.wildtrack.app.data.remote.SightingsResponseDto
import com.wildtrack.app.data.remote.SpeciesDto
import com.wildtrack.app.data.remote.TopSpeciesDto
import com.wildtrack.app.data.remote.TopSpeciesResponseDto
import com.wildtrack.app.data.remote.WildTrackApiService
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** An API that answers from memory, to test how the repository turns DTOs into models. */
private class FakeApi : WildTrackApiService {
    var lastTaxa: String? = "not called"

    override suspend fun getSightings(lat: Double, lng: Double, radius: Int, taxa: String?, limit: Int): SightingsResponseDto {
        lastTaxa = taxa
        return SightingsResponseDto(
            count = 3, total = 500,
            results = listOf(
                SightingDto(key = 1, speciesKey = 7, commonName = "Mallard", species = "Anas platyrhynchos",
                    taxonGroup = "Aves", eventDate = "2024-03-01T08:00:00"),
                SightingDto(key = 1, speciesKey = 7, commonName = "Mallard", taxonGroup = "Aves"),   // duplicate
                SightingDto(key = 2, species = "Zacco platypus", taxonGroup = "Actinopterygii"),
                SightingDto(key = null, species = "no key"),                                           // left out
            ),
        )
    }

    val speciesRequests = mutableListOf<Long>()

    override suspend fun getSpecies(speciesKey: Long): SpeciesDto {
        speciesRequests += speciesKey
        return when (speciesKey) {
            // a GBIF name with extra groups after ";", in lower case
            50L -> SpeciesDto(speciesKey = 50, species = "Chroicocephalus ridibundus", vernacularName = "black-headed gull; Gulls; Birds")
            // only a Korean name
            51L -> SpeciesDto(speciesKey = 51, species = "Hydropotes inermis", vernacularName = "고라니")
            else -> SpeciesDto(
                speciesKey = speciesKey, species = "Pica serica", vernacularName = "Oriental Magpie",
                kingdom = "Animalia", `class` = "Aves", order = "Passeriformes",
            )
        }
    }

    override suspend fun getAnimalList() = listOf(AnimalListEntryDto(6101070, "Cinereous Tit"), AnimalListEntryDto(9, null))

    override suspend fun getTopSpecies(taxa: String) =
        TopSpeciesResponseDto(total = 10, species = listOf(TopSpeciesDto(1, 300), TopSpeciesDto(2, 200)))

    override suspend fun getFacts(speciesKey: Long) = FactsResponseDto(IucnDto("LC", "LEAST_CONCERN"))

    override suspend fun findPlace(query: String) = PlaceDto(35.84, 129.21, "Gyeongju, North Gyeongsang, South Korea")
}

class RepositoryTest {
    private val api = FakeApi()
    private val repository = NetworkWildTrackRepository(api)
    private val ulsan = Place("Ulsan", 35.5, 129.3)

    @Test
    fun sightingsAreMappedAndDuplicatesRemoved() = runTest {
        val result = repository.getSightings(ulsan, 10, AnimalGroup.entries.toSet())
        assertEquals(500L, result.total)
        assertEquals(listOf(1L, 2L), result.sightings.map { it.id })
        assertEquals("2024-03-01", result.sightings[0].date)
        assertEquals(AnimalGroup.BIRDS, result.sightings[0].group)
        // no common name: the scientific name is shown
        assertEquals("Zacco platypus", result.sightings[1].name)
        assertEquals(AnimalGroup.FISH, result.sightings[1].group)
    }

    @Test
    fun allGroupsSendNoFilterAndSomeGroupsSendTheirTaxonKeys() = runTest {
        repository.getSightings(ulsan, 10, AnimalGroup.entries.toSet())
        assertNull(api.lastTaxa)
        repository.getSightings(ulsan, 10, setOf(AnimalGroup.MAMMALS, AnimalGroup.FISH))
        assertEquals("359,204,121", api.lastTaxa)
    }

    @Test
    fun speciesGetsItsConservationStatus() = runTest {
        val species = repository.getSpecies(10704098)
        assertEquals("Oriental Magpie", species.name)
        assertEquals("LC", species.conservation?.code)
        assertEquals(listOf("Kingdom", "Class", "Order"), species.taxonomy.map { it.first })
    }

    @Test
    fun topSpeciesKeepTheirRecordCounts() = runTest {
        val top = repository.getTopSpecies(AnimalGroup.BIRDS)
        assertEquals(listOf(300L, 200L), top.map { it.recordsInKorea })
    }

    @Test
    fun placeNameIsTheFirstPartOfTheDisplayName() = runTest {
        assertEquals("Gyeongju", repository.findPlace("gyeongju").name)
    }

    @Test
    fun englishNamesComeFromTheListFirstThenFromSpeciesDetails() = runTest {
        val names = repository.getCommonNames(listOf(6101070L, 50L, 51L))
        assertEquals("Cinereous Tit", names[6101070L])
        assertEquals("Black-headed Gull", names[50L])
        assertNull(names[51L])                              // only Korean: no English name
        assertEquals(listOf(50L, 51L), api.speciesRequests.sorted())   // the list answered 6101070
        repository.getCommonNames(listOf(50L))
        assertEquals(2, api.speciesRequests.size)          // remembered: not asked again
    }

    @Test
    fun namesAreCleanedLikeOnTheWebsite() {
        assertEquals("Black-headed Gull", cleanName("black-headed gull; Gulls"))
        assertEquals("Eurasian Tree Sparrow", cleanName("eurasian tree sparrow"))
        assertEquals("Lord of the Flies", cleanName("lord of the flies"))
        assertNull(cleanName("까치"))
        assertNull(cleanName("Clogmia albipunctata", "Clogmia albipunctata"))   // the Latin name, not English
        assertNull(cleanName("  "))
    }

    @Test
    fun realServerJsonIsRead() {
        // A shortened answer of species.php, including the "class" key and a field the app doesn't use
        val json = Json { ignoreUnknownKeys = true }
        val dto = json.decodeFromString<SpeciesDto>(
            """{"speciesKey":2440931,"scientificName":"Hydropotes inermis (Swinhoe, 1870)","vernacularName":"Water deer",
               "rank":"SPECIES","class":"Mammalia","imageUrl":null,"gbifUrl":"https://www.gbif.org/species/2440931"}"""
        )
        assertEquals("Mammalia", dto.`class`)
    }
}
