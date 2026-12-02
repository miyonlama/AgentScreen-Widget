package dev.miyonlama.agentwidget

import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

data class Box(val left: Double, val top: Double, val right: Double, val bottom: Double)
data class TapRegion(val id: Int, val action: MediaAction, val label: String, val box: Box)
data class ActionManifest(val viewportWidth: Double, val viewportHeight: Double, val regions: List<TapRegion>)
data class ActionLayout(val frameWidthPx: Int, val frameHeightPx: Int, val contentBounds: Box, val regions: List<TapRegion>)
data class RenderedInteraction(val layout: ActionLayout, val epoch: String, val sessionId: String?)

object ActionGeometry {
    fun parse(json: String): ActionManifest {
        require(json.length <= 65536 && json.toByteArray(Charsets.UTF_8).size <= 65536) { "Action capture exceeds 64 KiB" }
        try {
            val value = JSONObject(json)
            require(!value.has("error")) { value.optString("error", "Action capture failed") }
            fun number(obj: JSONObject, key: String): Double {
                val v = obj.opt(key)
                require(v is Number && v.toDouble().isFinite()) { "Invalid action number: $key" }
                return v.toDouble()
            }
            val regions = value.getJSONArray("regions")
            require(regions.length() <= 8) { "At most eight action regions are supported" }
            val result = ActionManifest(number(value, "viewportWidth"), number(value, "viewportHeight"),
                (0 until regions.length()).map { index ->
                    val item = regions.getJSONObject(index)
                    val id = number(item, "id")
                    require(id >= 0 && id <= Int.MAX_VALUE && id == id.toInt().toDouble()) { "Invalid action region ID" }
                    val action = MediaAction.fromWire(item.getString("action"))
                    require(action != null) { "Unsupported native action" }
                    TapRegion(id.toInt(), action, item.getString("label"), Box(number(item, "left"), number(item, "top"),
                        number(item, "right"), number(item, "bottom")))
                })
            validate(result)
            return result
        } catch (e: IllegalArgumentException) { throw e }
        catch (e: Exception) { throw IllegalArgumentException("Invalid action capture: " + e.message, e) }
    }

    fun map(manifest: ActionManifest, frameWidthPx: Int, frameHeightPx: Int,
            bitmapWidthPx: Int, bitmapHeightPx: Int, density: Float): ActionLayout {
        validate(manifest)
        require(frameWidthPx > 0 && frameHeightPx > 0 && bitmapWidthPx > 0 && bitmapHeightPx > 0) { "Invalid action frame dimensions" }
        require(density.isFinite() && density > 0) { "Invalid display density" }
        val scale = min(frameWidthPx.toDouble() / bitmapWidthPx, frameHeightPx.toDouble() / bitmapHeightPx)
        val width = bitmapWidthPx * scale
        val height = bitmapHeightPx * scale
        val left = (frameWidthPx - width) / 2
        val top = (frameHeightPx - height) / 2
        val bounds = Box(left, top, left + width, top + height)
        val regions = manifest.regions.map { region ->
            val box = region.box
            val mapped = Box(floor(left + box.left * width / manifest.viewportWidth),
                floor(top + box.top * height / manifest.viewportHeight),
                ceil(left + box.right * width / manifest.viewportWidth),
                ceil(top + box.bottom * height / manifest.viewportHeight))
            require(mapped.left >= 0 && mapped.top >= 0 && mapped.right <= frameWidthPx && mapped.bottom <= frameHeightPx) { "Action clips outside native frame" }
            require(mapped.right - mapped.left >= 48 * density && mapped.bottom - mapped.top >= 48 * density) { "Native action target must be at least 48 dp" }
            region.copy(box = mapped)
        }
        requireNoOverlap(regions)
        return ActionLayout(frameWidthPx, frameHeightPx, bounds, regions)
    }

    private fun validate(manifest: ActionManifest) {
        require(manifest.viewportWidth.isFinite() && manifest.viewportWidth > 0 &&
            manifest.viewportHeight.isFinite() && manifest.viewportHeight > 0) { "Invalid action viewport" }
        require(manifest.regions.size <= 8) { "At most eight action regions are supported" }
        require(manifest.regions.map { it.id }.distinct().size == manifest.regions.size) { "Duplicate action region ID" }
        manifest.regions.forEach {
            require(it.id >= 0) { "Invalid action region ID" }
            require(it.label.isNotBlank() && it.label.length <= 160) { "Action label must contain 1–160 characters" }
            val box = it.box
            require(listOf(box.left, box.top, box.right, box.bottom).all(Double::isFinite)) { "Nonfinite action bounds" }
            require(box.right > box.left && box.bottom > box.top) { "Empty action bounds" }
            require(box.left >= 0 && box.top >= 0 && box.right <= manifest.viewportWidth && box.bottom <= manifest.viewportHeight) { "Action clips outside viewport" }
        }
        requireNoOverlap(manifest.regions)
    }

    private fun requireNoOverlap(regions: List<TapRegion>) {
        regions.forEachIndexed { index, a -> regions.drop(index + 1).forEach { b ->
            require(!(a.box.left < b.box.right && a.box.right > b.box.left &&
                a.box.top < b.box.bottom && a.box.bottom > b.box.top)) { "Native action regions overlap" }
        } }
    }
}
