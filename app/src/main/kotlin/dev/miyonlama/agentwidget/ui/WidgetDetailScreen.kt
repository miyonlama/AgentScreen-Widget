package dev.miyonlama.agentwidget.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.miyonlama.agentwidget.Draft
import dev.miyonlama.agentwidget.FriendlyFields
import dev.miyonlama.agentwidget.MediaFrame
import dev.miyonlama.agentwidget.MediaSourcePanel
import dev.miyonlama.agentwidget.TemplateNames
import org.json.JSONObject

@Composable
fun WidgetDetailScreen(
    draft: Draft,
    preview: ImageBitmap?,
    previewError: String?,
    onEdit: (String, String) -> Unit,
    onName: (String) -> Unit,
    onAdd: () -> Unit,
    onSave: () -> Unit,
    onAdvanced: () -> Unit,
    onBack: () -> Unit,
    onChangeLayout: () -> Unit = {},
    busy: Boolean = false,
    previewRatio: Float = 2f,
    mediaFrame: MediaFrame? = null,
    onMediaSetup: () -> Unit = {},
) {
    val data = remember(draft.dataJson) {
        runCatching { JSONObject(draft.dataJson) }.getOrDefault(JSONObject())
    }
    val fields = draft.templateDirectory?.let(FriendlyFields::fields).orEmpty()
    val nameTooLong = draft.name.length > 80

    Column(
        modifier = Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack, enabled = !busy) { Text("Back") }
            TextButton(onClick = onAdvanced, enabled = !busy) { Text("Advanced tools") }
        }

        if (!draft.isNew) {
            TextButton(onClick = onChangeLayout, enabled = !busy) { Text("Change layout") }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(previewRatio)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            when {
                preview != null -> Image(
                    bitmap = preview,
                    contentDescription = "${draft.name} preview",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                previewError != null -> Text(
                    text = previewError,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(16.dp),
                )
                else -> CircularProgressIndicator(modifier = Modifier.size(32.dp))
            }
        }

        draft.templateDirectory?.let { directory ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(TemplateNames.label(directory), style = MaterialTheme.typography.titleLarge)
                Text(
                    templateExplanation(directory),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        mediaFrame?.let { MediaSourcePanel(it, onSetup = onMediaSetup) }

        OutlinedTextField(
            value = draft.name,
            onValueChange = onName,
            label = { Text("Name") },
            supportingText = {
                if (nameTooLong) Text("Use 80 characters or fewer.")
            },
            isError = nameTooLong,
            enabled = !busy,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        fields.forEach { field ->
            OutlinedTextField(
                value = data.optString(field.key),
                onValueChange = { onEdit(field.key, it) },
                label = { Text(field.label) },
                supportingText = { Text(field.explanation) },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (draft.templateDirectory == null) {
            Text(
                "This layout uses generic data fields. Open Advanced tools to edit its HTML and data.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(
            onClick = if (draft.isNew) onAdd else onSave,
            enabled = !busy && !nameTooLong,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp),
        ) {
            Text(
                when {
                    busy -> "Working…"
                    draft.isNew -> "Add to home screen"
                    else -> "Save changes"
                }
            )
        }
    }
}

private fun templateExplanation(directory: String): String = when (directory) {
    "clock" -> "Editable clock layout. Stored time does not currently advance as a live clock."
    "calendar" -> "Editable month-progress sample, without calendar sync or automatic rollover."
    "media" -> "Android's active media session and supported controls after optional notification access. Runtime metadata is read-only."
    "prayer" -> "Manual/sample schedule and countdown text, without location calculation or an automatic countdown source."
    "spotify" -> "Static example, without a Spotify connection or playback control."
    else -> "Custom layout."
}
