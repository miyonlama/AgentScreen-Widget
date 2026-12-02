package dev.miyonlama.agentwidget

import org.junit.Assert.*
import org.junit.Test

class ActionGeometryTest {
    private fun manifest(box: Box = Box(10.0, 10.0, 60.0, 60.0)) =
        ActionManifest(400.0, 200.0, listOf(TapRegion(0, MediaAction.PAUSE, "Pause", box)))

    @Test fun cssMapsToFrameIndependentlyOfBitmapMemoryCap() {
        val full = ActionGeometry.map(manifest(), 800, 400, 800, 400, 2f)
        val capped = ActionGeometry.map(manifest(), 800, 400, 400, 200, 2f)
        assertEquals(Box(20.0, 20.0, 120.0, 120.0), full.regions.single().box)
        assertEquals(full.regions, capped.regions)
        assertEquals(Box(0.0, 0.0, 800.0, 400.0), full.contentBounds)
    }
    @Test fun fitCenterLetterboxingAndResizeMoveTargetsWithImage() {
        assertEquals(Box(20.0, 220.0, 120.0, 320.0),
            ActionGeometry.map(manifest(), 800, 800, 400, 200, 2f).regions.single().box)
        assertEquals(Box(10.0, 10.0, 60.0, 60.0),
            ActionGeometry.map(manifest(), 400, 200, 400, 200, 1f).regions.single().box)
    }
    @Test fun parserReadsOnlyAllowlistedActionAndGeometry() {
        val parsed = ActionGeometry.parse("""{"viewportWidth":400,"viewportHeight":200,"regions":[{"id":0,"action":"media.pause","label":"Pause","left":10,"top":10,"right":60,"bottom":60}],"sessionId":"page-forgery"}""")
        assertEquals(manifest(), parsed)
    }
    @Test fun parserRejectsErrorsUnknownCommandsAndOversizedPayloads() {
        listOf("null", "{}", "not json", """{"error":"Rotated ancestor"}""", " ".repeat(65537)).forEach {
            assertThrows(IllegalArgumentException::class.java) { ActionGeometry.parse(it) }
        }
        val json = """{"viewportWidth":400,"viewportHeight":200,"regions":[{"id":0,"action":"shell.exec","label":"Go","left":0,"top":0,"right":50,"bottom":50}]}"""
        assertThrows(IllegalArgumentException::class.java) { ActionGeometry.parse(json) }
    }
    @Test fun invalidNumbersZeroAndClippedBoundsFailClosed() {
        listOf(Box(Double.NaN, 0.0, 60.0, 60.0), Box(0.0, 0.0, Double.POSITIVE_INFINITY, 60.0),
            Box(0.0, 0.0, 0.0, 60.0), Box(-1.0, 0.0, 60.0, 60.0), Box(0.0, 0.0, 401.0, 60.0)).forEach {
            assertThrows(IllegalArgumentException::class.java) { ActionGeometry.map(manifest(it), 800, 400, 800, 400, 2f) }
        }
        assertThrows(IllegalArgumentException::class.java) { ActionGeometry.map(manifest(), 0, 400, 800, 400, 2f) }
        assertThrows(IllegalArgumentException::class.java) { ActionGeometry.map(manifest(), 800, 400, 0, 400, 2f) }
        assertThrows(IllegalArgumentException::class.java) { ActionGeometry.map(manifest(), 800, 400, 800, 400, Float.NaN) }
    }
    @Test fun overlapAfterOutwardRoundingIsRejected() {
        val source = ActionManifest(400.0, 200.0, listOf(
            TapRegion(0, MediaAction.PLAY, "Play", Box(0.0, 0.0, 50.1, 50.0)),
            TapRegion(1, MediaAction.NEXT, "Next", Box(50.2, 0.0, 101.0, 50.0))))
        assertThrows(IllegalArgumentException::class.java) { ActionGeometry.map(source, 400, 200, 400, 200, 1f) }
    }
    @Test fun undersizedTargetsAreNotSilentlyExpanded() {
        assertThrows(IllegalArgumentException::class.java) { ActionGeometry.map(manifest(Box(0.0, 0.0, 47.0, 48.0)), 400, 200, 400, 200, 1f) }
    }
    @Test fun duplicateIdsEmptyLabelsAndMoreThanEightRegionsFail() {
        val region = TapRegion(0, MediaAction.PAUSE, "Pause", Box(0.0, 0.0, 50.0, 50.0))
        listOf(listOf(region.copy(label = " ")), listOf(region.copy(label = "x".repeat(161))),
            listOf(region, region.copy(box = Box(100.0, 0.0, 150.0, 50.0))),
            (0..8).map { region.copy(id = it) }).forEach {
            assertThrows(IllegalArgumentException::class.java) { ActionGeometry.map(ActionManifest(800.0, 800.0, it), 800, 800, 800, 800, 1f) }
        }
    }
    @Test fun emptyManifestKeepsStaticCaptureCompatible() {
        val result = ActionGeometry.map(ActionManifest(400.0, 200.0, emptyList()), 800, 400, 400, 200, 2f)
        assertTrue(result.regions.isEmpty())
    }
}
