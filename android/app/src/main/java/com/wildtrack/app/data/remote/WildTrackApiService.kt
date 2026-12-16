package com.wildtrack.app.data.remote

import retrofit2.http.GET
import retrofit2.http.Query

/**
 * The WildTrack web API (the PHP endpoints in public/api/ of the website).
 * Retrofit turns each function into an HTTP GET request and the JSON answer into a DTO.
 */
interface WildTrackApiService {

    /** Animal sightings within [radius] km of a place (GBIF records, cleaned by the server). */
    @GET("sightings.php")
    suspend fun getSightings(
        @Query("lat") lat: Double,
        @Query("lng") lng: Double,
        @Query("radius") radius: Int,
        @Query("taxa") taxa: String?,   // comma-separated GBIF taxon keys; null = all animals
        @Query("limit") limit: Int,
    ): SightingsResponseDto

    /** Names, taxonomy, photo and Wikipedia summary of one species. */
    @GET("species.php")
    suspend fun getSpecies(@Query("speciesKey") speciesKey: Long): SpeciesDto

    /** The most-recorded species of an animal group in South Korea. */
    @GET("encyclopedia.php?action=top&country=KR")
    suspend fun getTopSpecies(@Query("taxa") taxa: String): TopSpeciesResponseDto

    /** IUCN Red List status (conservation status) of one species. */
    @GET("encyclopedia.php?action=facts")
    suspend fun getFacts(@Query("speciesKey") speciesKey: Long): FactsResponseDto

    /**
     * English names of the 2000 animals with the most records in South Korea
     * (public/data/korea-animals.json, the same list the website uses).
     */
    @GET("../data/korea-animals.json")
    suspend fun getAnimalList(): List<AnimalListEntryDto>

    /** A place name in South Korea ("Busan", "Seoraksan", "부산") turned into coordinates. */
    @GET("geocode.php")
    suspend fun findPlace(@Query("q") query: String): PlaceDto
}
