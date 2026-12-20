package com.nanzhufeng.ai.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ConversationCostEstimatorTest {
    @Test fun `all RC models and returned aliases retain nominal CNY with cache pricing`() {
        val cases = listOf(
            Triple("claude-opus-5.5", 2100L, 1435L),
            Triple("claude-opus-5-5", 2100L, 1435L),
            Triple("claude-sonnet-5-5", 1050L, 735L),
            Triple("claude-sonnet-5.5", 1050L, 735L),
            Triple("gpt-6.1-sol", 750L, 513L),
            Triple("gpt-6-astra", 3750L, 2625L),
            Triple("gemini-3.8-flash", 315L, 221L),
            Triple("gemini-3.1-pro", 896L, 644L),
        )
        for ((id, uncached, cached) in cases) {
            for ((cacheTokens, expected) in listOf(0L to uncached, 500L to cached)) {
                val cost = requireNotNull(ConversationCostEstimator.estimate(id,
                    ProviderUsage(1000, 100, cachedInputTokens = cacheTokens), Instant.parse("2026-11-02T00:00:00Z"))) { id }
                assertEquals(id, "CNY", cost.currencyCode)
                assertEquals(id, expected, cost.totalMicros)
            }
        }
    }

    @Test fun `GLM current official estimate does not invent historical pricing`() {
        val usage=ProviderUsage(1000,100,cachedInputTokens=500)
        assertNull(ConversationCostEstimator.estimate("glm-5.3",usage,Instant.ofEpochMilli(1793351789999L)))
        val current=requireNotNull(ConversationCostEstimator.estimate("glm-5.3",usage,Instant.ofEpochMilli(1793351790000L)))
        assertEquals(7800L,current.totalMicros)
        assertEquals("CNY",current.currencyCode)
    }

    @Test fun `Gemini observed tariff keeps prior estimates historical`() {
        val usage=ProviderUsage(1_000,100,cachedInputTokens=500)
        val before=requireNotNull(ConversationCostEstimator.estimate("google/gemini-3.8-flash",usage,Instant.ofEpochMilli(1793350322076L)))
        val current=requireNotNull(ConversationCostEstimator.estimate("google/gemini-3.8-flash",usage,Instant.ofEpochMilli(1793350322077L)))
        val hydrogen = requireNotNull(ConversationCostEstimator.estimate("google/gemini-4-hydrogen", usage, Instant.parse("2026-11-14T00:00:00Z")))
        assertEquals(1538L, hydrogen.totalMicros)
        assertEquals("USD", hydrogen.currencyCode)
        assertEquals("openrouter-gemini-4-hydrogen-2026-11-14-v1", hydrogen.priceVersion)
        val helium = requireNotNull(ConversationCostEstimator.estimate("google/gemini-helium", usage, Instant.parse("2026-12-20T00:00:00Z")))
        assertEquals(1538L, helium.totalMicros)
        assertEquals("USD", helium.currencyCode)
        assertEquals("openrouter-gemini-helium-2026-12-20-v1", helium.priceVersion)
        assertEquals(788L,before.totalMicros)
        assertEquals(866L,current.totalMicros)
        assertEquals("openrouter-gemini-3.8-flash-observed-2026-10-30-v1",current.priceVersion)
        assertEquals(ConversationCostEstimator.GEMINI_3_8_OPENROUTER_PRICE_VERSION,before.priceVersion)
    }

    @Test fun `Sol 6_2 uses a separate standard rate and RelayCore price stays unknown`() {
        val usage = ProviderUsage(300_000, 100, cachedInputTokens = 500)
        val current = requireNotNull(ConversationCostEstimator.estimate("openai/gpt-6.2-sol", usage))
        assertEquals(600050L, current.totalMicros)
        assertEquals("openrouter-gpt-6.2-sol-standard-2026-11-18-v1", current.priceVersion)
        assertNull(ConversationCostEstimator.estimate("gpt-6.2-sol", usage))
    }

    @Test fun `Neon uses an independent standard rate with cache reads`() {
        val usage = ProviderUsage(1000, 100, cachedInputTokens = 500)
        val price = requireNotNull(ConversationCostEstimator.estimate("google/gemini-4-neon", usage))
        assertEquals(3075L, price.totalMicros)
        assertEquals("USD", price.currencyCode)
        assertEquals("openrouter-gemini-4-neon-standard-2026-11-20-v1", price.priceVersion)
    }

    @Test fun `Terra uses its current tariff and exact long context threshold`() {
        val regular=requireNotNull(ConversationCostEstimator.estimate("openai/gpt-6.1-terra",ProviderUsage(1_000,100,cachedInputTokens=500)))
        assertEquals(1025L,regular.totalMicros)
        assertEquals("USD",regular.currencyCode)
        val long=requireNotNull(ConversationCostEstimator.estimate("openai/gpt-6.1-terra",ProviderUsage(272_000,100,cachedInputTokens=0)))
        assertEquals(544750L,long.totalMicros)
    }

    @Test fun `Argon uses verified introduction tariff and cache rate`() {
        val price = requireNotNull(ConversationCostEstimator.estimate("google/gemini-4-argon", ProviderUsage(1_000, 100, cachedInputTokens=500), Instant.parse("2026-10-15T00:00:00Z")))
        assertEquals(2050L, price.totalMicros)
        assertEquals("USD", price.currencyCode)
        assertEquals("openrouter-gemini-4-argon-2026-10-15-v1", price.priceVersion)
    }

    @Test fun `current Beijing Qwen price is native CNY on both sides`() {
        val at=Instant.parse("2026-10-10T00:00:00Z")
        val plus=requireNotNull(ConversationCostEstimator.estimate("qwen3.7-plus",ProviderUsage(1_000_000,1_000_000),at))
        assertEquals("CNY",plus.currencyCode)
        assertEquals(30_000_000L,plus.totalMicros)
        val flash=requireNotNull(ConversationCostEstimator.estimate("qwen3.6-flash",ProviderUsage(100_000,100_000),at))
        assertEquals("CNY",flash.currencyCode)
        assertEquals(840_000L,flash.totalMicros)
    }

    @Test fun `Relay selected model token cost has a verified estimate`() {
        val estimate=requireNotNull(ConversationCostEstimator.estimate("claude-sonnet-5-5",ProviderUsage(1_000,100, cachedInputTokens=500),Instant.parse("2026-10-10T00:00:00Z")))
        assertEquals("CNY",estimate.currencyCode)
        assertEquals(735L,estimate.totalMicros)
    }

    @Test fun `Flash current prices include weekday peaks and weekend cache discount`() {
        val usage = ProviderUsage(inputTokens = 1_000_000, outputTokens = 1_000_000, cachedInputTokens = 400_000)
        val peak = requireNotNull(ConversationCostEstimator.estimate("deepseek-flash", usage, Instant.parse("2026-09-10T01:00:00Z")))
        val weekend = requireNotNull(ConversationCostEstimator.estimate("deepseek-flash", usage, Instant.parse("2026-09-12T01:00:00Z")))
        assertEquals(1_382_400L, peak.totalMicros)
        assertEquals(691_200L, weekend.totalMicros)
        assertEquals("USD", peak.currencyCode)
        assertNull(ConversationCostEstimator.estimate("deepseek-v4-flash", usage, Instant.parse("2026-09-10T01:00:00Z")))
    }

    @Test fun `every model with a verified local price has a token-only local estimate`() {
        val usage = ProviderUsage(inputTokens = 1_443, outputTokens = 2_405)
        val modelIds = listOf(
            "anthropic/claude-fable-5",
            "anthropic/claude-opus-5",
            "anthropic/claude-sonnet-5",
            "anthropic/claude-haiku-4.5",
            "openai/gpt-5.6-sol",
            "openai/gpt-5.6-terra",
            "openai/gpt-5.6-luna",
            "x-ai/grok-4.6",
            "google/gemini-3.7-flash",
            "google/gemini-3.8-flash",
            "qwen3.7-plus",
            "qwen3.8-max",
            "qwen3.6-flash",
            "deepseek-v4-pro",
            "deepseek-v4-flash",
            "glm-5.3-flash",
        )

        modelIds.forEach { modelId ->
            assertNotNull("missing local estimate for $modelId", ConversationCostEstimator.estimate(modelId, usage, Instant.parse("2026-08-29T00:00:00Z")))
        }
        assertNull(ConversationCostEstimator.estimate("x-ai/grok-4.1-fast", usage))
    }

    @Test fun `Grok 4_6 applies OpenRouter long context pricing without estimating web search fees`() {
        val regular = requireNotNull(ConversationCostEstimator.estimate("x-ai/grok-4.6", ProviderUsage(inputTokens = 100_000, outputTokens = 10_000, cachedInputTokens = 20_000)))
        val long = requireNotNull(ConversationCostEstimator.estimate("x-ai/grok-4.6", ProviderUsage(inputTokens = 200_000, outputTokens = 10_000, cachedInputTokens = 20_000)))

        assertEquals(230_000L, regular.totalMicros)
        assertEquals(860_000L, long.totalMicros)
    }

    @Test fun `GLM Flash uses the official time-bounded promotion then published standard rate`() {
        val usage = ProviderUsage(inputTokens = 1_000_000, outputTokens = 0, cachedInputTokens = 400_000)
        val promotion = requireNotNull(ConversationCostEstimator.estimate("glm-5.3-flash", usage, Instant.parse("2026-08-29T00:00:00Z")))
        val standard = requireNotNull(ConversationCostEstimator.estimate("glm-5.3-flash", usage, Instant.parse("2026-09-01T00:00:00Z")))

        assertEquals(ConversationCostEstimator.ZHIPU_GLM_5_3_FLASH_PROMOTION_PRICE_VERSION, promotion.priceVersion)
        assertEquals("CNY", promotion.currencyCode)
        assertEquals(286_000L, promotion.totalMicros)
        assertEquals(ConversationCostEstimator.ZHIPU_GLM_5_3_FLASH_STANDARD_PRICE_VERSION, standard.priceVersion)
        assertEquals(572_000L, standard.totalMicros)
    }

    @Test fun `GLM flagship does not fabricate a China direct price while token attribution remains available`() {
        assertNull(ConversationCostEstimator.estimate("glm-5.3", ProviderUsage(inputTokens = 1_443, outputTokens = 2_405), Instant.parse("2026-10-29T00:00:00Z")))
    }

    @Test fun `qwen plus uses the published lower input tier for the reported screenshot tokens`() {
        val estimate = requireNotNull(ConversationCostEstimator.estimate("qwen3.7-plus", ProviderUsage(1_443, 2_405),Instant.parse("2026-08-29T00:00:00Z")))

        assertEquals(ConversationCostEstimator.QWEN_PRICE_VERSION, estimate.priceVersion)
        assertEquals(3_046L, estimate.totalMicros)
    }

    @Test fun `qwen max uses Beijing CNY rates for the reported screenshot tokens`() {
        val estimate = requireNotNull(ConversationCostEstimator.estimate(
            "qwen3.8-max",
            ProviderUsage(inputTokens = 83_273, outputTokens = 17_242, cachedInputTokens = 0),
            Instant.parse("2026-08-29T00:00:00Z"),
        ))

        assertEquals(ConversationCostEstimator.QWEN_PRICE_VERSION, estimate.priceVersion)
        assertEquals("CNY", estimate.currencyCode)
        assertEquals(1_619_988L, estimate.totalMicros)
    }

    @Test fun `deepseek estimate uses official off peak rates and cache tokens`() {
        val offPeak = requireNotNull(ConversationCostEstimator.estimate(
            "deepseek-v4-pro",
            ProviderUsage(inputTokens = 1_000_000, outputTokens = 0, cachedInputTokens = 400_000),
            Instant.parse("2026-08-30T10:00:00Z"),
        ))

        assertEquals(ConversationCostEstimator.DEEPSEEK_OFF_PEAK_PRICE_VERSION, offPeak.priceVersion)
        assertEquals(404_800L, offPeak.totalMicros)
    }

    @Test fun `deepseek estimate uses official peak rates at the same UI boundary`() {
        val peak = requireNotNull(ConversationCostEstimator.estimate(
            "deepseek-v4-pro",
            ProviderUsage(inputTokens = 1_000_000, outputTokens = 0, cachedInputTokens = 400_000),
            Instant.parse("2026-08-31T06:00:00Z"),
        ))

        assertEquals(ConversationCostEstimator.DEEPSEEK_PEAK_PRICE_VERSION, peak.priceVersion)
        assertEquals(809_600L, peak.totalMicros)
    }

    @Test fun `deepseek flash estimate uses published off peak cache and token rates`() {
        val offPeak = requireNotNull(ConversationCostEstimator.estimate(
            "deepseek-v4-flash",
            ProviderUsage(inputTokens = 1_000_000, outputTokens = 0, cachedInputTokens = 400_000),
            Instant.parse("2026-08-30T10:00:00Z"),
        ))

        assertEquals(ConversationCostEstimator.DEEPSEEK_OFF_PEAK_PRICE_VERSION, offPeak.priceVersion)
        assertEquals(134_800L, offPeak.totalMicros)
    }

    @Test fun `historical DeepSeek estimates keep the pre peak pricing version`() {
        val historical = requireNotNull(ConversationCostEstimator.estimate(
            "deepseek-v4-pro",
            ProviderUsage(inputTokens = 1_000_000, outputTokens = 0, cachedInputTokens = 400_000),
            Instant.parse("2026-08-16T15:59:59Z"),
        ))

        assertEquals(ConversationCostEstimator.DEEPSEEK_LEGACY_PRICE_VERSION, historical.priceVersion)
        assertEquals(262_450L, historical.totalMicros)
    }

    @Test fun `a historical token-only attribution is projected as a clearly labelled estimate`() {
        val projected = AssistantResponseModelAttribution(
            assistantMessageId = MessageNodeId("historical-qwen"),
            attemptId = NormalChatSendAttemptId("historical-qwen-attempt"),
            providerId = ProviderId.QWEN,
            receiverProviderId = ProviderId.QWEN,
            modelId = "qwen3.7-plus",
            modelDisplayName = "Qwen3.7-Plus",
            recordedAt = java.time.Instant.EPOCH,
            usage = ProviderUsage(1_443, 2_405),
        ).withAvailableLocalCostEstimate()

        assertEquals(ConversationCostSource.LOCAL_ESTIMATE, projected.costSource)
        assertEquals(3_046L, projected.cost.totalMicros)
        assertEquals("¥0.02047", projected.footerCostLabel())
    }

    @Test fun `an existing GLM reply is backfilled with the rate from its recorded time`() {
        val projected = AssistantResponseModelAttribution(
            assistantMessageId = MessageNodeId("historical-glm"),
            attemptId = NormalChatSendAttemptId("historical-glm-attempt"),
            providerId = ProviderId.ZHIPU,
            receiverProviderId = ProviderId.ZHIPU,
            modelId = "glm-5.3-flash",
            modelDisplayName = "GLM-5.3 Flash",
            recordedAt = Instant.parse("2026-08-29T00:00:00Z"),
            usage = ProviderUsage(inputTokens = 1_443, outputTokens = 2_405),
        ).withAvailableLocalCostEstimate()

        assertEquals(ConversationCostEstimator.ZHIPU_GLM_5_3_FLASH_PROMOTION_PRICE_VERSION, projected.cost.priceVersion)
        assertEquals("CNY", projected.cost.currencyCode)
        assertEquals(3_944L, projected.cost.totalMicros)
        assertEquals("¥0.003944", projected.footerCostLabel())
    }
}
