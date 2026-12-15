package com.wildtrack.app.ui.species

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.wildtrack.app.WildTrackApplication
import com.wildtrack.app.data.WildTrackRepository
import com.wildtrack.app.data.model.Species
import com.wildtrack.app.ui.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface SpeciesUiState {
    data object Loading : SpeciesUiState
    data class Success(val species: Species) : SpeciesUiState
    data class Error(val message: String) : SpeciesUiState
}

/**
 * The ViewModel of the Species Profile. The species to show comes from the navigation route
 * ("species/{speciesKey}"), which Navigation puts in the [SavedStateHandle].
 */
class SpeciesViewModel(
    savedStateHandle: SavedStateHandle,
    private val repository: WildTrackRepository,
) : ViewModel() {

    private val speciesKey: Long = checkNotNull(savedStateHandle[SPECIES_KEY_ARG])

    private val _uiState = MutableStateFlow<SpeciesUiState>(SpeciesUiState.Loading)
    val uiState: StateFlow<SpeciesUiState> = _uiState.asStateFlow()

    init {
        load()
    }

    fun load() {
        _uiState.value = SpeciesUiState.Loading
        viewModelScope.launch {
            _uiState.value = try {
                SpeciesUiState.Success(repository.getSpecies(speciesKey))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SpeciesUiState.Error(e.toUserMessage(notFound = "GBIF has no species with this number."))
            }
        }
    }

    companion object {
        const val SPECIES_KEY_ARG = "speciesKey"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as WildTrackApplication
                SpeciesViewModel(createSavedStateHandle(), app.container.repository)
            }
        }
    }
}
