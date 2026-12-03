package com.nanzhufeng.ai.domain

/**
 * The five composer entries are product-level logical slots.  They are the only IDs the
 * conversation UI persists; concrete provider model IDs stay behind [NanfengModelServiceCatalog].
 */
enum class ComposerModelSlot(val label: String) {
    AUTO("自动"),
    /** Legacy persisted slot; no longer exposed by the model picker. */
    COMPARE("对比"),
    DAILY("日常"),
    DEEP("深度"),
    /** Legacy persisted slot; automatic capability routing still handles attachments. */
    MULTIMODAL("图像 / 视频 / PDF"),
}

data class ComposerModelChoice(
    val id: String,
    val slot: ComposerModelSlot,
    val label: String,
    val routes: List<ModelPresetId>,
) {
    init { require(id.isNotBlank() && label.isNotBlank() && routes.isNotEmpty()) }
    val isCompare: Boolean get() = slot == ComposerModelSlot.COMPARE
}

object ComposerModelRoutingCatalog {
    private const val PREFIX = "logical:"
    private const val LEGACY_KIMI_K3_DEEP_ID = "logical:deep:kimi-k3"
    private const val LEGACY_CLAUDE_FABLE_5_DEEP_ID = "logical:deep:claude-fable"
    private const val LEGACY_GROK_4_1_FAST_ID = "logical:daily:grok-4.1-fast"
    private const val LEGACY_GROK_4_5_ID = "logical:daily:grok-4.5"
    private const val LEGACY_GROK_4_6_HIGH_ID = "logical:deep:grok-4.6-high"
    val auto = ComposerModelChoice("${PREFIX}auto", ComposerModelSlot.AUTO, "自动", listOf(ModelPresetId.DEEPSEEK_V4_FLASH))
    val daily = listOf(
        ComposerModelChoice("${PREFIX}daily:claude-sonnet", ComposerModelSlot.DAILY, "Claude Sonnet 5.5", listOf(ModelPresetId.CLAUDE_SONNET_5_5)),
        ComposerModelChoice("${PREFIX}daily:claude-haiku", ComposerModelSlot.DAILY, "Claude Haiku 5.5", listOf(ModelPresetId.CLAUDE_HAIKU_5_5)),
        ComposerModelChoice("${PREFIX}daily:deepseek-flash", ComposerModelSlot.DAILY, "DeepSeek V4.1 Flash", listOf(ModelPresetId.DEEPSEEK_V4_FLASH)),
        ComposerModelChoice("${PREFIX}daily:gpt-6.1-terra", ComposerModelSlot.DAILY, "GPT-6.1 Terra", listOf(ModelPresetId.GPT_6_1_TERRA)),
        ComposerModelChoice("${PREFIX}daily:gpt-luna", ComposerModelSlot.DAILY, "GPT-6 Luna", listOf(ModelPresetId.GPT_6_LUNA)),
        ComposerModelChoice("${PREFIX}daily:glm-flash", ComposerModelSlot.DAILY, "GLM-5.3 Flash", listOf(ModelPresetId.GLM_5_3_FLASH)),
        ComposerModelChoice("${PREFIX}daily:qwen-plus", ComposerModelSlot.DAILY, "Qwen3.7-Plus", listOf(ModelPresetId.QWEN_3_7_PLUS)),
        ComposerModelChoice("${PREFIX}daily:gemini-flash", ComposerModelSlot.DAILY, "Gemini 4 Hydrogen", listOf(ModelPresetId.GEMINI_4_HYDROGEN)),
    )
    /** The canonical 日常 DeepSeek route.  Background title/history jobs consume this value
     * instead of carrying their own model preset, so a menu update follows automatically. */
    val dailyDeepSeekFlash: ComposerModelChoice
        get() = daily.single { it.id == "${PREFIX}daily:deepseek-flash" }
    val deep = listOf(
        ComposerModelChoice("${PREFIX}deep:claude-opus", ComposerModelSlot.DEEP, "Claude Opus 5.5", listOf(ModelPresetId.CLAUDE_OPUS_5_5)),
        ComposerModelChoice("${PREFIX}deep:gpt-sol", ComposerModelSlot.DEEP, "GPT-6.2 Sol", listOf(ModelPresetId.GPT_6_2_SOL)),
        ComposerModelChoice("${PREFIX}deep:deepseek-pro", ComposerModelSlot.DEEP, "DeepSeek V4 Pro", listOf(ModelPresetId.DEEPSEEK_V4_PRO)),
        ComposerModelChoice("${PREFIX}deep:muse-wonder", ComposerModelSlot.DEEP, "Muse Wonder", listOf(ModelPresetId.MUSE_WONDER)),
        ComposerModelChoice("${PREFIX}deep:gemini-4-neon", ComposerModelSlot.DEEP, "Gemini 4 Neon", listOf(ModelPresetId.GEMINI_4_NEON)),
        ComposerModelChoice("${PREFIX}deep:glm-5.3", ComposerModelSlot.DEEP, "GLM-5.3", listOf(ModelPresetId.GLM_5_3)),
        ComposerModelChoice("${PREFIX}deep:qwen-max", ComposerModelSlot.DEEP, "Qwen4 Max", listOf(ModelPresetId.QWEN_4_MAX)),
    )
    val relayCore = RelayCoreModels.specs.map { ComposerModelChoice("logical:relaycore:${it.preset.name}", it.slot, it.pickerName, listOf(it.preset)) }
    val groups: Map<ComposerModelSlot, List<ComposerModelChoice>> = mapOf(
        ComposerModelSlot.DAILY to daily,
        ComposerModelSlot.DEEP to deep,
    )
    // Preserve the persisted legacy ID so it fails visibly at the exact-model gate instead of
    // silently falling through to Auto and sending the user's message to another model.
    private val retired = listOf(
        ComposerModelChoice("${PREFIX}daily:mercury-3", ComposerModelSlot.DAILY, "Mercury 3", listOf(ModelPresetId.MERCURY_3)),
        ComposerModelChoice("${PREFIX}deep:claude-fable-5.1", ComposerModelSlot.DEEP, "Claude Fable 5.1", listOf(ModelPresetId.CLAUDE_FABLE_5_1)),
        ComposerModelChoice("${PREFIX}deep:gpt-astra", ComposerModelSlot.DEEP, "GPT-6 Astra", listOf(ModelPresetId.GPT_6_ASTRA)),
        ComposerModelChoice(LEGACY_CLAUDE_FABLE_5_DEEP_ID, ComposerModelSlot.DEEP, "Claude Fable 5（已升级）", listOf(ModelPresetId.CLAUDE_FABLE_5)),
        ComposerModelChoice(LEGACY_KIMI_K3_DEEP_ID, ComposerModelSlot.DEEP, "Kimi K3（已移出选择）", listOf(ModelPresetId.KIMI_K3)),
        ComposerModelChoice(LEGACY_GROK_4_1_FAST_ID, ComposerModelSlot.DAILY, "Grok 4.1 Fast（已下线）", listOf(ModelPresetId.GROK_4_1_FAST)),
        ComposerModelChoice(LEGACY_GROK_4_5_ID, ComposerModelSlot.DAILY, "Grok 4.5（已移除）", listOf(ModelPresetId.GROK_4_5)),
        ComposerModelChoice(LEGACY_GROK_4_6_HIGH_ID, ComposerModelSlot.DEEP, "Grok 4.6 High（已移除）", listOf(ModelPresetId.GROK_4_6_HIGH)),
    )
    /** Current selectable choices only; retired routes are deliberately excluded from catalogs. */
    val choices: List<ComposerModelChoice> = listOf(auto) + groups.values.flatten() + relayCore

    fun isRetired(id: String?): Boolean = retired.any { it.id == id }

    fun currentChoiceId(id: String?): String? =
        when (id) {
            "${PREFIX}daily:gpt-terra" -> "${PREFIX}daily:gpt-luna"
            "${PREFIX}relaycore:RELAYCORE_GPT_6_1_SOL" -> "${PREFIX}relaycore:RELAYCORE_GPT_6_2_SOL"
            "${PREFIX}relaycore:RELAYCORE_GPT_6_ASTRA" -> "${PREFIX}relaycore:RELAYCORE_GPT_6_2_ASTRA"
            "${PREFIX}relaycore:RELAYCORE_GEMINI_3_8_FLASH" -> "${PREFIX}relaycore:RELAYCORE_GEMINI_4_HYDROGEN"
            "${PREFIX}relaycore:RELAYCORE_GEMINI_3_1_PRO" -> "${PREFIX}relaycore:RELAYCORE_GEMINI_4_CARBON"
            "${PREFIX}deep:gemini-4-argon" -> "${PREFIX}deep:gemini-4-neon"
            else -> id
        }

    fun choice(id: String?): ComposerModelChoice {
        val currentId = currentChoiceId(id)
        return (choices + retired).firstOrNull { it.id == currentId } ?: auto
    }
    fun label(id: String?): String = if (id == null || id == auto.id) auto.label else RelayCoreModels.specByName(choice(id).label)?.let { "${it.uiName} · RC" } ?: choice(id).label
}

/**
 * This is deliberately pure: a caller supplies only local, already-known task facts.  It never
 * reads text, credentials or remote state in order to choose an automatic model.
 */
data class AutoRoutingFacts(
    val hasAttachment: Boolean = false,
    val requiresImage: Boolean = false,
    val requiresPdf: Boolean = false,
    val requiresVideo: Boolean = false,
    val requiresAudio: Boolean = false,
    /** Generic files use the provider's file/PDF capability family for preference only. */
    val requiresFile: Boolean = false,
    val requiresComplexReasoning: Boolean = false,
)

/**
 * A conservative, testable task classifier. Ordinary requests stay on the economical route;
 * escalation requires either a long prompt or an explicit deep-work signal.
 */
object AutoRoutingTaskClassifier {
    private const val LONG_PROMPT_THRESHOLD = 2_400
    private val complexSignal = Regex(
        "(?i)深入分析|深度分析|系统分析|完整方案|方案设计|架构设计|重构|代码审计|根因|权衡|" +
            "情景分析|风险传导|投资分析|估值分析|长期规划|多步骤推理|复杂推理|调试|复杂项目|报错|" +
            "\\b(?:debug|bug|stacktrace|exception|compile|architecture|root[ -]?cause|audit|" +
            "trade[ -]?offs?|migration|refactor|deep analysis|multi[ -]?step reasoning)\\b",
    )

    fun requiresComplexReasoning(text: String): Boolean =
        text.length >= LONG_PROMPT_THRESHOLD || complexSignal.containsMatchIn(text)
}

object AutoModelRouter {
    fun candidates(facts: AutoRoutingFacts): List<ModelPresetId> = NanfengModelServiceCatalog.autoRoutingCandidates(facts)

    fun resolve(facts: AutoRoutingFacts): ModelPresetId = candidates(facts).first()

    fun label(facts: AutoRoutingFacts): String = "Auto · ${modelDisplayNameForUser(NanfengModelServiceCatalog.preset(resolve(facts)).displayName)}"
}

/**
 * Keeps the product priority order in [AutoModelRouter], but never treats a category label as a
 * capability.  The selected route must have a resolved, currently usable model profile.
 */
class CapabilityAwareAutoModelRouter(private val resolver: ModelResolver) {
    fun resolve(facts: AutoRoutingFacts, isUsable: (ModelPresetId) -> Boolean): ModelPresetId {
        val candidates = AutoModelRouter.candidates(facts)
        val preferred = candidates.first()
        val usable = candidates.mapNotNull { preset ->
            if (!isUsable(preset)) return@mapNotNull null
            val model = (resolver.resolve(preset) as? ResolvedModelResult.Resolved)?.model
                ?: return@mapNotNull null
            if (model.health == ModelHealth.UNAVAILABLE || !model.capabilities.supportsText) null
            else preset to model
        }
        // Prefer verified attachment capabilities, but never turn an unknown provider capability
        // into a local rejection. The selected model still receives the complete original file and
        // any provider-level incompatibility remains an explicit, visible send result.
        val capabilityMatches = usable.filter { (_, model) ->
            model.capabilities.let { capabilities ->
                (!facts.requiresImage || capabilities.supportsVision) &&
                    (!facts.requiresPdf || capabilities.supportsPdf) &&
                    (!facts.requiresVideo || capabilities.supportsVideo) &&
                    (!facts.requiresAudio || capabilities.supportsAudio) &&
                    (!facts.requiresFile || capabilities.supportsPdf)
            }
        }
        val pool = capabilityMatches.ifEmpty { usable }
        return pool.firstOrNull { (_, model) -> model.health != ModelHealth.DEGRADED }?.first
            ?: pool.firstOrNull()?.first
            ?: preferred
    }
}
