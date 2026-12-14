package ai.antigem.ui.chat

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

internal object SharedChatArchive {
    private const val MAX_ARCHIVE_BYTES = 32 * 1024 * 1024
    private const val MAX_MANIFEST_BYTES = 256 * 1024
    private const val MAX_ENTRIES = 4096

    enum class Limit { FILE, EXPANDED, MANIFEST, ENTRIES }

    class LimitExceeded(val limit: Limit) : IOException("Shared chat limit exceeded: $limit")

    fun read(input: InputStream, limit: Int = MAX_ARCHIVE_BYTES): ByteArray {
        val output = ByteArrayOutputStream()
        copyLimited(input, output, limit, ByteArray(DEFAULT_BUFFER_SIZE), Limit.FILE)
        return output.toByteArray()
    }

    fun manifest(bytes: ByteArray, expandedLimit: Int = MAX_ARCHIVE_BYTES): String? {
        ZipInputStream(bytes.inputStream()).use { zip ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var remaining = expandedLimit
            var manifest: String? = null
            var entries = 0
            while (true) {
                val entry = zip.nextEntry ?: return manifest
                if (++entries > MAX_ENTRIES) throw LimitExceeded(Limit.ENTRIES)

                // Drain every entry explicitly, even after the title is known. nextEntry()
                // otherwise inflates unread data outside the shared byte budget.
                val isManifest = entry.name == "manifest.json"
                val capture = if (isManifest && manifest == null) ByteArrayOutputStream() else null
                val capManifest = isManifest && remaining >= MAX_MANIFEST_BYTES
                remaining -= copyLimited(
                    zip, capture, if (capManifest) MAX_MANIFEST_BYTES else remaining, buffer,
                    if (capManifest) Limit.MANIFEST else Limit.EXPANDED
                )
                if (capture != null) manifest = capture.toString("UTF-8")
            }
        }
    }

    private fun copyLimited(
        input: InputStream,
        output: ByteArrayOutputStream?,
        limit: Int,
        buffer: ByteArray,
        reason: Limit
    ): Int {
        var total = 0
        while (true) {
            val count = input.read(buffer, 0, minOf(buffer.size, limit - total + 1))
            if (count < 0) return total
            if (count == 0) throw IOException("Shared chat stream stalled")
            if (count > limit - total) throw LimitExceeded(reason)
            output?.write(buffer, 0, count)
            total += count
        }
    }
}
