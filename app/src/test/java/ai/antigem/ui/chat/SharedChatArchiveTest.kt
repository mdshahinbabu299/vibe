package ai.antigem.ui.chat

import java.io.ByteArrayOutputStream
import ai.antigem.ui.chat.SharedChatArchive.Limit
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SharedChatArchiveTest {
    @Test fun acceptsExactLimitAndLegacyText() {
        val bytes = "{}".toByteArray()
        assertArrayEquals(bytes, SharedChatArchive.read(bytes.inputStream(), bytes.size))
        assertNull(SharedChatArchive.manifest(bytes))
    }

    @Test fun rejectsExtraByteInsteadOfTruncating() {
        expectLimit(Limit.FILE) {
            SharedChatArchive.read(ByteArray(9).inputStream(), 8)
        }
    }

    @Test fun rejectsOversizedInflatedManifest() {
        expectLimit(Limit.MANIFEST) {
            SharedChatArchive.manifest(archive(manifest = ByteArray(256 * 1024 + 1)))
        }
    }

    @Test fun boundsInflationBeforeManifest() {
        expectLimit(Limit.EXPANDED) {
            SharedChatArchive.manifest(archive(before = 8193), expandedLimit = 8192)
        }
    }

    @Test fun countsManifestAndEntriesOnBothSidesAtExactBoundary() {
        val bytes = archive(before = 4096, after = 4096)
        assertEquals("{}", SharedChatArchive.manifest(bytes, expandedLimit = 8194))
        expectLimit(Limit.EXPANDED) {
            SharedChatArchive.manifest(bytes, expandedLimit = 8193)
        }
    }

    @Test fun rejectsOversizedEntryAfterManifest() {
        expectLimit(Limit.EXPANDED) {
            SharedChatArchive.manifest(archive(after = 16384), expandedLimit = 8192)
        }
    }

    @Test fun countsEmptyEntriesAfterManifest() {
        assertEquals("{}", SharedChatArchive.manifest(archive(emptyEntries = 4095)))
        expectLimit(Limit.ENTRIES) {
            SharedChatArchive.manifest(archive(emptyEntries = 4096))
        }
    }

    private fun expectLimit(expected: Limit, action: () -> Unit) {
        val error = assertThrows(SharedChatArchive.LimitExceeded::class.java) { action() }
        assertEquals(expected, error.limit)
    }

    private fun archive(
        manifest: ByteArray = "{}".toByteArray(),
        before: Int = 0,
        after: Int = 0,
        emptyEntries: Int = 0
    ): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            if (before > 0) {
                zip.putNextEntry(ZipEntry("before"))
                zip.write(ByteArray(before))
            }
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(manifest)
            if (after > 0) {
                zip.putNextEntry(ZipEntry("after"))
                zip.write(ByteArray(after))
            }
            repeat(emptyEntries) { zip.putNextEntry(ZipEntry("empty-$it")) }
        }
        return bytes.toByteArray()
    }
}
