package dev.miyonlama.agentwidget.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import dev.miyonlama.agentwidget.ActionLayout
import dev.miyonlama.agentwidget.ActionOverlay
import dev.miyonlama.agentwidget.FieldOps
import dev.miyonlama.agentwidget.MediaFrame
import dev.miyonlama.agentwidget.MediaSourcePanel
import org.json.JSONObject

@Composable
fun AdvancedScreen(
    html: String,
    dataJson: String,
    showRegions: Boolean,
    mediaFrame: MediaFrame?,
    onHtml: (String) -> Unit,
    onData: (String) -> Unit,
    onToggleRegions: (Boolean) -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    regions: ActionLayout? = null,
    onMediaSetup: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("Back to simple edits") }
            TextButton(onClick = onRefresh) { Text("Refresh preview") }
        }

        Text("Advanced tools", style = MaterialTheme.typography.titleLarge)
        Text(
            "Changes stay staged until you save or add the widget.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("HTML") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Data fields") })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Diagnostics") })
        }

        when (tab) {
            0 -> {
                OutlinedTextField(
                    value = html,
                    onValueChange = onHtml,
                    label = { Text("widget.html") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                )
                Text(
                    "Keep the existing document structure. Assets in the layout folder stay available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            1 -> DataFieldsTab(dataJson = dataJson, onData = onData)
            else -> DiagnosticsTab(
                showRegions = showRegions,
                regions = regions,
                mediaFrame = mediaFrame,
                onToggleRegions = onToggleRegions,
                onMediaSetup = onMediaSetup,
            )
        }
    }
}

@Composable
private fun DataFieldsTab(dataJson: String, onData: (String) -> Unit) {
    val keys = remember(dataJson) { FieldOps.keys(dataJson) }
    val values = remember(dataJson) {
        val obj = runCatching { JSONObject(dataJson) }.getOrDefault(JSONObject())
        keys.associateWith { obj.optString(it) }
    }
    var newKey by rememberSaveable { mutableStateOf("") }
    var newValue by rememberSaveable { mutableStateOf("") }
    val mediaKey = newKey.trim().startsWith("media.")

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            "Runtime media.* values are read-only. Unrecognized keys survive edits.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        keys.forEach { key ->
            val readOnly = key.startsWith("media.")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = values[key].orEmpty(),
                    onValueChange = { onData(FieldOps.set(dataJson, key, it)) },
                    label = { Text(key + if (readOnly) " (read-only)" else "") },
                    enabled = !readOnly,
                    singleLine = !readOnly,
                    modifier = Modifier.weight(1f),
                )
                if (!readOnly) {
                    TextButton(onClick = { onData(FieldOps.remove(dataJson, key)) }) { Text("Remove") }
                }
            }
        }

        OutlinedTextField(
            value = newKey,
            onValueChange = { newKey = it },
            label = { Text("Key") },
            supportingText = { if (mediaKey) Text("media.* keys are read-only.") },
            isError = mediaKey,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = newValue,
            onValueChange = { newValue = it },
            label = { Text("Value") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        Button(
            onClick = {
                onData(FieldOps.set(dataJson, newKey.trim(), newValue))
                newKey = ""
                newValue = ""
            },
            enabled = newKey.isNotBlank() && !mediaKey,
        ) {
            Text("Add key")
        }
    }
}

@Composable
private fun DiagnosticsTab(
    showRegions: Boolean,
    regions: ActionLayout?,
    mediaFrame: MediaFrame?,
    onToggleRegions: (Boolean) -> Unit,
    onMediaSetup: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = showRegions, onCheckedChange = onToggleRegions)
            Text("Show measured tap regions")
        }
        if (showRegions && regions != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f)
                    .clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                ActionOverlay(regions, Modifier.matchParentSize())
            }
        } else if (!showRegions) {
            Text(
                "Turn on measured tap regions to inspect the current draft.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            Text(
                "No measured tap regions for this draft.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        mediaFrame?.let { frame ->
            MediaSourcePanel(frame, onSetup = onMediaSetup)
        }
    }
}
