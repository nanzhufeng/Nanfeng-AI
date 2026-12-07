package com.nanzhufeng.ai.domain

import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipFile

/** K0 only inventories an already private ZIP. It never extracts an entry or parses provider data. */
// The user-provided 2026-08 ChatGPT export is 4,905,893,691 B compressed and
// 5,174,074,477 B uncompressed.  Six GiB preserves a hard ceiling while admitting
// that real official cumulative export without relaxing per-entry/bomb guards.
const val P6K_ZIP_MAX_ARCHIVE_BYTES = 6L * 1024 * 1024 * 1024
const val P6K_ZIP_MAX_ENTRIES = 5_000
// Verified ChatGPT export media includes a 246,982,191-byte entry.  The cap is
// deliberately just above that evidence; entries are still streamed, never extracted.
const val P6K_ZIP_MAX_ENTRY_BYTES = 256L * 1024 * 1024
const val P6K_ZIP_MAX_TOTAL_UNCOMPRESSED_BYTES = 6L * 1024 * 1024 * 1024
const val P6K_ZIP_MAX_COMPRESSION_RATIO = 100L

enum class ThirdPartyZipProvider { CHATGPT, CLAUDE }
enum class ThirdPartyZipInventoryFailure { NOT_ZIP, TOO_LARGE, UNREADABLE_ZIP, UNSAFE_PATH, DUPLICATE_ENTRY, TOO_MANY_ENTRIES, ENTRY_TOO_LARGE, TOTAL_TOO_LARGE, COMPRESSION_BOMB, UNKNOWN_MANIFEST_SCHEMA }
data class ThirdPartyZipEntryMetadata(val name: String, val uncompressedBytes: Long, val compressedBytes: Long, val mimeType: String)
sealed interface ThirdPartyZipInventoryResult {
    data class InventoriedUnsupported(val entries: List<ThirdPartyZipEntryMetadata>) : ThirdPartyZipInventoryResult
    data class Rejected(val failure: ThirdPartyZipInventoryFailure) : ThirdPartyZipInventoryResult
}

object ThirdPartyZipInventoryPolicy {
    fun inspect(privateZip: File): ThirdPartyZipInventoryResult {
        if (!privateZip.name.endsWith(".zip", ignoreCase = true) || !privateZip.isFile || privateZip.length() !in 1..P6K_ZIP_MAX_ARCHIVE_BYTES) return ThirdPartyZipInventoryResult.Rejected(if (privateZip.length() > P6K_ZIP_MAX_ARCHIVE_BYTES) ThirdPartyZipInventoryFailure.TOO_LARGE else ThirdPartyZipInventoryFailure.NOT_ZIP)
        return try {
            ZipFile(privateZip).use { zip ->
                val seen = linkedSetOf<String>(); var total = 0L; val entries = mutableListOf<ThirdPartyZipEntryMetadata>()
                val iterator = zip.entries()
                while (iterator.hasMoreElements()) {
                    if (entries.size >= P6K_ZIP_MAX_ENTRIES) return ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.TOO_MANY_ENTRIES)
                    val entry = iterator.nextElement(); if (entry.isDirectory) continue
                    val normalized = entry.name.replace('\\', '/')
                    if (normalized.isBlank() || normalized.startsWith('/') || Regex("^[A-Za-z]:/").containsMatchIn(normalized) || normalized.split('/').any { it == ".." || it.isBlank() }) return ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.UNSAFE_PATH)
                    if (!seen.add(normalized.lowercase())) return ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.DUPLICATE_ENTRY)
                    val size = entry.size; val compressed = entry.compressedSize
                    if (size !in 0..P6K_ZIP_MAX_ENTRY_BYTES) return ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.ENTRY_TOO_LARGE)
                    if (compressed < 0 || (size > 0 && compressed == 0L) || (compressed > 0 && size / compressed > P6K_ZIP_MAX_COMPRESSION_RATIO)) return ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.COMPRESSION_BOMB)
                    total = try { Math.addExact(total, size) } catch (_: ArithmeticException) { return ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.TOTAL_TOO_LARGE) }
                    if (total > P6K_ZIP_MAX_TOTAL_UNCOMPRESSED_BYTES) return ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.TOTAL_TOO_LARGE)
                    entries += ThirdPartyZipEntryMetadata(normalized, size, compressed, inferMime(normalized))
                }
                // Provider version/manifest schemas are deliberately unregistered in K0.
                ThirdPartyZipInventoryResult.InventoriedUnsupported(entries)
            }
        } catch (_: Exception) { ThirdPartyZipInventoryResult.Rejected(ThirdPartyZipInventoryFailure.UNREADABLE_ZIP) }
    }

    private fun inferMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "json" -> "application/json"; "pdf" -> "application/pdf"; "png" -> "image/png"; "jpg", "jpeg" -> "image/jpeg"; "webp" -> "image/webp"; "mp4" -> "video/mp4"; "mp3" -> "audio/mpeg"; "wav" -> "audio/wav"; "txt", "md" -> "text/plain"; else -> "application/octet-stream"
    }
}

/**
 * K1 registers one deliberately narrow official OpenAI envelope: a root
 * conversations.json whose bytes still pass the pre-existing P6-H contract.
 * Other ZIP entries never acquire an ownership guess from a pathname.
 */
const val P6K_CHATGPT_ROOT_CONVERSATIONS_ENTRY = "conversations.json"
const val P6K_CHATGPT_ZIP_FORMAT_VERSION = "openai-chatgpt-conversations-json/v1"
const val P6K_CHATGPT_NUMBERED_ZIP_FORMAT_VERSION = "openai-chatgpt-numbered-conversations-json/v1"
const val P6K_CLAUDE_ZIP_FORMAT_VERSION = "anthropic-claude-conversations-json/v1"
const val P6K_CHATGPT_ZIP_MAX_CONVERSATIONS = 1_000

enum class P6KZipTaskStatus { WAITING_FORMAT_EVIDENCE, PARSING, AWAITING_CONFIRMATION, PARTIALLY_COMPLETED, COMPLETED, FAILED, CANCELLED }
enum class P6KZipItemStatus { PENDING_CONFIRMATION, CONFIRMED, SKIPPED, FAILED }
enum class P6KZipCandidateFailure { UNKNOWN_MANIFEST_SCHEMA, MISSING_CONVERSATIONS_JSON, CHATGPT_CONVERSATIONS_NOT_STRICT, CLAUDE_CONVERSATIONS_NOT_STRICT, MISSING_PRIVATE_ARCHIVE, INTERRUPTED, NOT_ZIP, TOO_LARGE, PRIVATE_COPY_FAILED, INVENTORY_REJECTED, CONFLICT_REIMPORT, COMMIT_FAILED }
/** A ZIP asset remains rejected until the user explicitly associates this exact candidate with one imported message. */
enum class P6KZipAssetRole { UNMAPPED_REJECTED, SOURCE_MAPPED, MANUAL_LINKED, MANUAL_LINK_FAILED }
enum class P6KZipAssetRecoveryState { PENDING, INDEXING, MAPPING, LINKING, COMPLETED, PARTIAL, FAILED }
enum class P6KZipAssetRecoveryFailureKind { MISSING_PRIVATE_ARCHIVE, INDEX_REJECTED, MAPPING_REJECTED, LINKING_FAILED, INTERRUPTED }

/** Content-free durable progress for one ZIP task's attachment recovery. */
data class P6KZipAssetRecoveryJob(
    val taskId: P6KZipTaskId,
    val state: P6KZipAssetRecoveryState,
    val totalOccurrences: Int = 0,
    val linkedOccurrences: Int = 0,
    val totalConversations: Int = 0,
    val processedConversations: Int = 0,
    val failedConversations: Int = 0,
    val uniqueAssets: Int = 0,
    val missingEntries: Int = 0,
    val unattributedCandidates: Int = 0,
    val sourceReferenceRecords: Int = 0,
    val fallbackNamedAssets: Int = 0,
    val inferredGeneratedImages: Int = 0,
    val originLinkedLibraryImages: Int = 0,
    val inferredLibraryImages: Int = 0,
    val lastFailureKind: P6KZipAssetRecoveryFailureKind? = null,
    val lastFailureAtMs: Long? = null,
    val indexVersion: Int = P6K_ZIP_ASSET_MAPPING_INDEX_VERSION,
    val updatedAtMs: Long,
)

const val P6K_ZIP_ASSET_MAPPING_INDEX_VERSION = 5

interface P6KZipAssetRecoveryJobRepository {
    fun save(job: P6KZipAssetRecoveryJob): P6KZipAssetRecoveryJob
    fun find(taskId: P6KZipTaskId): P6KZipAssetRecoveryJob?
    fun list(): List<P6KZipAssetRecoveryJob>
    fun resumable(): List<P6KZipAssetRecoveryJob>
    fun delete(taskId: P6KZipTaskId)
}

interface P6KZipAssetRecoveryScheduler {
    fun enqueue(taskId: P6KZipTaskId)
    fun resumePending()
    fun cancel(taskId: P6KZipTaskId)
}

@JvmInline value class P6KZipTaskId(val value: String) { companion object { fun new() = P6KZipTaskId(UUID.randomUUID().toString()) } }
@JvmInline value class P6KZipItemId(val value: String) { companion object { fun new() = P6KZipItemId(UUID.randomUUID().toString()) } }
data class P6KZipAssetCandidate(
    val entryName: String,
    val sha256: String,
    val byteCount: Long,
    val mimeType: String,
    val role: P6KZipAssetRole = P6KZipAssetRole.UNMAPPED_REJECTED,
    val sourceConversationId: String? = null,
    val sourceMessageId: String? = null,
    val linkedConversationId: String? = null,
    val linkedMessageId: String? = null,
    val attachmentId: String? = null,
    val failure: String? = null,
)

/**
 * Official ChatGPT ZIP attachment ownership. Inferred library image ownership stays on the
 * current path. Other branches can restore assets with an explicit official pointer.
 */
data class P6KZipSourceMessageAssets(
    val sourceMessageId: String,
    val parentSourceMessageId: String?,
    val role: MessageRole,
    val createdAt: Instant,
    val hasSafeText: Boolean,
    val entryNames: List<String>,
    val sourceReferenceRecords: Int = entryNames.size,
)

data class P6KZipSourceConversationAssets(
    val sourceConversationId: String,
    val currentPath: List<P6KZipSourceMessageAssets>,
    val otherBranchMessages: List<P6KZipSourceMessageAssets> = emptyList(),
) {
    val messages: List<P6KZipSourceMessageAssets> get() = currentPath + otherBranchMessages
}

data class P6KZipMappedAsset(
    val candidate: P6KZipAssetCandidate,
    val displayName: String,
)

data class P6KZipAssetMapping(
    val conversations: List<P6KZipSourceConversationAssets>,
    val assets: Map<String, P6KZipMappedAsset>,
    val fallbackNamedEntries: Set<String> = emptySet(),
    /** library_files has no direct message IDs for these image-gen originals. Each entry is
     * attached to a bounded assistant record by the deterministic rule documented by the mapper. */
    val inferredGeneratedImageEntries: Set<String> = emptySet(),
    /** Non-generation library images carrying OpenAI's exact origin thread metadata. */
    val originLinkedLibraryImageEntries: Set<String> = emptySet(),
    /** Library images without origin IDs, linked only when one conversation wins a bounded window. */
    val inferredLibraryImageEntries: Set<String> = emptySet(),
)

data class P6KZipMappedAssetLinkSummary(
    val linkedAssetCount: Int,
    val createdMessageCount: Int,
    val unresolvedAssetCount: Int,
    val failedConversationCount: Int = 0,
)

/** Room is the only owner allowed to make an official source mapping visible in Message Tree. */
interface P6KZipMappedAssetLinkOwner {
    fun reconcile(
        task: P6KZipImportTask,
        mapping: P6KZipAssetMapping,
        privateAssets: Map<String, AttachmentReference>,
        at: Instant,
    ): P6KZipMappedAssetLinkSummary

    /** The Room implementation checkpoints each completed conversation in the same transaction. */
    fun reconcileResumable(
        task: P6KZipImportTask,
        mapping: P6KZipAssetMapping,
        privateAssets: Map<String, AttachmentReference>,
        job: P6KZipAssetRecoveryJob,
        at: Instant,
    ): P6KZipMappedAssetLinkSummary = reconcile(task, mapping, privateAssets, at)
}

sealed interface P6KZipAssetMappingResult {
    data class Mapped(val value: P6KZipAssetMapping) : P6KZipAssetMappingResult
    data object Rejected : P6KZipAssetMappingResult
}

/** Settings receives no message body: only a user-pickable imported-message target. */
data class P6KZipManualLinkTarget(
    val conversationId: ConversationId,
    val messageId: MessageNodeId,
    val conversationTitle: String,
    val messageOrdinal: Int,
    val role: MessageRole,
    val createdAt: Instant,
)

sealed interface P6KZipManualAssetLinkResult { data object Linked : P6KZipManualAssetLinkResult; data object Replayed : P6KZipManualAssetLinkResult; data object Conflict : P6KZipManualAssetLinkResult; data object Failed : P6KZipManualAssetLinkResult }
interface P6KZipManualAssetLinkOwner {
    fun link(task: P6KZipImportTask, asset: P6KZipAssetCandidate, target: P6KZipManualLinkTarget, attachment: AttachmentReference, at: Instant): P6KZipManualAssetLinkResult
    fun revokeBatch(task: P6KZipImportTask, at: Instant): Boolean
}
/** Recovery-safe profile task status only; values belong to the native settings owner, never this queue. */
data class P6KImportedProfileCandidate(
    val status: String = "NO_SAFE_PROFILE_FIELDS",
    val mappedFieldCount: Int = 0,
    /** Present only while the strict ZIP mapper hands the safe value to the native settings owner.
     * The P6-K task journal persists status/count only. */
    val personalization: ThirdPartyProfilePersonalization? = null,
)
data class P6KZipImportItem(val id: P6KZipItemId, val ordinal: Int, val candidate: ChatGptImportCandidate?, val status: P6KZipItemStatus = P6KZipItemStatus.PENDING_CONFIRMATION, val failure: String? = null, val conversationId: ConversationId? = null)
data class P6KZipImportTask(
    val id: P6KZipTaskId,
    val provider: ThirdPartyZipProvider,
    val displayName: String,
    val byteCount: Long,
    val packageHash: String,
    val status: P6KZipTaskStatus,
    val failure: P6KZipCandidateFailure? = null,
    val formatVersion: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
    val items: List<P6KZipImportItem> = emptyList(),
    val assets: List<P6KZipAssetCandidate> = emptyList(),
    val profile: P6KImportedProfileCandidate = P6KImportedProfileCandidate(),
    val receipt: P6KImportBatchReceipt? = null,
)

data class P6KImportBatchReceipt(
    val status: String,
    val importedNewConversations: Int,
    val importedNewMessages: Int,
    val importedNewAttachments: Int,
    val reusedAssetBytes: Long,
    val skippedExisting: Int,
    val skippedUserDeleted: Int,
    val identityConflicts: Int,
    val failed: Int,
)

interface P6KZipImportTaskRepository {
    fun save(task: P6KZipImportTask): P6KZipImportTask
    fun find(id: P6KZipTaskId): P6KZipImportTask?
    fun list(): List<P6KZipImportTask>
    fun delete(id: P6KZipTaskId)
}

sealed interface P6KZipCommitResult {
    data class Created(val conversationId: ConversationId) : P6KZipCommitResult
    data class Replayed(val conversationId: ConversationId) : P6KZipCommitResult
    data class Merged(val conversationId: ConversationId, val appendedMessageCount: Int) : P6KZipCommitResult
    data object SkippedUserDeleted : P6KZipCommitResult
    data object ConflictReimport : P6KZipCommitResult
    data object Failed : P6KZipCommitResult
}
interface P6KZipImportCommitStore {
    fun confirm(task: P6KZipImportTask, item: P6KZipImportItem, importedAt: Instant): P6KZipCommitResult
    fun skip(task: P6KZipImportTask, item: P6KZipImportItem, at: Instant): Boolean
    fun deleteBatch(task: P6KZipImportTask, at: Instant): Boolean
}

/** K6's only profile/settings write path.  It owns canonical values, receipt/provenance,
 * idempotency/conflict handling and batch revoke; ZIP adapters only supply the bounded IR. */
sealed interface P6KProfileCommitResult { data object Committed : P6KProfileCommitResult; data object Replayed : P6KProfileCommitResult; data object Conflict : P6KProfileCommitResult; data object Failed : P6KProfileCommitResult }
interface P6KProfilePersonalizationSettingsOwner {
    fun commit(task: P6KZipImportTask, value: ThirdPartyProfilePersonalization, at: Instant): P6KProfileCommitResult
    fun revokeBatch(task: P6KZipImportTask, at: Instant): Boolean
    fun read(): ThirdPartyProfilePersonalization?
}

/** K2 owns explicit per-item decisions only; no candidate can reach Conversation before this call. */
class ManageP6KChatGptZipImportUseCase(
    private val tasks: P6KZipImportTaskRepository,
    private val commits: P6KZipImportCommitStore,
    private val clock: java.time.Clock,
) {
    /** User's explicit ZIP selection is the import command; this only runs the already strict, local transaction per item. */
    fun importAll(taskId: P6KZipTaskId): P6KZipImportTask {
        var task = requireNotNull(tasks.find(taskId))
        if (task.provider !in setOf(ThirdPartyZipProvider.CHATGPT, ThirdPartyZipProvider.CLAUDE) || task.status !in setOf(P6KZipTaskStatus.AWAITING_CONFIRMATION, P6KZipTaskStatus.PARTIALLY_COMPLETED)) return task
        task.items.filter { it.status == P6KZipItemStatus.PENDING_CONFIRMATION && it.candidate != null }.forEach { item ->
            commits.confirm(task, item, clock.instant())
            task = requireNotNull(tasks.find(taskId))
        }
        return task
    }
    fun confirm(taskId: P6KZipTaskId, itemId: P6KZipItemId): P6KZipImportTask {
        val task = requireNotNull(tasks.find(taskId)); val item = task.items.firstOrNull { it.id == itemId } ?: error("missing P6-K ZIP item")
        if (task.provider != ThirdPartyZipProvider.CHATGPT || task.status !in setOf(P6KZipTaskStatus.AWAITING_CONFIRMATION, P6KZipTaskStatus.PARTIALLY_COMPLETED) || item.status != P6KZipItemStatus.PENDING_CONFIRMATION || item.candidate == null) return task
        commits.confirm(task, item, clock.instant())
        return requireNotNull(tasks.find(taskId))
    }
    fun skip(taskId: P6KZipTaskId, itemId: P6KZipItemId): P6KZipImportTask {
        val task = requireNotNull(tasks.find(taskId)); val item = task.items.firstOrNull { it.id == itemId } ?: error("missing P6-K ZIP item")
        if (task.provider != ThirdPartyZipProvider.CHATGPT || task.status !in setOf(P6KZipTaskStatus.AWAITING_CONFIRMATION, P6KZipTaskStatus.PARTIALLY_COMPLETED) || item.status != P6KZipItemStatus.PENDING_CONFIRMATION) return task
        commits.skip(task, item, clock.instant())
        return requireNotNull(tasks.find(taskId))
    }
    fun deleteBatch(taskId: P6KZipTaskId): Boolean {
        val task = requireNotNull(tasks.find(taskId))
        return commits.deleteBatch(task, clock.instant())
    }
}

sealed interface P6KChatGptZipMappingResult {
    data class Mapped(val formatVersion: String, val items: List<P6KZipImportItem>, val assets: List<P6KZipAssetCandidate>, val profile: P6KImportedProfileCandidate = P6KImportedProfileCandidate()) : P6KChatGptZipMappingResult
    data class Waiting(val failure: P6KZipCandidateFailure) : P6KChatGptZipMappingResult
    data class Rejected(val failure: P6KZipCandidateFailure) : P6KChatGptZipMappingResult
}

/**
 * Reads OpenAI's explicit attachment ownership fields first. Historical image-gen originals are
 * additionally recoverable only when library_files supplies generation provenance and the bounded,
 * deterministic timestamp rule below resolves one exported message; all other loose entries stay
 * unmapped.
 */
class P6KChatGptZipAssetMapper {
    fun map(archive: File, candidates: List<P6KZipAssetCandidate>): P6KZipAssetMappingResult = try {
        ZipFile(archive).use { zip -> map(zip, candidates) }
    } catch (_: Exception) {
        P6KZipAssetMappingResult.Rejected
    }

    fun map(zip: ZipFile, candidates: List<P6KZipAssetCandidate>): P6KZipAssetMappingResult = try {
        val candidateByEntry = candidates.associateBy(P6KZipAssetCandidate::entryName)
        val libraryImages = readLibraryImages(zip, candidateByEntry)
        val names = readDisplayNames(zip) + libraryImages.associate { it.entryName to it.displayName }
        val ownership = linkedMapOf<String, Pair<String, String>>()
        val entryNames = zip.entries().asSequence()
            .filter { !it.isDirectory && P6K_CHATGPT_NUMBERED_CONVERSATIONS.matches(it.name) }
            .map { it.name }
            .sorted()
            .toList()
        val parsed = buildList {
            ChatGptZipShards(zip, entryNames).forEachConversation { conversation ->
                if (conversation != null) add(parseConversationAssets(listOf(conversation), candidateByEntry, ownership))
            }
        }
        val sourceMessages = parsed.flatMap(ParsedConversationAssets::sourceMessages)
        val visibleCurrentMessageKeys = parsed
            .flatMap(ParsedConversationAssets::conversations)
            .flatMap { conversation ->
                conversation.currentPath.map { message -> conversation.sourceConversationId to message.sourceMessageId }
            }
            .toSet()
        val visibleCurrentMessages = sourceMessages.filter { message ->
            message.onCurrentPath && message.conversationId to message.messageId in visibleCurrentMessageKeys
        }
        val unownedLibraryImages = libraryImages.filter { it.entryName !in ownership }
        val originTargets = unownedLibraryImages.filterNot { it.isGenerated }.mapNotNull { image ->
            originLibraryImageTarget(image, sourceMessages, visibleCurrentMessages)?.let { target -> image.entryName to target }
        }.toMap()
        val generatedTargets = unownedLibraryImages
            .filter { it.isGenerated }
            .mapNotNull { image ->
            generatedImageTarget(image, sourceMessages, visibleCurrentMessageKeys)?.let { target -> image.entryName to target }
        }.toMap()
        val anonymousTargets = unownedLibraryImages
            .filter { !it.isGenerated && it.originConversationId == null && it.entryName !in originTargets }
            .mapNotNull { image ->
                anonymousLibraryImageTarget(image, visibleCurrentMessages)?.let { target -> image.entryName to target }
            }.toMap()
        val libraryTargets = originTargets + generatedTargets + anonymousTargets
        val generatedByMessage = libraryTargets.entries.groupBy(
            keySelector = { (_, target) -> target.conversationId to target.messageId },
            valueTransform = Map.Entry<String, SourceMessageIndex>::key,
        )
        val syntheticGeneratedByConversation = generatedTargets.values
            .filter { it.syntheticParentMessageId != null }
            .groupBy(SourceMessageIndex::conversationId)
        val conversations = parsed.flatMap(ParsedConversationAssets::conversations).map { conversation ->
            val syntheticByParent = syntheticGeneratedByConversation[conversation.sourceConversationId].orEmpty()
                .distinctBy(SourceMessageIndex::messageId)
                .groupBy { requireNotNull(it.syntheticParentMessageId) }
            conversation.copy(currentPath = conversation.currentPath.flatMap { message ->
                val generated = generatedByMessage[conversation.sourceConversationId to message.sourceMessageId].orEmpty()
                val restored = if (generated.isEmpty()) message else message.copy(
                    entryNames = (message.entryNames + generated).distinct(),
                    sourceReferenceRecords = message.sourceReferenceRecords + generated.distinct().size,
                )
                listOf(restored) + syntheticByParent[message.sourceMessageId].orEmpty().map { synthetic ->
                    val syntheticEntries = generatedByMessage[synthetic.conversationId to synthetic.messageId].orEmpty().distinct()
                    P6KZipSourceMessageAssets(
                        sourceMessageId = synthetic.messageId,
                        parentSourceMessageId = message.sourceMessageId,
                        role = MessageRole.ASSISTANT,
                        createdAt = synthetic.createdAt,
                        hasSafeText = false,
                        entryNames = syntheticEntries,
                        sourceReferenceRecords = syntheticEntries.size,
                    )
                }
            })
        }
        libraryTargets.forEach { (entryName, target) ->
            ownership.putIfAbsent(entryName, target.conversationId to target.messageId)
        }
        val fallbackNamedEntries = ownership.keys.filterTo(linkedSetOf()) { entryName ->
            normalizedDisplayName(names[entryName]) == null
        }
        val assets = ownership.mapValues { (entryName, owner) ->
            val candidate = requireNotNull(candidateByEntry[entryName])
            val displayName = safeDisplayName(names[entryName], entryName, candidate.mimeType)
            val mimeType = inferMime(displayName, candidate.mimeType) {
                zip.getInputStream(requireNotNull(zip.getEntry(entryName))).use { it.readPrefix(64) }
            }
            P6KZipMappedAsset(
                candidate.copy(mimeType = mimeType, sourceConversationId = owner.first, sourceMessageId = owner.second),
                displayName,
            )
        }
        P6KZipAssetMappingResult.Mapped(
            P6KZipAssetMapping(
                conversations, assets, fallbackNamedEntries, generatedTargets.keys,
                originTargets.keys, anonymousTargets.keys,
            ),
        )
    } catch (_: Exception) {
        P6KZipAssetMappingResult.Rejected
    }

    private fun readDisplayNames(zip: ZipFile): Map<String, String> {
        val entry = zip.getEntry(ASSET_NAMES_ENTRY) ?: return emptyMap()
        val root = StrictJsonDocument.parseUtf8(
            zip.getInputStream(entry).use { it.readBounded(ASSET_NAMES_MAX_BYTES) },
            maxDepth = 4,
            maxStringCodePoints = 512,
        ) as? StrictJsonValue.Obj ?: return emptyMap()
        return root.fields.mapNotNull { (entryName, value) ->
            val displayName = (value as? StrictJsonValue.Str)?.value ?: return@mapNotNull null
            entryName.takeIf(::safeEntryName)?.let { it to displayName }
        }.toMap()
    }

    private data class LibraryImageFile(
        val entryName: String,
        val displayName: String,
        val createdAt: Instant,
        val isGenerated: Boolean,
        val originConversationId: String?,
        val originMessageId: String?,
    )

    private data class SourceMessageIndex(
        val conversationId: String,
        val messageId: String,
        val createdAt: Instant,
        val role: MessageRole,
        val contentType: String?,
        val onCurrentPath: Boolean,
        val syntheticParentMessageId: String? = null,
    )

    private data class ParsedConversationAssets(
        val conversations: List<P6KZipSourceConversationAssets>,
        val sourceMessages: List<SourceMessageIndex>,
    )

    /** OpenAI exports image-gen originals in library_files with generation provenance but leaves
     * initiating_conversation_id/origination_message_id empty. The file creation time follows the
     * current-path assistant reasoning record in this registered export. Every fallback remains
     * assistant-owned: a nearby user prompt can identify timing, but can never own generated output. */
    private fun readLibraryImages(
        zip: ZipFile,
        candidates: Map<String, P6KZipAssetCandidate>,
    ): List<LibraryImageFile> {
        val entry = zip.getEntry(LIBRARY_FILES_ENTRY) ?: return emptyList()
        val root = StrictJsonDocument.parseUtf8(
            zip.getInputStream(entry).use { it.readBounded(LIBRARY_FILES_MAX_BYTES) },
            maxDepth = 12,
            maxStringCodePoints = 512,
        ) as? StrictJsonValue.Arr ?: return emptyList()
        return root.values.mapNotNull { value ->
            val row = value as? StrictJsonValue.Obj ?: return@mapNotNull null
            val fileId = row.string("file_id") ?: return@mapNotNull null
            val entryName = listOf(fileId, "$fileId.dat").firstOrNull(candidates::containsKey) ?: return@mapNotNull null
            val displayName = normalizedDisplayName(row.string("file_name")) ?: return@mapNotNull null
            val createdAt = row.isoInstant("created_at") ?: return@mapNotNull null
            val declaredMime = row.string("mime_type").orEmpty()
            val isGenerated = !row.string("image_gen_generation_id").isNullOrBlank()
            val isImage = isGenerated || declaredMime.startsWith("image/") || zip.getInputStream(
                requireNotNull(zip.getEntry(entryName)),
            ).use { input ->
                val prefix = input.readPrefix(8)
                prefix.hasPrefix(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47)) ||
                    prefix.hasPrefix(byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte()))
            }
            if (!isImage) return@mapNotNull null
            LibraryImageFile(
                entryName = entryName,
                displayName = displayName,
                createdAt = createdAt,
                isGenerated = isGenerated,
                originConversationId = row.string("origination_thread_id")?.takeIf(::safeSourceId),
                originMessageId = row.string("origination_message_id")?.takeIf(::safeSourceId),
            )
        }.distinctBy(LibraryImageFile::entryName)
    }

    private fun originLibraryImageTarget(
        image: LibraryImageFile,
        messages: List<SourceMessageIndex>,
        visibleCurrentMessages: List<SourceMessageIndex>,
    ): SourceMessageIndex? {
        val conversationId = image.originConversationId ?: return null
        val visibleInConversation = visibleCurrentMessages.filter { it.conversationId == conversationId }
        if (visibleInConversation.isEmpty()) return null
        image.originMessageId?.let { messageId ->
            visibleInConversation.firstOrNull { it.messageId == messageId }?.let { return it }
        }
        val exactSourceTime = image.originMessageId?.let { messageId ->
            messages.firstOrNull { it.conversationId == conversationId && it.messageId == messageId }?.createdAt
        }
        val targetTime = exactSourceTime ?: image.createdAt
        return visibleInConversation.minByOrNull { message ->
            kotlin.math.abs(message.createdAt.toEpochMilli() - targetTime.toEpochMilli())
        }
    }

    private fun anonymousLibraryImageTarget(
        image: LibraryImageFile,
        visibleCurrentMessages: List<SourceMessageIndex>,
    ): SourceMessageIndex? {
        val nearestByConversation = visibleCurrentMessages.groupBy(SourceMessageIndex::conversationId)
            .mapNotNull { (_, messages) ->
                messages.minByOrNull { message ->
                    kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli())
                }
            }
            .sortedBy { message -> kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli()) }
        val best = nearestByConversation.firstOrNull() ?: return null
        val bestDistance = kotlin.math.abs(best.createdAt.toEpochMilli() - image.createdAt.toEpochMilli())
        if (bestDistance > LIBRARY_IMAGE_NEAREST_WINDOW_MS) return null
        val secondDistance = nearestByConversation.getOrNull(1)?.let { message ->
            kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli())
        }
        if (secondDistance != null && secondDistance < bestDistance * LIBRARY_IMAGE_MIN_CONFIDENCE_RATIO) return null
        return best
    }

    private fun generatedImageTarget(
        image: LibraryImageFile,
        messages: List<SourceMessageIndex>,
        visibleCurrentMessageKeys: Set<Pair<String, String>>,
    ): SourceMessageIndex? {
        val current = messages.filter { message ->
            message.onCurrentPath && message.conversationId to message.messageId in visibleCurrentMessageKeys
        }
        val currentAssistants = current.filter { it.role == MessageRole.ASSISTANT }
        fun assistantOwned(anchor: SourceMessageIndex): SourceMessageIndex {
            if (anchor.role == MessageRole.ASSISTANT) return anchor
            currentAssistants
                .filter { assistant ->
                    assistant.conversationId == anchor.conversationId &&
                        !assistant.createdAt.isBefore(anchor.createdAt)
                }
                .minByOrNull { assistant -> kotlin.math.abs(assistant.createdAt.toEpochMilli() - image.createdAt.toEpochMilli()) }
                ?.let { return it }
            val stableId = "nanfeng-generated:${("${anchor.conversationId}|${anchor.messageId}").toByteArray().sha256().take(40)}"
            return SourceMessageIndex(
                anchor.conversationId,
                stableId,
                image.createdAt,
                MessageRole.ASSISTANT,
                "generated_image_group",
                true,
                anchor.messageId,
            )
        }
        fun preceding(role: MessageRole, contentType: String? = null): SourceMessageIndex? = current
            .asSequence()
            .filter { it.role == role && (contentType == null || it.contentType == contentType) }
            .filter { message -> java.time.Duration.between(message.createdAt, image.createdAt).toMillis() in 0..GENERATED_IMAGE_PRECEDING_WINDOW_MS }
            .maxByOrNull(SourceMessageIndex::createdAt)
        val precedingUser = preceding(MessageRole.USER)
        val precedingReasoning = preceding(MessageRole.ASSISTANT, "reasoning_recap")
        val precedingAssistant = precedingReasoning ?: preceding(MessageRole.ASSISTANT)
        if (precedingUser != null && (precedingAssistant == null || precedingUser.createdAt.isAfter(precedingAssistant.createdAt))) {
            return assistantOwned(precedingUser)
        }
        precedingAssistant?.let { return it }
        current.minByOrNull { message -> kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli()) }
            ?.takeIf { message -> kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli()) <= GENERATED_IMAGE_NEAREST_WINDOW_MS }
            ?.let { nearest -> return assistantOwned(nearest) }
        val nearestBranch = messages.minByOrNull { message -> kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli()) }
            ?.takeIf { message -> kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli()) <= GENERATED_IMAGE_NEAREST_WINDOW_MS }
            ?: return null
        val currentCounterpart = current.filter { it.conversationId == nearestBranch.conversationId }
            .minByOrNull { message -> kotlin.math.abs(message.createdAt.toEpochMilli() - image.createdAt.toEpochMilli()) }
            ?: return null
        return assistantOwned(currentCounterpart)
    }

    private fun parseConversationAssets(
        conversationsJson: List<StrictJsonValue>,
        candidates: Map<String, P6KZipAssetCandidate>,
        ownership: MutableMap<String, Pair<String, String>>,
    ): ParsedConversationAssets {
        val indexedMessages = mutableListOf<SourceMessageIndex>()
        val conversations = conversationsJson.mapNotNull { raw ->
            val conversation = raw as? StrictJsonValue.Obj ?: return@mapNotNull null
            val conversationId = conversation.string("id") ?: conversation.string("conversation_id") ?: return@mapNotNull null
            if (!safeSourceId(conversationId)) return@mapNotNull null
            val fallbackTime = conversation.timestamp("create_time") ?: Instant.EPOCH
            val mapping = conversation.obj("mapping") ?: return@mapNotNull null
            val path = mutableListOf<Pair<String, StrictJsonValue.Obj>>()
            val seen = mutableSetOf<String>()
            var sourceId: String? = conversation.string("current_node") ?: return@mapNotNull null
            while (sourceId != null && seen.add(sourceId)) {
                val node = mapping.fields[sourceId] as? StrictJsonValue.Obj ?: break
                path += sourceId to node
                sourceId = node.string("parent")
            }
            val currentPathIds = path.mapTo(mutableSetOf(), Pair<String, StrictJsonValue.Obj>::first)
            mapping.fields.forEach { (messageId, rawNode) ->
                if (!safeSourceId(messageId)) return@forEach
                val message = (rawNode as? StrictJsonValue.Obj)?.obj("message") ?: return@forEach
                val role = when (message.obj("author")?.string("role")) {
                    "user" -> MessageRole.USER; "assistant" -> MessageRole.ASSISTANT; "tool" -> MessageRole.TOOL; else -> return@forEach
                }
                indexedMessages += SourceMessageIndex(
                    conversationId, messageId, message.timestamp("create_time") ?: fallbackTime,
                    role, message.obj("content")?.string("content_type"), messageId in currentPathIds,
                )
            }
            fun visibleSourceMessage(messageId: String, node: StrictJsonValue.Obj, onCurrentPath: Boolean): P6KZipSourceMessageAssets? {
                if (!safeSourceId(messageId)) return null
                val message = node.obj("message") ?: return null
                val role = when (message.obj("author")?.string("role")) {
                    "user" -> MessageRole.USER
                    "assistant" -> MessageRole.ASSISTANT
                    "tool" -> MessageRole.TOOL
                    else -> return null
                }
                val metadata = message.obj("metadata")
                val content = message.obj("content")
                if (!onCurrentPath && (
                    metadata?.fields?.get("is_visually_hidden_from_conversation") == StrictJsonValue.Bool(true) ||
                        content?.string("content_type") in setOf("thoughts", "reasoning_recap")
                    )
                ) return null
                val parts = content?.array("parts").orEmpty()
                val hasText = parts.any { part ->
                    (part as? StrictJsonValue.Str)?.value?.isNotBlank() == true ||
                        (part as? StrictJsonValue.Obj)?.takeIf { it.string("content_type") == "audio_transcription" }
                            ?.string("text")?.isNotBlank() == true
                }
                val metadataPointers = metadata?.array("attachments").orEmpty().mapNotNull { value ->
                    val attachment = value as? StrictJsonValue.Obj ?: return@mapNotNull null
                    attachment.string("id") ?: attachment.string("name").takeIf { onCurrentPath }
                }
                val contentPointers = parts.filterIsInstance<StrictJsonValue.Obj>().flatMap { part ->
                    listOfNotNull(part.string("asset_pointer"), part.obj("audio_asset_pointer")?.string("asset_pointer"))
                }
                val metadataEntries = metadataPointers.mapNotNull(::entryNameForPointer)
                val contentEntries = contentPointers.mapNotNull(::entryNameForPointer)
                // metadata.attachments is the export's attachment inventory. A content pointer
                // can corroborate it or add an entry that is actually present, but a dangling
                // content-only pointer is not promoted into a fabricated missing attachment.
                val contentOnlyPresent = contentEntries.filter { it !in metadataEntries && candidates.containsKey(it) }
                val entryNames = (metadataEntries + contentOnlyPresent).distinct()
                val sourceReferenceRecords = metadataEntries.size + contentOnlyPresent.distinct().size
                entryNames.filter(candidates::containsKey).forEach { entryName ->
                    val owner = conversationId to messageId
                    // Official exports can reference the same file ID from more than one message.
                    // Keep one deterministic metadata owner while retaining every exact
                    // source occurrence, allowing the normal renderer to show the shared asset in
                    // each message without cloning its bytes or guessing ownership.
                    ownership.putIfAbsent(entryName, owner)
                }
                if (!hasText && entryNames.isEmpty()) return null
                return P6KZipSourceMessageAssets(
                    messageId, node.string("parent"), role,
                    message.timestamp("create_time") ?: fallbackTime,
                    hasText, entryNames, sourceReferenceRecords,
                )
            }
            val messages = path.asReversed().mapNotNull { (id, node) -> visibleSourceMessage(id, node, true) }
            val nodes = mapping.fields.mapNotNull { (id, value) ->
                (value as? StrictJsonValue.Obj)?.let { id to it }
            }.toMap()
            val children = nodes.entries.groupBy { it.value.string("parent") }
            val otherBranches = buildList {
                val remaining = ArrayDeque(children[null].orEmpty())
                val visited = mutableSetOf<String>()
                val rendered = messages.mapTo(mutableSetOf(), P6KZipSourceMessageAssets::sourceMessageId)
                while (remaining.isNotEmpty()) {
                    val (id, node) = remaining.removeFirst()
                    if (!visited.add(id)) continue
                    remaining.addAll(children[id].orEmpty())
                    if (id in currentPathIds) continue
                    val message = visibleSourceMessage(id, node, false) ?: continue
                    var parent = message.parentSourceMessageId
                    while (parent != null && parent !in rendered) parent = nodes[parent]?.string("parent")
                    add(message.copy(parentSourceMessageId = parent))
                    rendered.add(id)
                }
            }
            P6KZipSourceConversationAssets(conversationId, messages, otherBranches)
        }
        return ParsedConversationAssets(conversations, indexedMessages)
    }

    private fun entryNameForPointer(pointer: String): String? {
        val id = pointer.removePrefix("file-service://").removePrefix("sediment://").removeSuffix(".dat")
        return "$id.dat".takeIf(::safeEntryName)
    }

    private fun StrictJsonValue.Obj.string(key: String) = (fields[key] as? StrictJsonValue.Str)?.value
    private fun StrictJsonValue.Obj.obj(key: String) = fields[key] as? StrictJsonValue.Obj
    private fun StrictJsonValue.Obj.array(key: String) = (fields[key] as? StrictJsonValue.Arr)?.values.orEmpty()
    private fun StrictJsonValue.Obj.timestamp(key: String): Instant? = when (val value = fields[key]) {
        is StrictJsonValue.Num -> value.lexical.toDoubleOrNull()
        is StrictJsonValue.Str -> value.value.toDoubleOrNull()
        else -> null
    }?.takeIf { it.isFinite() && it >= 0.0 }?.let { Instant.ofEpochMilli((it * 1000.0).toLong()) }

    private fun StrictJsonValue.Obj.isoInstant(key: String): Instant? = string(key)?.let { value ->
        runCatching { Instant.parse(value) }.getOrNull()
    }

    private fun safeDisplayName(value: String?, entryName: String, mimeType: String): String {
        val safe = normalizedDisplayName(value).orEmpty()
        return safe.ifBlank { "ChatGPT 导入附件-${entryName.removeSuffix(".dat").takeLast(12)}${extensionFor(mimeType)}" }
    }

    private fun normalizedDisplayName(value: String?): String? = value.orEmpty()
        .substringAfterLast('/').substringAfterLast('\\')
        .filterNot(Char::isISOControl).trim().take(160).takeIf(String::isNotBlank)

    private fun inferMime(displayName: String, candidateMimeType: String, header: () -> ByteArray): String {
        val named = when (displayName.substringAfterLast('.', "").lowercase()) {
            "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"
            "mp4" -> "video/mp4"; "mp3" -> "audio/mpeg"; "wav" -> "audio/wav"; "m4a" -> "audio/mp4"
            "pdf" -> "application/pdf"; "md", "markdown" -> "text/markdown"; "txt" -> "text/plain"
            "json" -> "application/json"; "csv" -> "text/csv"; "docx" -> DOCX_MIME; "zip" -> "application/zip"
            else -> null
        }
        if (named != null) return named
        if (candidateMimeType != "application/octet-stream") return candidateMimeType
        val bytes = header()
        return when {
            bytes.hasPrefix(byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)) -> "image/png"
            bytes.size >= 3 && bytes[0] == 0xff.toByte() && bytes[1] == 0xd8.toByte() && bytes[2] == 0xff.toByte() -> "image/jpeg"
            bytes.size >= 12 && String(bytes, 4, 4, Charsets.US_ASCII) == "ftyp" -> "video/mp4"
            bytes.size >= 5 && String(bytes, 0, 5, Charsets.US_ASCII) == "%PDF-" -> "application/pdf"
            else -> "application/octet-stream"
        }
    }

    private fun ByteArray.hasPrefix(prefix: ByteArray) = size >= prefix.size && copyOfRange(0, prefix.size).contentEquals(prefix)
    private fun extensionFor(mimeType: String) = when (mimeType) {
        "image/jpeg" -> ".jpg"; "image/png" -> ".png"; "video/mp4" -> ".mp4"
        "audio/mpeg" -> ".mp3"; "application/pdf" -> ".pdf"; else -> ".dat"
    }
    private fun safeEntryName(value: String) = value.matches(Regex("[A-Za-z0-9._-]{1,240}"))
    private fun safeSourceId(value: String) = value.matches(Regex("[A-Za-z0-9._:-]{1,200}"))

    private companion object {
        const val ASSET_NAMES_ENTRY = "conversation_asset_file_names.json"
        const val ASSET_NAMES_MAX_BYTES = 2L * 1024L * 1024L
        const val LIBRARY_FILES_ENTRY = "library_files.json"
        const val LIBRARY_FILES_MAX_BYTES = 16L * 1024L * 1024L
        const val GENERATED_IMAGE_PRECEDING_WINDOW_MS = 60_000L
        const val GENERATED_IMAGE_NEAREST_WINDOW_MS = 30_000L
        const val LIBRARY_IMAGE_NEAREST_WINDOW_MS = 15L * 60L * 1000L
        const val LIBRARY_IMAGE_MIN_CONFIDENCE_RATIO = 2L
        const val DOCX_MIME = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    }
}

/** Streaming-only candidate mapper: it never extracts an entry, writes business data, or parses profile data. */
class P6KChatGptZipCandidateMapper(
    private val chatGptAdapter: ChatGptExportJsonAdapter = ChatGptExportJsonAdapter(),
    private val claudeAdapter: ClaudeExportJsonAdapter = ClaudeExportJsonAdapter(),
) {
    fun map(provider: ThirdPartyZipProvider, archive: File, inventory: List<ThirdPartyZipEntryMetadata>): P6KChatGptZipMappingResult {
        return when (provider) {
            ThirdPartyZipProvider.CHATGPT -> mapChatGpt(archive, inventory)
            ThirdPartyZipProvider.CLAUDE -> mapClaude(archive, inventory)
        }
    }

    private fun mapChatGpt(archive: File, inventory: List<ThirdPartyZipEntryMetadata>): P6KChatGptZipMappingResult {
        val jsonEntries = inventory.filter { it.name == P6K_CHATGPT_ROOT_CONVERSATIONS_ENTRY || P6K_CHATGPT_NUMBERED_CONVERSATIONS.matches(it.name) }
        if (jsonEntries.isEmpty()) return P6KChatGptZipMappingResult.Waiting(P6KZipCandidateFailure.MISSING_CONVERSATIONS_JSON)
        return try {
            ZipFile(archive).use { zip ->
                val items = buildList {
                    ChatGptZipShards(zip, jsonEntries.map { it.name }).forEachConversation { conversation ->
                        val ordinal = size
                        val item = chatGptAdapter.parseArchiveConversation(ordinal, conversation)
                        add(P6KZipImportItem(P6KZipItemId.new(), ordinal, item.candidate, if (item.candidate == null) P6KZipItemStatus.FAILED else P6KZipItemStatus.PENDING_CONFIRMATION, item.failure?.name))
                    }
                }
                if (items.none { it.candidate != null } || items.size > P6K_CHATGPT_ZIP_MAX_CONVERSATIONS || items.mapNotNull { it.candidate?.sourceConversationId }.distinct().size != items.count { it.candidate != null }) return P6KChatGptZipMappingResult.Rejected(P6KZipCandidateFailure.CHATGPT_CONVERSATIONS_NOT_STRICT)
                val jsonEntryNames = jsonEntries.mapTo(mutableSetOf()) { it.name }
                // Persist central-directory metadata only. Content hashing belongs to the durable
                // recovery worker after official ownership has narrowed the set of entries.
                val assets = inventory.filter { it.name !in jsonEntryNames && it.mimeType != "application/json" }.map { entry ->
                    P6KZipAssetCandidate(entry.name, "", entry.uncompressedBytes, entry.mimeType)
                }
                P6KChatGptZipMappingResult.Mapped(if (jsonEntries.singleOrNull()?.name == P6K_CHATGPT_ROOT_CONVERSATIONS_ENTRY) P6K_CHATGPT_ZIP_FORMAT_VERSION else P6K_CHATGPT_NUMBERED_ZIP_FORMAT_VERSION, items, assets, mapProfile(zip))
            }
        } catch (_: Exception) { P6KChatGptZipMappingResult.Rejected(P6KZipCandidateFailure.CHATGPT_CONVERSATIONS_NOT_STRICT) }
    }

    private fun mapClaude(archive: File, inventory: List<ThirdPartyZipEntryMetadata>): P6KChatGptZipMappingResult {
        val entry = inventory.singleOrNull { it.name == P6K_CHATGPT_ROOT_CONVERSATIONS_ENTRY }
            ?: return P6KChatGptZipMappingResult.Waiting(P6KZipCandidateFailure.MISSING_CONVERSATIONS_JSON)
        return try {
            ZipFile(archive).use { zip ->
                val parsed = claudeAdapter.parse(zip.getInputStream(requireNotNull(zip.getEntry(entry.name))).use { it.readBounded(CLAUDE_EXPORT_MAX_BYTES) })
                val items = when (parsed) {
                    is ClaudeExportParseResult.Rejected -> return P6KChatGptZipMappingResult.Rejected(P6KZipCandidateFailure.CLAUDE_CONVERSATIONS_NOT_STRICT)
                    is ClaudeExportParseResult.Parsed -> parsed.items.map { item ->
                        val candidate = item.candidate?.let { it.toP6KCandidate() }
                        P6KZipImportItem(P6KZipItemId.new(), item.ordinal, candidate, if (candidate == null) P6KZipItemStatus.FAILED else P6KZipItemStatus.PENDING_CONFIRMATION, item.failure?.name)
                    }
                }
                if (items.none { it.candidate != null }) P6KChatGptZipMappingResult.Rejected(P6KZipCandidateFailure.CLAUDE_CONVERSATIONS_NOT_STRICT)
                else P6KChatGptZipMappingResult.Mapped(P6K_CLAUDE_ZIP_FORMAT_VERSION, items, emptyList(), mapProfile(zip))
            }
        } catch (_: Exception) { P6KChatGptZipMappingResult.Rejected(P6KZipCandidateFailure.CLAUDE_CONVERSATIONS_NOT_STRICT) }
    }

    private fun mapProfile(zip: ZipFile): P6KImportedProfileCandidate {
        // Only an explicit, separately versioned sidecar is eligible.  Unknown provider JSON is
        // not a profile schema and cannot block otherwise valid conversation candidates.
        val entry = zip.getEntry("profile-personalization-v1.json") ?: return P6KImportedProfileCandidate()
        return when (val result = zip.getInputStream(entry).use { ThirdPartyProfilePersonalizationSchema.parse(it.readBounded(16L * 1024L)) }) {
            is ThirdPartyProfilePersonalizationParseResult.Mapped -> P6KImportedProfileCandidate("MAPPED_PENDING_OWNER_COMMIT", result.value.mappedFieldCount, result.value)
            ThirdPartyProfilePersonalizationParseResult.NoSafeFields -> P6KImportedProfileCandidate()
            ThirdPartyProfilePersonalizationParseResult.Rejected -> P6KImportedProfileCandidate("REJECTED_UNSAFE_PROFILE_SCHEMA", 0)
        }
    }
}

internal val P6K_CHATGPT_NUMBERED_CONVERSATIONS = Regex("^conversations(?:[-_]\\d+)?\\.json$")
internal fun ZipFile.readP6kConversationEntry(name: String): ByteArray =
    getInputStream(requireNotNull(getEntry(name))).use { it.readBounded(CHATGPT_EXPORT_MAX_BYTES) }

private fun java.io.InputStream.readBounded(limit: Long): ByteArray {
    val output = java.io.ByteArrayOutputStream(); val buffer = ByteArray(8 * 1024); var total = 0L
    while (true) { val count = read(buffer); if (count < 0) break; total += count; require(total <= limit); output.write(buffer, 0, count) }
    return output.toByteArray()
}
private fun java.io.InputStream.readPrefix(limit: Int): ByteArray {
    require(limit >= 0)
    val output = java.io.ByteArrayOutputStream(limit)
    val buffer = ByteArray(minOf(8 * 1024, maxOf(limit, 1)))
    while (output.size() < limit) {
        val count = read(buffer, 0, minOf(buffer.size, limit - output.size()))
        if (count < 0) break
        if (count == 0) continue
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
private fun java.io.InputStream.sha256Bounded(limit: Long): String {
    val digest = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(8 * 1024); var total = 0L
    while (true) { val count = read(buffer); if (count < 0) break; total += count; require(total <= limit); digest.update(buffer, 0, count) }
    return digest.digest().joinToString("") { "%02x".format(it) }
}
private fun ByteArray.sha256() = MessageDigest.getInstance("SHA-256").digest(this).joinToString("") { "%02x".format(it) }
private fun ClaudeExportCandidate.toP6KCandidate() = ChatGptImportCandidate(
    sourceConversationId, title, createdAt, updatedAt,
    messages.map { ChatGptImportMessage(it.sourceId, it.parentSourceId, it.siblingPosition, it.role, it.text, it.createdAt, null) }, contentHash,
)
