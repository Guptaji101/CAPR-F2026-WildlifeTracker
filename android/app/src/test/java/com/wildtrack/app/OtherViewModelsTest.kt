package com.wildtrack.app

import androidx.lifecycle.SavedStateHandle
import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.ui.encyclopedia.EncyclopediaLoadState
import com.wildtrack.app.ui.encyclopedia.EncyclopediaViewModel
import com.wildtrack.app.ui.species.SpeciesUiState
import com.wildtrack.app.ui.species.SpeciesViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OtherViewModelsTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun speciesViewModelLoadsTheSpeciesFromTheRoute() {
        val handle = SavedStateHandle(mapOf(SpeciesViewModel.SPECIES_KEY_ARG to 2481197L))
        val state = SpeciesViewModel(handle, FakeRepository()).uiState.value
        assertTrue(state is SpeciesUiState.Success)
        assertEquals(2481197L, (state as SpeciesUiState.Success).species.key)
    }

    @Test
    fun speciesViewModelShowsAnErrorWhenOffline() {
        val handle = SavedStateHandle(mapOf(SpeciesViewModel.SPECIES_KEY_ARG to 1L))
        assertTrue(SpeciesViewModel(handle, FakeRepository(failing = true)).uiState.value is SpeciesUiState.Error)
    }

    @Test
    fun encyclopediaSwitchesGroups() {
        val viewModel = EncyclopediaViewModel(FakeRepository())
        viewModel.selectGroup(AnimalGroup.BIRDS)
        val state = viewModel.uiState.value
        assertEquals(AnimalGroup.BIRDS, state.group)
        assertTrue(state.load is EncyclopediaLoadState.Success)
    }
}
