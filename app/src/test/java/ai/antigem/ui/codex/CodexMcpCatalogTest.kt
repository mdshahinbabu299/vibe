package ai.antigem.ui.codex

import java.net.URI
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodexMcpCatalogTest {
    private val openai = codexMcpCatalog.single { it.id == "openaiDeveloperDocs" }

    @Test fun publicEndpointsAreUniqueAndCredentialFree() {
        assertEquals(codexMcpCatalog.size, codexMcpCatalog.map { it.id.lowercase() }.distinct().size)
        for (entry in codexMcpCatalog) {
            val uri = URI(entry.url)
            assertEquals("https", uri.scheme)
            assertTrue(uri.host != null && uri.userInfo == null && uri.query == null && uri.fragment == null)
            assertEquals(1, codexMcpCatalog.count { it.sameEndpoint(entry.url) })
        }
    }

    @Test fun searchCombinesWordsAcrossFields() {
        assertTrue(codexMcpCatalog.all { it.matches("  ") && it.matches("docs") })
        assertEquals("Microsoft Learn", codexMcpCatalog.single { it.matches(" Azure  LEARN ") }.title)
        assertTrue(openai.matches("codex developers.openai.com"))
        assertFalse(openai.matches("codex azure"))
    }

    @Test fun detectsAliasesWithoutConflatingDifferentServices() {
        assertTrue(openai.sameEndpoint(" HTTPS://DEVELOPERS.OPENAI.COM:443/mcp/?foo=1#fragment "))
        assertFalse(openai.sameEndpoint("https://developers.openai.com:8443/mcp"))
        assertFalse(openai.sameEndpoint("https://developers.openai.com/MCP"))
        assertFalse(openai.sameEndpoint("bad url"))
        assertFalse(openai.sameEndpoint(null))
    }

    @Test fun avoidsOverwritingNamesEvenWithDifferentCase() {
        assertEquals(openai.id, openai.availableName(emptyList()))
        assertEquals("openaiDeveloperDocs_3", openai.availableName(listOf("OPENAIDEVELOPERDOCS", "openaiDeveloperDocs_2")))
    }
}
