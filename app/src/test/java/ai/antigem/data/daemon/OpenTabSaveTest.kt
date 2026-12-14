package ai.antigem.data.daemon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenTabSaveTest {
    @Test fun saveAsRefreshesUnchangedCleanDestination() {
        val tab = OpenTab("dest", "dest", "old", "old", originalHash = "oldHash")
        val saved = tab.afterSaveAs(tab, "submitted", "serverHash")
        assertEquals("submitted", saved.content)
        assertEquals("submitted", saved.originalContent)
        assertEquals("serverHash", saved.originalHash)
        assertFalse(saved.isModified)
    }

    @Test fun saveAsPreservesExistingAndInFlightEdits() {
        val clean = OpenTab("dest", "dest", "old", "old")
        val edited = clean.copy(content = "mine", isModified = true)
        for (snapshot in listOf(edited, clean, null)) {
            val saved = edited.afterSaveAs(snapshot, "submitted", "")
            assertEquals("mine", saved.content)
            assertEquals("submitted", saved.originalContent)
            assertEquals(computeSha256("submitted"), saved.originalHash)
            assertTrue(saved.isModified)
        }
    }

    @Test fun saveAsPreservesDestinationEvenWhenEditsReturnToClean() {
        val initial = OpenTab("dest", "dest", "old", "old")
        val live = initial.copy()
        val saved = live.afterSaveAs(initial, "submitted", "hash")
        assertEquals("old", saved.content)
        assertEquals("submitted", saved.originalContent)
        assertTrue(saved.isModified)
    }

    @Test fun newerEditsSurviveSaveAndFallbackHashUsesSubmittedText() {
        val live = OpenTab("file", "file", "new edit", "old", isModified = true)
        val saved = live.afterSave("submitted", "")
        assertEquals("new edit", saved.content)
        assertEquals("submitted", saved.originalContent)
        assertEquals(computeSha256("submitted"), saved.originalHash)
        assertTrue(saved.isModified)
    }

    @Test fun undoToPreviousBaselineDuringSaveBecomesDirty() {
        val live = OpenTab("file", "file", "old", "old")
        assertTrue(live.afterSave("submitted", "hash").isModified)
    }

    @Test fun matchingOverwriteClearsConflictAndUsesServerHash() {
        val live = OpenTab("file", "file", "mine", "old", isModified = true,
            diskConflict = true, diskContentOnConflict = "theirs")
        val saved = live.afterSave("mine", "hash")
        assertFalse(saved.isModified)
        assertFalse(saved.diskConflict)
        assertEquals("", saved.diskContentOnConflict)
        assertEquals("hash", saved.originalHash)
    }
}
