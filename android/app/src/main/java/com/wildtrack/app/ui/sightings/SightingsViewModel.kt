package com.wildtrack.app.ui.sightings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.wildtrack.app.WildTrackApplication
import com.wildtrack.app.data.WildTrackRepository
import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.data.model.Place
import com.wildtrack.app.data.model.Sighting
import com.wildtrack.app.ui.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** What the Nearby screen loads: still loading, the sightings, or an error. */
sealed interface SightingsLoadState {
    data object Loading : SightingsLoadState
    data class Success(val total: Long, val sightings: List<Sighting>, val isSampleData: Boolean) : SightingsLoadState
    data class Error(val message: String) : SightingsLoadState
}

/** Everything the Nearby screen shows. */
data class SightingsUiState(
    val place: Place = QUICK_PLACES.first(),
    val radiusKm: Int = 10,
    val groups: Set<AnimalGroup> = AnimalGroup.entries.toSet(),
    val load: SightingsLoadState = SightingsLoadState.Loading,
    val isFindingPlace: Boolean = false,
    val message: String? = null,   // a short note shown once in a snackbar
)

/** The Quick Locations of the website, with their coordinates. */
val QUICK_PLACES = listOf(
    Place("Seoul", 37.5665, 126.9780),
    Place("Busan", 35.1796, 129.0756),
    Place("Ulsan", 35.5384, 129.3114),
    Place("Jeju Island", 33.4996, 126.5312),
    Place("Seoraksan", 38.1195, 128.4656),
    Place("Suncheon Bay", 34.8836, 127.5093),
)

val RADIUS_OPTIONS = listOf(5, 10, 25, 50, 100)

/**
 * The ViewModel of the Nearby screen. It keeps the search (place, radius, animal groups),
 * asks the repository for the sightings, and offers the result as [uiState].
 * It survives screen rotation, so a search isn't repeated when the phone turns.
 */
class SightingsViewModel(private val repository: WildTrackRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(SightingsUiState())
    val uiState: StateFlow<SightingsUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null

    init {
        loadSightings()
    }

    /** Loads the sightings for the current place, radius and groups. A running search is cancelled. */
    fun loadSightings() {
        loadJob?.cancel()
        val state = _uiState.value
        if (state.groups.isEmpty()) {
            _uiState.update { it.copy(load = SightingsLoadState.Error("Choose at least one animal group.")) }
            return
        }
        _uiState.update { it.copy(load = SightingsLoadState.Loading) }
        loadJob = viewModelScope.launch {
            val load = try {
                val result = repository.getSightings(state.place, state.radiusKm, state.groups)
                SightingsLoadState.Success(result.total, result.sightings, result.isSampleData)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SightingsLoadState.Error(e.toUserMessage())
            }
            _uiState.update { it.copy(load = load) }
            if (load is SightingsLoadState.Success) fillCommonNames(load)
        }
    }

    /**
     * GBIF records rarely carry an English name, so the list is shown first with the
     * scientific names, and the English names are filled in as soon as they are known.
     */
    private suspend fun fillCommonNames(load: SightingsLoadState.Success) {
        val missing = load.sightings.filter { !it.hasCommonName }.mapNotNull { it.speciesKey }
        if (missing.isEmpty()) return
        val names = try {
            repository.getCommonNames(missing)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return   // the scientific names stay; not worth an error message
        }
        if (names.isEmpty()) return
        val named = load.copy(sightings = load.sightings.map { s ->
            val english = s.speciesKey?.let(names::get)
            if (s.hasCommonName || english == null) s else s.copy(name = english, hasCommonName = true)
        })
        // Only if this search is still the one on screen
        _uiState.update { if (it.load === load) it.copy(load = named) else it }
    }

    fun selectPlace(place: Place) {
        _uiState.update { it.copy(place = place) }
        loadSightings()
    }

    fun selectRadius(km: Int) {
        if (km == _uiState.value.radiusKm) return
        _uiState.update { it.copy(radiusKm = km) }
        loadSightings()
    }

    fun toggleGroup(group: AnimalGroup) {
        _uiState.update {
            it.copy(groups = if (group in it.groups) it.groups - group else it.groups + group)
        }
        loadSightings()
    }

    /** Finds a place by name with the WildTrack place search, then loads its sightings. */
    fun searchPlace(query: String) {
        val q = query.trim()
        if (q.isEmpty()) return
        _uiState.update { it.copy(isFindingPlace = true) }
        viewModelScope.launch {
            try {
                val place = repository.findPlace(q)
                _uiState.update { it.copy(isFindingPlace = false, place = place) }
                loadSightings()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isFindingPlace = false,
                        message = e.toUserMessage(notFound = "\"$q\" wasn't found in South Korea. Try another spelling."),
                    )
                }
            }
        }
    }

    /** The phone's GPS position, from "Use my location". */
    fun useMyLocation(lat: Double, lng: Double) = selectPlace(Place("My location", lat, lng))

    fun showMessage(text: String) = _uiState.update { it.copy(message = text) }

    fun messageShown() = _uiState.update { it.copy(message = null) }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as WildTrackApplication
                SightingsViewModel(app.container.repository)
            }
        }
    }
}
