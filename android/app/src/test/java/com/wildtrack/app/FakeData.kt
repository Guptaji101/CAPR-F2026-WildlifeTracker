package com.wildtrack.app

import com.wildtrack.app.data.WildTrackRepository
import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.data.model.Place
import com.wildtrack.app.data.model.Sighting
import com.wildtrack.app.data.model.SightingsResult
import com.wildtrack.app.data.model.Species
import java.io.IOException

val waterDeer = Sighting(
    id = 1, speciesKey = 2440931, name = "Chinese Water Deer", scientificName = "Hydropotes inermis",
    group = AnimalGroup.MAMMALS, imageUrl = null, imageCredit = null, lat = 35.5, lng = 129.3,
    date = "2024-05-12", place = "Taehwa River, Ulsan",
)

val unnamedTit = Sighting(
    id = 2, speciesKey = 6101070, name = "Parus cinereus", scientificName = "Parus cinereus",
    group = AnimalGroup.BIRDS, imageUrl = null, imageCredit = null, lat = 35.5, lng = 129.3,
    date = "2024-05-13", place = "Ulsan", hasCommonName = false,
)

val magpieSpecies = Species(
    key = 10704098, name = "Oriental Magpie", scientificName = "Pica serica", group = AnimalGroup.BIRDS,
    imageUrl = null, summary = "A bird of the crow family.", taxonomy = listOf("Class" to "Aves"),
    conservation = null, wikiUrl = null, gbifUrl = "https://www.gbif.org/species/10704098",
)

/** A repository without internet, for ViewModel tests. */
class FakeRepository(var failing: Boolean = false) : WildTrackRepository {
    val sightingRequests = mutableListOf<Triple<Place, Int, Set<AnimalGroup>>>()

    override suspend fun getSightings(place: Place, radiusKm: Int, groups: Set<AnimalGroup>): SightingsResult {
        sightingRequests += Triple(place, radiusKm, groups)
        if (failing) throw IOException("offline")
        return SightingsResult(total = 1234, sightings = listOf(waterDeer, unnamedTit), isSampleData = false)
    }

    override suspend fun getSpecies(speciesKey: Long): Species {
        if (failing) throw IOException("offline")
        return magpieSpecies.copy(key = speciesKey)
    }

    override suspend fun getTopSpecies(group: AnimalGroup, count: Int): List<Species> {
        if (failing) throw IOException("offline")
        return listOf(magpieSpecies)
    }

    override suspend fun getCommonNames(speciesKeys: Collection<Long>): Map<Long, String> {
        if (failing) throw IOException("offline")
        return speciesKeys.filter { it == 6101070L }.associateWith { "Cinereous Tit" }
    }

    override suspend fun findPlace(query: String): Place {
        if (failing) throw IOException("offline")
        return Place(query, 35.84, 129.21)
    }
}
