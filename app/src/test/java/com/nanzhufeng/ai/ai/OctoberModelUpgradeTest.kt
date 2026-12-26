package com.nanzhufeng.ai.ai

import com.nanzhufeng.ai.domain.*
import org.junit.Assert.*
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
class OctoberModelUpgradeTest {
    @Test fun `Neon takes the deep slot while Argon stays the exact attachment receiver`() {
        val preset = ModelPresetId.GEMINI_4_NEON
        val deep = ComposerModelRoutingCatalog.deep.flatMap { it.routes }
        assertEquals(preset, deep[deep.indexOf(ModelPresetId.GLM_5_3) - 1])
        assertEquals(preset, ComposerModelRoutingCatalog.choice("logical:deep:gemini-4-argon").routes.single())
        assertEquals(preset, NanfengModelServiceCatalog.currentPreset(ModelPresetId.GEMINI_4_ARGON))
        assertEquals(ProviderId.OPENROUTER, NanfengModelServiceCatalog.providerFor(preset))
        assertFalse(NanfengModelServiceCatalog.chatPresets.any { it.id == ModelPresetId.GEMINI_4_ARGON })
        assertEquals(ModelPresetId.GEMINI_4_ARGON, AttachmentInputPolicy.mediaReader.preset)
        assertEquals("google/gemini-4-argon", AttachmentInputPolicy.mediaReader.modelId)
        assertTrue(AutoModelRouter.candidates(AutoRoutingFacts()).none { it == preset })
        val fixture = java.io.File("../protocol/fixtures/gemini-4-argon-20261015.json").readBytes()
        val argon = com.nanzhufeng.ai.data.OpenRouterCatalogJsonParser.parse(fixture).single()
        val neon = argon.copy(id = "google/gemini-4-neon", displayName = "Gemini 4 Neon")
        val now = java.time.Instant.parse("2026-11-20T00:00:00Z")
        val verifier = OpenRouterRegistrySnapshotVerifier()
        val snapshot = verifier.verify(OpenRouterCatalogResponse(listOf(argon, neon), null), now)!!
        assertEquals(neon.id, snapshot.modelFor(preset)?.id)
        assertEquals(argon.id, snapshot.modelFor(ModelPresetId.GEMINI_4_ARGON)?.id)
        val priorityOnly = verifier.verify(OpenRouterCatalogResponse(listOf(argon, neon.copy(id = "${neon.id}:priority")), null), now)!!
        assertNull(priorityOnly.modelFor(preset))
        val batch = "${neon.id}:batch"
        val corrupted = snapshot.copy(
            models = snapshot.models.map { if (it.id == neon.id) it.copy(id = batch) else it },
            presetMappings = snapshot.presetMappings.map { if (it.presetId == preset) it.copy(modelId = batch) else it },
        )
        assertTrue(InMemoryVersionedModelRegistry(listOf(corrupted)).resolve(ProviderId.OPENROUTER, preset) is ModelRegistryResolution.Rejected)
    }

    @Test fun `standard selections reject alternate cached API identities`() {
        val catalog = com.nanzhufeng.ai.data.OpenRouterCatalogJsonParser.parse(java.io.File("../protocol/fixtures/model-upgrade-20261009.json").readBytes())
        val oldGemini = catalog.single { it.id == "google/gemini-3.8-flash" }
        val hydrogenId = "google/gemini-4-hydrogen"
        val hydrogen = oldGemini.copy(id = hydrogenId, displayName = "Gemini 4 Hydrogen")
        val withoutFlash = catalog - oldGemini
        val verifier = OpenRouterRegistrySnapshotVerifier()
        val now = java.time.Instant.parse("2026-11-14T00:00:00Z")
        val alternateOnly = verifier.verify(OpenRouterCatalogResponse(withoutFlash + hydrogen.copy(id = "$hydrogenId:priority"), null), now)!!
        assertNull(alternateOnly.modelFor(ModelPresetId.GEMINI_4_HYDROGEN))
        assertNotNull(alternateOnly.modelFor(ModelPresetId.GPT_6_1_SOL))
        val snapshot = verifier.verify(OpenRouterCatalogResponse(withoutFlash + hydrogen + catalog.single { it.id == "openai/gpt-6.1-sol" }.copy(id = "openai/gpt-6.2-sol"), null), now)!!
        assertEquals(hydrogenId, snapshot.modelFor(ModelPresetId.GEMINI_4_HYDROGEN)?.id)
        assertNull(snapshot.modelFor(ModelPresetId.GEMINI_3_8_FLASH))
        for ((preset, original, alternate) in listOf(
            Triple(ModelPresetId.GPT_6_2_SOL, "openai/gpt-6.2-sol", "openai/gpt-6.2-sol-pro"),
            Triple(ModelPresetId.GPT_6_1_SOL, "openai/gpt-6.1-sol", "openai/gpt-6.1-sol-pro"),
            Triple(ModelPresetId.GEMINI_4_HYDROGEN, hydrogenId, "$hydrogenId:priority"),
            Triple(ModelPresetId.GEMINI_4_HYDROGEN, hydrogenId, "$hydrogenId:batch"),
        )) {
            val corrupted = snapshot.copy(
                models = snapshot.models.map { if (it.id == original) it.copy(id = alternate) else it },
                presetMappings = snapshot.presetMappings.map { if (it.presetId == preset) it.copy(modelId = alternate) else it },
            )
            assertTrue(InMemoryVersionedModelRegistry(listOf(corrupted)).resolve(ProviderId.OPENROUTER, preset) is ModelRegistryResolution.Rejected)
        }
    }
    @Test fun `Helium requires its standard API ID and leaves Hydrogen's archived identity intact`() {
        val preset = ModelPresetId.GEMINI_HELIUM
        val parsed = com.nanzhufeng.ai.data.OpenRouterCatalogJsonParser.parse(
            java.io.File("../protocol/fixtures/model-upgrade-20261009.json").readBytes(),
        )
        val oldFlash = parsed.single { it.id == "google/gemini-3.8-flash" }
        val helium = oldFlash.copy(id = "google/gemini-helium", displayName = "Gemini Helium")
        val hydrogen = oldFlash.copy(id = "google/gemini-4-hydrogen", displayName = "Gemini 4 Hydrogen")
        val unsupported = listOf(helium.copy(id = "~google/gemini-helium-latest"), helium.copy(id = "${helium.id}:batch"))
        val verifier = OpenRouterRegistrySnapshotVerifier()
        val now = java.time.Instant.parse("2026-12-20T00:00:00Z")
        val before = verifier.verify(OpenRouterCatalogResponse(parsed + unsupported, null), now)!!
        assertNull(before.modelFor(preset))
        val after = verifier.verify(OpenRouterCatalogResponse(parsed - oldFlash + helium + hydrogen, null), now)!!
        assertEquals(helium.id, after.modelFor(preset)?.id)
        assertEquals(hydrogen.id, after.modelFor(ModelPresetId.GEMINI_4_HYDROGEN)?.id)
        assertEquals(preset, NanfengModelServiceCatalog.currentPreset(ModelPresetId.GEMINI_4_HYDROGEN))
    }

    @Test fun `live October catalog resolves exact new IDs without requiring retired models`() {
        val bytes = java.io.File("../protocol/fixtures/model-upgrade-20261009.json").readBytes()
        val parsed = com.nanzhufeng.ai.data.OpenRouterCatalogJsonParser.parse(bytes)
        val gemini = parsed.single { it.id == "google/gemini-3.8-flash" }
        val catalog = parsed + gemini.copy(id = "google/gemini-3.8-flash:priority")
        val snapshot = OpenRouterRegistrySnapshotVerifier().verify(OpenRouterCatalogResponse(catalog, null), java.time.Instant.parse("2026-10-09T00:00:00Z"))!!
        for ((preset, apiId) in listOf(
            "CLAUDE_OPUS_5_5" to "anthropic/claude-opus-5.5",
            "CLAUDE_SONNET_5_5" to "anthropic/claude-sonnet-5.5",
            "CLAUDE_HAIKU_5_5" to "anthropic/claude-haiku-5.5",
            "GPT_6_1_SOL" to "openai/gpt-6.1-sol",
            "GPT_6_LUNA" to "openai/gpt-6-luna",
            "GEMINI_3_8_FLASH" to "google/gemini-3.8-flash",
        )) assertEquals(apiId, snapshot.modelFor(ModelPresetId.valueOf(preset))?.id)
        assertNull(snapshot.modelFor(ModelPresetId.CLAUDE_OPUS_5))
        assertEquals("Opus 5", composerModelShortNameForUser("Claude Opus 5"))
    }
    @Test fun `OpenRouter Claude 5 point 6 requires exact IDs and keeps previous versions distinct`() {
        val parsed = com.nanzhufeng.ai.data.OpenRouterCatalogJsonParser.parse(
            java.io.File("../protocol/fixtures/model-upgrade-20261009.json").readBytes(),
        )
        val verifier = OpenRouterRegistrySnapshotVerifier()
        val now = java.time.Instant.parse("2026-12-22T00:00:00Z")
        val oldCatalog = verifier.verify(OpenRouterCatalogResponse(parsed, null), now)!!
        for ((old, current, name) in listOf(
            Triple(ModelPresetId.CLAUDE_OPUS_5_5, ModelPresetId.CLAUDE_OPUS_5_6, "opus"),
            Triple(ModelPresetId.CLAUDE_SONNET_5_5, ModelPresetId.CLAUDE_SONNET_5_6, "sonnet"),
        )) {
            val legacy = parsed.single { it.id == "anthropic/claude-$name-5.5" }
            val updated = legacy.copy(id = "anthropic/claude-$name-5.6")
            assertNull(oldCatalog.modelFor(current))
            val newCatalog = verifier.verify(OpenRouterCatalogResponse(parsed + updated, null), now)!!
            assertEquals(updated.id, newCatalog.modelFor(current)?.id)
            assertEquals(legacy.id, newCatalog.modelFor(old)?.id)
            assertEquals(current, NanfengModelServiceCatalog.currentPreset(old))
            assertTrue(NanfengModelServiceCatalog.chatPresets.none { it.id == old })
        }
    }

    @Test fun `current menus contain new daily models and Sol immediately before DeepSeek Pro`() {
        val daily = ComposerModelRoutingCatalog.daily.flatMap { it.routes }.map { it.name }
        assertTrue(daily.containsAll(listOf("CLAUDE_SONNET_5_6", "GPT_6_LUNA", "GEMINI_HELIUM")))
        assertFalse(daily.contains("GEMINI_3_8_FLASH"))
        assertFalse(daily.contains("GEMINI_4_HYDROGEN"))
        assertEquals("Gemini 3.8", composerModelShortNameForUser("Gemini 3.8 Flash"))
        assertFalse(daily.contains("GPT_5_6_TERRA"))
        val deep = ComposerModelRoutingCatalog.deep.flatMap { it.routes }.map { it.name }
        assertEquals(deep.indexOf("DEEPSEEK_V4_PRO") - 1, deep.indexOf("GPT_6_2_SOL"))
        assertFalse(deep.contains("GPT_5_6_SOL"))
        assertTrue(deep.contains("CLAUDE_OPUS_5_6"))
    }

    @Test fun `new Claude efforts apply to explicit choices and Auto presets without losing web search`() {
        for ((id, effort) in listOf("CLAUDE_SONNET_5_6" to "high", "CLAUDE_OPUS_5_6" to "medium")) {
            val preset = ModelPresetId.valueOf(id)
            val choice = ComposerModelRoutingCatalog.choices.single { preset in it.routes }
            assertEquals(effort, OpenRouterDeepReasoningPolicy.forChoice(choice).reasoningEffort?.wireValue)
            val options = OpenRouterDeepReasoningPolicy.forPreset(preset, ChatRequestOptions(OfficialWebSearchRoute.OPENROUTER_SERVER_TOOL))
            assertEquals(effort, options.reasoningEffort?.wireValue)
            assertTrue(options.liveWebSearch)
        }
    }

    @Test fun `removed presets remain historical identities but cannot be selected or used by Auto`() {
        val removed = setOf("CLAUDE_OPUS_5", "CLAUDE_SONNET_5", "CLAUDE_HAIKU_4_5", "GPT_5_6_SOL", "GPT_5_6_TERRA", "GPT_5_6_LUNA")
        assertTrue(NanfengModelServiceCatalog.chatPresets.none { it.id.name in removed })
        for (facts in listOf(AutoRoutingFacts(), AutoRoutingFacts(requiresComplexReasoning = true), AutoRoutingFacts(hasAttachment = true))) {
            assertTrue(AutoModelRouter.candidates(facts).none { it.name in removed })
        }
    }
}
