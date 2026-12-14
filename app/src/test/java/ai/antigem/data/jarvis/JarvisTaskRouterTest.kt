package ai.antigem.data.jarvis

import ai.antigem.data.agent.claude.ClaudeModelInfo
import ai.antigem.data.agent.claude.ClaudeSettingsResponse
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import ai.antigem.domain.model.AgentKind
import ai.antigem.domain.model.AiModel
import ai.antigem.domain.model.ModelQuota
import ai.antigem.domain.model.QuotaGroup
import ai.antigem.domain.model.QuotaWindowUi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import org.junit.Assert.*
import org.junit.Test

class JarvisTaskRouterTest {
    private val router = JarvisTaskRouter

    private fun route(agent: AgentKind, goal: String, default: String, vararg ids: String) =
        router.choose(agent, goal, default, ids.map { AiModel(it, it.substringAfter('/')) })

    @Test fun requiresOptInAndRespectsOverrides() {
        assertFalse(router.shouldRoute(false, null, false, ""))
        assertFalse(router.shouldRoute(true, "manual", false, ""))
        assertFalse(router.shouldRoute(true, null, true, ""))
        assertFalse(router.shouldRoute(true, null, false, "high"))
        assertTrue(router.shouldRoute(true, null, false, "default"))
    }

    @Test fun taskTypeAndPrecedence() {
        val models = arrayOf("haiku", "sonnet", "opus")
        fun pick(goal: String) = route(AgentKind.CLAUDE, goal, "default", *models)
        assertEquals("haiku", pick("Translate the report").id)
        assertEquals("sonnet", pick("Implement search").id)
        val complex = pick("Debug the code and summarize findings")
        assertEquals("opus", complex.id)
        assertTrue(complex.reason.contains("Complex analysis"))
        assertNull(pick("Send a greeting").id)
        assertNull(pick("Read the prefix").id)
    }

    @Test fun staysWithinNewChatProvider() {
        for (agent in listOf(AgentKind.OPENCODE, AgentKind.DSH)) {
            assertEquals("a/mini", route(agent, "translate", "a/base", "b/mini", "a/base", "a/mini").id)
            assertNull(route(agent, "translate", "a/base", "a/base", "ab/mini").id)
            assertNull(route(agent, "translate", "", "a/mini").id)
        }
        assertNull(route(AgentKind.CLAUDE, "debug", "default", "@other/opus").id)
        assertNull(route(AgentKind.CODEX, "fix", "gpt", "gpt", "@other/codex").id)
        assertEquals("@a/codex", route(AgentKind.CODEX, "fix", "@a/base", "codex", "@a/base", "@a/codex").id)
    }

    @Test fun recognizesBengaliAndMixedLanguageGoals() {
        fun pick(goal: String) = route(AgentKind.CLAUDE, goal, "default", "haiku", "sonnet", "opus")
        assertEquals("haiku", pick("রিপোর্টটা বাংলায় অনুবাদ করো।").id)
        assertEquals("sonnet", pick("নতুন ফিচার অ্যাড করো।").id)
        assertEquals("opus", pick("বাগের মূল কারণ বের করে patch লিখো।").id)
        assertNull(pick("প্রকল্পটা খোলো।").id)
    }

    @Test fun missingOrUnsupportedModelsLeaveBackendInControl() {
        assertNull(route(AgentKind.CODEX, "fix", "gone", "codex").id)
        assertNull(route(AgentKind.LOCAL, "translate", "", "mini").id)
        assertNull(route(AgentKind.AGY, "audit", "").id)
        assertNull(route(AgentKind.AGY, "audit", "", "flash").id)
        assertEquals("flash", route(AgentKind.AGY, "translate", "", "pro", "flash").id)
    }

    private val claude = listOf(
        ClaudeModelInfo("default", "claude-sonnet-4"),
        ClaudeModelInfo("sonnet", "claude-sonnet-4"),
        ClaudeModelInfo("opus", "claude-opus-4"),
        ClaudeModelInfo("haiku", "claude-haiku-4", disabled = true)
    )
    private fun settings(json: String) =
        ClaudeSettingsResponse(success = true, settings = Json.parseToJsonElement(json).jsonObject)

    private fun candidates(response: ClaudeSettingsResponse?, infos: List<ClaudeModelInfo> = claude) =
        router.claudeModels(response, infos, (infos.map { it.value } + "@other/opus").map { AiModel(it, it) })

    @Test fun claudeChecksSettingsAliasesAndDisabledModels() {
        for (config in listOf("{}", """{"model":"sonnet"}""", """{"model":"claude-sonnet-4"}""")) {
            val models = candidates(settings(config))
            assertEquals(listOf("default", "sonnet", "opus"), models.map { it.id })
            assertEquals("opus", router.choose(AgentKind.CLAUDE, "audit", "", models).id)
            assertNull(router.choose(AgentKind.CLAUDE, "translate", "", models).id)
        }
    }

    @Test fun claudeFallsBackForUnverifiedProviderOrAlias() {
        assertTrue(candidates(null).isEmpty())
        assertTrue(candidates(ClaudeSettingsResponse(success = false)).isEmpty())
        for (config in listOf(
            """{"model":"@other/opus"}""", """{"model":"unlisted"}""", """{"model":"haiku"}""",
            """{"env":{"ANTHROPIC_BASE_URL":"custom"}}""", """{"env":{"ANTHROPIC_DEFAULT_OPUS_MODEL":"custom"}}"""
        )) assertTrue(config, candidates(settings(config)).isEmpty())
        val redirected = claude.map { if (it.value == "opus") it.copy(resolvedModel = "@other/opus") else it }
        assertFalse(candidates(settings("{}"), redirected).any { it.id == "opus" })
        val disabled = claude.map { if (it.value == "sonnet") it.copy(disabled = true) else it }
        assertTrue(candidates(settings("{}"), disabled).isEmpty())
    }

    @Test fun agyChecksSavedFilterBeforeTrustingPublishedList() {
        val flash = AiModel("M1", "Flash", key = "flash")
        val all = listOf(flash, AiModel("M2", "Pro"))
        assertEquals(all, router.agyModels(null, null, all))
        assertEquals(all, router.agyModels(emptySet(), emptySet(), all))
        assertTrue(router.agyModels(setOf("M1"), null, all).isEmpty())
        assertTrue(router.agyModels(null, setOf("M1"), all).isEmpty())
        assertTrue(router.agyModels(setOf("gone"), setOf("gone"), all).isEmpty())
        for (key in listOf("M1", "flash")) {
            val models = router.agyModels(setOf(key), setOf(key), all)
            assertEquals(listOf(flash), models)
            assertNull(router.choose(AgentKind.AGY, "audit", "", models).id)
        }
    }

    @Test fun rejectsCatalogsDuringRefreshAndAfterPartialErrors() {
        assertTrue(router.catalogReady(false, null))
        assertFalse(router.catalogReady(true, null))
        assertFalse(router.catalogReady(false, "one provider failed"))
        assertFalse(router.catalogReady(true, "stale"))
        assertFalse(router.catalogReady(false, ""))
    }

    @Test fun staleCodexAndAgyCatalogsFallBackEvenWithMatchingModelsAndNoError() {
        val models = listOf(AiModel("base", "Base"), AiModel("mini", "Mini"))
        for (agent in listOf(AgentKind.CODEX, AgentKind.AGY)) {
            fun pick(fresh: Boolean): String? {
                val ready = router.catalogReady(refreshing = false, error = null, fresh = fresh)
                return router.choose(agent, "Translate", "base", if (ready) models else emptyList()).id
            }
            assertNull(pick(false))
            assertEquals("mini", pick(true))
        }
        assertFalse(router.catalogReady(refreshing = true, error = null, fresh = true))
        assertFalse(router.catalogReady(refreshing = false, error = "failed", fresh = true))
    }

    @Test fun settingsTimeoutCancelsStalledCall() = runBlocking {
        // The delegate only supplies Call bookkeeping. No HTTP request is dispatched.
        val delegate = OkHttpClient().newCall(Request.Builder().url("https://example.invalid/").build())
        val stalled = object : Call by delegate {
            override fun enqueue(responseCallback: Callback) = Unit
            override fun execute(): okhttp3.Response = error("Blocking lookup")
        }
        val settings = withTimeoutOrNull(100) { router.awaitSettings(stalled) }
        assertNull(settings)
        assertTrue(delegate.isCanceled())
    }

    @Test fun quotaChecksIncludeBothWindowsAndAgyModelKeys() {
        assertTrue(router.codexQuotaAvailable(null, null))
        assertTrue(router.codexQuotaAvailable(99.9, 0.0))
        assertFalse(router.codexQuotaAvailable(100.0, 1.0))
        assertFalse(router.codexQuotaAvailable(null, 101.0))
        val model = AiModel("M1", "Flash", key = "flash")
        assertTrue(router.agyQuotaAvailable(model, listOf(ModelQuota("other", 0f))))
        assertFalse(router.agyQuotaAvailable(model, listOf(ModelQuota("M1", -0.1f))))
        assertFalse(router.agyQuotaAvailable(model, listOf(ModelQuota("flash", 1f, weeklyRemainingFraction = 0f))))
        assertFalse(router.agyQuotaAvailable(model, listOf(ModelQuota("M1", pillFraction = 0f))))
        assertFalse(router.agyQuotaAvailable(model, listOf(ModelQuota("M1", weeklyRemainingFraction = 0.0004f))))
        assertTrue(router.agyQuotaAvailable(model, listOf(ModelQuota("M1", weeklyRemainingFraction = 0.01f))))
    }

    @Test fun claudeChecksScopedAndAccountQuotasBeforeRouting() {
        val models = claude.map { AiModel(it.value, it.value) }
        val full = QuotaWindowUi("7d", 0f)
        val open = QuotaWindowUi("7d", 0.8f)
        val scoped = QuotaGroup("model:opus", "Opus", weekly = listOf(full))
        fun ids(vararg groups: QuotaGroup) =
            router.claudeModels(settings("{}"), claude, models, groups.toList()).map { it.id }
        assertEquals(listOf("default", "sonnet"), ids(scoped))
        assertTrue(ids(QuotaGroup("all", "All", fiveHour = full)).isEmpty())
        assertTrue(ids(QuotaGroup("all", "All", weekly = listOf(full)), scoped.copy(weekly = listOf(open))).isEmpty())
        assertFalse("opus" in ids(scoped.copy(weekly = listOf(open, full))))
        val overridden = router.claudeModels(
            settings("{}"), claude, models, listOf(QuotaGroup("all", "All"), scoped), mapOf("opus" to "all")
        )
        assertFalse(overridden.any { it.id == "opus" })
    }
}
