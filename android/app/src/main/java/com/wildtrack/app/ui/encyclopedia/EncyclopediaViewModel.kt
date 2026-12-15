package com.wildtrack.app.ui.encyclopedia

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.wildtrack.app.WildTrackApplication
import com.wildtrack.app.data.WildTrackRepository
import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.data.model.Species
import com.wildtrack.app.ui.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface EncyclopediaLoadState {
    data object Loading : EncyclopediaLoadState
    data class Success(val species: List<Species>) : EncyclopediaLoadState
    data class Error(val message: String) : EncyclopediaLoadState
}

data class EncyclopediaUiState(
    val group: AnimalGroup = AnimalGroup.MAMMALS,
    val load: EncyclopediaLoadState = EncyclopediaLoadState.Loading,
)

/**
 * The ViewModel of the Animal Encyclopedia: the best-known animals of one group in South Korea.
 * A group that was loaded once is kept, so switching back to it is instant.
 */
class EncyclopediaViewModel(private val repository: WildTrackRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(EncyclopediaUiState())
    val uiState: StateFlow<EncyclopediaUiState> = _uiState.asStateFlow()

    private val loaded = mutableMapOf<AnimalGroup, List<Species>>()
    private var loadJob: Job? = null

    init {
        selectGroup(AnimalGroup.MAMMALS)
    }

    fun selectGroup(group: AnimalGroup) {
        loadJob?.cancel()
        val cached = loaded[group]
        if (cached != null) {
            _uiState.update { EncyclopediaUiState(group, EncyclopediaLoadState.Success(cached)) }
            return
        }
        _uiState.update { EncyclopediaUiState(group, EncyclopediaLoadState.Loading) }
        loadJob = viewModelScope.launch {
            val load = try {
                val species = repository.getTopSpecies(group)
                loaded[group] = species
                EncyclopediaLoadState.Success(species)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                EncyclopediaLoadState.Error(e.toUserMessage())
            }
            _uiState.update { it.copy(load = load) }
        }
    }

    fun retry() = selectGroup(_uiState.value.group)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as WildTrackApplication
                EncyclopediaViewModel(app.container.repository)
            }
        }
    }
}
