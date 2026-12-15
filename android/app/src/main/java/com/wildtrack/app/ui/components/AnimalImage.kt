package com.wildtrack.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.TextUnit
import coil.compose.SubcomposeAsyncImage
import com.wildtrack.app.data.model.AnimalGroup

/** A photo from the internet (loaded by Coil); the group's emoji while loading or when there is none. */
@Composable
fun AnimalImage(
    url: String?,
    group: AnimalGroup,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    emojiSize: TextUnit = TextUnit.Unspecified,
) {
    val placeholder: @Composable (Modifier) -> Unit = { boxModifier ->
        Box(
            modifier = boxModifier.background(Color(group.color).copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) { Text(group.emoji, fontSize = emojiSize) }
    }
    if (url == null) {
        placeholder(modifier)
    } else {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier,
            loading = { placeholder(Modifier.fillMaxSize()) },
            error = { placeholder(Modifier.fillMaxSize()) },
        )
    }
}
