package ai.antigem.ui.codex

import java.net.URI

/** Public documentation servers only. The review copy assumes read-only tools and no auth. */
internal data class CodexMcpCatalogEntry(
    val id: String,
    val title: String,
    val url: String,
    val topics: String
) {
    fun matches(query: String): Boolean {
        val searchable = "$id $title $url $topics documentation docs"
        return query.trim().split(Regex("\\s+")).all { searchable.contains(it, ignoreCase = true) }
    }

    // Compare against a trusted HTTPS endpoint. Keep path case significant.
    fun sameEndpoint(configured: String?): Boolean {
        val other = configured?.let { runCatching { URI(it.trim()).normalize() }.getOrNull() } ?: return false
        val endpoint = URI(url)
        return other.scheme.equals("https", ignoreCase = true) &&
            other.host?.trimEnd('.').equals(endpoint.host, ignoreCase = true) &&
            (other.port == -1 || other.port == 443) &&
            other.path?.trimEnd('/') == endpoint.path.trimEnd('/')
    }

    fun availableName(names: Collection<String>): String {
        val taken = names.map { it.trim().lowercase() }.toSet()
        if (id.lowercase() !in taken) return id
        return generateSequence(2) { it + 1 }.map { "${id}_$it" }.first { it.lowercase() !in taken }
    }
}

internal val codexMcpCatalog = listOf(
    // https://developers.openai.com/resources/docs-mcp
    CodexMcpCatalogEntry("openaiDeveloperDocs", "OpenAI Docs", "https://developers.openai.com/mcp", "Codex API SDK"),
    // https://learn.microsoft.com/training/support/mcp
    CodexMcpCatalogEntry("microsoftLearn", "Microsoft Learn", "https://learn.microsoft.com/api/mcp", "Azure .NET Windows"),
    // https://awslabs.github.io/mcp/servers/aws-knowledge-mcp-server
    CodexMcpCatalogEntry("awsKnowledge", "AWS Knowledge", "https://knowledge-mcp.global.api.aws", "Amazon Web Services Lambda S3")
)
