package com.wildtrack.app.ui.species

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wildtrack.app.data.model.ConservationStatus
import com.wildtrack.app.data.model.Species
import com.wildtrack.app.ui.components.AnimalImage
import com.wildtrack.app.ui.components.ErrorView
import com.wildtrack.app.ui.components.GroupTag
import com.wildtrack.app.ui.components.LoadingView

/** The Species Profile: photo, description, conservation status and classification of one animal. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeciesScreen(
    viewModel: SpeciesViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        (uiState as? SpeciesUiState.Success)?.species?.name ?: "Species Profile",
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            when (val state = uiState) {
                is SpeciesUiState.Loading -> LoadingView("Loading the species profile…")
                is SpeciesUiState.Error -> ErrorView(state.message, onRetry = viewModel::load)
                is SpeciesUiState.Success -> SpeciesDetails(state.species)
            }
        }
    }
}

@Composable
private fun SpeciesDetails(species: Species) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        AnimalImage(
            url = species.imageUrl,
            group = species.group,
            contentDescription = species.name,
            modifier = Modifier.fillMaxWidth().height(260.dp),
            emojiSize = 72.sp,
        )
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(species.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                species.scientificName?.let {
                    Text(it, style = MaterialTheme.typography.titleMedium, fontStyle = FontStyle.Italic)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GroupTag(species.group)
            }
            ConservationCard(species.conservation)

            species.summary?.let {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("About", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(it, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "From Wikipedia (CC BY-SA)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (species.taxonomy.isNotEmpty()) {
                Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Classification", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        species.taxonomy.forEach { (rank, name) ->
                            Row {
                                Text(
                                    rank,
                                    modifier = Modifier.weight(0.35f),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(name, modifier = Modifier.weight(0.65f), fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                species.wikiUrl?.let { url ->
                    OutlinedButton(onClick = { uriHandler.openUri(url) }) {
                        Text("Wikipedia")
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(start = 4.dp))
                    }
                }
                OutlinedButton(onClick = { uriHandler.openUri(species.gbifUrl) }) {
                    Text("GBIF record")
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.padding(start = 4.dp))
                }
            }
            Text(
                "Data: GBIF.org, Wikipedia, IUCN Red List",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The IUCN Red List status, coloured like the website (green = safe, red = endangered). */
@Composable
private fun ConservationCard(status: ConservationStatus?) {
    val (color, meaning) = when (status?.code) {
        "LC" -> Color(0xFF2E7D32) to "not at risk"
        "NT" -> Color(0xFF7CB342) to "may become threatened soon"
        "VU" -> Color(0xFFF9A825) to "at high risk in the wild"
        "EN" -> Color(0xFFEF6C00) to "at very high risk in the wild"
        "CR" -> Color(0xFFC62828) to "at extremely high risk in the wild"
        "EW" -> Color(0xFF6A1B9A) to "survives only in captivity"
        "EX" -> Color(0xFF212529) to "no longer exists"
        else -> Color(0xFF78909C) to "not assessed, or too little is known"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(color.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            status?.code ?: "?",
            color = Color.White,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.background(color, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Column {
            Text(
                "Conservation status: " + (status?.category?.lowercase()?.replace('_', ' ')?.replaceFirstChar { it.uppercase() } ?: "Unknown"),
                fontWeight = FontWeight.SemiBold,
            )
            Text(meaning, style = MaterialTheme.typography.bodySmall)
        }
    }
}
