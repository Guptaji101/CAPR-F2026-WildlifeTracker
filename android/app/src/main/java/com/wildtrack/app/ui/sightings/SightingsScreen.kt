package com.wildtrack.app.ui.sightings

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.data.model.Sighting
import com.wildtrack.app.ui.components.AnimalImage
import com.wildtrack.app.ui.components.ErrorView
import com.wildtrack.app.ui.components.GroupTag
import com.wildtrack.app.ui.components.LoadingView
import java.text.NumberFormat

/**
 * The Nearby screen: animal sightings around a place in South Korea.
 * It only draws [SightingsViewModel.uiState] and passes the user's taps back to the ViewModel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SightingsScreen(
    viewModel: SightingsViewModel,
    onSightingClick: (speciesKey: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(uiState.message) {
        uiState.message?.let {
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    var locating by remember { mutableStateOf(false) }
    fun locate() {
        locating = true
        requestCurrentLocation(context) { location ->
            locating = false
            if (location != null) viewModel.useMyLocation(location.latitude, location.longitude)
            else viewModel.showMessage("Your position isn't known yet. Turn on location and try again.")
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) locate()
        else viewModel.showMessage("Location access was refused. You can still search for a place.")
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("WildTrack", fontWeight = FontWeight.Bold)
                        Text(
                            "Animals recorded near you",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::loadSightings) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Search again")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item {
                PlaceSearch(
                    isSearching = uiState.isFindingPlace,
                    isLocating = locating,
                    onSearch = viewModel::searchPlace,
                    onLocate = {
                        if (hasLocationPermission(context)) locate()
                        else permissionLauncher.launch(
                            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                        )
                    },
                )
            }
            item {
                SectionLabel("Quick locations")
                ChipRow {
                    items(QUICK_PLACES) { place ->
                        FilterChip(
                            selected = place == uiState.place,
                            onClick = { viewModel.selectPlace(place) },
                            label = { Text(place.name) },
                        )
                    }
                }
            }
            item {
                SectionLabel("Distance")
                ChipRow {
                    items(RADIUS_OPTIONS) { km ->
                        FilterChip(
                            selected = km == uiState.radiusKm,
                            onClick = { viewModel.selectRadius(km) },
                            label = { Text("$km km") },
                        )
                    }
                }
            }
            item {
                SectionLabel("Animal groups")
                ChipRow {
                    items(AnimalGroup.entries) { group ->
                        FilterChip(
                            selected = group in uiState.groups,
                            onClick = { viewModel.toggleGroup(group) },
                            label = { Text("${group.emoji} ${group.label}") },
                        )
                    }
                }
            }
            item {
                Text(
                    "Near ${uiState.place.name} · within ${uiState.radiusKm} km",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
                )
            }

            when (val load = uiState.load) {
                is SightingsLoadState.Loading -> item {
                    LoadingView("Finding animals near ${uiState.place.name}…")
                }
                is SightingsLoadState.Error -> item {
                    ErrorView(load.message, onRetry = viewModel::loadSightings)
                }
                is SightingsLoadState.Success -> {
                    item { ResultSummary(load) }
                    items(load.sightings, key = { it.id }) { sighting ->
                        SightingCard(
                            sighting = sighting,
                            onClick = { sighting.speciesKey?.let(onSightingClick) },
                            onShowOnMap = {
                                val uri = Uri.parse("geo:${sighting.lat},${sighting.lng}?q=${sighting.lat},${sighting.lng}(${Uri.encode(sighting.name)})")
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                                    .onFailure { viewModel.showMessage("No map app is installed.") }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaceSearch(
    isSearching: Boolean,
    isLocating: Boolean,
    onSearch: (String) -> Unit,
    onLocate: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val focus = LocalFocusManager.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.weight(1f),
            placeholder = { Text("Search a place (e.g. Gyeongju)") },
            leadingIcon = {
                if (isSearching) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                else Icon(Icons.Filled.Search, contentDescription = null)
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focus.clearFocus()
                onSearch(query)
            }),
        )
        IconButton(onClick = onLocate, enabled = !isLocating) {
            if (isLocating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(Icons.Filled.MyLocation, contentDescription = "Use my location", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, top = 12.dp),
    )
}

@Composable
private fun ChipRow(content: androidx.compose.foundation.lazy.LazyListScope.() -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        content = content,
    )
}

@Composable
private fun ResultSummary(load: SightingsLoadState.Success) {
    val number = NumberFormat.getIntegerInstance()
    val species = load.sightings.mapNotNull { it.speciesKey }.distinct().size
    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            if (load.sightings.isEmpty()) "No animals were recorded here. Try a larger distance or other groups."
            else "Showing ${number.format(load.sightings.size)} of ${number.format(load.total)} records · $species species",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (load.isSampleData) {
            Text(
                "GBIF can't be reached right now, so these are sample records.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
fun SightingCard(
    sighting: Sighting,
    onClick: () -> Unit,
    onShowOnMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth().clickable(enabled = sighting.speciesKey != null, onClick = onClick),
    ) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimalImage(
                url = sighting.imageUrl,
                group = sighting.group,
                contentDescription = sighting.name,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(12.dp)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    sighting.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                sighting.scientificName?.takeIf { it != sighting.name }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, maxLines = 1)
                }
                GroupTag(sighting.group)
                Text(
                    listOfNotNull(sighting.date, sighting.place).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (sighting.lat != null && sighting.lng != null) {
                IconButton(onClick = onShowOnMap) {
                    Icon(Icons.Outlined.Map, contentDescription = "Show on map", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}
