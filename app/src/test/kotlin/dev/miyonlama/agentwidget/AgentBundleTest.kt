package dev.miyonlama.agentwidget

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.file.Files
import java.util.Base64

class AgentBundleTest {
    @get:Rule val temp = TemporaryFolder()

    private fun bundle(title: String = "First") = AgentBundle(
        "<html><head></head><body>$title</body></html>",
        "{ \"title\": \"$title\" }\n",
        mapOf("fonts/display.woff2" to byteArrayOf(0, 1, -1, 32)), "My widget")

    private fun invalid(block: () -> Unit) {
        val failure = assertThrows(AgentFailure::class.java, block)
        assertEquals("invalid_request", failure.code)
    }

    @Test fun wireAndDiskPreserveExactAuthoredBytes() {
        val source = bundle()
        val decoded = AgentBundle.fromJson(source.toJson())
        decoded.write(temp.root)
        val exported = AgentBundle.read(temp.root)
        assertEquals(source.html, exported.html)
        assertEquals("{ \"title\": \"First\" }\n", exported.dataJson)
        assertArrayEquals(byteArrayOf(0, 1, -1, 32), exported.assets.getValue("fonts/display.woff2"))
        assertEquals(source.revision(), exported.revision())
    }

    @Test fun revisionTracksContentButNotAssetOrderOrDiagnostics() {
        val a = bundle().copy(assets = linkedMapOf("a.png" to byteArrayOf(1), "b.png" to byteArrayOf(2)))
        val b = a.copy(assets = linkedMapOf("b.png" to byteArrayOf(2), "a.png" to byteArrayOf(1)))
        assertEquals(a.revision(), b.revision())
        a.write(temp.root)
        File(temp.root, "last-render.png").writeBytes(byteArrayOf(9))
        File(temp.root, "last-error.txt").writeText("old diagnostic")
        assertEquals(a.revision(), AgentBundle.read(temp.root).revision())
        assertNotEquals(a.revision(), a.copy(dataJson = "{\"title\":\"Other\"}").revision())
        assertNotEquals(a.revision(), a.copy(assets = mapOf("a.png" to byteArrayOf(2))).revision())
        assertNotEquals(a.revision(), a.copy(name = "Renamed").revision())
    }

    @Test fun rejectsNonStringDataAndTrailingJson() {
        for (data in listOf("[]", "{\"a\":true}", "{\"a\":1}", "{\"a\":null}", "{} trailing",
            "{a:\"x\"}", "{'a':'x'}", "{\"a\":\"x\",}", "{\"a\":\"x\";\"b\":\"y\"}")) {
            invalid { AgentBundle.fromJson(bundle().toJson().put("dataJson", data)) }
        }
    }

    @Test fun packagedFontLicenseRoundTripsWithoutBecomingARenderableAsset() {
        val source = bundle().copy(assets = mapOf("OFL.txt" to "Font licence must travel with the font".toByteArray()))
        AgentBundle.fromJson(source.toJson()).write(temp.root)
        assertArrayEquals("Font licence must travel with the font".toByteArray(), AgentBundle.read(temp.root).assets.getValue("OFL.txt"))
        assertNull(WidgetAssetResolver(WidgetConfig.assetsDir(temp.root)).resolve("https://agentwidget.local/assets/OFL.txt"))
    }

    @Test fun existingInvalidDataCanBeExportedForRepairButCannotBeApplied() {
        bundle().write(temp.root)
        File(temp.root, "layout/data.json").writeText("broken data")
        val exported = AgentBundle.read(temp.root)
        assertEquals("broken data", exported.dataJson)
        assertEquals(64, exported.revision().length)
        invalid { AgentBundle.fromJson(exported.toJson()) }
    }

    @Test fun rejectsUnsafeOrUnsupportedAssetPaths() {
        for (path in listOf("../outside.png", "/absolute.png", "a/../outside.png", "a\\b.png",
            "a//b.png", "./a.png", "evil.js", "a.png/other.png", "font:bad.woff")) {
            val assets = JSONObject().put(path, "AA==")
            if (path == "a.png/other.png") assets.put("a.png", "AA==")
            invalid { AgentBundle.fromJson(bundle().toJson().put("assets", assets)) }
        }
        assertFalse(File(temp.root.parentFile, "outside.png").exists())
    }

    @Test fun rejectsInvalidBase64AndResourceOverflow() {
        invalid { AgentBundle.fromJson(bundle().toJson().put("assets", JSONObject().put("a.png", "%%%"))) }
        invalid { AgentBundle.fromJson(bundle().toJson().put("html", "x".repeat(1_048_577))) }
        val tooMany = JSONObject()
        repeat(129) { tooMany.put("$it.png", "AA==") }
        invalid { AgentBundle.fromJson(bundle().toJson().put("assets", tooMany)) }
        val tooLarge = Base64.getEncoder().encodeToString(ByteArray(8_388_609))
        invalid { AgentBundle.fromJson(bundle().toJson().put("assets", JSONObject().put("big.png", tooLarge))) }
    }

    @Test fun refusesSymlinkExportWhereSupported() {
        bundle().write(temp.root)
        val link = File(temp.root, "layout/assets/link.png").toPath()
        try { Files.createSymbolicLink(link, File(temp.root, "name.txt").toPath()) }
        catch (_: Exception) { org.junit.Assume.assumeTrue("Host cannot create symlinks", false) }
        invalid { AgentBundle.read(temp.root) }
    }

    @Test fun staleApplyLeavesTheWorkspaceUntouched() {
        val root = File(temp.root, "49")
        bundle().write(root)
        val expected = AgentBundle.read(root).revision()
        bundle("Human edit").write(root)
        val staged = AgentWorkspace.stage(root, bundle("Agent edit"))
        val failure = assertThrows(AgentFailure::class.java) {
            AgentWorkspace.install(root, staged, expected) { fail("Stale apply reached publication") }
        }
        assertEquals("conflict", failure.code)
        assertTrue(WidgetConfig.readLayout(root).contains("Human edit"))
    }

    @Test fun installPreservesSiblingAndUnknownInstanceFiles() {
        val root = File(temp.root, "49")
        bundle().write(root)
        File(root, "notes.txt").writeText("keep")
        val sibling = File(temp.root, "46").also { bundle("Gothic").write(it) }
        val expected = AgentBundle.read(root).revision()
        val staged = AgentWorkspace.stage(root, bundle("New"))
        var published = false
        AgentWorkspace.install(root, staged, expected) {
            assertTrue(WidgetConfig.readLayout(root).contains("New"))
            published = true
        }
        assertTrue(published)
        assertEquals("keep", File(root, "notes.txt").readText())
        assertTrue(WidgetConfig.readLayout(sibling).contains("Gothic"))
        assertFalse(staged.exists())
    }

    @Test fun failedPublicationRestoresExactPreviousBundle() {
        val root = File(temp.root, "49")
        bundle().write(root)
        val expected = AgentBundle.read(root).revision()
        val staged = AgentWorkspace.stage(root, bundle("New"))
        assertThrows(IllegalStateException::class.java) {
            AgentWorkspace.install(root, staged, expected) { error("Launcher rejected publication") }
        }
        assertEquals(expected, AgentBundle.read(root).revision())
        assertTrue(AgentWorkspace.needsPublication(root))
    }

    @Test fun interruptedSwapRestoresBackupBeforeManagedRead() {
        val root = File(temp.root, "widgets/49")
        bundle().write(root)
        val expected = AgentBundle.read(root).revision()
        val staged = AgentWorkspace.stage(root, bundle("New"))
        val backup = File(root.parentFile, ".agent-49-backup-test")
        File(root.parentFile, ".agent-49-transaction.json").writeText(JSONObject()
            .put("stage", staged.name).put("backup", backup.name)
            .put("hadRoot", true).put("committed", false).toString())
        assertTrue(root.renameTo(backup))
        assertTrue(staged.renameTo(root))
        assertEquals(root, WidgetInstances.readRoot(temp.root, 49))
        assertEquals(expected, AgentBundle.read(root).revision())
        assertTrue(AgentWorkspace.needsPublication(root))
        assertFalse(backup.exists())
    }

    @Test fun interruptedRollbackKeepsPublicationRequiredAfterBackupWasRenamed() {
        val root = File(temp.root, "49")
        bundle("Restored").write(root)
        File(temp.root, ".agent-49-transaction.json").writeText(JSONObject()
            .put("stage", ".agent-49-stage-interrupted").put("backup", ".agent-49-backup-interrupted")
            .put("hadRoot", true).put("committed", false).toString())
        AgentWorkspace.recover(root)
        assertTrue(AgentWorkspace.needsPublication(root))
        AgentWorkspace.recover(root)
        assertTrue(AgentWorkspace.needsPublication(root))
        assertTrue(AgentBundle.read(root).html.contains("Restored"))
    }

    @Test fun recoveryReclaimsAbandonedStagesButKeepsActiveAndJournaledStages() {
        val root = File(temp.root, "49")
        bundle().write(root)
        val abandoned = File(temp.root, ".agent-49-stage-abandoned").also { bundle().write(it) }
        val active = AgentWorkspace.stage(root, bundle("In progress"))
        val referenced = File(temp.root, ".agent-48-stage-journaled").also { bundle().write(it) }
        File(temp.root, ".agent-48-transaction.json").writeText(JSONObject()
            .put("stage", referenced.name).put("backup", ".agent-48-backup-journaled")
            .put("hadRoot", true).put("committed", false).toString())
        AgentWorkspace.recover(root)
        assertFalse(abandoned.exists())
        assertTrue(active.exists())
        assertTrue(referenced.exists())
        val deletedStage = File(temp.root, ".agent-49-stage-deleted").also { bundle().write(it) }
        AgentWorkspace.discard(root)
        assertFalse(deletedStage.exists())
        assertFalse(root.exists())
        assertTrue(referenced.exists())
    }

    @Test fun committedJournalKeepsNewBundleAndDeletionNeverResurrectsBackup() {
        val root = File(temp.root, "49")
        bundle("New").write(root)
        val backup = File(temp.root, ".agent-49-backup-test").also { bundle().write(it) }
        val stage = File(temp.root, ".agent-49-stage-test")
        File(temp.root, ".agent-49-transaction.json").writeText(JSONObject()
            .put("stage", stage.name).put("backup", backup.name)
            .put("hadRoot", true).put("committed", true).toString())
        AgentWorkspace.recover(root)
        assertTrue(WidgetConfig.readLayout(root).contains("New"))
        assertFalse(backup.exists())
        AgentWorkspace.discard(root)
        AgentWorkspace.recover(root)
        assertFalse(root.exists())
    }
}
