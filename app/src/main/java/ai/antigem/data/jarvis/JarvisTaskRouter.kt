package ai.antigem.data.jarvis

import ai.antigem.data.agent.claude.ClaudeJson
import ai.antigem.data.agent.claude.ClaudeQuotaGroups
import ai.antigem.data.agent.claude.ClaudeModelInfo
import ai.antigem.data.agent.claude.ClaudeSettingsResponse
import ai.antigem.domain.model.AgentKind
import ai.antigem.domain.model.AiModel
import ai.antigem.domain.model.ModelQuota
import ai.antigem.domain.model.QuotaGroup
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume

/** Local rules for new delegated chats only. A null id leaves backend defaults untouched. */
internal object JarvisTaskRouter {
    data class Route(val id: String?, val reason: String)

    private enum class Work(val label: String, val goals: Regex, val models: Regex) {
        COMPLEX("Complex analysis", goalWords(
            "architect(ure)?|investigate|audit|debug|root cause|refactor|migration|reasoning",
            "স্থাপত্য|ডিবাগ|অডিট|রিফ্যাক্টর|মাইগ্রেশন|মূল কারণ|সমস্যার কারণ"
        ),
            words("opus|pro|reasoner|thinking|o[134]|r1")),
        CODE("Coding", goalWords(
            "implement|code|fix|patch|program|write tests|unit tests",
            "বাস্তবায়ন|বাস্তবায়ন|কোড লেখো|কোড লিখো|বাগ ঠিক|ফিচার যোগ|ফিচার অ্যাড|ইউনিট টেস্ট"
        ),
            words("codex|coder|sonnet")),
        SHORT("Text processing", goalWords(
            "summari[sz]e|translate|proofread|rephrase|rewrite|extract|classify",
            "অনুবাদ|সারাংশ|সংক্ষেপে|বানান ঠিক"
        ),
            words("mini|flash|haiku|lite|nano"))
    }

    private fun words(pattern: String) = Regex("(?<![a-z0-9])(?:$pattern)(?![a-z0-9])", RegexOption.IGNORE_CASE)

    private fun goalWords(english: String, bengali: String) =
        Regex("(?<![\\p{L}\\p{M}\\p{N}])(?:$english|$bengali)(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE)

    fun shouldRoute(enabled: Boolean, manual: String?, team: Boolean, effort: String): Boolean =
        enabled && manual == null && !team && (effort.isBlank() || effort.equals("default", true))

    // Codex and AGY can retain old models after a failed refresh without a visible error.
    fun catalogReady(refreshing: Boolean, error: String?, fresh: Boolean = true) =
        fresh && !refreshing && error == null

    // ClaudeBridgeClient.settings uses blocking execute(). Keep the optional routing lookup
    // cancellable even while waiting for response headers or reading a stalled response body.
    suspend fun awaitSettings(request: Call): ClaudeSettingsResponse? = suspendCancellableCoroutine { result ->
        result.invokeOnCancellation { request.cancel() }
        request.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = result.resume(null)

            override fun onResponse(call: Call, response: Response) {
                val settings = try {
                    response.use {
                        if (!it.isSuccessful || !result.isActive) null
                        else ClaudeJson.decodeFromString<ClaudeSettingsResponse>(it.body?.string().orEmpty())
                    }
                } catch (_: Exception) {
                    null
                }
                result.resume(settings)
            }
        })
    }

    fun codexQuotaAvailable(primary: Double?, secondary: Double?): Boolean =
        listOfNotNull(primary, secondary).all { it >= 0.0 && it < 100.0 }

    fun agyQuotaAvailable(model: AiModel, quotas: List<ModelQuota>): Boolean = quotas.all { quota ->
        if (quota.modelId != model.id && (model.key.isBlank() || quota.modelId != model.key)) true
        // Match AgyChatBackend.recomputeQuotas for a weekly window displayed as empty.
        else if (quota.weeklyRemainingFraction?.let { it * 100f < 0.05f } == true) false
        else listOfNotNull(quota.remainingFraction, quota.weeklyRemainingFraction, quota.pillFraction)
            .all { it > 0f && it <= 1f }
    }

    // A fresh delegated backend sends "default". Session.Configure clears that flag, so the
    // CLI uses settings.json. Never interpret a custom ref in that file as a bridge provider.
    fun claudeModels(
        response: ClaudeSettingsResponse?, infos: List<ClaudeModelInfo>, available: List<AiModel>,
        groups: List<QuotaGroup> = emptyList(), overrides: Map<String, String> = emptyMap()
    ): List<AiModel> {
        val settings = response?.takeIf { it.success }?.settings ?: return emptyList()
        val env = settings["env"]
        if (env != null && (env !is JsonObject || env.keys.any {
                it.startsWith("ANTHROPIC_") || it.startsWith("CLAUDE_CODE_")
            })) return emptyList()
        val model = settings["model"]
        val configured = if (model == null) "default" else
            (model as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return emptyList()
        fun native(id: String) = id in setOf("default", "opus", "sonnet", "haiku", "opusplan", "best") ||
            id.matches(Regex("claude-[a-zA-Z0-9.-]+"))
        fun eligible(info: ClaudeModelInfo): Boolean {
            val resolved = info.resolvedModel ?: info.value
            return !info.disabled && native(info.value) && native(resolved) &&
                infos.none { it.disabled && (it.value == resolved || it.resolvedModel == resolved) }
        }
        if (!native(configured) || infos.any { it.value == configured && !eligible(it) } || infos.none {
                eligible(it) && (it.value == configured || it.resolvedModel == configured)
            }) return emptyList()
        return available.filter { modelInfo ->
            val info = infos.singleOrNull { it.value == modelInfo.id } ?: return@filter false
            if (!eligible(info)) return@filter false
            val label = modelInfo.displayName + " " + info.resolvedModel.orEmpty()
            val group = ClaudeQuotaGroups.groupOf(modelInfo.id, label, groups, overrides)
            val scoped = ClaudeQuotaGroups.autoGroup(modelInfo.id, label, groups)
            // A scoped limit and the shared account windows both apply.
            listOfNotNull(group, scoped, groups.firstOrNull { it.id == ClaudeQuotaGroups.ALL }).all { g ->
                (listOfNotNull(g.fiveHour) + g.weekly).all { it.remaining > 0f && it.remaining <= 1f }
            }
        }
    }

    // AGY treats null and empty as unrestricted, but also publishes all for stale filters.
    // Recheck a confirmed DataStore snapshot to avoid widening an explicit allowlist.
    fun agyModels(saved: Set<String>?, observed: Set<String>?, enabled: List<AiModel>): List<AiModel> {
        if (saved != observed) return emptyList()
        if (saved.isNullOrEmpty()) return enabled
        return enabled.filter { it.id in saved || (it.key.isNotBlank() && it.key in saved) }
    }

    fun choose(agent: AgentKind, goal: String, defaultId: String, available: List<AiModel>): Route {
        val work = Work.entries.firstOrNull { it.goals.containsMatchIn(goal.take(4096)) }
            ?: return Route(null, "Agent default · No task rule matched")
        val fallback = Route(null, "Agent default · No eligible model for ${work.label.lowercase()}")
        // Never infer a provider from the currently open conversation or a display name.
        val provider = when (agent) {
            AgentKind.LOCAL -> return fallback
            AgentKind.AGY, AgentKind.CLAUDE -> ""
            AgentKind.CODEX -> {
                if (defaultId.startsWith('@')) defaultId.substringBefore('/', "") else ""
            }
            AgentKind.OPENCODE, AgentKind.DSH -> defaultId.substringBefore('/', "")
        }
        if (agent != AgentKind.AGY && agent != AgentKind.CLAUDE &&
            (defaultId.isBlank() || available.none { it.id == defaultId })) return fallback
        if (provider.isBlank() && (defaultId.startsWith('@') || agent == AgentKind.OPENCODE || agent == AgentKind.DSH)) return fallback
        val match = available.firstOrNull { model ->
            val id = model.id
            val sameProvider = when {
                provider.isNotBlank() -> id.startsWith("$provider/")
                agent == AgentKind.AGY -> true
                else -> !id.startsWith('@') && '/' !in id
            }
            sameProvider && id.isNotBlank() && id != "default" &&
                work.models.containsMatchIn(id.removePrefix("$provider/") + " " + model.displayName)
        } ?: return fallback
        return Route(match.id, "${match.displayName.ifBlank { match.id }} · ${work.label}")
    }
}
