package dev.miyonlama.agentwidget

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.WindowManager
import dev.gonodono.webwidgets.shooter.DelayStrategy
import dev.gonodono.webwidgets.shooter.WebShot
import dev.gonodono.webwidgets.shooter.createWebShooter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sqrt
import kotlin.time.Duration.Companion.milliseconds

sealed class RenderOutcome {
    data class Success(val bitmap: Bitmap) : RenderOutcome()
    data class Failure(val message: String) : RenderOutcome()
    private fun isBlank(bitmap: Bitmap): Boolean {
        if (bitmap.width == 0 || bitmap.height == 0) return true
        val first = bitmap.getPixel(0, 0)
        val step = maxOf(1, bitmap.width / 32, bitmap.height / 32)
        for (x in 0 until bitmap.width step step) {
            for (y in 0 until bitmap.height step step) {
                if (bitmap.getPixel(x, y) != first) return false
            }
        }
        return true
    }
}

class WidgetRenderer(private val context: Context) {

    suspend fun render(
        width: Int,
        height: Int,
        html: String,
        dataJson: String
    ): RenderOutcome = try {
        createWebShooter(context).use { shooter ->
            val shot = shooter.shoot(
                url = HtmlDataUrl.encode(withData(html, dataJson)),
                width = width,
                maxHeight = height,
                layoutWidth = width,
                delayStrategy = DelayStrategy.Time(150.milliseconds),
                injectJs = null
            )
            when (shot) {
                is WebShot.Complete ->
                    if (isBlank(shot.bitmap)) {
                        RenderOutcome.Failure("Blank render")
                    } else {
                        RenderOutcome.Success(capped(context, shot.bitmap))
                    }
                is WebShot.Error -> RenderOutcome.Failure(shot.message ?: "Render error")
            }
        }
    } catch (e: Exception) {
        RenderOutcome.Failure(e.message ?: "Render error")
    }

    private fun capped(context: Context, bitmap: Bitmap): Bitmap {
        val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.getSystemService(WindowManager::class.java)
                ?.currentWindowMetrics?.bounds
        } else null
        val screenWidth = bounds?.width()?.takeIf { it > 0 }
            ?: context.resources.displayMetrics.widthPixels
        val screenHeight = bounds?.height()?.takeIf { it > 0 }
            ?: context.resources.displayMetrics.heightPixels
        val capBytes = 6L * screenWidth.toLong() * screenHeight.toLong()
        val bytes = bitmap.byteCount.toLong()
        if (bytes <= capBytes) return bitmap
        val scale = sqrt(capBytes.toDouble() / bytes)
        val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
    }

    private fun isBlank(bitmap: Bitmap): Boolean {
        if (bitmap.width == 0 || bitmap.height == 0) return true
        val first = bitmap.getPixel(0, 0)
        val step = maxOf(1, bitmap.width / 32, bitmap.height / 32)
        for (x in 0 until bitmap.width step step) {
            for (y in 0 until bitmap.height step step) {
                if (bitmap.getPixel(x, y) != first) return false
            }
        }
        return true
    }

    private fun withData(html: String, dataJson: String): String {
        val tag = "<script>" + AgentData.script(dataJson) + "</script>"
        return if (html.contains("<head>", ignoreCase = true)) {
            html.replace("<head>", "<head>" + tag, ignoreCase = true)
        } else {
            tag + html
        }
    }
}
