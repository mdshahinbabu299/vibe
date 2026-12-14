package ai.antigem.data.agent.codex

import ai.antigem.ui.codex.codexMcpCatalog
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodexMcpReviewTest {
    private fun config(json: String) = Json.parseToJsonElement(json).jsonObject
    private val original = config("""{"url":"https://example.org","enabled":false,"http_headers":{"A":"1"}}""")
    private val reviewed = CodexChatBackend.McpServer("docs", original, "disabled", null, 0)

    @Test fun togglesAndEditsRequireTheEntireOriginalEntryAtTheSameName() {
        val current = JsonObject(mapOf("docs" to original, "other" to original))
        assertTrue(matchesMcpReview(current, "docs", reviewed))
        assertFalse(matchesMcpReview(current, "other", reviewed))
        assertFalse(matchesMcpReview(current, "docs", null))
        assertFalse(matchesMcpReview(config("{}"), "docs", reviewed))
        for (change in listOf(
            """{"url":"https://changed.example"}""", """{"command":"local"}""",
            """{"enabled":true}""", """{"http_headers":{"A":"2"}}""",
            """{"env_http_headers":{"X-Device-Id":"ID"}}"""
        )) {
            val changed = JsonObject(original + config(change))
            assertFalse(matchesMcpReview(JsonObject(mapOf("docs" to changed)), "docs", reviewed))
        }
    }

    @Test fun catalogRejectsNewNameConflictsAndDisabledEndpointAliases() {
        val entry = codexMcpCatalog.first()
        fun allowed(json: String) = matchesMcpReview(config(json), entry.id, null, entry::sameEndpoint)
        assertTrue(allowed("""{"other":{"command":"local"}}"""))
        assertFalse(allowed("""{" ${entry.id.uppercase()} ":{"command":"local"}}"""))
        assertFalse(allowed("""{"alias":{"url":"${entry.url}/","enabled":false}}"""))
    }

    @Test fun ambiguousPathsFailEvenWhenTheLiteralKeyMatches() {
        for (name in listOf("", " docs", "docs ", "docs.enabled", "a/b", "a[0]", "\"docs\"", "a\nb")) {
            assertFalse(matchesMcpReview(config("{}"), name, null))
            assertFalse(matchesMcpReview(JsonObject(mapOf(name to original)), name, reviewed.copy(name = name)))
        }
        assertTrue(matchesMcpReview(config("{}"), "docs_2-local", null))
    }
}
