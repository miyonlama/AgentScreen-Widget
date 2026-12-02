package dev.miyonlama.agentwidget

import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WidgetInstancesTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun independentWritesLeaveOtherInstancesAndLegacyUntouched() {
        WidgetConfig.writeData(temp.root, """{"time":"legacy"}""")
        val clock = WidgetInstances.ensure(temp.root, 41)
        val calendar = WidgetInstances.ensure(temp.root, 42)
        WidgetConfig.writeData(clock, """{"time":"12:34"}""")
        WidgetConfig.writeData(calendar, """{"month":"December"}""")
        assertEquals("""{"time":"12:34"}""", WidgetConfig.readData(WidgetInstances.readRoot(temp.root, 41)))
        assertEquals("""{"month":"December"}""", WidgetConfig.readData(WidgetInstances.readRoot(temp.root, 42)))
        assertEquals("""{"time":"legacy"}""", WidgetConfig.readData(temp.root))
    }

    @Test fun migrationCopiesAssetsOnlyOnce() {
        val assets = WidgetConfig.assetsDir(temp.root).apply { mkdirs() }
        File(assets, "cover.png").writeBytes(byteArrayOf(0, 1, -1))
        File(WidgetConfig.layoutDir(temp.root), "widget.html").writeText("old layout")
        val root = WidgetInstances.ensure(temp.root, 41)
        assertArrayEquals(byteArrayOf(0, 1, -1), File(WidgetConfig.assetsDir(root), "cover.png").readBytes())
        File(WidgetConfig.layoutDir(root), "widget.html").writeText("custom clock")
        WidgetInstances.ensure(temp.root, 41)
        assertEquals("custom clock", WidgetConfig.readLayout(root))
        assertEquals("old layout", WidgetConfig.readLayout(temp.root))
    }

    @Test fun legacyFallbackStopsOnceInstanceIsInitialized() {
        WidgetConfig.writeData(temp.root, """{"value":"old"}""")
        assertEquals(temp.root, WidgetInstances.readRoot(temp.root, 41))
        val root = WidgetInstances.ensure(temp.root, 41)
        WidgetConfig.writeData(temp.root, """{"value":"new"}""")
        assertEquals("""{"value":"old"}""", WidgetConfig.readData(WidgetInstances.readRoot(temp.root, 41)))
        assertEquals(root, WidgetInstances.readRoot(temp.root, 41))
    }

    @Test fun explicitTargetsNeverFallBackToAllWidgets() {
        assertArrayEquals(intArrayOf(41, 42), WidgetInstances.targets(null, intArrayOf(41, 42)))
        assertArrayEquals(intArrayOf(42), WidgetInstances.targets(42, intArrayOf(41, 42)))
        for (invalid in listOf(-1, 0, 99)) {
            assertThrows(IllegalArgumentException::class.java) {
                WidgetInstances.targets(invalid, intArrayOf(41, 42))
            }
        }
        assertThrows(IllegalArgumentException::class.java) { WidgetInstances.directory(temp.root, -1) }
    }

    @Test fun restoreMovesWorkspaceWithoutOverwritingDestination() {
        WidgetConfig.writeData(WidgetInstances.ensure(temp.root, 41), """{"a":"clock"}""")
        WidgetInstances.restore(temp.root, 41, 51)
        assertEquals("""{"a":"clock"}""", WidgetConfig.readData(WidgetInstances.readRoot(temp.root, 51)))
        assertFalse(WidgetInstances.directory(temp.root, 41).exists())
        WidgetConfig.writeData(WidgetInstances.ensure(temp.root, 52), """{"a":"calendar"}""")
        WidgetInstances.restore(temp.root, 51, 52)
        assertEquals("""{"a":"calendar"}""", WidgetConfig.readData(WidgetInstances.readRoot(temp.root, 52)))
    }

    @Test fun commitStagedWorkspaceCopiesOnlyAfterConfirmation() {
        val stage = temp.newFolder("stage")
        WidgetConfig.writeData(stage, """{"title":"Spotify"}""")
        WidgetConfig.layoutDir(stage).resolve("widget.html").writeText("spotify html")
        WidgetConfig.assetsDir(stage).mkdirs()
        WidgetConfig.assetsDir(stage).resolve("cover.png").writeBytes(byteArrayOf(4, 5))
        assertFalse(WidgetInstances.directory(temp.root, 41).exists())
        WidgetInstances.commit(temp.root, 41, stage)
        val root = WidgetInstances.readRoot(temp.root, 41)
        assertEquals("spotify html", WidgetConfig.readLayout(root))
        assertEquals("""{"title":"Spotify"}""", WidgetConfig.readData(root))
        assertArrayEquals(byteArrayOf(4, 5), WidgetConfig.assetsDir(root).resolve("cover.png").readBytes())
    }

    @Test fun seedCopiesExistingInstanceWithoutChangingSource() {
        val root = WidgetInstances.ensure(temp.root, 41)
        WidgetConfig.writeData(root, """{"time":"09:41"}""")
        WidgetConfig.layoutDir(root).resolve("widget.html").writeText("custom clock")
        val assets = WidgetConfig.assetsDir(root).apply { mkdirs() }
        File(assets, "cover.png").writeBytes(byteArrayOf(0, 1, -1))
        File(root, "name.txt").writeText("Clock")
        val stage = temp.newFolder("stage-seed")
        WidgetInstances.seed(temp.root, 41, stage)
        assertEquals("custom clock", WidgetConfig.readLayout(stage))
        assertEquals("""{"time":"09:41"}""", WidgetConfig.readData(stage))
        assertArrayEquals(byteArrayOf(0, 1, -1), File(WidgetConfig.assetsDir(stage), "cover.png").readBytes())
        assertEquals("Clock", File(stage, "name.txt").readText())
        assertEquals("custom clock", WidgetConfig.readLayout(root))
        assertEquals("""{"time":"09:41"}""", WidgetConfig.readData(root))
    }

    @Test fun seedFallsBackToLegacyWithoutCreatingInstance() {
        WidgetConfig.writeData(temp.root, """{"time":"legacy"}""")
        WidgetConfig.layoutDir(temp.root).resolve("widget.html").writeText("legacy html")
        val stage = temp.newFolder("stage-legacy")
        WidgetInstances.seed(temp.root, 41, stage)
        assertEquals("legacy html", WidgetConfig.readLayout(stage))
        assertEquals("""{"time":"legacy"}""", WidgetConfig.readData(stage))
        assertFalse(WidgetInstances.directory(temp.root, 41).exists())
    }

    @Test fun diagnosticRootValidatesIdWithoutCreatingInstance() {
        assertEquals(temp.root, WidgetInstances.diagnosticRoot(temp.root, 41, intArrayOf(41)))
        assertFalse(WidgetInstances.directory(temp.root, 41).exists())
        assertThrows(IllegalArgumentException::class.java) {
            WidgetInstances.diagnosticRoot(temp.root, 99, intArrayOf(41))
        }
    }

    @Test fun selectionUsesInstalledIdsAndFallsBackToFirst() {
        assertEquals(42, WidgetSelection.selected(42, intArrayOf(41, 42)))
        assertEquals(41, WidgetSelection.selected(99, intArrayOf(41, 42)))
        assertEquals(null, WidgetSelection.selected(null, intArrayOf()))
        assertEquals(listOf(41, 42), WidgetSelection.ids(intArrayOf(41, 42)))
    }
}
