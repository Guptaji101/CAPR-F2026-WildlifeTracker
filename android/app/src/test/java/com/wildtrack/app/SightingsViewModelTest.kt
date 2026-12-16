package com.wildtrack.app

import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.ui.sightings.SightingsLoadState
import com.wildtrack.app.ui.sightings.SightingsViewModel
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
class SightingsViewModelTest {

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadsSightingsWhenCreated() {
        val viewModel = SightingsViewModel(FakeRepository())
        val load = viewModel.uiState.value.load
        assertTrue(load is SightingsLoadState.Success)
        load as SightingsLoadState.Success
        assertEquals(1234L, load.total)
        assertEquals("Chinese Water Deer", load.sightings.first().name)
    }

    @Test
    fun englishNamesAreFilledInAfterLoading() {
        val load = SightingsViewModel(FakeRepository()).uiState.value.load as SightingsLoadState.Success
        val tit = load.sightings.single { it.id == 2L }
        assertEquals("Cinereous Tit", tit.name)
        assertEquals("Parus cinereus", tit.scientificName)
        assertTrue(tit.hasCommonName)
    }

    @Test
    fun showsAnErrorWhenOffline() {
        val viewModel = SightingsViewModel(FakeRepository(failing = true))
        assertTrue(viewModel.uiState.value.load is SightingsLoadState.Error)
    }

    @Test
    fun newRadiusAndGroupsAreSentToTheRepository() {
        val repository = FakeRepository()
        val viewModel = SightingsViewModel(repository)
        viewModel.selectRadius(50)
        viewModel.toggleGroup(AnimalGroup.BIRDS)
        val (_, radius, groups) = repository.sightingRequests.last()
        assertEquals(50, radius)
        assertTrue(AnimalGroup.BIRDS !in groups)
        assertEquals(AnimalGroup.entries.size - 1, groups.size)
    }

    @Test
    fun noGroupsSelectedAsksForOneWithoutLoading() {
        val repository = FakeRepository()
        val viewModel = SightingsViewModel(repository)
        AnimalGroup.entries.forEach { viewModel.toggleGroup(it) }
        val requests = repository.sightingRequests.size
        assertTrue(viewModel.uiState.value.load is SightingsLoadState.Error)
        viewModel.loadSightings()
        assertEquals(requests, repository.sightingRequests.size)
    }

    @Test
    fun placeSearchLoadsSightingsForTheFoundPlace() {
        val repository = FakeRepository()
        val viewModel = SightingsViewModel(repository)
        viewModel.searchPlace("Gyeongju")
        assertEquals("Gyeongju", viewModel.uiState.value.place.name)
        assertEquals("Gyeongju", repository.sightingRequests.last().first.name)
    }
}
