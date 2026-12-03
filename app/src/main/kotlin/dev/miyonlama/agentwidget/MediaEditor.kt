package dev.miyonlama.agentwidget

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

internal fun mediaSetupId(requestedId: Int, installed: IntArray): Int? =
    requestedId.takeIf { it > 0 && it in installed }

@Composable
fun MediaSourcePanel(frame: MediaFrame, onSetup: () -> Unit) {
    val snapshot = frame.snapshot
    val status = when (snapshot.status) {
        MediaStatus.PLAYING -> "Playing"
        MediaStatus.PAUSED -> "Paused"
        MediaStatus.CONNECTING -> "Reconnecting to media"
        MediaStatus.PERMISSION_REQUIRED -> "Media access required"
        MediaStatus.EMPTY -> "Nothing playing yet"
        MediaStatus.UNAVAILABLE -> "Media access unavailable"
    }
    Column {
        Text("Live media · $status", style = MaterialTheme.typography.titleSmall)
        if (snapshot.app.isNotBlank()) Text(snapshot.app, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onSetup) { Text("Media access and recovery") }
    }
}

@Composable
fun ActionOverlay(layout: ActionLayout, modifier: Modifier = Modifier) {
    Canvas(modifier.semantics { contentDescription = "Measured tap regions" }) {
        val scale = minOf(size.width / layout.frameWidthPx, size.height / layout.frameHeightPx)
        val left = (size.width - layout.frameWidthPx * scale) / 2
        val top = (size.height - layout.frameHeightPx * scale) / 2
        layout.regions.forEach { region ->
            val box = region.box
            drawRect(Color(0xFFFFD6A4), Offset(left + box.left.toFloat() * scale, top + box.top.toFloat() * scale),
                Size((box.right - box.left).toFloat() * scale, (box.bottom - box.top).toFloat() * scale),
                style = Stroke(width = 2f * density))
        }
    }
}
