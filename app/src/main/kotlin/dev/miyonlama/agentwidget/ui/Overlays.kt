package dev.miyonlama.agentwidget.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.miyonlama.agentwidget.FlowDecisions
import dev.miyonlama.agentwidget.FlowOverlay

@Composable
fun OverlayHost(
    overlay: FlowOverlay,
    mediaAccess: Boolean,
    onAdd: () -> Unit,
    onCancel: () -> Unit,
    onOpenSettings: () -> Unit,
    onKeepEditing: () -> Unit,
    onReviewSaved: () -> Unit,
    onDiscard: () -> Unit,
    onDismiss: () -> Unit,
) {
    when (overlay) {
        FlowOverlay.None -> Unit

        FlowOverlay.Launcher -> AlertDialog(
            onDismissRequest = onCancel,
            title = { Text("Confirm placement") },
            text = {
                Text("Your launcher will ask you to place the widget. Keep this screen open while you confirm.")
            },
            confirmButton = { Button(onClick = onAdd) { Text("Add") } },
            dismissButton = { TextButton(onClick = onCancel) { Text("Cancel") } },
        )

        FlowOverlay.MediaLauncher -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Optional media access") },
            text = {
                Text("Android notification access powers the live media layout. Without it, this layout shows that access is required. You can also return and choose a static layout.")
            },
            confirmButton = { Button(onClick = onOpenSettings) { Text("Set up media") } },
            dismissButton = { TextButton(onClick = onAdd) { Text("Continue without access") } },
        )

        FlowOverlay.MediaAccess -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Media access") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(FlowDecisions.resultLabel(mediaAccess))
                    Text(
                        "Notification access lets Android show your active media session and controls. Only you can grant it in Android settings. You can decline and still add a static layout.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(FlowDecisions.statusText(mediaAccess), style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { Button(onClick = onOpenSettings) { Text("Open settings") } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } },
        )

        FlowOverlay.Conflict -> AlertDialog(
            onDismissRequest = onKeepEditing,
            title = { Text("This widget changed outside the app") },
            text = {
                Text("Your draft is still here. Review the saved version before you save again, so you do not overwrite newer content.")
            },
            confirmButton = { Button(onClick = onKeepEditing) { Text("Keep editing") } },
            dismissButton = { TextButton(onClick = onReviewSaved) { Text("Review saved") } },
        )

        FlowOverlay.Discard -> AlertDialog(
            onDismissRequest = onKeepEditing,
            title = { Text("Discard changes?") },
            text = { Text("Your unsaved changes will be lost.") },
            confirmButton = { Button(onClick = onDiscard) { Text("Discard") } },
            dismissButton = { TextButton(onClick = onKeepEditing) { Text("Keep editing") } },
        )
    }
}
