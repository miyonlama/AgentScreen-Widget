package dev.miyonlama.agentwidget.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.miyonlama.agentwidget.CatalogEntry
import dev.miyonlama.agentwidget.CatalogFilter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    entries: List<CatalogEntry>,
    filter: CatalogFilter,
    onFilter: (CatalogFilter) -> Unit,
    onOpen: (CatalogEntry) -> Unit,
    thumbnail: (String) -> ImageBitmap?,
    failed: Set<String>,
    onRetry: (String) -> Unit,
    expanded: Boolean,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .fillMaxSize()
                .then(if (expanded) Modifier.widthIn(max = 840.dp) else Modifier),
            contentPadding = PaddingValues(
                start = if (expanded) 24.dp else 20.dp,
                end = if (expanded) 24.dp else 20.dp,
                top = 20.dp,
                bottom = 20.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Choose a ready-made widget",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        text = "Start with a layout, make it yours, then add it to your home screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(CatalogFilter.entries.toList()) { option ->
                            FilterChip(
                                selected = option == filter,
                                onClick = { onFilter(option) },
                                label = { Text(filterLabel(option)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
            items(entries, key = { it.directory }) { entry ->
                CatalogCard(
                    entry = entry,
                    bitmap = thumbnail(entry.directory),
                    failed = entry.directory in failed,
                    onOpen = { onOpen(entry) },
                    onRetry = { onRetry(entry.directory) },
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogCard(
    entry: CatalogEntry,
    bitmap: ImageBitmap?,
    failed: Boolean,
    onOpen: () -> Unit,
    onRetry: () -> Unit,
) {
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    bitmap != null -> Image(
                        bitmap = bitmap,
                        contentDescription = "\${entry.label} preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                    failed -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text("Preview unavailable", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = onRetry) { Text("Retry") }
                    }
                    else -> CircularProgressIndicator(modifier = Modifier.size(32.dp))
                }
            }
            Text(entry.label, style = MaterialTheme.typography.titleMedium)
            Text(
                entry.tag,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun filterLabel(filter: CatalogFilter): String = when (filter) {
    CatalogFilter.All -> "All"
    CatalogFilter.Everyday -> "Everyday"
    CatalogFilter.Media -> "Media"
}
