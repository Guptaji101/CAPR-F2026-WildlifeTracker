package com.wildtrack.app.ui.encyclopedia

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wildtrack.app.data.model.AnimalGroup
import com.wildtrack.app.data.model.Species
import com.wildtrack.app.ui.components.AnimalImage
import com.wildtrack.app.ui.components.ErrorView
import com.wildtrack.app.ui.components.LoadingView
import java.text.NumberFormat

/** The Animal Encyclopedia: the most-recorded animals of each group in South Korea. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EncyclopediaScreen(
    viewModel: EncyclopediaViewModel,
    onSpeciesClick: (speciesKey: Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val groups = AnimalGroup.entries

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Animal Encyclopedia", fontWeight = FontWeight.Bold)
                        Text("The best-known animals of South Korea", style = MaterialTheme.typography.bodySmall)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            ScrollableTabRow(selectedTabIndex = groups.indexOf(uiState.group), edgePadding = 8.dp) {
                groups.forEach { group ->
                    Tab(
                        selected = group == uiState.group,
                        onClick = { viewModel.selectGroup(group) },
                        text = { Text("${group.emoji} ${group.label}") },
                    )
                }
            }
            when (val load = uiState.load) {
                is EncyclopediaLoadState.Loading ->
                    LoadingView("Loading the best-known ${uiState.group.label.lowercase()}…")
                is EncyclopediaLoadState.Error ->
                    ErrorView(load.message, onRetry = viewModel::retry)
                is EncyclopediaLoadState.Success ->
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(minSize = 160.dp),
                        contentPadding = PaddingValues(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(load.species, key = { it.key }) { species ->
                            SpeciesCard(species, onClick = { onSpeciesClick(species.key) })
                        }
                    }
            }
        }
    }
}

@Composable
private fun SpeciesCard(species: Species, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        AnimalImage(
            url = species.imageUrl,
            group = species.group,
            contentDescription = species.name,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
            emojiSize = 40.sp,
        )
        Column(Modifier.padding(10.dp)) {
            Text(
                species.name,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            species.scientificName?.takeIf { it != species.name }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, maxLines = 1)
            }
            species.recordsInKorea?.let {
                Text(
                    "${NumberFormat.getIntegerInstance().format(it)} records in Korea",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
