package com.nanzhufeng.ai.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.nanzhufeng.ai.domain.AiRuntimeEventId
import com.nanzhufeng.ai.domain.AiRuntimeSecurityMetadata
import com.nanzhufeng.ai.domain.AppendConversationMessageUseCase
import com.nanzhufeng.ai.domain.AppendMessageRequest
import com.nanzhufeng.ai.domain.ApplyConversationRuntimeEventUseCase
import com.nanzhufeng.ai.domain.ContentBlock
import com.nanzhufeng.ai.domain.Conversation
import com.nanzhufeng.ai.domain.ConversationSnapshot
import com.nanzhufeng.ai.domain.ConversationActionKind
import com.nanzhufeng.ai.domain.ConversationActionOrchestrator
import com.nanzhufeng.ai.domain.ConversationActionRequest
import com.nanzhufeng.ai.domain.ConversationActionIntentId
import com.nanzhufeng.ai.domain.ConversationActionResult
import com.nanzhufeng.ai.domain.ConversationAttemptLineage
import com.nanzhufeng.ai.domain.ConversationAttemptHistoryItem
import com.nanzhufeng.ai.domain.ConversationDraft
import com.nanzhufeng.ai.domain.ConversationDraftResult
import com.nanzhufeng.ai.domain.ConversationDraftSubmissionResult
import com.nanzhufeng.ai.domain.ConversationMutationResult
import com.nanzhufeng.ai.domain.ConversationRecoveryPresentation
import com.nanzhufeng.ai.domain.ConversationRecoveryPresenter
import com.nanzhufeng.ai.domain.ConversationRepository
import com.nanzhufeng.ai.domain.ConversationListRepository
import com.nanzhufeng.ai.domain.ConversationListScope
import com.nanzhufeng.ai.domain.ConversationSurface
import com.nanzhufeng.ai.domain.ConversationSurfaceRepository
import com.nanzhufeng.ai.domain.ImportedConversationProvenanceReader
import com.nanzhufeng.ai.domain.InvocationRepository
import com.nanzhufeng.ai.domain.AssistantResponseModelAttributionStore
import com.nanzhufeng.ai.domain.CloudResponseModelUsageStore
import com.nanzhufeng.ai.domain.AssistantResponseModelAttribution
import com.nanzhufeng.ai.domain.ContextSelectionAuditRecord
import com.nanzhufeng.ai.domain.ContextSelectionAuditStore
import com.nanzhufeng.ai.domain.ConversationManagementAction
import com.nanzhufeng.ai.domain.ConversationPurgeResult
import com.nanzhufeng.ai.domain.ConversationManagementIntent
import com.nanzhufeng.ai.domain.ConversationManagementIntentId
import com.nanzhufeng.ai.domain.ConversationManagementResult
import com.nanzhufeng.ai.domain.ManageConversationUseCase
import com.nanzhufeng.ai.domain.SearchConversationsUseCase
import com.nanzhufeng.ai.domain.SearchConversationAttachmentsUseCase
import com.nanzhufeng.ai.domain.ConversationSearchHit
import com.nanzhufeng.ai.domain.conversationSearchLeafForMessage
import com.nanzhufeng.ai.domain.ConversationAttachmentSearchHit
import com.nanzhufeng.ai.domain.ConversationSearchCategory
import com.nanzhufeng.ai.domain.GlmOcrDocumentSearchHit
import com.nanzhufeng.ai.domain.GlmOcrTaskOwner
import com.nanzhufeng.ai.domain.LocalSearchHistoryStore
import com.nanzhufeng.ai.domain.ConversationReadMarkerStore
import com.nanzhufeng.ai.domain.ExportConversationPackageUseCase
import com.nanzhufeng.ai.domain.ConversationExportResult
import com.nanzhufeng.ai.domain.ConversationRuntimePersistenceResult
import com.nanzhufeng.ai.domain.ConversationRuntimeRepository
import com.nanzhufeng.ai.domain.ConversationRuntimeState
import com.nanzhufeng.ai.domain.ConversationActionRepository
import com.nanzhufeng.ai.domain.ConversationBranchHistory
import com.nanzhufeng.ai.domain.CreateConversationUseCase
import com.nanzhufeng.ai.domain.EditConversationUserMessageUseCase
import com.nanzhufeng.ai.domain.EditableConversationUserMessage
import com.nanzhufeng.ai.domain.DeterministicFixtureStreamingAdapter
import com.nanzhufeng.ai.domain.MessageNodeId
import com.nanzhufeng.ai.domain.MessageNode
import com.nanzhufeng.ai.domain.MessagePresentationRenderer
import com.nanzhufeng.ai.domain.MessageRole
import com.nanzhufeng.ai.domain.ModelPresetId
import com.nanzhufeng.ai.domain.PresentedTranscriptMessage
import com.nanzhufeng.ai.domain.ConversationTranscriptPresentation
import com.nanzhufeng.ai.domain.RuntimeCancelled
import com.nanzhufeng.ai.domain.SaveConversationDraftUseCase
import com.nanzhufeng.ai.domain.StartLocalConversationRuntimeUseCase
import com.nanzhufeng.ai.domain.SubmitConversationDraftUseCase
import com.nanzhufeng.ai.domain.AddConversationImageAttachmentUseCase
import com.nanzhufeng.ai.domain.AddConversationAttachmentResult
import com.nanzhufeng.ai.domain.RemoveConversationAttachmentUseCase
import com.nanzhufeng.ai.domain.RemoveConversationAttachmentResult
import com.nanzhufeng.ai.domain.DeletePersistedConversationAttachmentUseCase
import com.nanzhufeng.ai.domain.DeletePersistedConversationAttachmentResult
import com.nanzhufeng.ai.domain.ConversationAttachmentPreviewProjection
import com.nanzhufeng.ai.domain.ReadConversationAttemptHistoryUseCase
import com.nanzhufeng.ai.domain.ConversationAttachmentPreview
import com.nanzhufeng.ai.domain.ConversationAttachmentOriginalPreview
import com.nanzhufeng.ai.domain.ConversationAttachmentPdfPreview
import com.nanzhufeng.ai.domain.ConversationAttachmentVideoPreview
import com.nanzhufeng.ai.domain.ConversationAttachmentAudioPreview
import com.nanzhufeng.ai.domain.ConversationAttachmentTextPreview
import com.nanzhufeng.ai.domain.PdfPreviewPositionStore
import com.nanzhufeng.ai.domain.VideoPreviewPositionStore
import com.nanzhufeng.ai.domain.AudioPreviewPositionStore
import com.nanzhufeng.ai.domain.ConversationAttachmentReference
import com.nanzhufeng.ai.domain.ConversationAttachmentSelection
import com.nanzhufeng.ai.domain.AttachmentId
import com.nanzhufeng.ai.domain.AttachmentOpenResult
import com.nanzhufeng.ai.domain.TemporaryConversationDomain
import com.nanzhufeng.ai.domain.TemporaryConversationRecovery
import com.nanzhufeng.ai.domain.TemporaryConversationIsolation
import com.nanzhufeng.ai.domain.AddTemporaryConversationAttachmentUseCase
import com.nanzhufeng.ai.domain.ClearTemporaryConversationUseCase
import com.nanzhufeng.ai.domain.P6GConversationOverride
import com.nanzhufeng.ai.domain.P6GGlobalDefault
import com.nanzhufeng.ai.domain.P6GLocalCatalogSnapshot
import com.nanzhufeng.ai.domain.P6GCatalogCandidate
import com.nanzhufeng.ai.domain.P6GCapability
import com.nanzhufeng.ai.domain.P6GModelSelectionOwner
import com.nanzhufeng.ai.domain.P6GModelTier
import com.nanzhufeng.ai.domain.ConversationWebSearchOverride
import com.nanzhufeng.ai.domain.ConversationWebSearchOverrideOwner
import com.nanzhufeng.ai.domain.ConversationWebSearchOverrideMutationResult
import com.nanzhufeng.ai.domain.ConversationStyle
import com.nanzhufeng.ai.domain.ConversationStyleOverride
import com.nanzhufeng.ai.domain.ConversationStyleOverrideOwner
import com.nanzhufeng.ai.domain.ConversationStyleOverrideMutationResult
import com.nanzhufeng.ai.domain.LoadAssistantExperienceSettingsUseCase
import com.nanzhufeng.ai.domain.P6GProviderFamily
import com.nanzhufeng.ai.domain.P6GRouteRequest
import com.nanzhufeng.ai.domain.P6GSelectionMutationResult
import com.nanzhufeng.ai.domain.NormalChatEgressAuthorization
import com.nanzhufeng.ai.ai.NormalChatOpenRouterExecutor
import com.nanzhufeng.ai.background.NoopNormalChatBackgroundExecution
import com.nanzhufeng.ai.background.NormalChatBackgroundExecution
import com.nanzhufeng.ai.background.NormalChatBackgroundOperation
import com.nanzhufeng.ai.domain.TemporaryAttachmentResult
import com.nanzhufeng.ai.data.AndroidGalleryOpenResult
import com.nanzhufeng.ai.data.AndroidVisualAttachmentOpenResult
import com.nanzhufeng.ai.data.AndroidGallerySelectionReader
import com.nanzhufeng.ai.data.AndroidDocumentSelectionReader
import com.nanzhufeng.ai.data.AndroidDocumentOpenResult
import android.net.Uri
import com.nanzhufeng.ai.domain.SwitchConversationBranchUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Returning after this gap is treated like a fresh chat entry, never a resume of old prose. */
private const val FRESH_CHAT_AFTER_BACKGROUND_MS = com.nanzhufeng.ai.domain.ConversationAppEntryPolicy.RETENTION_MILLIS
private const val PDF_PAGE_CACHE_MAX_ENTRIES = 4
private const val PDF_PAGE_CACHE_MAX_BYTES = 24L * 1024L * 1024L
private const val PDF_NEIGHBOUR_PREFETCH_DELAY_MS = 90L

private sealed interface PickedConversationAttachment {
    data class Opened(val selection: ConversationAttachmentSelection) : PickedConversationAttachment
    data class Rejected(val reason: String) : PickedConversationAttachment
}

private data class AttachmentBatchOutcome(
    val addedCount: Int,
    val duplicateCount: Int,
    val rejectionReasons: List<String>,
    val temporaryRecovery: TemporaryConversationRecovery? = null,
)

data class ConversationFoundationUiState(
    val isLoading: Boolean = true,
    val isCreating: Boolean = false,
    val isSending: Boolean = false,
    /** Foreground-service tasks are owned by conversation, never by the visible route. */
    val runningConversationIds: Set<com.nanzhufeng.ai.domain.ConversationId> = emptySet(),
    val conversations: List<Conversation> = emptyList(),
    val unreadConversationIds: Set<com.nanzhufeng.ai.domain.ConversationId> = emptySet(),
    /** Content-free user reminder. Its timestamp controls priority within pinned/recent. */
    val watchLaterAtEpochMs: Map<com.nanzhufeng.ai.domain.ConversationId, Long> = emptyMap(),
    val listScope: ConversationListScope = ConversationListScope.ACTIVE,
    val searchQuery: String = "",
    val searchSubmittedQuery: String = "",
    val searchResultsQuery: String = "",
    val searchCategory: ConversationSearchCategory = ConversationSearchCategory.ALL,
    val searchResults: List<ConversationSearchHit> = emptyList(),
    val attachmentSearchResults: List<ConversationAttachmentSearchHit> = emptyList(),
    val glmOcrSearchResults: List<GlmOcrDocumentSearchHit> = emptyList(),
    val searchAttachmentPreviews: Map<AttachmentId, ConversationAttachmentPreview> = emptyMap(),
    /** Inert, bounded excerpts make text/PDF catalog cards informative before opening. */
    val searchAttachmentTextPreviews: Map<AttachmentId, ConversationAttachmentTextPreview> = emptyMap(),
    val searchPanelOpen: Boolean = false,
    val searchHistory: List<String> = emptyList(),
    val searchHistoryOpen: Boolean = false,
    /** The persisted history row currently suggested by the bottom search input. */
    val searchHistoryHighlightedQuery: String? = null,
    /** A manual History tap keeps the panel open even while input has no automatic match. */
    val searchHistoryManuallyOpened: Boolean = false,
    val searchAnchorMessageId: MessageNodeId? = null,
    val searchAnchorQuery: String? = null,
    /** A quick-locate request owns the exact attachment, not merely its containing message. */
    val searchAnchorAttachmentId: AttachmentId? = null,
    /** Monotonic identity lets locating the same attachment twice replay its visible cue. */
    val searchAnchorRequestId: Long = 0L,
    val selectedConversationId: com.nanzhufeng.ai.domain.ConversationId? = null,
    val surface: ConversationSurface = ConversationSurface.CHAT,
    val currentProjectId: String? = null,
    val runtime: ConversationRuntimeState? = null,
    val messages: List<PresentedTranscriptMessage> = emptyList(),
    /** Local, content-free source disclosures bound to individual visible assistant answers. */
    val answerContextSelections: Map<MessageNodeId, List<ContextSelectionAuditRecord>> = emptyMap(),
    /** Durable answer execution facts; unlike bounded diagnostics these remain answer-owned. */
    val answerResponseAttributions: Map<MessageNodeId, List<AssistantResponseModelAttribution>> = emptyMap(),
    val draft: ConversationDraft? = null,
    val recovery: ConversationRecoveryPresentation? = null,
    val currentLeafId: MessageNodeId? = null,
    val branchLeaves: List<ConversationBranchUi> = emptyList(),
    /** Ephemeral screen feedback after a newly created local branch has been opened. */
    val branchCreation: ConversationBranchCreationUi? = null,
    val editableUserMessages: List<EditableConversationUserMessage> = emptyList(),
    val lineage: ConversationAttemptLineage? = null,
    val attemptHistory: List<ConversationAttemptHistoryItem> = emptyList(),
    val attachmentPreviews: Map<AttachmentId, ConversationAttachmentPreview> = emptyMap(),
    val attachmentTransfer: AttachmentTransferRequest? = null,
    val imagePreview: ConversationAttachmentOriginalPreview? = null,
    val pdfPreview: ConversationAttachmentPdfPreview? = null,
    val pdfPreviewLoading: Boolean = false,
    val videoPreview: ConversationAttachmentVideoPreview? = null,
    val audioPreview: ConversationAttachmentAudioPreview? = null,
    val textPreview: ConversationAttachmentTextPreview? = null,
    val archivePreview: com.nanzhufeng.ai.domain.ConversationAttachmentArchivePreview? = null,
    val temporaryRecovery: TemporaryConversationRecovery? = null,
    val p6gCatalog: P6GLocalCatalogSnapshot? = null,
    val normalChatRouting: com.nanzhufeng.ai.domain.NormalChatRoutingSnapshot? = null,
    val p6gGlobalDefault: P6GGlobalDefault = P6GGlobalDefault(0, null),
    val p6gConversationOverride: P6GConversationOverride? = null,
    val globalWebSearchEnabled: Boolean = true,
    val conversationWebSearchOverride: ConversationWebSearchOverride? = null,
    val globalConversationStyle: ConversationStyle = ConversationStyle.DEFAULT,
    val conversationStyleOverride: ConversationStyleOverride? = null,
    val importedFromChatGptExport: Boolean = false,
    val importedFromClaudeExport: Boolean = false,
    val importedFromChatGptZip: Boolean = false,
    /** Inline feedback only for a submitted chat message that did not get a reply. */
    val sendError: String? = null,
    /** The inline error belongs to one conversation and must never follow navigation. */
    val sendErrorConversationId: com.nanzhufeng.ai.domain.ConversationId? = null,
    /** Durable, content-free decision point for a prior ordinary Provider attempt. */
    val normalSendRecovery: NormalChatOpenRouterExecutor.Recovery? = null,
    /** True only while an explicit retry owns a new assistant placeholder. */
    val normalSendRetryInProgress: Boolean = false,
    val notice: String? = null,
)

enum class AttachmentTransferAction { DOWNLOAD, SHARE }

/** An explicit user download/share receives a verified one-shot stream, never a giant UI byte array. */
data class AttachmentTransferItem(
    val id: AttachmentId,
    val displayName: String?,
    val mimeType: String,
    val byteCount: Long,
    val open: () -> java.io.InputStream,
)

data class AttachmentTransferRequest(
    val id: AttachmentId,
    val action: AttachmentTransferAction,
    val displayName: String?,
    val mimeType: String,
    val byteCount: Long,
    val open: () -> java.io.InputStream,
    val batch: List<AttachmentTransferItem> = listOf(AttachmentTransferItem(id, displayName, mimeType, byteCount, open)),
)

data class ConversationBranchUi(
    val leafId: MessageNodeId,
    val role: MessageRole,
    val label: String,
    val revision: Int,
    val isCurrent: Boolean,
)

data class ConversationBranchCreationUi(
    val branchConversationId: com.nanzhufeng.ai.domain.ConversationId,
)

private data class LoadedConversation(
    val conversations: List<Conversation>,
    val snapshot: com.nanzhufeng.ai.domain.ConversationSnapshot?,
    val runtime: ConversationRuntimeState?,
    val lineage: ConversationAttemptLineage?,
    val lineages: List<ConversationAttemptLineage>,
    val attemptHistory: List<ConversationAttemptHistoryItem>,
    val importedFromChatGptExport: Boolean,
    val importedFromClaudeExport: Boolean,
    val importedFromChatGptZip: Boolean,
    val unreadConversationIds: Set<com.nanzhufeng.ai.domain.ConversationId>,
    val watchLaterAtEpochMs: Map<com.nanzhufeng.ai.domain.ConversationId, Long>,
)

/** The high-frequency stream path deliberately avoids reloading the conversation directory. */
private data class StreamTranscriptProjection(
    val runtime: ConversationRuntimeState?,
    val messages: List<PresentedTranscriptMessage>,
    val draft: ConversationDraft?,
)

/** P3-D observes persisted snapshots; it neither parses chunks nor owns drafts or runtime truth. */
class ConversationFoundationViewModel(
    private val repository: ConversationRepository,
    private val createConversation: CreateConversationUseCase,
    private val appendMessage: AppendConversationMessageUseCase,
    private val editUserMessage: EditConversationUserMessageUseCase,
    private val saveDraft: SaveConversationDraftUseCase,
    private val submitDraft: SubmitConversationDraftUseCase,
    private val renderer: MessagePresentationRenderer,
    private val startLocalRuntime: StartLocalConversationRuntimeUseCase,
    private val applyRuntimeEvent: ApplyConversationRuntimeEventUseCase,
    private val fixture: DeterministicFixtureStreamingAdapter,
    private val actions: ConversationActionOrchestrator,
    private val switchBranch: SwitchConversationBranchUseCase,
    private val manageConversation: ManageConversationUseCase,
    private val searchConversations: SearchConversationsUseCase,
    private val searchConversationAttachments: SearchConversationAttachmentsUseCase,
    private val glmOcr: GlmOcrTaskOwner,
    private val searchHistory: LocalSearchHistoryStore,
    private val conversationReadMarkerStore: ConversationReadMarkerStore,
    private val exportConversation: ExportConversationPackageUseCase,
    private val galleryReader: AndroidGallerySelectionReader,
    private val documentReader: AndroidDocumentSelectionReader,
    private val addAttachment: AddConversationImageAttachmentUseCase,
    private val removeAttachment: RemoveConversationAttachmentUseCase,
    private val deletePersistedAttachment: DeletePersistedConversationAttachmentUseCase,
    private val attachmentPreview: ConversationAttachmentPreviewProjection,
    private val pdfPreviewPosition: PdfPreviewPositionStore,
    private val videoPreviewPosition: VideoPreviewPositionStore,
    private val audioPreviewPosition: AudioPreviewPositionStore,
    private val readAttemptHistory: ReadConversationAttemptHistoryUseCase,
    private val temporary: TemporaryConversationDomain,
    private val addTemporaryAttachment: AddTemporaryConversationAttachmentUseCase,
    private val clearTemporary: ClearTemporaryConversationUseCase,
    private val p6gModelSelection: P6GModelSelectionOwner,
    private val conversationWebSearchOverrides: ConversationWebSearchOverrideOwner,
    private val conversationStyleOverrides: ConversationStyleOverrideOwner,
    private val loadAssistantExperienceSettings: LoadAssistantExperienceSettingsUseCase,
    private val invocations: InvocationRepository,
    private val responseModelAttributions: AssistantResponseModelAttributionStore,
    private val cloudResponseModelUsages: CloudResponseModelUsageStore,
    private val contextSelectionAudits: ContextSelectionAuditStore,
    private val normalChatOpenRouterExecutor: NormalChatOpenRouterExecutor,
    private val normalChatBackgroundExecution: NormalChatBackgroundExecution = NoopNormalChatBackgroundExecution,
    private val startWithFreshChat: Boolean = false,
    private val entryConversationId: com.nanzhufeng.ai.domain.ConversationId? = null,
    private val ownedSurface: ConversationSurface? = null,
    private val onAreaRequested: ((ConversationSurface) -> Unit)? = null,
        private val onReferenceMessage: ((com.nanzhufeng.ai.domain.ConversationId, MessageNodeId) -> Unit)? = null,
    private val saveAppEntryCheckpoint: (com.nanzhufeng.ai.domain.ConversationId, Boolean) -> Boolean = { _, _ -> true },
) : ViewModel() {
    private var streamJob: Job? = null
    private var searchExecutionJob: Job? = null
    /** Search keeps the full lightweight catalogue; only composed rows request local bytes. */
    private val searchPreviewRequests = mutableSetOf<AttachmentId>()
    /** Transcript previews follow the same rule: off-screen history must not read or decode files. */
    private val attachmentPreviewRequests = mutableSetOf<AttachmentId>()
    private var currentAttachmentReferences: Map<AttachmentId, ConversationAttachmentReference> = emptyMap()
    private var temporaryAttachmentReferences: Map<AttachmentId, ConversationAttachmentReference> = emptyMap()
    /** A viewer keeps its verified owner reference even if transcript projection refreshes mid-read. */
    private var openedPdfReference: ConversationAttachmentReference? = null
    private var openedArchivePdfContext: ArchivePdfContext? = null
    /** Only the latest asynchronous page render may update the visible page. */
    private var pdfPreviewRequestGeneration = 0L
    /** A small byte-bounded LRU makes back/forward paging immediate without retaining decoded bitmaps. */
    private val pdfPageCache = LinkedHashMap<PdfPageCacheKey, ConversationAttachmentPdfPreview>(8, 0.75f, true)
    private var pdfPageCacheBytes = 0L
    private var pdfNeighbourPrefetchJob: Job? = null
    /** The archive index is restored after an explicitly opened child entry closes. */
    private var archiveEntryReturnPreview: com.nanzhufeng.ai.domain.ConversationAttachmentArchivePreview? = null
    private var draftSaveGeneration = 0L
    /** Serializes draft writes and send so the text under the send button is the text committed. */
    private val draftMutationMutex = Mutex()
    /** Full reloads and stream deltas share one fence so stale work cannot replace a newer route. */
    private var projectionGeneration = 0L
    private var appEntryPending = false
    private var surfaceRequestGeneration = 0L
    private var selectedChatConversationId: com.nanzhufeng.ai.domain.ConversationId? = null
    private var selectedWorkConversationId: com.nanzhufeng.ai.domain.ConversationId? = null
    private var appBackgroundElapsedRealtime: Long? = null
    private var backgroundGenerationConversationIds = emptySet<com.nanzhufeng.ai.domain.ConversationId>()
    var state by mutableStateOf(ConversationFoundationUiState(surface = ownedSurface ?: ConversationSurface.CHAT))
        private set

    init {
        // P6-E maintenance is owner-clock based and runs on process entry; it never scans normal conversations.
        viewModelScope.launch {
            withContext(Dispatchers.IO) {
                clearTemporary.pruneExpired()
                temporary.readRecovery()
            }
        }
        viewModelScope.launch {
            while (true) {
                delay(1_000)
                val id = state.selectedConversationId ?: continue
                val draft = state.draft ?: continue
                val selected = state.conversations.firstOrNull { it.id == id } ?: continue
                if ((!selected.autoTitlePending && selected.title != com.nanzhufeng.ai.domain.ConversationAutoTitle.NEW_CONVERSATION_TITLE) || selected.pinnedAt != null) continue
                if (state.isSending || state.messages.isNotEmpty() || draft.text.isEmpty() ||
                    java.time.Instant.now().isBefore(draft.updatedAt.plusMillis(com.nanzhufeng.ai.domain.NewConversationDraftPolicy.RETENTION_MILLIS))) continue
                val generation = draftSaveGeneration
                val restored = draftMutationMutex.withLock {
                    withContext(Dispatchers.IO) { repository.findById(id)?.draft }
                }
                if (id == state.selectedConversationId && generation == draftSaveGeneration && restored != null && restored.text != state.draft?.text) {
                    state = state.copy(draft = restored)
                }
            }
        }
        when {
            startWithFreshChat || (ownedSurface == ConversationSurface.WORK && entryConversationId == null) -> openFreshChatForAppEntry()
            entryConversationId != null -> restoreConversationForAppEntry(entryConversationId)
            else -> reload() // Explicit navigation resolves its own target after Activity creation.
        }
    }

    private fun restoreConversationForAppEntry(id: com.nanzhufeng.ai.domain.ConversationId) {
        appEntryPending = true
        val initialProjectionGeneration = ++projectionGeneration
        viewModelScope.launch {
            val conversation = withContext(Dispatchers.IO) {
                com.nanzhufeng.ai.domain.ConversationAppEntryPolicy.restorableConversation(
                    repository.findById(id)?.conversation,
                )
            }
            // A shortcut or user navigation issued while reading takes precedence.
            if (projectionGeneration != initialProjectionGeneration) return@launch
            if (conversation == null) {
                appEntryPending = false
                openFreshChatForAppEntry()
                return@launch
            }
            when (conversation.surface) {
                ConversationSurface.CHAT -> selectedChatConversationId = id
                ConversationSurface.WORK -> selectedWorkConversationId = id
            }
            state = state.copy(surface = conversation.surface, selectedConversationId = id)
            appEntryPending = false
            reload(targetSurface = conversation.surface, selectedBefore = id)
        }
    }

    fun hasRunningGenerationForAppEntry(): Boolean =
        state.runningConversationIds.isNotEmpty() || normalChatBackgroundExecution.runningConversationIds().isNotEmpty()

    /** Process start always lands on a reusable blank chat or creates one; history stays in the drawer. */
    private fun openFreshChatForAppEntry() {
        if (state.isCreating) return
        appEntryPending = true
        val entryRequest = ++projectionGeneration
        if (ownedSurface == ConversationSurface.WORK) selectedWorkConversationId = null else selectedChatConversationId = null
        state = state.copy(
            isCreating = true,
            isLoading = true,
            selectedConversationId = null,
            messages = emptyList(),
            draft = null,
            runtime = null,
            normalSendRecovery = null,
            sendError = null,
            sendErrorConversationId = null,
            surface = (ownedSurface ?: ConversationSurface.CHAT),
            listScope = ConversationListScope.ACTIVE,
            notice = null,
        )
        viewModelScope.launch {
            val selected = when (val result = draftMutationMutex.withLock {
                withContext(Dispatchers.IO) { createConversation.resumeOrCreateDraft(surface = (ownedSurface ?: ConversationSurface.CHAT)) }
            }) {
                is ConversationMutationResult.Saved -> result.snapshot.conversation.id
                is ConversationMutationResult.Rejected -> null
            }
            if (entryRequest != projectionGeneration) return@launch
            appEntryPending = false
            if (selected == null) {
                state = state.copy(isCreating = false, notice = "新对话未能在本机创建。")
                reload(targetSurface = (ownedSurface ?: ConversationSurface.CHAT), selectedBefore = null)
                return@launch
            }
            if (ownedSurface == ConversationSurface.WORK) selectedWorkConversationId = selected else selectedChatConversationId = selected
            state = state.copy(selectedConversationId = selected, isCreating = false)
            reload(targetSurface = (ownedSurface ?: ConversationSurface.CHAT), selectedBefore = selected)
        }
    }

    fun onAppBackground(nowElapsedRealtime: Long) {
        appBackgroundElapsedRealtime = nowElapsedRealtime
        backgroundGenerationConversationIds = state.runningConversationIds +
            normalChatBackgroundExecution.runningConversationIds()
    }

    /** Returns true only when the background gap requires the Activity to reveal a fresh chat. */
    fun onAppForeground(nowElapsedRealtime: Long): Boolean {
        val backgroundAt = appBackgroundElapsedRealtime ?: return false
        appBackgroundElapsedRealtime = null
        val runningConversationIds = normalChatBackgroundExecution.runningConversationIds()
        val preservesGenerationContinuity = backgroundGenerationConversationIds.isNotEmpty() || runningConversationIds.isNotEmpty()
        backgroundGenerationConversationIds = emptySet()
        if (preservesGenerationContinuity) {
            state = state.copy(runningConversationIds = runningConversationIds)
            reload(keepSending = state.selectedConversationId in runningConversationIds)
            return false
        }
        if (nowElapsedRealtime - backgroundAt < FRESH_CHAT_AFTER_BACKGROUND_MS) return false
        openFreshChatForAppEntry()
        return true
    }

    fun reload(
        notice: String? = null,
        keepSending: Boolean = false,
        targetSurface: ConversationSurface = state.surface,
        selectedBefore: com.nanzhufeng.ai.domain.ConversationId? = when (targetSurface) {
            ConversationSurface.CHAT -> selectedChatConversationId ?: state.selectedConversationId
            ConversationSurface.WORK -> selectedWorkConversationId ?: state.selectedConversationId
        },
        requestedSurfaceGeneration: Long? = null,
    ) {
        // Background completions must not choose or replace a transcript during entry resolution.
        if (appEntryPending) return
        val reloadRequest = ++projectionGeneration
        val surface = targetSurface
        val selectedIdBeforeLoad = selectedBefore
        state = state.copy(isLoading = true, notice = notice ?: state.notice)
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                repository.repairLegacyCreationTimes()
                val conversations = (repository as? ConversationListRepository)?.list(state.listScope) ?: repository.listActive()
                val surfaceConversations = when (surface) {
                    ConversationSurface.CHAT -> conversations
                    ConversationSurface.WORK -> (repository as? ConversationSurfaceRepository)?.listActive(ConversationSurface.WORK).orEmpty()
                }
                val snapshot = com.nanzhufeng.ai.domain.ConversationRefreshSelection.resolve(
                    repository, selectedIdBeforeLoad, surface,
                )
                val persistedRuntime = snapshot?.let { (repository as? ConversationRuntimeRepository)?.stateFor(it.conversation.id) }
                // A completed sibling is historical runtime evidence, not an action surface for a
                // newer current user leaf. Only the current-path leaf may expose P3-B/C actions.
                val runtime = persistedRuntime?.takeIf { active -> snapshot?.conversation?.currentLeafMessageId == active.messageId }
                val lineage = runtime?.let { (repository as? ConversationActionRepository)?.lineageForInvocation(it.invocationId) }
                val lineages = snapshot?.conversation?.id?.let { id ->
                    (repository as? ConversationActionRepository)?.lineagesForConversation(id)
                }.orEmpty()
                val attemptHistory = snapshot?.let(readAttemptHistory::execute).orEmpty()
                val provenance = repository as? ImportedConversationProvenanceReader
                val chatGptImported = snapshot?.conversation?.id?.let { id -> provenance?.isChatGptExportImported(id) ?: false } ?: false
                val claudeImported = snapshot?.conversation?.id?.let { id -> provenance?.isClaudeExportImported(id) ?: false } ?: false
                val chatGptZipImported = snapshot?.conversation?.id?.let { id -> provenance?.isP6KZipImported(id) ?: false } ?: false
                // The drawer, canvas and selection must consume the same surface projection.
                // Returning the broad CHAT list here used to make the WORK drawer display normal
                // conversations even though the selected transcript itself was correctly WORK.
                val selectedId = snapshot?.conversation?.id
                val unreadConversationIds = if (!conversationReadMarkerStore.isInitialized()) {
                    surfaceConversations.forEach { conversation ->
                        conversationReadMarkerStore.markRead(conversation.id, conversation.updatedAt.toEpochMilli())
                    }
                    conversationReadMarkerStore.markInitialized()
                    emptySet()
                } else {
                    snapshot?.conversation?.let { conversation ->
                        conversationReadMarkerStore.markRead(conversation.id, conversation.updatedAt.toEpochMilli())
                    }
                    surfaceConversations.asSequence()
                        .filter { conversation -> conversation.id != selectedId }
                        .filter { conversation ->
                            (conversationReadMarkerStore.lastReadAtEpochMs(conversation.id) ?: Long.MAX_VALUE) < conversation.updatedAt.toEpochMilli()
                        }
                        .map(Conversation::id)
                        .toSet()
                }
                val watchLaterAtEpochMs = surfaceConversations.mapNotNull { conversation ->
                    conversationReadMarkerStore.watchLaterAtEpochMs(conversation.id)?.let { conversation.id to it }
                }.toMap()
                LoadedConversation(surfaceConversations, snapshot, runtime, lineage, lineages, attemptHistory, chatGptImported, claudeImported, chatGptZipImported, unreadConversationIds, watchLaterAtEpochMs)
            }
            val conversations = loaded.conversations
            val snapshot = loaded.snapshot
            val runtime = loaded.runtime
            val lineage = loaded.lineage
            val lineages = loaded.lineages
            val attemptHistory = loaded.attemptHistory
            val unreadConversationIds = loaded.unreadConversationIds
            val watchLaterAtEpochMs = loaded.watchLaterAtEpochMs
            val branchProjection = snapshot?.let(ConversationBranchHistory::project)
            val path = branchProjection?.path.orEmpty()
            val invocationById = withContext(Dispatchers.IO) {
                path.mapNotNull { node ->
                    node.invocation?.invocationId?.let { invocationId ->
                        invocations.findById(invocationId)?.let { invocationId to it }
                    }
                }.toMap()
            }
            val responseAttributions = withContext(Dispatchers.IO) {
                responseModelAttributions.forMessages(path.map(MessageNode::id))
            }
            val cloudModelUsages = withContext(Dispatchers.IO) {
                cloudResponseModelUsages.forMessages(path.map(MessageNode::id))
            }
            val answerContextSelections = withContext(Dispatchers.IO) {
                contextSelectionAudits.forAssistantMessages(path.map(MessageNode::id))
            }
            val failedRetrievals = withContext(Dispatchers.IO) {
                responseModelAttributions.failedRetrievals(path,answerContextSelections)
            }
            val runtimeByMessage = runtime
                ?.let { persisted -> mapOf(persisted.messageId to persisted) }
                .orEmpty()
            val messages = ConversationTranscriptPresentation(renderer).render(
                path,
                lineages,
                invocationById,
                runtimeByMessage,
                responseAttributions,
                cloudModelUsages,
                importedFromChatGptZip = loaded.importedFromChatGptZip,
                failedRetrievals = failedRetrievals,
            )
            val attachmentReferences = snapshot?.draft?.attachments.orEmpty() + path.flatMap { node ->
                node.content.filterIsInstance<ContentBlock.Attachment>().map { it.attachment }
            }
            val attachmentIds = attachmentReferences.asSequence().map { it.id }.toSet()
            val attachmentPreviews = state.attachmentPreviews.filterKeys { it in attachmentIds || it in temporaryAttachmentReferences }
            if (reloadRequest != projectionGeneration || (requestedSurfaceGeneration != null && requestedSurfaceGeneration != surfaceRequestGeneration)) return@launch
            val currentLeaf = snapshot?.conversation?.currentLeafMessageId
            val leaves = branchProjection?.leaves
                ?.map { leaf -> ConversationBranchUi(leaf.leafId, leaf.role, leaf.preview.take(22), leaf.revision, leaf.isCurrent) }
                .orEmpty()
            val editable = branchProjection?.editableUserMessages.orEmpty()
            val runtimeMessage = snapshot?.nodes?.firstOrNull { it.id == runtime?.messageId }
            // Stream progress does not need another directory/presence read on every chunk.
            val normalChatRouting = state.normalChatRouting?.takeIf { state.isSending && runtime?.isTerminal == false }
                ?: withContext(Dispatchers.IO) { normalChatOpenRouterExecutor.routingSnapshot() }
            val p6gCatalog = withContext(Dispatchers.IO) { p6gModelSelection.readCatalog() }
            val p6gGlobalDefault = withContext(Dispatchers.IO) { p6gModelSelection.readGlobalDefault() }
            val p6gConversationOverride = snapshot?.conversation?.id?.let { id ->
                withContext(Dispatchers.IO) { p6gModelSelection.readConversationOverride(id) }
            }
            val assistantExperience = withContext(Dispatchers.IO) { loadAssistantExperienceSettings.execute() }
            val globalWebSearchEnabled = assistantExperience.webSearchEnabled
            val conversationWebSearchOverride = snapshot?.conversation?.id?.let { id ->
                withContext(Dispatchers.IO) { conversationWebSearchOverrides.read(id) }
            }
            val conversationStyleOverride = snapshot?.conversation?.id?.let { id ->
                withContext(Dispatchers.IO) { conversationStyleOverrides.read(id) }
            }
            val normalSendRecovery = snapshot?.conversation?.id?.let { id ->
                val latest = withContext(Dispatchers.IO) { normalChatOpenRouterExecutor.recoveryForConversation(id) }
                val leaf = snapshot.nodes.firstOrNull { it.id == snapshot.conversation.currentLeafMessageId }
                latest?.takeIf { recovery ->
                    leaf?.role == com.nanzhufeng.ai.domain.MessageRole.ASSISTANT &&
                        leaf.deliveryState in setOf(com.nanzhufeng.ai.domain.MessageDeliveryState.FAILED,com.nanzhufeng.ai.domain.MessageDeliveryState.CANCELLED) &&
                        leaf.parentMessageId == recovery.userMessageId
                }
            }
            val visibleSendError = state.sendError.takeIf {
                state.sendErrorConversationId == snapshot?.conversation?.id
            }
            val serviceRunningConversationIds = normalChatBackgroundExecution.runningConversationIds()
            val projectedRunningConversationIds = if (
                keepSending && snapshot?.conversation?.id != null && normalChatBackgroundExecution.ownsExecution()
            ) {
                serviceRunningConversationIds + snapshot.conversation.id
            } else {
                serviceRunningConversationIds
            }
            val selectedIsSending = if (normalChatBackgroundExecution.ownsExecution()) {
                snapshot?.conversation?.id in projectedRunningConversationIds
            } else {
                keepSending
            }
            // Model/attribution reads above suspend too. Validate at the actual publication point.
            if (reloadRequest != projectionGeneration || (requestedSurfaceGeneration != null && requestedSurfaceGeneration != surfaceRequestGeneration)) return@launch
            currentAttachmentReferences = attachmentReferences.distinctBy { it.id }.associateBy { it.id }
            attachmentPreviewRequests.retainAll(currentAttachmentReferences.keys + temporaryAttachmentReferences.keys)
            when (surface) {
                ConversationSurface.CHAT -> selectedChatConversationId = snapshot?.conversation?.id
                ConversationSurface.WORK -> selectedWorkConversationId = snapshot?.conversation?.id
            }
            state = state.copy(
                surface = surface,
                isLoading = false, isCreating = false, isSending = selectedIsSending,
                runningConversationIds = projectedRunningConversationIds,
                conversations = conversations, unreadConversationIds = unreadConversationIds, watchLaterAtEpochMs = watchLaterAtEpochMs, selectedConversationId = snapshot?.conversation?.id,
                currentProjectId = snapshot?.conversation?.projectId,
                runtime = runtime, messages = messages, draft = snapshot?.draft,
                answerContextSelections = answerContextSelections,
                answerResponseAttributions = responseAttributions,
                recovery = ConversationRecoveryPresenter.present(runtime, runtimeMessage),
                currentLeafId = currentLeaf, branchLeaves = leaves, editableUserMessages = editable, lineage = lineage,
                attemptHistory = attemptHistory,
                attachmentPreviews = attachmentPreviews,
                imagePreview = null,
                pdfPreview = null,
                videoPreview = null,
                p6gCatalog = p6gCatalog,
                normalChatRouting = normalChatRouting.copy(webSearchEnabled = conversationWebSearchOverride?.enabled ?: globalWebSearchEnabled),
                p6gGlobalDefault = p6gGlobalDefault,
                globalWebSearchEnabled = globalWebSearchEnabled,
                conversationWebSearchOverride = conversationWebSearchOverride,
                globalConversationStyle = assistantExperience.conversationStyle,
                conversationStyleOverride = conversationStyleOverride,
                p6gConversationOverride = p6gConversationOverride,
                importedFromChatGptExport = loaded.importedFromChatGptExport,
                importedFromClaudeExport = loaded.importedFromClaudeExport,
                importedFromChatGptZip = loaded.importedFromChatGptZip,
                normalSendRecovery = normalSendRecovery,
                sendError = visibleSendError,
                sendErrorConversationId = snapshot?.conversation?.id.takeIf { visibleSendError != null },
            )
        }
    }

    /** Title refreshes read current execution ownership; a late title cannot clear or revive Send. */
    fun onConversationCompletionMetadataChanged() {
        reload(keepSending = if (normalChatBackgroundExecution.ownsExecution()) false else state.isSending)
    }

    /** Service broadcasts contain only an opaque local conversation id and terminal/running state. */
    fun onNormalChatBackgroundExecutionStateChanged(
        conversationId: com.nanzhufeng.ai.domain.ConversationId,
        running: Boolean,
        safeResult: String? = null,
        progress: Boolean = false,
    ) {
        val runningConversationIds = if (running) {
            state.runningConversationIds + conversationId
        } else {
            state.runningConversationIds - conversationId
        }
        if (conversationId != state.selectedConversationId) {
            state = state.copy(runningConversationIds = runningConversationIds)
            // A background delta must never force the user away from their current transcript
            // or repeatedly reload unrelated pages. Completion still performs one full refresh.
            if (progress) return
            // Completion refreshes timestamps and unread state, but never steals the route the
            // user is currently reading.
            reload(keepSending = state.selectedConversationId in runningConversationIds)
            return
        }
        val error = safeResult?.toNormalChatBackgroundErrorLabel()
        val notice = safeResult?.toNormalChatBackgroundNoticeLabel()
        state = state.copy(
            isSending = running,
            runningConversationIds = runningConversationIds,
            sendError = error ?: state.sendError,
            sendErrorConversationId = if (error != null) conversationId else state.sendErrorConversationId,
            notice = notice ?: state.notice,
            normalSendRetryInProgress = if (running) state.normalSendRetryInProgress else false,
        )
        if (progress) {
            refreshSelectedTranscriptFromStream(conversationId)
        } else {
            reload(keepSending = running)
        }
    }

    /**
     * A provider can deliver several chunks per second. Re-running [reload] here used to read
     * the entire drawer, model catalog, settings, attempt history and attachment projection for
     * every chunk. On a long local history those loads outran the next chunk and were continually
     * discarded by the generation guard, so text could remain invisible until the stream stopped.
     * This path reads only the durable selected transcript; terminal broadcasts still use the full
     * reload path to refresh completion-only facts.
     */
    private var streamProjectionJob: kotlinx.coroutines.Job? = null
    private var pendingStreamRefresh: com.nanzhufeng.ai.domain.ConversationId? = null
    private var lastPreviewStreamRefreshNs = 0L
    private fun refreshSelectedTranscriptFromStream(conversationId: com.nanzhufeng.ai.domain.ConversationId) {
        if (streamProjectionJob?.isActive == true) {
            pendingStreamRefresh = conversationId
            return
        }
        val previewOpen = state.imagePreview != null || state.pdfPreview != null || state.pdfPreviewLoading || state.textPreview != null || state.archivePreview != null || state.videoPreview != null || state.audioPreview != null
        val now = System.nanoTime()
        if (previewOpen && now - lastPreviewStreamRefreshNs < 500_000_000L) return
        lastPreviewStreamRefreshNs = now
        val projectionRequest = ++projectionGeneration
        streamProjectionJob = viewModelScope.launch {
            try {
                val priorReceipts=state.messages.mapNotNull { row ->
                    row.metadata.retrievalReceipt?.let {row.metadata.messageId to it}
                }.toMap()
                val projection = withContext(Dispatchers.IO) {
                    val snapshot = repository.findById(conversationId) ?: return@withContext null
                    val persistedRuntime = (repository as? ConversationRuntimeRepository)?.stateFor(conversationId)
                    val runtime = persistedRuntime?.takeIf { active ->
                        snapshot.conversation.currentLeafMessageId == active.messageId
                    }
                    val lineages = (repository as? ConversationActionRepository)
                        ?.lineagesForConversation(conversationId)
                        .orEmpty()
                    val path = ConversationBranchHistory.project(snapshot).path
                    val invocationById = path.mapNotNull { node ->
                        node.invocation?.invocationId?.let { invocationId ->
                            invocations.findById(invocationId)?.let { invocationId to it }
                        }
                    }.toMap()
                    val responseAttributions = responseModelAttributions.forMessages(path.map(MessageNode::id))
                    val cloudModelUsages = cloudResponseModelUsages.forMessages(path.map(MessageNode::id))
                    val runtimeByMessage = runtime?.let { persisted -> mapOf(persisted.messageId to persisted) }.orEmpty()
                    val partial=path.takeLast(1).filter {it.role==com.nanzhufeng.ai.domain.MessageRole.ASSISTANT}
                    val records=contextSelectionAudits.forAssistantMessages(partial.map(MessageNode::id))
                    val live=if(records.isEmpty()) emptyMap() else responseModelAttributions.failedRetrievals(partial,records)
                    StreamTranscriptProjection(
                        runtime = runtime,
                        messages = ConversationTranscriptPresentation(renderer).render(
                            path,
                            lineages,
                            invocationById,
                            runtimeByMessage,
                            responseAttributions,
                            cloudModelUsages,
                            failedRetrievals = priorReceipts + live,
                            importedFromChatGptZip = (repository as? ImportedConversationProvenanceReader)
                                ?.isP6KZipImported(conversationId) == true,
                        ),
                        draft = snapshot.draft,
                    )
                } ?: return@launch
                // A terminal update, route change or newer delta supersedes this projection.
                if (
                    projectionRequest != projectionGeneration ||
                    state.selectedConversationId != conversationId ||
                    conversationId !in state.runningConversationIds
                ) return@launch
                state = state.copy(
                    isLoading = false,
                    isSending = true,
                    runtime = projection.runtime,
                    messages = projection.messages,
                    draft = projection.draft,
                )
            } finally {
                val next = pendingStreamRefresh
                pendingStreamRefresh = null
                streamProjectionJob = null
                if (next != null && next == state.selectedConversationId && next in state.runningConversationIds)
                    refreshSelectedTranscriptFromStream(next)
            }
        }
    }

    private fun launchPreview(work: suspend () -> Unit) = viewModelScope.launch {
        com.nanzhufeng.ai.domain.protectAttachmentPreview(onFailure = { failure ->
            if (failure == com.nanzhufeng.ai.domain.AttachmentPreviewFailure.MEMORY_PRESSURE) {
                pdfPageCache.clear()
                pdfPageCacheBytes = 0
                state = state.copy(imagePreview = null, pdfPreview = null, textPreview = null, attachmentPreviews = emptyMap())
            }
            state = state.copy(pdfPreviewLoading = false, notice = "本地文件预览暂时不可用；请关闭预览后重试。")
        }, work = work)
    }

    fun openImagePreview(id: AttachmentId) {
        val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[id] ?: run {
            state = state.copy(notice = "该本地图片附件不可用。")
            return
        }
        if (!reference.mimeType.startsWith("image/")) {
            state = state.copy(notice = "该本地附件不是图片。")
            return
        }
        launchPreview {
            val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.original(reference) }
            state = state.copy(imagePreview = preview, notice = if (preview.bytes == null) preview.unavailableReason else "正在查看本地原图；不会外发。")
        }
    }

    fun closeImagePreview() {
        val archive = archiveEntryReturnPreview.also { archiveEntryReturnPreview = null }
        state = state.copy(imagePreview = null, archivePreview = archive ?: state.archivePreview)
    }

    /** Search owns no conversation navigation for files: a normal tap opens the local file. */
    fun openSearchAttachment(reference: ConversationAttachmentReference) {
        state.searchAttachmentTextPreviews[reference.id]?.takeIf { it.text != null }?.let { cached ->
            state = state.copy(textPreview = cached, notice = "正在查看本地文件；不会外发。")
            return
        }
        when {
            reference.mimeType.startsWith("image/") -> launchPreview {
                val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.original(reference) }
                state = state.copy(imagePreview = preview, notice = if (preview.bytes == null) preview.unavailableReason else "正在查看本地原图；不会外发。")
            }
            reference.mimeType == "application/pdf" -> {
                openedPdfReference = reference
                openedArchivePdfContext = null
                loadPdfPage(reference, pdfPreviewPosition.pageFor(reference.id))
            }
            reference.mimeType == "video/mp4" -> launchPreview {
                val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.video(reference) }
                state = state.copy(videoPreview = preview.copy(positionMillis = videoPreviewPosition.positionFor(reference.id)), notice = if (preview.bytes == null && preview.open == null) preview.unavailableReason else "正在打开本地视频并自动播放。")
            }
            reference.mimeType in com.nanzhufeng.ai.domain.CONVERSATION_ALLOWED_AUDIO_MIME_TYPES -> launchPreview {
                val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.audio(reference) }
                state = state.copy(audioPreview = preview.copy(positionMillis = audioPreviewPosition.positionFor(reference.id)), notice = if (preview.bytes == null && preview.open == null) preview.unavailableReason else "正在打开本地音频并自动播放。")
            }
            com.nanzhufeng.ai.domain.isSafeArchiveAttachment(reference.mimeType, reference.displayName) -> openArchivePreview(reference)
            else -> launchPreview {
                val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.text(reference) }
                state = state.copy(textPreview = preview, notice = if (preview.text == null) preview.unavailableReason else "正在安全读取本地文本；不会执行文件内容。")
            }
        }
    }

    fun requestAttachmentTransfer(id: AttachmentId, action: AttachmentTransferAction) {
        requestAttachmentTransfers(listOf(id), action)
    }

    /** Multi-image download is an explicit action from one AI result; sharing remains singular. */
    fun requestAttachmentTransfers(ids: List<AttachmentId>, action: AttachmentTransferAction) {
        // Search may open a durable file that is not owned by the current conversation (for
        // example a 南枫转写 source/result). Transfers resolve the same visible search reference.
        val searchReferences = (state.attachmentSearchResults.map { it.attachment } + state.glmOcrSearchResults.map { it.attachment })
            .associateBy { it.id }
        val references = currentAttachmentReferences + temporaryAttachmentReferences + searchReferences
        val requestedIds = ids.distinct()
        if (requestedIds.isEmpty()) return
        viewModelScope.launch {
            val items = withContext(Dispatchers.IO) {
                requestedIds.mapNotNull { id ->
                    val reference = references[id] ?: return@mapNotNull null
                    when (val opened = attachmentPreview.openVerified(reference)) {
                        is AttachmentOpenResult.Opened -> AttachmentTransferItem(id, reference.displayName, reference.mimeType, opened.byteCount, opened.open)
                        is AttachmentOpenResult.Rejected -> null
                    }
                }
            }
            state = if (items.isEmpty()) {
                state.copy(notice = "所选本地附件不可用，无法${if (action == AttachmentTransferAction.DOWNLOAD) "下载" else "分享"}。")
            } else {
                val first = items.first()
                state.copy(
                    attachmentTransfer = AttachmentTransferRequest(first.id, action, first.displayName, first.mimeType, first.byteCount, first.open, items),
                    notice = null,
                )
            }
        }
    }

    fun consumeAttachmentTransfer(id: AttachmentId) {
        if (state.attachmentTransfer?.id == id) state = state.copy(attachmentTransfer = null)
    }

    /** One picker action fixes this conversation and persists the next-conversation default. */
    fun selectP6GModel(modelId: String?) {
        if (state.isSending) return
        val conversationId = state.selectedConversationId ?: return
        val currentConversation = state.p6gConversationOverride ?: return
        val currentGlobal = state.p6gGlobalDefault
        viewModelScope.launch {
            var entrySaved = true
            val result = withContext(Dispatchers.IO) {
                p6gModelSelection.setComposerModelSelection(
                    conversationId = conversationId,
                    modelId = modelId,
                    expectedConversationRevision = currentConversation.revision,
                    expectedGlobalRevision = currentGlobal.revision,
                ).also { applied ->
                    if (applied is P6GSelectionMutationResult.Applied) {
                        entrySaved = runCatching { saveAppEntryCheckpoint(conversationId, false) }.getOrDefault(false)
                        p6gModelSelection.evaluate(
                            conversationId,
                            P6GRouteRequest(P6GModelTier.BALANCED, exactHistoricalCacheHit = false, localSafeRequired = false, unknownCostConfirmed = false, contextTokens = null, budgetMicros = null),
                        )
                    }
                }
            }
            when (result) {
                is P6GSelectionMutationResult.Applied -> reload(
                    if (!entrySaved) "模型已保存，但会话恢复记录未保存；请重试。"
                    else if (modelId == null) "已选择自动；当前内容可参与路由，后续新会话也沿用自动。"
                    else "已固定当前模型；后续新会话也沿用此选择，未读取 Key、未调用 Provider。",
                )
                P6GSelectionMutationResult.Conflict -> reload("模型选择已更新；请按最新本地版本重试。")
                P6GSelectionMutationResult.InvalidModel -> reload("该模型不在本地 catalog 中，未保存。")
                P6GSelectionMutationResult.PersistenceFailed -> reload("模型选择未保存；本地数据保持不变。")
            }
        }
    }

    fun setP6GGlobalDefault(tier: P6GModelTier?) {
        val current = state.p6gGlobalDefault
        viewModelScope.launch {
            when (withContext(Dispatchers.IO) { p6gModelSelection.setGlobalDefault(tier, current.revision) }) {
                is P6GSelectionMutationResult.Applied -> reload(if (tier == null) "已清除本地全局默认；自动策略使用请求档位。" else "已保存本地全局默认：${tier.name}。")
                P6GSelectionMutationResult.Conflict -> reload("全局默认已更新；请按最新本地版本重试。")
                P6GSelectionMutationResult.InvalidModel -> reload("无效的本地模型选择。")
                P6GSelectionMutationResult.PersistenceFailed -> reload("全局默认未保存；本地数据保持不变。")
            }
        }
    }

    /** The Composer action intentionally fixes only this conversation; global settings stay untouched. */
    fun setCurrentConversationWebSearchEnabled(enabled: Boolean) {
        val conversationId = state.selectedConversationId ?: return
        val current = state.conversationWebSearchOverride ?: return
        viewModelScope.launch {
            when (withContext(Dispatchers.IO) {
                conversationWebSearchOverrides.setEnabled(conversationId, enabled, current.revision)
            }) {
                is ConversationWebSearchOverrideMutationResult.Applied -> {
                    state = state.copy(notice = null)
                    reload()
                }
                ConversationWebSearchOverrideMutationResult.Conflict -> reload("当前对话联网状态已更新；请按最新状态重试。")
                ConversationWebSearchOverrideMutationResult.PersistenceFailed -> reload("当前对话联网状态未保存；本机设置保持不变。")
            }
        }
    }

    /** Quick switching is scoped to this conversation and affects only subsequent requests. */
    fun setCurrentConversationStyle(style: ConversationStyle) {
        val conversationId = state.selectedConversationId ?: return
        val current = state.conversationStyleOverride ?: return
        viewModelScope.launch {
            when (withContext(Dispatchers.IO) {
                conversationStyleOverrides.setStyle(conversationId, style, current.revision)
            }) {
                is ConversationStyleOverrideMutationResult.Applied -> {
                    state = state.copy(notice = null)
                    reload()
                }
                ConversationStyleOverrideMutationResult.Conflict -> reload("当前对话风格已更新；请按最新状态重试。")
                ConversationStyleOverrideMutationResult.PersistenceFailed -> reload("当前对话风格未保存；本机设置保持不变。")
            }
        }
    }

    /** Adds one clearly-labelled LOCAL-only fixture so the selection owner can be accepted without a Provider. */
    fun installP6GLocalFixtureCatalog() {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val current = p6gModelSelection.readCatalog()
                val fixture = P6GCatalogCandidate(
                    providerFamily = P6GProviderFamily.LOCAL,
                    providerId = "local-fixture",
                    modelId = "local-p6g-fixture-balanced-v1",
                    displayName = "本地确定性 fixture（仅验收）",
                    tiers = setOf(P6GModelTier.BALANCED),
                    capabilities = setOf(P6GCapability.TEXT),
                    available = true,
                    knownCostMicros = 0,
                    latencyRank = 0,
                    contextWindowTokens = 32_768,
                )
                p6gModelSelection.replaceCatalog(
                    current.copy(
                        catalogVersion = "local-fixture-catalog-v1",
                        policyVersion = current.policyVersion + 1,
                        candidates = current.candidates.filterNot { it.modelId == fixture.modelId } + fixture,
                    ),
                )
            }
            when (result) {
                is P6GSelectionMutationResult.Applied -> reload("已保存本地确定性 fixture catalog；仅用于验收，不读取 Key、不配置 Provider、不会调用网络。")
                P6GSelectionMutationResult.Conflict -> reload("本地 catalog 已更新；请按最新版本重试。")
                P6GSelectionMutationResult.InvalidModel -> reload("本地 fixture catalog 无效，未保存。")
                P6GSelectionMutationResult.PersistenceFailed -> reload("本地 fixture catalog 未保存；数据保持不变。")
            }
        }
    }

    fun openPdfPreview(id: AttachmentId) {
        val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[id] ?: run {
            state = state.copy(notice = "该本地 PDF 附件不可用。")
            return
        }
        if (reference.mimeType != "application/pdf") {
            state = state.copy(notice = "该本地附件不是 PDF。")
            return
        }
        openedPdfReference = reference
        openedArchivePdfContext = null
        loadPdfPage(reference, pdfPreviewPosition.pageFor(id))
    }

    fun openPdfPage(pageNumber: Int) {
        val preview = state.pdfPreview ?: return
        val reference = openedPdfReference?.takeIf { it.id == preview.id } ?: run {
            state = state.copy(notice = "该本地 PDF 附件不可用。", pdfPreviewLoading = false)
            return
        }
        loadPdfPage(reference, pageNumber)
    }

    private fun loadPdfPage(reference: ConversationAttachmentReference, pageNumber: Int) {
        pdfNeighbourPrefetchJob?.cancel()
        val requestGeneration = ++pdfPreviewRequestGeneration
        val sourceKey = activePdfSourceKey(reference)
        cachedPdfPage(reference, pageNumber, sourceKey)?.let { cached ->
            cached.page?.let { pdfPreviewPosition.savePage(reference.id, it.pageNumber) }
            state = state.copy(
                pdfPreview = cached,
                pdfPreviewLoading = false,
                notice = "正在阅读本地 PDF；不会外发。",
            )
            prefetchPdfNeighbours(reference, cached)
            return
        }
        state = state.copy(pdfPreviewLoading = true)
        launchPreview {
            val archiveContext = openedArchivePdfContext
            val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) {
                if (archiveContext == null) attachmentPreview.pdfPage(reference, pageNumber)
                else attachmentPreview.archivePdfPage(reference, archiveContext.containerPath, archiveContext.entryPath, pageNumber)
            }
            if (requestGeneration != pdfPreviewRequestGeneration || openedPdfReference?.id != reference.id) return@launchPreview
            cachePdfPage(reference, preview, sourceKey)
            preview.page?.let { pdfPreviewPosition.savePage(reference.id, it.pageNumber) }
            val visiblePreview = if (preview.page != null || state.pdfPreview == null) preview else state.pdfPreview
            state = state.copy(
                pdfPreview = visiblePreview,
                pdfPreviewLoading = false,
                notice = if (preview.page == null) preview.unavailableReason else "正在阅读本地 PDF；不会外发。",
            )
            if (preview.page != null) prefetchPdfNeighbours(reference, preview)
        }
    }

    private fun cachedPdfPage(reference: ConversationAttachmentReference, pageNumber: Int, sourceKey: String = activePdfSourceKey(reference)): ConversationAttachmentPdfPreview? =
        pdfPageCache[PdfPageCacheKey(reference.id.value, sourceKey, pageNumber)]

    private fun cachePdfPage(reference: ConversationAttachmentReference, preview: ConversationAttachmentPdfPreview, sourceKey: String = activePdfSourceKey(reference)) {
        val page = preview.page ?: return
        val key = PdfPageCacheKey(reference.id.value, sourceKey, page.pageNumber)
        pdfPageCache.put(key, preview)?.page?.image?.bytes?.size?.let { pdfPageCacheBytes -= it }
        pdfPageCacheBytes += page.image.bytes.size
        val iterator = pdfPageCache.entries.iterator()
        while ((pdfPageCache.size > PDF_PAGE_CACHE_MAX_ENTRIES || pdfPageCacheBytes > PDF_PAGE_CACHE_MAX_BYTES) && iterator.hasNext()) {
            val removed = iterator.next().value
            pdfPageCacheBytes -= removed.page?.image?.bytes?.size ?: 0
            iterator.remove()
        }
    }

    /** Wait briefly so a rapid explicit tap wins, then render the next and previous pages without
     * replacing visible state. PdfRenderer access remains serialized by the attachment store. */
    private fun prefetchPdfNeighbours(reference: ConversationAttachmentReference, preview: ConversationAttachmentPdfPreview) {
        val page = preview.page ?: return
        val sourceKey = activePdfSourceKey(reference)
        val neighbours = listOf(page.pageNumber + 1, page.pageNumber - 1)
            .filter { it in 1..page.pageCount && cachedPdfPage(reference, it, sourceKey) == null }
        if (neighbours.isEmpty()) return
        pdfNeighbourPrefetchJob?.cancel()
        pdfNeighbourPrefetchJob = launchPreview {
            delay(PDF_NEIGHBOUR_PREFETCH_DELAY_MS)
            for (neighbour in neighbours) {
                if (openedPdfReference?.id != reference.id || activePdfSourceKey(reference) != sourceKey || cachedPdfPage(reference, neighbour, sourceKey) != null) return@launchPreview
                val archiveContext = openedArchivePdfContext
                val prefetched = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) {
                    if (archiveContext == null) attachmentPreview.pdfPage(reference, neighbour)
                    else attachmentPreview.archivePdfPage(reference, archiveContext.containerPath, archiveContext.entryPath, neighbour)
                }
                if (openedPdfReference?.id != reference.id || activePdfSourceKey(reference) != sourceKey) return@launchPreview
                cachePdfPage(reference, prefetched, sourceKey)
            }
        }
    }

    fun closePdfPreview() {
        pdfPreviewRequestGeneration += 1
        pdfNeighbourPrefetchJob?.cancel()
        pdfNeighbourPrefetchJob = null
        openedPdfReference = null
        openedArchivePdfContext = null
        val archive = archiveEntryReturnPreview.also { archiveEntryReturnPreview = null }
        state = state.copy(pdfPreview = null, pdfPreviewLoading = false, archivePreview = archive ?: state.archivePreview)
    }

    private fun activePdfSourceKey(reference: ConversationAttachmentReference): String = openedArchivePdfContext?.let { context ->
        "${reference.sha256}:${(context.containerPath + context.entryPath).joinToString("|")}"
    } ?: reference.sha256

    fun openVideoPreview(id: AttachmentId) {
        val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[id] ?: run { state = state.copy(notice = "该本地视频附件不可用。"); return }
        if (reference.mimeType != "video/mp4") { state = state.copy(notice = "该本地附件不是受支持的视频。"); return }
        launchPreview {
            val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.video(reference) }
            state = state.copy(videoPreview = preview.copy(positionMillis = videoPreviewPosition.positionFor(id)), notice = if (preview.bytes == null && preview.open == null) preview.unavailableReason else "正在打开本地视频并自动播放。")
        }
    }

    fun closeVideoPreview(positionMillis: Long) {
        state.videoPreview?.id?.let { saveVideoPreviewPosition(it, positionMillis) }
        val archive = archiveEntryReturnPreview.also { archiveEntryReturnPreview = null }
        state = state.copy(videoPreview = null, archivePreview = archive ?: state.archivePreview)
    }

    fun saveVideoPreviewPosition(id: AttachmentId, positionMillis: Long) {
        state.videoPreview?.takeIf { it.id == id && it.canTransfer }?.let { videoPreviewPosition.savePosition(id, positionMillis) }
    }

    fun openAudioPreview(id: AttachmentId) {
        val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[id] ?: run { state = state.copy(notice = "该本地音频附件不可用。"); return }
        if (reference.mimeType !in com.nanzhufeng.ai.domain.CONVERSATION_ALLOWED_AUDIO_MIME_TYPES) { state = state.copy(notice = "该本地附件不是受支持的音频。"); return }
        launchPreview {
            val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.audio(reference) }
            state = state.copy(audioPreview = preview.copy(positionMillis = audioPreviewPosition.positionFor(id)), notice = if (preview.bytes == null && preview.open == null) preview.unavailableReason else "正在打开本地音频并自动播放。")
        }
    }

    fun closeAudioPreview(positionMillis: Long) {
        state.audioPreview?.takeIf { it.canTransfer }?.id?.let { audioPreviewPosition.savePosition(it, positionMillis) }
        val archive = archiveEntryReturnPreview.also { archiveEntryReturnPreview = null }
        state = state.copy(audioPreview = null, archivePreview = archive ?: state.archivePreview)
    }

    fun openTextPreview(id: AttachmentId) {
        val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[id] ?: run { state = state.copy(notice = "该本地文本附件不可用。"); return }
        if (com.nanzhufeng.ai.domain.isSafeArchiveAttachment(reference.mimeType, reference.displayName)) {
            openArchivePreview(reference)
            return
        }
        launchPreview {
            val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.text(reference) }
            state = state.copy(textPreview = preview, notice = if (preview.text == null) preview.unavailableReason else "正在安全读取本地文本；不会执行文件内容。")
        }
    }

    private fun openArchivePreview(
        reference: ConversationAttachmentReference,
        containerPath: List<String> = emptyList(),
        directoryPath: List<String> = emptyList(),
    ) {
        launchPreview {
            val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.archive(reference, containerPath, directoryPath) }
            state = state.copy(
                archivePreview = preview,
                notice = preview.unavailableReason ?: "正在查看压缩包内容。",
            )
        }
    }

    fun openArchiveEntry(entry: com.nanzhufeng.ai.domain.AttachmentArchiveEntry) {
        val archive = state.archivePreview ?: return
        val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[archive.id] ?: run {
            state = state.copy(notice = "该压缩文件不可用。")
            return
        }
        if (entry.isDirectory) {
            openArchivePreview(reference, archive.containerPath, entry.path.split('/'))
            return
        }
        if (entry.mimeType == "application/zip") {
            openArchivePreview(reference, archive.containerPath + entry.path)
            return
        }
        launchPreview {
            when (val result = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.archiveEntry(reference, archive.containerPath, entry.path) }) {
                is com.nanzhufeng.ai.domain.AttachmentArchiveEntryReadResult.Rejected -> {
                    state = state.copy(notice = if (entry.mimeType == null) "暂不支持该文件类型。" else "该文件无法安全打开。")
                }
                is com.nanzhufeng.ai.domain.AttachmentArchiveEntryReadResult.Content -> {
                    val content = result.entry
                    if (content.mimeType == "application/pdf") {
                        archiveEntryReturnPreview = archive
                        openedPdfReference = reference
                        openedArchivePdfContext = ArchivePdfContext(archive.containerPath, content.path)
                        state = state.copy(archivePreview = null)
                        loadPdfPage(reference, 1)
                        return@launchPreview
                    }
                    archiveEntryReturnPreview = archive
                    state = when {
                        content.mimeType.startsWith("image/") -> state.copy(
                            archivePreview = null,
                            imagePreview = ConversationAttachmentOriginalPreview(archive.id, content.mimeType, content.path.substringAfterLast('/'), content.bytes.size.toLong(), content.bytes, canTransfer = false),
                            notice = "正在查看压缩包内图片。",
                        )
                        content.mimeType == "video/mp4" -> state.copy(
                            archivePreview = null,
                            videoPreview = ConversationAttachmentVideoPreview(archive.id, content.path.substringAfterLast('/'), content.bytes.size.toLong(), bytes = content.bytes, canTransfer = false),
                            notice = "正在播放压缩包内视频。",
                        )
                        content.mimeType in com.nanzhufeng.ai.domain.CONVERSATION_ALLOWED_AUDIO_MIME_TYPES -> state.copy(
                            archivePreview = null,
                            audioPreview = ConversationAttachmentAudioPreview(archive.id, content.path.substringAfterLast('/'), content.bytes.size.toLong(), content.mimeType, bytes = content.bytes, canTransfer = false),
                            notice = "正在播放压缩包内音频。",
                        )
                        content.mimeType in com.nanzhufeng.ai.domain.TEXT_ATTACHMENT_MIME_TYPES -> state.copy(
                            archivePreview = null,
                            textPreview = com.nanzhufeng.ai.domain.inertConversationAttachmentTextPreview(
                                archive.id,
                                content.path.substringAfterLast('/'),
                                content.mimeType,
                                content.bytes.size.toLong(),
                                content.bytes,
                                canTransfer = false,
                            ),
                            notice = "正在查看压缩包内文件。",
                        )
                        else -> {
                            archiveEntryReturnPreview = null
                            state.copy(notice = "暂不支持该文件类型。")
                        }
                    }
                }
            }
        }
    }

    fun closeTextPreview() {
        val returnArchive = archiveEntryReturnPreview.also { archiveEntryReturnPreview = null }
        if (returnArchive != null) {
            state = state.copy(textPreview = null, archivePreview = returnArchive)
            return
        }
        val archive = state.archivePreview
        if (archive != null && archive.directoryPath.isNotEmpty()) {
            val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[archive.id]
            if (reference != null) openArchivePreview(reference, archive.containerPath, archive.directoryPath.dropLast(1))
            else state = state.copy(archivePreview = null)
            return
        }
        if (archive != null && archive.containerPath.isNotEmpty()) {
            val reference = (currentAttachmentReferences + temporaryAttachmentReferences)[archive.id]
            if (reference != null) openArchivePreview(reference, archive.containerPath.dropLast(1))
            else state = state.copy(archivePreview = null)
            return
        }
        state = state.copy(textPreview = null, archivePreview = null)
    }

    fun ensureAttachmentPreview(reference: ConversationAttachmentReference) {
        if (state.attachmentPreviews.containsKey(reference.id) || !attachmentPreviewRequests.add(reference.id)) return
        launchPreview {
            try {
                val preview = withContext(com.nanzhufeng.ai.domain.AttachmentPreviewWork.dispatcher) { attachmentPreview.project(reference) }
                val current = (currentAttachmentReferences + temporaryAttachmentReferences)[reference.id]
                if (current == reference) {
                    state = state.copy(attachmentPreviews = state.attachmentPreviews + (reference.id to preview))
                }
            } finally {
                attachmentPreviewRequests.remove(reference.id)
            }
        }
    }

    fun savedVideoPosition(id: AttachmentId): Long = videoPreviewPosition.positionFor(id)

    private suspend fun applyTemporaryRecovery(recovery: TemporaryConversationRecovery, notice: String?) {
        val previousIds = temporaryAttachmentReferences.keys
        val references = withContext(Dispatchers.IO) {
            recovery.draftAttachmentIds.mapNotNull { id -> attachmentPreview.referenceFor(id) }.associateBy { it.id }
        }
        val previews = withContext(Dispatchers.IO) {
            references.values.associate { reference -> reference.id to attachmentPreview.project(reference) }
        }
        temporaryAttachmentReferences = references
        state = state.copy(
            temporaryRecovery = recovery,
            attachmentPreviews = (state.attachmentPreviews - previousIds) + previews,
            notice = notice,
        )
    }

    fun enterTemporaryConversation() {
        viewModelScope.launch {
            val recovery = withContext(Dispatchers.IO) { temporary.enterOrRestore() }
            applyTemporaryRecovery(recovery, TemporaryConversationIsolation.entryNotice())
        }
    }

    fun updateTemporaryDraft(text: String) {
        val current = state.temporaryRecovery ?: return
        viewModelScope.launch {
            val recovery = withContext(Dispatchers.IO) { temporary.updateDraft(text, current.draftAttachmentIds) }
            applyTemporaryRecovery(recovery, null)
        }
    }

    fun removeTemporaryDraftAttachment(id: AttachmentId) {
        if (state.temporaryRecovery == null) return
        viewModelScope.launch {
            val recovery = withContext(Dispatchers.IO) { temporary.removeDraftAttachment(id) }
            applyTemporaryRecovery(recovery, null)
        }
    }

    fun submitTemporaryDraft() {
        viewModelScope.launch {
            val recovery = withContext(Dispatchers.IO) { temporary.appendOfflineMessage() }
            applyTemporaryRecovery(recovery, TemporaryConversationIsolation.sentNotice())
        }
    }

    /** This opaque local field is not P6-G model selection and never calls a Provider. */
    fun updateTemporaryModelOverride(modelId: String?) {
        viewModelScope.launch {
            val recovery = withContext(Dispatchers.IO) {
                temporary.updateModelOverride(modelId?.trim()?.takeIf { it.isNotEmpty() })
            }
            applyTemporaryRecovery(recovery, "临时模型标识仅保存在本次临时会话；没有选择或调用模型。")
        }
    }

    /** Returning to NORMAL is a view-mode change only: the isolated record remains until expiry. */
    fun leaveTemporaryConversation() {
        if (state.temporaryRecovery == null) return
        val temporaryPreviewIds = temporaryAttachmentReferences.keys
        temporaryAttachmentReferences = emptyMap()
        state = state.copy(
            temporaryRecovery = null,
            attachmentPreviews = state.attachmentPreviews - temporaryPreviewIds,
            notice = "已返回普通聊天；临时内容仍可在 24 小时内继续。",
        )
    }

    fun onTemporaryVisualPickerResults(uris: List<Uri>) {
        onTemporaryAttachmentPickerResults(uris) { uri ->
            when (val opened = galleryReader.openConversationVisual(uri)) {
                is AndroidVisualAttachmentOpenResult.Opened -> PickedConversationAttachment.Opened(opened.selection)
                is AndroidVisualAttachmentOpenResult.Rejected -> PickedConversationAttachment.Rejected("图片或视频不可读取，临时草稿未改变。")
            }
        }
    }

    fun onTemporaryDocumentPickerResults(uris: List<Uri>) {
        onTemporaryAttachmentPickerResults(uris) { uri ->
            when (val opened = documentReader.open(uri)) {
                is AndroidDocumentOpenResult.Opened -> PickedConversationAttachment.Opened(opened.selection)
                AndroidDocumentOpenResult.Cancelled -> PickedConversationAttachment.Rejected("文件选择已取消，临时草稿未改变。")
                is AndroidDocumentOpenResult.Rejected -> PickedConversationAttachment.Rejected(opened.reason)
            }
        }
    }

    private fun onTemporaryAttachmentPickerResults(uris: List<Uri>, open: (Uri) -> PickedConversationAttachment) {
        viewModelScope.launch {
            if (uris.isEmpty()) {
                state = state.copy(notice = "已取消选择，临时草稿未改变。")
                return@launch
            }
            val outcome = withContext(Dispatchers.IO) {
                var added = 0
                var duplicates = 0
                var recovery: TemporaryConversationRecovery? = null
                val rejected = mutableListOf<String>()
                uris.forEach { uri ->
                    when (val picked = open(uri)) {
                        is PickedConversationAttachment.Rejected -> rejected += picked.reason
                        is PickedConversationAttachment.Opened -> when (val result = addTemporaryAttachment.add(picked.selection)) {
                            is TemporaryAttachmentResult.Added -> {
                                recovery = result.recovery
                                if (result.wasAlreadyAttached) duplicates += 1 else added += 1
                            }
                            TemporaryAttachmentResult.Cancelled -> Unit
                            is TemporaryAttachmentResult.Rejected -> rejected += result.reason
                        }
                    }
                }
                AttachmentBatchOutcome(added, duplicates, rejected, recovery)
            }
            val notice = attachmentBatchNotice(outcome, "临时会话")
            outcome.temporaryRecovery?.let { applyTemporaryRecovery(it, notice) } ?: run { state = state.copy(notice = notice) }
        }
    }

    private fun attachmentBatchNotice(outcome: AttachmentBatchOutcome, destination: String): String = when {
        outcome.addedCount > 0 -> buildString {
            append("已加入 ${outcome.addedCount} 项附件到${destination}，仅本地保存。")
            if (outcome.duplicateCount > 0) append(" ${outcome.duplicateCount} 项已存在。")
            if (outcome.rejectionReasons.isNotEmpty()) append(" 另有 ${outcome.rejectionReasons.size} 项未加入：${outcome.rejectionReasons.first()}")
        }
        outcome.duplicateCount > 0 -> "所选附件已在${destination}草稿中，未重复添加。"
        else -> outcome.rejectionReasons.firstOrNull() ?: "已取消选择，草稿未改变。"
    }

    fun onConversationVisualPickerResults(uris: List<Uri>) {
        onConversationAttachmentPickerResults(uris) { uri ->
            when (val opened = galleryReader.openConversationVisual(uri)) {
                is AndroidVisualAttachmentOpenResult.Opened -> PickedConversationAttachment.Opened(opened.selection)
                is AndroidVisualAttachmentOpenResult.Rejected -> PickedConversationAttachment.Rejected("图片或视频不可读取；当前会话草稿未改变。")
            }
        }
    }

    fun onConversationDocumentPickerResults(uris: List<Uri>) {
        onConversationAttachmentPickerResults(uris) { uri ->
            when (val opened = documentReader.open(uri)) {
                is AndroidDocumentOpenResult.Opened -> PickedConversationAttachment.Opened(opened.selection)
                AndroidDocumentOpenResult.Cancelled -> PickedConversationAttachment.Rejected("文件选择已取消，当前会话草稿未改变。")
                is AndroidDocumentOpenResult.Rejected -> PickedConversationAttachment.Rejected(opened.reason)
            }
        }
    }

    /** TEMP camera imports the original TakePicture bytes before deleting the app-private capture source. */
    fun onTemporaryCameraResult(uri: Uri?, captured: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (!captured || uri == null) {
                    galleryReader.discardAppPrivateCapture(uri)
                    return@withContext TemporaryAttachmentResult.Cancelled
                }
                try {
                    when (val opened = galleryReader.openConversationVisual(uri)) {
                        is AndroidVisualAttachmentOpenResult.Opened -> addTemporaryAttachment.add(opened.selection)
                        is AndroidVisualAttachmentOpenResult.Rejected -> TemporaryAttachmentResult.Rejected("相机原图不可读取，临时草稿未改变。")
                    }
                } finally {
                    galleryReader.discardAppPrivateCapture(uri)
                }
            }
            when (result) {
                is TemporaryAttachmentResult.Added -> applyTemporaryRecovery(result.recovery, "相机原图已加入临时会话，仅本地引用。")
                TemporaryAttachmentResult.Cancelled -> state = state.copy(notice = "已取消拍照，临时草稿没有改变。")
                is TemporaryAttachmentResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    fun reportCameraCaptureUnavailable(temporary: Boolean) {
        state = state.copy(
            notice = if (temporary) {
                "无法创建本机相机临时文件，临时草稿没有改变。"
            } else {
                "无法创建本机相机临时文件，当前会话草稿没有改变。"
            },
        )
    }

    fun onTemporaryDocumentPickerResult(uri: Uri?) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                when (val opened = documentReader.open(uri)) {
                    AndroidDocumentOpenResult.Cancelled -> TemporaryAttachmentResult.Cancelled
                    is AndroidDocumentOpenResult.Rejected -> TemporaryAttachmentResult.Rejected(opened.reason)
                    is AndroidDocumentOpenResult.Opened -> addTemporaryAttachment.add(opened.selection)
                }
            }
            when (result) {
                is TemporaryAttachmentResult.Added -> applyTemporaryRecovery(result.recovery, "文件已加入临时会话，仅本地引用。")
                TemporaryAttachmentResult.Cancelled -> state = state.copy(notice = "已取消选择，临时草稿未改变。")
                is TemporaryAttachmentResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    fun selectConversation(id: com.nanzhufeng.ai.domain.ConversationId) {
        if (id == state.selectedConversationId) return
        appEntryPending = false
        when (state.surface) {
            ConversationSurface.CHAT -> selectedChatConversationId = id
            ConversationSurface.WORK -> selectedWorkConversationId = id
        }
        state = state.copy(
            selectedConversationId = id,
            isSending = id in state.runningConversationIds,
            unreadConversationIds = state.unreadConversationIds - id,
        )
        // Selection changes only the UI projection. The service continues every active request,
        // while this conversation restores its own sending state.
        reload(keepSending = id in state.runningConversationIds, targetSurface = state.surface, selectedBefore = id)
    }

    fun clearConversationWatchLater(id: com.nanzhufeng.ai.domain.ConversationId) {
        if (id !in state.watchLaterAtEpochMs) return
        conversationReadMarkerStore.clearWatchLater(id)
        state = state.copy(watchLaterAtEpochMs = state.watchLaterAtEpochMs - id)
    }

    fun markConversationWatchLater(conversation: Conversation) {
        val markedAt = System.currentTimeMillis()
        conversationReadMarkerStore.markWatchLater(conversation.id, markedAt)
        state = state.copy(
            watchLaterAtEpochMs = state.watchLaterAtEpochMs + (conversation.id to markedAt),
            notice = "已标为未读；点击进入后提醒会消失。",
        )
    }

    /** A launcher shortcut may reopen only an existing, active local conversation. */
    fun openConversationShortcut(id: com.nanzhufeng.ai.domain.ConversationId) {
        appEntryPending = false
        val request = ++projectionGeneration
        viewModelScope.launch {
            val conversation = withContext(Dispatchers.IO) { repository.findById(id)?.conversation }
            if (request != projectionGeneration) return@launch
            when {
                conversation == null -> state = state.copy(notice = "该对话已不存在，未打开。")
                conversation.deletedAt != null -> state = state.copy(notice = "该对话已在回收站，未从桌面快捷方式打开。")
                conversation.archivedAt != null -> state = state.copy(notice = "该对话已归档，请先在对话管理中恢复。")
                else -> {
                    when (conversation.surface) {
                        ConversationSurface.CHAT -> selectedChatConversationId = conversation.id
                        ConversationSurface.WORK -> selectedWorkConversationId = conversation.id
                    }
                    state = state.copy(
                        surface = conversation.surface,
                        selectedConversationId = conversation.id,
                        listScope = ConversationListScope.ACTIVE,
                    )
                    reload(targetSurface = conversation.surface, selectedBefore = conversation.id)
                }
            }
        }
    }

    /**
     * The visual transcript is shared, while this switch changes its persisted content owner.
     * Work is a dedicated local conversation surface, never a projection of the selected chat.
     */
    fun referenceMessageToOtherArea(messageId: MessageNodeId) {
        if (!com.nanzhufeng.ai.domain.ProductScope.workspacesVisible) return
        val conversationId = state.selectedConversationId ?: return
        onReferenceMessage?.invoke(conversationId, messageId)
    }

    fun selectSurface(surface: ConversationSurface) {
        if (!com.nanzhufeng.ai.domain.ProductScope.canOpen(surface)) return
        if (ownedSurface != null && surface != ownedSurface) {
            onAreaRequested?.invoke(surface)
            return
        }
        val request = ++surfaceRequestGeneration
        val selectedBefore = when (surface) {
            ConversationSurface.CHAT -> selectedChatConversationId
            ConversationSurface.WORK -> selectedWorkConversationId
        }
        // A second tap on the surface that is still visible cancels an in-flight swap instead
        // of allowing its stale background read to replace the canvas afterwards.
        if (state.surface == surface && !state.isLoading) {
            state = state.copy(isCreating = false, notice = null)
            return
        }
        if (surface == ConversationSurface.WORK && selectedBefore == null) {
            state = state.copy(isCreating = true)
            viewModelScope.launch {
                val existing = withContext(Dispatchers.IO) {
                    (repository as? ConversationSurfaceRepository)
                        ?.listActive(ConversationSurface.WORK)
                        ?.firstOrNull()
                }
                if (request != surfaceRequestGeneration) return@launch
                if (existing != null) {
                    selectedWorkConversationId = existing.id
                    state = state.copy(isCreating = false)
                    reload(targetSurface = ConversationSurface.WORK, selectedBefore = existing.id, requestedSurfaceGeneration = request)
                } else {
                    // WORK belongs to a user-created Project. Do not silently create an
                    // unassigned generic "工作" conversation merely by opening the surface.
                    state = state.copy(isCreating = false)
                    reload(targetSurface = ConversationSurface.WORK, selectedBefore = null, requestedSurfaceGeneration = request)
                }
            }
        } else {
            reload(targetSurface = surface, selectedBefore = selectedBefore, requestedSurfaceGeneration = request)
        }
    }

    fun setListScope(scope: ConversationListScope) {
        if (state.listScope == scope) return
        cancelPendingSearch()
        state = state.copy(listScope = scope, searchResults = emptyList(), attachmentSearchResults = emptyList(), glmOcrSearchResults = emptyList(), searchAttachmentPreviews = emptyMap(), searchAttachmentTextPreviews = emptyMap(), searchQuery = "", searchSubmittedQuery = "", searchResultsQuery = "", searchPanelOpen = false, searchHistoryOpen = false, searchHistoryHighlightedQuery = null, searchHistoryManuallyOpened = false)
        reload()
    }

    fun updateSearchQuery(query: String) {
        state = state.copy(
            searchQuery = query,
            searchHistoryOpen = false,
            searchHistoryHighlightedQuery = null,
            searchHistoryManuallyOpened = false,
        )
    }

    fun browseSearch(category: ConversationSearchCategory? = null) {
        state = state.copy(searchQuery = "", searchSubmittedQuery = "", searchCategory = category ?: state.searchCategory)
        executeSearch(closeHistoryOnComplete = true)
    }

    fun selectSearchCategory(category: ConversationSearchCategory) {
        if (state.searchCategory == category) return
        cancelPendingSearch()
        searchPreviewRequests.clear()
        state = state.copy(searchCategory = category, searchResults = emptyList(), attachmentSearchResults = emptyList(), glmOcrSearchResults = emptyList(), searchAttachmentPreviews = emptyMap(), searchAttachmentTextPreviews = emptyMap(), searchPanelOpen = false, searchHistoryOpen = false, searchHistoryHighlightedQuery = null, searchHistoryManuallyOpened = false)
        executeSearch(closeHistoryOnComplete = true)
    }

    fun openSearchHistory() {
        val recentHistory = searchHistory.recent(state.listScope)
        state = state.copy(
            searchHistory = recentHistory,
            searchHistoryOpen = true,
            searchHistoryHighlightedQuery = bestSearchHistoryMatch(state.searchQuery, recentHistory),
            searchHistoryManuallyOpened = true,
        )
    }
    fun closeSearchHistory() { state = state.copy(searchHistoryOpen = false, searchHistoryHighlightedQuery = null, searchHistoryManuallyOpened = false) }
    fun fillSearchHistory(query: String) { updateSearchQuery(query) }
    fun clearSearchHistory() { searchHistory.clear(state.listScope); state = state.copy(searchHistory = emptyList(), searchHistoryHighlightedQuery = null) }
    fun removeSearchHistory(query: String) {
        val scope = state.listScope
        searchHistory.remove(query, scope)
        val recent = searchHistory.recent(scope)
        state = state.copy(searchHistory = recent, searchHistoryHighlightedQuery = bestSearchHistoryMatch(state.searchQuery, recent))
    }

    /** IME Search and the explicit search control commit the completed draft. */
    fun submitSearch() {
        val query = state.searchQuery.trim()
        val scope = state.listScope
        if (query.isNotEmpty()) searchHistory.record(query, scope)
        state = state.copy(
            searchSubmittedQuery = query,
            searchHistory = searchHistory.recent(scope),
            searchHistoryOpen = false,
            searchHistoryHighlightedQuery = null,
            searchHistoryManuallyOpened = false,
        )
        executeSearch(closeHistoryOnComplete = false)
    }

    private fun cancelPendingSearch() {
        searchExecutionJob?.cancel()
        searchExecutionJob = null
    }

    private fun executeSearch(closeHistoryOnComplete: Boolean) {
        val query = state.searchSubmittedQuery
        val browsing = query.isBlank()
        val category = state.searchCategory
        val scope = state.listScope
        searchExecutionJob?.cancel()
        searchExecutionJob = viewModelScope.launch {
            // Each catalogue has an independent local owner.  Loading them concurrently keeps
            // the All tab bounded by its slowest query rather than serially waiting for text,
            // attachments and OCR documents before Compose can present the next category.
            val (results, attachments, glmOcrDocuments) = coroutineScope {
                val text = async(Dispatchers.IO) {
                    if (category == ConversationSearchCategory.TEXT || category == ConversationSearchCategory.ALL) {
                        if (browsing) searchConversations.browse(scope) else searchConversations.execute(query, scope)
                    } else emptyList()
                }
                val attachment = async(Dispatchers.IO) {
                    if (browsing) searchConversationAttachments.browse(category, scope)
                    else searchConversationAttachments.execute(query, category, scope)
                }
                val ocr = async(Dispatchers.IO) { glmOcr.searchDocuments(query, category) }
                Triple(text.await(), attachment.await(), ocr.await())
            }
            if (state.searchSubmittedQuery == query && state.searchCategory == category && state.listScope == scope) {
                searchPreviewRequests.clear()
                state = state.copy(
                    searchResults = results,
                    searchResultsQuery = query,
                    attachmentSearchResults = attachments,
                    glmOcrSearchResults = glmOcrDocuments,
                    searchAttachmentPreviews = emptyMap(),
                    searchAttachmentTextPreviews = emptyMap(),
                    searchPanelOpen = false,
                    searchHistoryOpen = if (closeHistoryOnComplete) false else state.searchHistoryOpen,
                    searchHistoryHighlightedQuery = if (closeHistoryOnComplete) null else state.searchHistoryHighlightedQuery,
                    searchHistoryManuallyOpened = if (closeHistoryOnComplete) false else state.searchHistoryManuallyOpened,
                    searchHistory = searchHistory.recent(scope),
                )
            }
        }
    }

    /** A Lazy list/grid calls this only for composed attachment rows. Full catalogue discovery
     * remains metadata-only, while visible images, video posters and file excerpts become useful. */
    fun ensureSearchAttachmentPreview(reference: ConversationAttachmentReference) {
        if (state.searchAttachmentPreviews.containsKey(reference.id) || !searchPreviewRequests.add(reference.id)) return
        viewModelScope.launch {
            try {
                val preview = withContext(Dispatchers.IO) { attachmentPreview.project(reference) }
                if (state.attachmentSearchResults.any { it.attachment.id == reference.id } || state.glmOcrSearchResults.any { it.attachment.id == reference.id }) {
                    state = state.copy(
                        searchAttachmentPreviews = state.searchAttachmentPreviews + (reference.id to preview),
                        searchAttachmentTextPreviews = preview.textPreview?.let { text ->
                            state.searchAttachmentTextPreviews + (reference.id to text)
                        } ?: state.searchAttachmentTextPreviews,
                    )
                }
            } finally {
                searchPreviewRequests.remove(reference.id)
            }
        }
    }

    fun closeSearchPanel() { state = state.copy(searchPanelOpen = false) }

    fun openSearchHit(hit: ConversationSearchHit) {
        val query = state.searchResultsQuery.takeIf { it.isNotEmpty() && hit.messageNodeId != null }
        viewModelScope.launch {
            val target = withContext(Dispatchers.IO) {
                val snapshot = repository.findById(hit.conversationId) ?: return@withContext null
                val messageId = hit.messageNodeId ?: return@withContext snapshot
                val leafId = conversationSearchLeafForMessage(snapshot, messageId) ?: return@withContext snapshot
                if (leafId == snapshot.conversation.currentLeafMessageId) snapshot
                else when (val switched = switchBranch.execute(snapshot, leafId)) {
                    is ConversationMutationResult.Saved -> switched.snapshot
                    is ConversationMutationResult.Rejected -> null
                }
            }
            if (target == null) {
                state = state.copy(notice = "搜索结果对应的本地对话或分支已变化，请刷新搜索后重试。")
                return@launch
            }
            selectedChatConversationId = hit.conversationId
            state = state.copy(
                surface = ConversationSurface.CHAT,
                selectedConversationId = hit.conversationId,
                searchPanelOpen = false,
                searchAnchorMessageId = hit.messageNodeId,
                searchAnchorQuery = query,
                searchAnchorAttachmentId = null,
                searchAnchorRequestId = state.searchAnchorRequestId + 1L,
            )
            reload()
        }
    }

    fun locateSearchAttachment(hit: ConversationAttachmentSearchHit) {
        selectedChatConversationId = hit.conversationId
        state = state.copy(
            surface = ConversationSurface.CHAT,
            selectedConversationId = hit.conversationId,
            searchPanelOpen = false,
            searchAnchorMessageId = hit.messageNodeId,
            searchAnchorQuery = null,
            searchAnchorAttachmentId = hit.attachment.id,
            searchAnchorRequestId = state.searchAnchorRequestId + 1L,
        )
        reload()
    }

    fun deleteSearchAttachment(hit: ConversationAttachmentSearchHit) {
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { deletePersistedAttachment.execute(hit) }) {
                is DeletePersistedConversationAttachmentResult.Rejected -> {
                    state = state.copy(notice = result.reason)
                }
                is DeletePersistedConversationAttachmentResult.Removed -> {
                    val remainingHits = state.attachmentSearchResults.filterNot { current ->
                        current.conversationId == hit.conversationId &&
                            current.messageNodeId == hit.messageNodeId &&
                            current.attachment.id == hit.attachment.id
                    }
                    val stillVisible = remainingHits.any { it.attachment.id == hit.attachment.id }
                    searchPreviewRequests.remove(hit.attachment.id)
                    state = state.copy(
                        attachmentSearchResults = remainingHits,
                        searchAttachmentPreviews = if (stillVisible) state.searchAttachmentPreviews else state.searchAttachmentPreviews - hit.attachment.id,
                        searchAttachmentTextPreviews = if (stillVisible) state.searchAttachmentTextPreviews else state.searchAttachmentTextPreviews - hit.attachment.id,
                    )
                    val notice = when {
                        result.cleanupPending -> "附件引用已删除；消息和对话保留，物理文件清理失败，目录记录已保留。"
                        result.sharedReferenceCount > 0 -> "附件已从该消息移除；消息和对话保留，共享文件仍被其他位置引用。"
                        result.privateFileDeleted -> "附件已删除；所属消息和对话保留，最后一份受管附件资产已清理。"
                        else -> "附件引用已删除；所属消息和对话保留。"
                    }
                    reload(notice)
                }
            }
        }
    }

    fun deleteGlmOcrSearchDocument(hit: GlmOcrDocumentSearchHit) {
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { glmOcr.delete(hit.taskId) }) {
                is com.nanzhufeng.ai.domain.GlmOcrDeleteResult.Rejected -> {
                    state = state.copy(notice = result.reason)
                }
                is com.nanzhufeng.ai.domain.GlmOcrDeleteResult.Deleted -> {
                    val removedIds = state.glmOcrSearchResults
                        .filter { it.taskId == hit.taskId }
                        .mapTo(mutableSetOf()) { it.attachment.id }
                    removedIds.forEach(searchPreviewRequests::remove)
                    state = state.copy(
                        glmOcrSearchResults = state.glmOcrSearchResults.filterNot { it.taskId == hit.taskId },
                        searchAttachmentPreviews = state.searchAttachmentPreviews - removedIds,
                        searchAttachmentTextPreviews = state.searchAttachmentTextPreviews - removedIds,
                        notice = if (result.retainedSharedAttachmentCount > 0) {
                            "南枫转写记录已删除；${result.retainedSharedAttachmentCount} 个共享文件仍被其他位置引用。"
                        } else {
                            "南枫转写记录及其本机文件已删除。"
                        },
                    )
                    executeSearch(closeHistoryOnComplete = false)
                }
            }
        }
    }

    fun manageCurrent(action: ConversationManagementAction, title: String? = null) {
        val conversation = state.conversations.firstOrNull { it.id == state.selectedConversationId } ?: return
        manage(conversation, action, title)
    }

    fun manage(conversation: Conversation, action: ConversationManagementAction, title: String? = null, projectId: String? = null) {
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) {
                manageConversation.execute(ConversationManagementIntent(ConversationManagementIntentId.new(), conversation.id, action, conversation.revision, title, projectId))
            }) {
                is ConversationManagementResult.Applied -> reload(managementNotice(action, result.snapshot.conversation.title))
                is ConversationManagementResult.Replayed -> reload("已回读相同本地管理操作。")
                is ConversationManagementResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    suspend fun rename(conversation: Conversation, title: String): String? {
        val result = try {
            withContext(Dispatchers.IO) { manageConversation.rename(conversation, title) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return "未能保存标题，请重试。"
        }
        reload(keepSending = state.isSending)
        return when (result) {
            is ConversationManagementResult.Applied, is ConversationManagementResult.Replayed -> null
            is ConversationManagementResult.Rejected -> result.reason
        }
    }

    fun permanentlyDelete(conversation: Conversation) {
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { repository.permanentlyDelete(conversation.id, conversation.revision) }) {
                ConversationPurgeResult.Deleted -> reload("已永久删除会话。")
                is ConversationPurgeResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    /** Bulk recycle-bin cleanup reuses the same irreversible owner as a single permanent delete. */
    fun permanentlyDeleteConversations(conversations: List<Conversation>) {
        val targets = conversations.distinctBy { it.id.value }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val outcomes = withContext(Dispatchers.IO) {
                targets.map { conversation -> repository.permanentlyDelete(conversation.id, conversation.revision) }
            }
            val completed = outcomes.count { it is ConversationPurgeResult.Deleted }
            val rejected = outcomes.filterIsInstance<ConversationPurgeResult.Rejected>()
            if (completed > 0) {
                val notice = if (rejected.isEmpty()) {
                    "已永久删除 $completed 个回收站会话。"
                } else {
                    "已永久删除 $completed 个回收站会话；${rejected.size} 个未完成：${rejected.first().reason}"
                }
                reload(notice)
            } else {
                state = state.copy(notice = "回收站未清空：${rejected.firstOrNull()?.reason ?: "本机操作未完成。"}")
            }
        }
    }

    /**
     * The drawer's batch editor never bypasses the existing soft-delete owner.  Every
     * selected local conversation gets its own idempotent management intent so a
     * concurrent revision can be reported as a partial result instead of being hidden.
     */
    fun softDeleteConversations(conversations: List<Conversation>) {
        val targets = conversations.distinctBy { it.id.value }
        if (targets.isEmpty()) return
        viewModelScope.launch {
            val outcomes = withContext(Dispatchers.IO) {
                targets.map { conversation ->
                    manageConversation.execute(
                        ConversationManagementIntent(
                            id = ConversationManagementIntentId.new(),
                            conversationId = conversation.id,
                            action = ConversationManagementAction.SOFT_DELETE,
                            expectedRevision = conversation.revision,
                        ),
                    )
                }
            }
            val completed = outcomes.count {
                it is ConversationManagementResult.Applied || it is ConversationManagementResult.Replayed
            }
            val rejected = outcomes.filterIsInstance<ConversationManagementResult.Rejected>()
            if (completed > 0) {
                val notice = if (rejected.isEmpty()) {
                    "已将 $completed 个会话移入回收站。"
                } else {
                    "已将 $completed 个会话移入回收站；${rejected.size} 个未完成：${rejected.first().reason}"
                }
                reload(notice)
            } else {
                state = state.copy(notice = "所选会话未移入回收站：${rejected.firstOrNull()?.reason ?: "本机操作未完成。"}")
            }
        }
    }

    fun assignProject(conversation: Conversation, projectId: com.nanzhufeng.ai.domain.ProjectId?) =
        manage(conversation, if (projectId == null) ConversationManagementAction.REMOVE_PROJECT else ConversationManagementAction.ASSIGN_PROJECT, projectId = projectId?.value)

    fun exportCurrentConversation() {
        val id = state.selectedConversationId ?: return
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { exportConversation.execute(id) }) {
                is ConversationExportResult.Success -> state = state.copy(notice = "已导出 ${result.export.fileName} · ${result.export.sha256.take(12)} · 当前路径")
                ConversationExportResult.MissingConversation -> state = state.copy(notice = "会话未能从本机回读，未导出。")
                ConversationExportResult.Cancelled -> state = state.copy(notice = "导出已取消，未留下成功文件。")
                is ConversationExportResult.Failed -> state = state.copy(notice = "导出未完成，未报告为成功。")
            }
        }
    }

    fun createDevelopmentConversation() {
        if (state.isCreating) return
        val surface = state.surface
        // A new-chat entry resumes its own unsent draft; it never borrows another surface.
        state = state.copy(isCreating = true, notice = null, listScope = ConversationListScope.ACTIVE)
        viewModelScope.launch {
            val result = draftMutationMutex.withLock {
                withContext(Dispatchers.IO) { createConversation.resumeOrCreateDraft(surface = surface) }
            }
            when (result) {
                is ConversationMutationResult.Saved -> {
                    when (surface) {
                        ConversationSurface.CHAT -> selectedChatConversationId = result.snapshot.conversation.id
                        ConversationSurface.WORK -> selectedWorkConversationId = result.snapshot.conversation.id
                    }
                    state = state.copy(selectedConversationId = result.snapshot.conversation.id, isCreating = false)
                    reload(
                        notice = if (surface == ConversationSurface.CHAT) "已打开新对话。" else "已打开独立工作内容。",
                        targetSurface = surface,
                        selectedBefore = result.snapshot.conversation.id,
                    )
                }
                is ConversationMutationResult.Rejected -> state = state.copy(isCreating = false, notice = result.reason)
            }
        }
    }

    /** A work conversation is born inside the explicitly selected local Project. */
    fun createWorkConversation(projectId: com.nanzhufeng.ai.domain.ProjectId) {
        if (state.isCreating) return
        state = state.copy(isCreating = true, notice = null)
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) {
                createConversation.resumeOrCreateDraft(projectId = projectId.value, surface = ConversationSurface.WORK)
            }) {
                is ConversationMutationResult.Saved -> {
                    selectedWorkConversationId = result.snapshot.conversation.id
                    state = state.copy(isCreating = false, selectedConversationId = result.snapshot.conversation.id)
                    reload(
                        notice = "已在当前项目创建工作对话。",
                        targetSurface = ConversationSurface.WORK,
                        selectedBefore = result.snapshot.conversation.id,
                    )
                }
                is ConversationMutationResult.Rejected -> state = state.copy(isCreating = false, notice = result.reason)
            }
        }
    }

    fun updateDraft(text: String) {
        val id = state.selectedConversationId ?: return
        val current = state.draft ?: return
        if (state.isSending) return
        state = state.copy(
            draft = current.copy(text = text),
            sendError = null,
            sendErrorConversationId = null,
            notice = null,
        )
        val generation = ++draftSaveGeneration
        viewModelScope.launch {
            val result = draftMutationMutex.withLock {
                withContext(Dispatchers.IO) { saveDraft.execute(id, text, current.attachments) }
            }
            if (generation != draftSaveGeneration) return@launch
            when (result) {
                is ConversationDraftResult.Saved -> state = state.copy(draft = result.draft)
                is ConversationDraftResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    fun submitCurrentDraft(disclosedConversationId: com.nanzhufeng.ai.domain.ConversationId?, egressAuthorization: NormalChatEgressAuthorization?) {
        val id = state.selectedConversationId ?: return
        val draft = state.draft ?: return
        if (state.isSending) return
        if (id != disclosedConversationId) return
        // The receipt was created by the rendered send affordance. Reject a stale draft before saving.
        if (state.surface == ConversationSurface.CHAT && egressAuthorization?.matches(draft) != true) {
            state = state.copy(sendError = if (egressAuthorization == null) "所选模型的目录尚未就绪，请检查该平台是否已启用并保存 Key，稍候重试。" else "当前内容或模型披露已变化，请检查模型设置与草稿后重试。", sendErrorConversationId = id)
            return
        }
        // Older text-save jobs may already be running. The mutex makes them finish before this
        // exact visible draft is persisted, so clicking send cannot submit an older empty draft.
        ++draftSaveGeneration
        state = state.copy(
            isSending = true,
            runningConversationIds = if (
                state.surface == ConversationSurface.CHAT && normalChatBackgroundExecution.ownsExecution()
            ) state.runningConversationIds + id else state.runningConversationIds,
            sendError = null,
            sendErrorConversationId = null,
            notice = null,
            normalSendRecovery = null,
            normalSendRetryInProgress = false,
        )
        viewModelScope.launch {
            if (state.surface == ConversationSurface.CHAT) {
                if (!checkpointBeforeGeneration(id)) return@launch
                val saved = draftMutationMutex.withLock {
                    val saved = withContext(Dispatchers.IO) { saveDraft.execute(id, draft.text, draft.attachments) }
                    saved
                }
                if (saved !is ConversationDraftResult.Saved) {
                    state = state.copy(
                        isSending = false,
                        runningConversationIds = state.runningConversationIds - id,
                        sendError = normalChatResultLabel(NormalChatOpenRouterExecutor.Code.DRAFT_UNAVAILABLE, sent = false),
                        sendErrorConversationId = id,
                    )
                    return@launch
                }
                // Android production transfers the entire actual request to the foreground
                // service. The ViewModel never owns its socket or stream callbacks.
                if (normalChatBackgroundExecution.ownsExecution()) {
                    if (!normalChatBackgroundExecution.begin(id, NormalChatBackgroundOperation.SEND, egressAuthorization)) {
                        state = state.copy(
                            isSending = false,
                            runningConversationIds = state.runningConversationIds - id,
                            sendError = "系统未能启动后台生成；本次没有向服务商发送内容。",
                            sendErrorConversationId = id,
                        )
                    } else {
                        reload(keepSending = true)
                    }
                    return@launch
                }
                val result = withContext(Dispatchers.IO) {
                            normalChatOpenRouterExecutor.execute(
                                id,
                                authorization = egressAuthorization,
                                onLocalSubmission = {
                                    // User and assistant placeholder are durable before the first
                                    // SSE chunk, so a failed send has a stable in-place target.
                                    viewModelScope.launch {
                                        if (state.isSending && state.selectedConversationId == id) reload(keepSending = true)
                                    }
                                },
                                onStreamProgress = {
                                    viewModelScope.launch {
                                        if (state.isSending && state.selectedConversationId == id) reload(keepSending = true)
                                    }
                                },
                            )
                }
                when (result) {
                    NormalChatOpenRouterExecutor.Result.Sent -> reload()
                    is NormalChatOpenRouterExecutor.Result.SentWithNotice -> {
                        state = state.copy(isSending = false, notice = normalChatCompletionNoticeLabel(result.notice))
                        reload()
                    }
                    is NormalChatOpenRouterExecutor.Result.Blocked -> {
                        state = state.copy(isSending = false, sendError = normalChatResultLabel(result.code, sent = false), sendErrorConversationId = id)
                        reload()
                    }
                    is NormalChatOpenRouterExecutor.Result.Failed -> {
                        // Keep the durable recovery card, but also leave a direct error under
                        // the composer when a reload cannot project that card yet.
                        state = state.copy(isSending = false, sendError = normalChatResultLabel(result.code, sent = true), sendErrorConversationId = id)
                        reload()
                    }
                }
                return@launch
            }
            when (val result = draftMutationMutex.withLock {
                val saved = withContext(Dispatchers.IO) { saveDraft.execute(id, draft.text, draft.attachments) }
                if (saved !is ConversationDraftResult.Saved) ConversationDraftSubmissionResult.Rejected("草稿未能安全保存，本次没有发送。")
                else withContext(Dispatchers.IO) { submitDraft.execute(id) }
            }) {
                is ConversationDraftSubmissionResult.Submitted -> reload()
                is ConversationDraftSubmissionResult.Rejected -> state = state.copy(isSending = false, sendError = result.reason, sendErrorConversationId = id)
            }
        }
    }

    /** Explicitly replays the latest durable ordinary-chat attempt with its original key. */
    private suspend fun checkpointBeforeGeneration(id: com.nanzhufeng.ai.domain.ConversationId): Boolean {
        val saved = withContext(Dispatchers.IO) { runCatching { saveAppEntryCheckpoint(id, true) }.getOrDefault(false) }
        if (!saved) state = if (state.selectedConversationId == id) {
            state.copy(isSending = false, runningConversationIds = state.runningConversationIds - id,
                normalSendRetryInProgress = false, sendError = "会话恢复记录未能保存，本次没有发出请求；请重试。", sendErrorConversationId = id)
        } else state.copy(runningConversationIds = state.runningConversationIds - id)
        return saved
    }

    fun retryLatestNormalSend(additionalMicros:Long=0) {
        val id = state.selectedConversationId ?: return
        if (state.isSending || state.normalSendRecovery?.canRetry != true) return
        val recoveryBeforeRetry = state.normalSendRecovery ?: return
        val approvalKey=com.nanzhufeng.ai.ai.retrievalApprovalKey(recoveryBeforeRetry.userMessageId.value,recoveryBeforeRetry.retrievalBudget)
        state = state.copy(
            isSending = true,
            runningConversationIds = if (normalChatBackgroundExecution.ownsExecution()) {
                state.runningConversationIds + id
            } else {
                state.runningConversationIds
            },
            sendError = null,
            sendErrorConversationId = null,
            notice = null,
            // The failure decision is superseded by a new durable assistant placeholder.
            // Keep this state through the first local projection so the transcript labels the
            // attempt as a regeneration rather than a generic send.
            normalSendRecovery = null,
            normalSendRetryInProgress = true,
        )
        viewModelScope.launch {
            if (!checkpointBeforeGeneration(id)) {
                if (state.selectedConversationId == id) state = state.copy(normalSendRecovery = recoveryBeforeRetry)
                return@launch
            }
            if (normalChatBackgroundExecution.ownsExecution()) {
                if (!normalChatBackgroundExecution.beginRetry(id,additionalMicros,approvalKey)) {
                    state = if (state.selectedConversationId == id) state.copy(
                        isSending = false,
                        runningConversationIds = state.runningConversationIds - id,
                        sendError = "系统未能启动后台重试；本次没有向服务商发送内容。",
                        sendErrorConversationId = id,
                        normalSendRetryInProgress = false,
                        normalSendRecovery = recoveryBeforeRetry,
                    ) else state.copy(runningConversationIds = state.runningConversationIds - id)
                } else {
                    if (state.selectedConversationId == id) reload(keepSending = true)
                }
                return@launch
            }
            val result = withContext(Dispatchers.IO) {
                normalChatOpenRouterExecutor.retryLatestAttempt(
                    id, additionalMicros=additionalMicros, expectedBudget=approvalKey,
                    onLocalSubmission = {
                        // `retryLatestAttempt` has committed its PARTIAL assistant node.
                        // Reload now, not after the network request completes.
                        viewModelScope.launch {
                            if (state.isSending && state.selectedConversationId == id) reload(keepSending = true)
                        }
                    },
                    onStreamProgress = {
                        viewModelScope.launch {
                            if (state.isSending && state.selectedConversationId == id) reload(keepSending = true)
                        }
                    },
                )
            }
            when (result) {
                NormalChatOpenRouterExecutor.Result.Sent -> {
                    state = state.copy(normalSendRetryInProgress = false)
                    reload("已按原发送编号重试；未更换服务商或模型。")
                }
                is NormalChatOpenRouterExecutor.Result.SentWithNotice -> {
                    state = state.copy(normalSendRetryInProgress = false, notice = normalChatCompletionNoticeLabel(result.notice))
                    reload()
                }
                is NormalChatOpenRouterExecutor.Result.Blocked -> {
                    state = state.copy(
                        isSending = false,
                        sendError = normalChatResultLabel(result.code, sent = false),
                        sendErrorConversationId = id,
                        normalSendRetryInProgress = false,
                    )
                    reload()
                }
                is NormalChatOpenRouterExecutor.Result.Failed -> {
                    state = state.copy(
                        isSending = false,
                        sendError = normalChatResultLabel(result.code, sent = true),
                        sendErrorConversationId = id,
                        normalSendRetryInProgress = false,
                    )
                    reload()
                }
            }
        }
    }

    fun markLatestNormalSendFailed() {
        val id = state.selectedConversationId ?: return
        viewModelScope.launch {
            val marked = withContext(Dispatchers.IO) { normalChatOpenRouterExecutor.markLatestAttemptFailed(id) }
            reload(if (marked) "已标记该次发送失败；历史记录和幂等编号仍保留在本机。" else "没有可标记的发送记录。")
        }
    }

    private fun onConversationAttachmentPickerResults(uris: List<Uri>, open: (Uri) -> PickedConversationAttachment) {
        val conversationId = state.selectedConversationId ?: return
        viewModelScope.launch {
            if (uris.isEmpty()) {
                state = state.copy(notice = "已取消选择，当前会话草稿没有改变。")
                return@launch
            }
            val outcome = withContext(Dispatchers.IO) {
                var added = 0
                var duplicates = 0
                val rejected = mutableListOf<String>()
                uris.forEach { uri ->
                    when (val picked = open(uri)) {
                        is PickedConversationAttachment.Rejected -> rejected += picked.reason
                        is PickedConversationAttachment.Opened -> when (val result = addAttachment.add(conversationId, picked.selection)) {
                            is AddConversationAttachmentResult.Added -> if (result.wasAlreadyAttached) duplicates += 1 else added += 1
                            AddConversationAttachmentResult.Cancelled -> Unit
                            is AddConversationAttachmentResult.Rejected -> rejected += result.reason
                        }
                    }
                }
                AttachmentBatchOutcome(added, duplicates, rejected)
            }
            if (outcome.addedCount > 0 || outcome.duplicateCount > 0) reload(attachmentBatchNotice(outcome, "当前会话"))
            else state = state.copy(notice = attachmentBatchNotice(outcome, "当前会话"))
        }
    }

    /** Camera imports the full TakePicture output; the preview-bitmap path is deliberately never used. */
    fun onConversationCameraResult(uri: Uri?, captured: Boolean) {
        val conversationId = state.selectedConversationId ?: run {
            galleryReader.discardAppPrivateCapture(uri)
            state = state.copy(notice = "当前会话不可用，相机原图未加入草稿。")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                if (!captured || uri == null) {
                    galleryReader.discardAppPrivateCapture(uri)
                    return@withContext AddConversationAttachmentResult.Cancelled
                }
                try {
                    when (val opened = galleryReader.openConversationVisual(uri)) {
                        is AndroidVisualAttachmentOpenResult.Opened -> addAttachment.add(conversationId, opened.selection)
                        is AndroidVisualAttachmentOpenResult.Rejected -> AddConversationAttachmentResult.Rejected("相机原图不可读取，当前会话草稿未改变。")
                    }
                } finally {
                    galleryReader.discardAppPrivateCapture(uri)
                }
            }
            when (result) {
                is AddConversationAttachmentResult.Added -> reload("相机原图已私有复制到本地草稿；不会发送给 AI 或第三方。")
                AddConversationAttachmentResult.Cancelled -> state = state.copy(notice = "已取消拍照，当前会话草稿没有改变。")
                is AddConversationAttachmentResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    fun removeDraftAttachment(id: AttachmentId) {
        val conversationId = state.selectedConversationId ?: return
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { removeAttachment.execute(conversationId, id) }) {
                is RemoveConversationAttachmentResult.Removed -> reload("已从当前会话草稿移除图片；私有资产未删除。")
                is RemoveConversationAttachmentResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    fun startDeterministicLocalStream(fail: Boolean = false) {
        val conversationId = state.selectedConversationId ?: run { state = state.copy(notice = "请先创建本地会话。") ; return }
        streamJob?.cancel()
        viewModelScope.launch {
            when (val started = withContext(Dispatchers.IO) { startLocalRuntime.execute(conversationId) }) {
                is ConversationRuntimePersistenceResult.Applied -> startFixture(started.projection, "本地确定性流已启动；不会连接 Provider。", fail)
                is ConversationRuntimePersistenceResult.Rejected -> state = state.copy(notice = started.reason)
                is ConversationRuntimePersistenceResult.Replayed -> Unit
            }
        }
    }

    fun stopLocalStream() {
        val visibleRuntime = state.runtime ?: return
        if (visibleRuntime.isTerminal) return
        if (normalChatBackgroundExecution.ownsExecution()) normalChatBackgroundExecution.cancel(visibleRuntime.conversationId)
        else normalChatOpenRouterExecutor.cancelActive(visibleRuntime.conversationId)
        streamJob?.cancel()
        viewModelScope.launch {
            val runtime = withContext(Dispatchers.IO) { (repository as? ConversationRuntimeRepository)?.stateFor(visibleRuntime.conversationId) ?: visibleRuntime }
            if (runtime.isTerminal) { reload(); return@launch }
            val event = RuntimeCancelled(AiRuntimeEventId.new(), runtime.invocationId, runtime.conversationId, runtime.messageId,
                runtime.nextExpectedSequence, java.time.Instant.now(), AiRuntimeSecurityMetadata("LOCAL_USER_STOP"))
            when (val result = withContext(Dispatchers.IO) { applyRuntimeEvent.execute(event) }) {
                is ConversationRuntimePersistenceResult.Applied, is ConversationRuntimePersistenceResult.Replayed -> reload("已停止本地流；部分输出已保留。")
                is ConversationRuntimePersistenceResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    fun performAction(kind: ConversationActionKind, preset: ModelPresetId? = null) {
        val runtime = state.runtime ?: run { state = state.copy(notice = "当前没有可操作的本地 assistant。") ; return }
        if (!runtime.isTerminal) { state = state.copy(notice = "请先停止或等待当前本地流结束。") ; return }
        val source = state.currentLeafId ?: runtime.messageId
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) {
                actions.execute(ConversationActionRequest(ConversationActionIntentId.new(), runtime.conversationId, source, kind, preset))
            }) {
                is ConversationActionResult.Started -> startFixture(result.projection, "${result.lineage.actionKind.name} 已创建新的本地 Invocation；不会连接 Provider。")
                is ConversationActionResult.Replayed -> startFixture(result.projection, "已回读相同本地 intent；不会连接 Provider。")
                is ConversationActionResult.Rejected -> state = state.copy(notice = result.reason)
            }
        }
    }

    fun switchToBranch(leafId: MessageNodeId) {
        val conversation = state.selectedConversationId ?: return
        viewModelScope.launch {
            when (val result = withContext(Dispatchers.IO) { switchBranch.execute(repository.findById(conversation) ?: return@withContext null, leafId) }) {
                is ConversationMutationResult.Saved -> reload("已切换到保留的回答版本。")
                is ConversationMutationResult.Rejected -> state = state.copy(notice = result.reason)
                null -> state = state.copy(notice = "会话未能从本机回读。")
            }
        }
    }

    /** FB-P6-034: an assistant-owned branch action creates a new local conversation prefix. */
    fun branchFromMessage(messageId: MessageNodeId) {
        val conversationId = state.selectedConversationId ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val source = repository.findById(conversationId) ?: return@withContext null
                val byId = source.nodes.associateBy { it.id }
                val target = byId[messageId] ?: return@withContext null
                if (target.role != MessageRole.ASSISTANT) return@withContext source
                val path = generateSequence(target) { node -> node.parentMessageId?.let(byId::get) }.toList().asReversed()
                val branchId = com.nanzhufeng.ai.domain.ConversationId.new()
                val ids = path.associate { it.id to MessageNodeId.new() }
                val now = java.time.Instant.now()
                val conversation = source.conversation.copy(
                    id = branchId,
                    title = "${source.conversation.title} · 分支",
                    currentLeafMessageId = ids.getValue(target.id),
                    createdAt = now,
                    updatedAt = now,
                    pinnedAt = null,
                    archivedAt = null,
                    deletedAt = null,
                    revision = 1L,
                )
                val nodes = path.map { node ->
                    node.copy(
                        id = ids.getValue(node.id),
                        conversationId = branchId,
                        parentMessageId = node.parentMessageId?.let(ids::get),
                        siblingPosition = 0,
                    )
                }
                repository.save(ConversationSnapshot(conversation, nodes, ConversationDraft(updatedAt = now)))
            }
            when {
                result == null -> state = state.copy(notice = "消息未能从本机回读，未创建分支。")
                result.conversation.id == conversationId -> state = state.copy(notice = "只有 assistant 消息可以创建分支。")
                else -> {
                    selectConversation(result.conversation.id)
                    state = state.copy(branchCreation = ConversationBranchCreationUi(result.conversation.id))
                }
            }
        }
    }

    fun dismissBranchCreation(branchConversationId: com.nanzhufeng.ai.domain.ConversationId) {
        if (state.branchCreation?.branchConversationId == branchConversationId) {
            state = state.copy(branchCreation = null)
        }
    }

    fun editCurrentPathUserMessage(messageId: MessageNodeId, text: String) {
        val conversationId = state.selectedConversationId ?: return
        if (text.isBlank()) { state = state.copy(notice = "编辑内容不能为空；原消息未改变。") ; return }
        if (state.editableUserMessages.none { it.messageId == messageId }) {
            state = state.copy(notice = "该消息不在当前可编辑路径，原分支未改变。")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val snapshot = repository.findById(conversationId) ?: return@withContext null
                if (ConversationBranchHistory.editableUserMessages(snapshot).none { it.messageId == messageId }) return@withContext null
                editUserMessage.execute(snapshot, messageId, listOf(ContentBlock.Text(text)))
            }
            when (result) {
                is ConversationMutationResult.Saved -> reload("已在本机创建修订分支；原消息保持不变，未连接 Provider。")
                is ConversationMutationResult.Rejected -> state = state.copy(notice = result.reason)
                null -> state = state.copy(notice = "消息未能从当前本地路径回读，未创建分支。")
            }
        }
    }

    private fun startFixture(
        projection: com.nanzhufeng.ai.domain.ConversationRuntimeProjection,
        notice: String,
        fail: Boolean = false,
    ) {
        state = state.copy(runtime = projection.state, notice = notice)
        streamJob?.cancel()
        streamJob = viewModelScope.launch {
            fixture.events(projection.state, fail).forEach { event ->
                delay(350)
                when (val result = withContext(Dispatchers.IO) { applyRuntimeEvent.execute(event) }) {
                    is ConversationRuntimePersistenceResult.Applied, is ConversationRuntimePersistenceResult.Replayed -> reload()
                    is ConversationRuntimePersistenceResult.Rejected -> { state = state.copy(notice = result.reason); return@launch }
                }
            }
        }
    }

    private fun managementNotice(action: ConversationManagementAction, title: String) = when (action) {
        ConversationManagementAction.RENAME -> "已重命名为“$title”。"
        ConversationManagementAction.PIN -> "已置顶本地会话。"
        ConversationManagementAction.UNPIN -> "已取消置顶本地会话。"
        ConversationManagementAction.FAVORITE -> "已收藏本地会话。"
        ConversationManagementAction.UNFAVORITE -> "已取消收藏本地会话。"
        ConversationManagementAction.ARCHIVE -> "已归档；消息、附件和调用关联未改变。"
        ConversationManagementAction.UNARCHIVE -> "已恢复到本地会话列表。"
        ConversationManagementAction.ASSIGN_PROJECT -> "已移动到所选项目。"
        ConversationManagementAction.REMOVE_PROJECT -> "已移出当前项目。"
        ConversationManagementAction.SOFT_DELETE -> "已移入回收站；消息树未物理删除。"
        ConversationManagementAction.RESTORE_DELETED -> "已从回收站恢复。"
    }

    class Factory(
        private val repository: ConversationRepository,
        private val createConversation: CreateConversationUseCase,
        private val appendMessage: AppendConversationMessageUseCase,
        private val editUserMessage: EditConversationUserMessageUseCase,
        private val saveDraft: SaveConversationDraftUseCase,
        private val submitDraft: SubmitConversationDraftUseCase,
        private val renderer: MessagePresentationRenderer,
        private val startLocalRuntime: StartLocalConversationRuntimeUseCase,
        private val applyRuntimeEvent: ApplyConversationRuntimeEventUseCase,
        private val fixture: DeterministicFixtureStreamingAdapter,
        private val actions: ConversationActionOrchestrator,
        private val switchBranch: SwitchConversationBranchUseCase,
        private val manageConversation: ManageConversationUseCase,
        private val searchConversations: SearchConversationsUseCase,
        private val searchConversationAttachments: SearchConversationAttachmentsUseCase,
        private val glmOcr: GlmOcrTaskOwner,
        private val searchHistory: LocalSearchHistoryStore,
        private val conversationReadMarkerStore: ConversationReadMarkerStore,
        private val exportConversation: ExportConversationPackageUseCase,
        private val galleryReader: AndroidGallerySelectionReader,
        private val documentReader: AndroidDocumentSelectionReader,
        private val addAttachment: AddConversationImageAttachmentUseCase,
        private val removeAttachment: RemoveConversationAttachmentUseCase,
        private val deletePersistedAttachment: DeletePersistedConversationAttachmentUseCase,
        private val attachmentPreview: ConversationAttachmentPreviewProjection,
        private val pdfPreviewPosition: PdfPreviewPositionStore,
        private val videoPreviewPosition: VideoPreviewPositionStore,
        private val audioPreviewPosition: AudioPreviewPositionStore,
        private val readAttemptHistory: ReadConversationAttemptHistoryUseCase,
        private val temporary: TemporaryConversationDomain,
        private val addTemporaryAttachment: AddTemporaryConversationAttachmentUseCase,
        private val clearTemporary: ClearTemporaryConversationUseCase,
        private val p6gModelSelection: P6GModelSelectionOwner,
        private val conversationWebSearchOverrides: ConversationWebSearchOverrideOwner,
        private val conversationStyleOverrides: ConversationStyleOverrideOwner,
        private val loadAssistantExperienceSettings: LoadAssistantExperienceSettingsUseCase,
        private val invocations: InvocationRepository,
        private val responseModelAttributions: AssistantResponseModelAttributionStore,
        private val cloudResponseModelUsages: CloudResponseModelUsageStore,
        private val contextSelectionAudits: ContextSelectionAuditStore,
        private val normalChatOpenRouterExecutor: NormalChatOpenRouterExecutor,
        private val normalChatBackgroundExecution: NormalChatBackgroundExecution,
        private val startWithFreshChat: Boolean = false,
        private val entryConversationId: com.nanzhufeng.ai.domain.ConversationId? = null,
        private val ownedSurface: ConversationSurface? = null,
        private val onAreaRequested: ((ConversationSurface) -> Unit)? = null,
        private val onReferenceMessage: ((com.nanzhufeng.ai.domain.ConversationId, MessageNodeId) -> Unit)? = null,
        private val saveAppEntryCheckpoint: (com.nanzhufeng.ai.domain.ConversationId, Boolean) -> Boolean = { _, _ -> true },
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(ConversationFoundationViewModel::class.java))
            return ConversationFoundationViewModel(repository, createConversation, appendMessage, editUserMessage, saveDraft, submitDraft, renderer, startLocalRuntime, applyRuntimeEvent, fixture, actions, switchBranch, manageConversation, searchConversations, searchConversationAttachments, glmOcr, searchHistory, conversationReadMarkerStore, exportConversation, galleryReader, documentReader, addAttachment, removeAttachment, deletePersistedAttachment, attachmentPreview, pdfPreviewPosition, videoPreviewPosition, audioPreviewPosition, readAttemptHistory, temporary, addTemporaryAttachment, clearTemporary, p6gModelSelection, conversationWebSearchOverrides, conversationStyleOverrides, loadAssistantExperienceSettings, invocations, responseModelAttributions, cloudResponseModelUsages, contextSelectionAudits, normalChatOpenRouterExecutor, normalChatBackgroundExecution, startWithFreshChat, entryConversationId, ownedSurface, onAreaRequested, onReferenceMessage, saveAppEntryCheckpoint) as T
        }
    }
}

internal fun normalChatResultLabel(code: NormalChatOpenRouterExecutor.Code, sent: Boolean): String = when (code) {
    NormalChatOpenRouterExecutor.Code.SERVICE_DISABLED -> "本次实际接收服务商未启用：请在设置中启用后再发送。"
    NormalChatOpenRouterExecutor.Code.CREDENTIAL_MISSING -> "本次实际接收服务商未保存 API Key：请在设置中保存后再发送。"
    NormalChatOpenRouterExecutor.Code.REGISTRY_UNVERIFIED -> "模型目录尚未核验：请在设置中先核验公开目录。"
    NormalChatOpenRouterExecutor.Code.MODEL_UNAVAILABLE -> "当前预设模型不可用：请在设置中重新选择并核验。"
    NormalChatOpenRouterExecutor.Code.ATTACHMENTS_UNSUPPORTED -> "本次附件未能安全读取或超过数量／大小上限，未发送任何内容。"
    NormalChatOpenRouterExecutor.Code.ATTACHMENT_MODEL_UNSUPPORTED -> "附件已安全保留；当前模型不能直接处理该附件，本次未发送。请更换支持该附件的模型后重试。"
    NormalChatOpenRouterExecutor.Code.ATTACHMENT_BRIDGE_UNAVAILABLE -> "附件已安全保留；当前模型不能直接处理该附件，本次未发送。请更换支持该附件的模型后重试。"
    NormalChatOpenRouterExecutor.Code.CONTEXT_LIMIT -> "当前消息与完整附件超过所选模型的上下文容量，本次没有外发；请改用更大上下文模型或减少本次附件。"
    NormalChatOpenRouterExecutor.Code.ANSWER_CONTEXT_LIMIT -> "已有检索调用完成，但完整附件与检索证据超过本次回答的输入容量，最终回答未发送；已完成的检索记录和费用已保留。"
    NormalChatOpenRouterExecutor.Code.DRAFT_UNAVAILABLE -> "草稿未能安全提交，本次没有外发。"
    NormalChatOpenRouterExecutor.Code.AUTHENTICATION -> "服务商拒绝鉴权：请检查本机保存的 API Key。"
    NormalChatOpenRouterExecutor.Code.BALANCE -> "服务商余额或额度不足，未自动重试。"
    NormalChatOpenRouterExecutor.Code.RATE_LIMIT -> "服务商限流，未自动重试。"
    NormalChatOpenRouterExecutor.Code.TIMEOUT -> "服务响应超时，未自动重试。"
    NormalChatOpenRouterExecutor.Code.NETWORK -> "网络连接已中断，未收到服务返回结果。"
    NormalChatOpenRouterExecutor.Code.SERVICE -> "服务商未完成本次请求，未自动重试。"
    NormalChatOpenRouterExecutor.Code.MODEL_NOT_FOUND -> "当前模型已不在服务商目录，本次未发送任何内容；请在模型设置中重新选择模型。"
    NormalChatOpenRouterExecutor.Code.STREAM_REQUIRED -> "该模型要求流式输出；流式发送升级正在启用，请稍后重试。"
    NormalChatOpenRouterExecutor.Code.INVALID_REQUEST -> "服务商拒绝了本次请求格式；可在模型设置的本机诊断中查看脱敏原因。"
    NormalChatOpenRouterExecutor.Code.OUTPUT_LIMIT -> "回答达到服务输出上限，已保留已生成内容，可重试。"
    NormalChatOpenRouterExecutor.Code.RESPONSE_INCOMPLETE -> "服务未完整结束回答，已保留已生成内容，可重试。"
    NormalChatOpenRouterExecutor.Code.RESPONSE_FORMAT -> "服务返回内容无法安全读取，未自动重试。"
    NormalChatOpenRouterExecutor.Code.TOOL_CALL_UNSUPPORTED -> "服务要求执行工具调用；普通聊天未执行该工具，也没有伪造回答。"
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_COMPANION_FAILED -> "GPT 分组的实时检索未完成；请检查该分组的 Key、余额或网络后重试。回答模型未被替换。"
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_CONNECT_FAILED,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_SEND_FAILED,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_HEADERS_FAILED,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_READ_FAILED,
    NormalChatOpenRouterExecutor.Code.LOCAL_SEARCH_REUSE_UNAVAILABLE,
    NormalChatOpenRouterExecutor.Code.LOCAL_SEARCH_ITEM_TOO_LONG,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_NETWORK_FAILED,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_CONNECT_TIMEOUT,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_SEND_TIMEOUT,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_HEADERS_TIMEOUT,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_STAGE_TIMEOUT,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_READ_TIMEOUT,
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_TIMEOUT -> requireNotNull(code.retrievalFailureLabel)
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_COMPANION_NOT_CONFIGURED -> "实时检索需要先启用 GPT 分组并保存 Key；你的回答模型保持当前选择。"
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_UNAVAILABLE -> "当前模型没有可验证的官方实时网页搜索路由，本次未改用模型记忆回答。请更换支持联网的模型后重试。"
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_SCOPE_INCOMPLETE -> "附件检索未完成。非实时结果长期保留，续查只处理剩余事项。费用不明时暂停，不会自动追加预算。"
    NormalChatOpenRouterExecutor.Code.WEB_SEARCH_NO_SOURCES -> "已请求实时网页搜索，但服务商没有返回可验证的公开来源；本次未保存为完整回答。请显式重试或更换支持联网的模型。"
    NormalChatOpenRouterExecutor.Code.EGRESS_AUTHORIZATION_REQUIRED -> "本次发送授权与当前内容不一致，未向服务商发送任何内容；请在当前草稿上再次点击发送。"
    NormalChatOpenRouterExecutor.Code.LOCAL_RESPONSE_PERSISTENCE -> if (sent) "服务已返回，但本机未能确认本条回复已完整保存；不会自动重发。你仍可正常发送新问题或同题新请求。" else "本机未能创建可保存的回复。"
    NormalChatOpenRouterExecutor.Code.LOCAL_ACCOUNTING_PERSISTENCE -> "回复已保存，但部分本机计量与回答执行记录未完成；不会影响继续提问。"
    NormalChatOpenRouterExecutor.Code.LOCAL_EXECUTION_INTERRUPTED -> "生成期间发生本机异常，已保留收到的内容；服务商结果未知，不会自动重发。你可以继续提问或手动重试。"
    NormalChatOpenRouterExecutor.Code.LOCAL_ATTEMPT_PERSISTENCE -> "本机未能保存本次发送记录，未继续请求服务商。"
    NormalChatOpenRouterExecutor.Code.RECOVERY_UNAVAILABLE -> "这次发送无法从本机恢复；不会擅自新建请求。"
    NormalChatOpenRouterExecutor.Code.RECOVERY_MODEL_CHANGED -> "原模型档案已变化，不能安全地把旧请求改发给新模型。"
}

private fun normalChatCompletionNoticeLabel(notice: NormalChatOpenRouterExecutor.CompletionNotice): String = when (notice) {
    NormalChatOpenRouterExecutor.CompletionNotice.MODEL_IDENTITY_UNVERIFIED -> "回复已保存；服务商未返回模型身份，不能确认实际调用的模型。"
    NormalChatOpenRouterExecutor.CompletionNotice.MODEL_IDENTITY_MISMATCH -> "回复已保存；服务商返回模型与请求不一致，请查看本次回答信息。"
    NormalChatOpenRouterExecutor.CompletionNotice.REASONING_NOT_SAVED -> "回复、标题与费用已保存；本次模型思考过程未能保留。"
    NormalChatOpenRouterExecutor.CompletionNotice.TOOL_CALL_NOT_EXECUTED -> "回复与工具调用协议已保存；当前普通对话没有执行该工具。"
    NormalChatOpenRouterExecutor.CompletionNotice.WEB_SEARCH_NOT_VERIFIED -> "回复已保存，但服务商没有返回可验证的联网检索结果；请勿将这段回答视为已核实的实时资料。"
}

private fun String.toNormalChatBackgroundErrorLabel(): String? {
    val separator = indexOf(':')
    if (separator <= 0 || separator == lastIndex) return null
    val sent = substring(0, separator) == "FAILED"
    if (!sent && substring(0, separator) != "BLOCKED") return null
    val code = runCatching { NormalChatOpenRouterExecutor.Code.valueOf(substring(separator + 1)) }.getOrNull() ?: return null
    return normalChatResultLabel(code, sent)
}

private fun String.toNormalChatBackgroundNoticeLabel(): String? {
    if (!startsWith("NOTICE:")) return null
    val raw = removePrefix("NOTICE:")
    val notice = runCatching { NormalChatOpenRouterExecutor.CompletionNotice.valueOf(raw) }.getOrNull() ?: return null
    return normalChatCompletionNoticeLabel(notice)
}
