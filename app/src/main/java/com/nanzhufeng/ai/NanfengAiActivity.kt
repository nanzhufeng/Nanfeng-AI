package com.nanzhufeng.ai

import android.os.Bundle
import android.os.SystemClock
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import com.nanzhufeng.ai.app.AppContainer
import com.nanzhufeng.ai.background.NormalChatGenerationForegroundService
import com.nanzhufeng.ai.BuildConfig
import com.nanzhufeng.ai.data.AndroidTextShareIntentGate
import com.nanzhufeng.ai.data.AndroidScheduledMonitorScheduler
import com.nanzhufeng.ai.ui.CaptureViewModel
import com.nanzhufeng.ai.ui.NanfengAiApp
import com.nanzhufeng.ai.ui.ModelSettingsViewModel
import com.nanzhufeng.ai.ui.GlmOcrWorkspaceViewModel
import com.nanzhufeng.ai.ui.InvocationLedgerViewModel
import com.nanzhufeng.ai.ui.ConversationCostLedgerViewModel
import com.nanzhufeng.ai.ui.KnowledgeLibraryViewModel
import com.nanzhufeng.ai.ui.KnowledgeExportViewModel
import com.nanzhufeng.ai.ui.ConversationFoundationViewModel
import com.nanzhufeng.ai.ui.ProjectViewModel
import com.nanzhufeng.ai.ui.MemoryViewModel
import com.nanzhufeng.ai.ui.ContextBodySelectionViewModel
import com.nanzhufeng.ai.ui.AssistantExperienceSettingsViewModel
import com.nanzhufeng.ai.ui.NotificationReminderSettingsViewModel
import com.nanzhufeng.ai.ui.AppearanceSettingsViewModel
import com.nanzhufeng.ai.ui.MarkdownKnowledgeImportViewModel
import com.nanzhufeng.ai.ui.MarkdownKnowledgeExportViewModel
import com.nanzhufeng.ai.ui.OfflineEvalViewModel
import com.nanzhufeng.ai.ui.JsonKnowledgeImportViewModel
import com.nanzhufeng.ai.ui.JsonKnowledgeExportViewModel
import com.nanzhufeng.ai.ui.ChatGptExportImportViewModel
import com.nanzhufeng.ai.ui.ClaudeExportImportViewModel
import com.nanzhufeng.ai.ui.P6KZipImportViewModel
import com.nanzhufeng.ai.ui.NanfengKnowledgeExportImportViewModel
import com.nanzhufeng.ai.ui.PdfTextImportViewModel
import com.nanzhufeng.ai.ui.WebTextSnapshotViewModel
import com.nanzhufeng.ai.ui.P5ANavigationViewModel
import com.nanzhufeng.ai.ui.P5A_ROUTE_EXTRA
import com.nanzhufeng.ai.ui.P5A_ROUTE_PREFERENCE_KEY
import com.nanzhufeng.ai.ui.P5A_CONVERSATION_DRAWER_PREFERENCE_KEY
import com.nanzhufeng.ai.ui.P5ARoute
import com.nanzhufeng.ai.ui.PrivacyDataViewModel
import com.nanzhufeng.ai.ui.LocalBackupRestoreViewModel
import com.nanzhufeng.ai.ui.DataStorageLocationViewModel
import com.nanzhufeng.ai.ui.ConversationExchangeExportViewModel
import com.nanzhufeng.ai.ui.WorkspaceExchangeV2ExportViewModel
import com.nanzhufeng.ai.ui.WorkspaceExchangeV2RestoreViewModel
import com.nanzhufeng.ai.ui.P7DAccountSyncViewModel
import com.nanzhufeng.ai.ui.DualPathConnectionViewModel
import com.nanzhufeng.ai.ui.P8ControlledAgentViewModel
import com.nanzhufeng.ai.ui.ScheduledMonitorViewModel
import com.nanzhufeng.ai.domain.ConversationId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Pinned shortcuts carry only an opaque local conversation ID, never message or provider data. */
const val CONVERSATION_SHORTCUT_ID_EXTRA = "com.nanzhufeng.ai.extra.CONVERSATION_SHORTCUT_ID"

/** Root activity: all user-visible actions remain rooted in the local app container. */
class NanfengWorkActivity : NanfengAiActivity() {
    override val dataArea = com.nanzhufeng.ai.domain.ConversationSurface.WORK
}

open class NanfengAiActivity : ComponentActivity() {
    protected open val dataArea = com.nanzhufeng.ai.domain.ConversationSurface.CHAT
    private lateinit var container: AppContainer
    private lateinit var textShareGate: AndroidTextShareIntentGate
    private lateinit var captureViewModel: CaptureViewModel
    private lateinit var modelSettingsViewModel: ModelSettingsViewModel
    private lateinit var glmOcrWorkspaceViewModel: GlmOcrWorkspaceViewModel
    private lateinit var invocationLedgerViewModel: InvocationLedgerViewModel
    private lateinit var conversationCostLedgerViewModel: ConversationCostLedgerViewModel
    private lateinit var knowledgeLibraryViewModel: KnowledgeLibraryViewModel
    private lateinit var knowledgeExportViewModel: KnowledgeExportViewModel
    private lateinit var conversationFoundationViewModel: ConversationFoundationViewModel
    private lateinit var projectViewModel: ProjectViewModel
    private lateinit var memoryViewModel: MemoryViewModel
    private lateinit var contextBodySelectionViewModel: ContextBodySelectionViewModel
    private lateinit var assistantExperienceSettingsViewModel: AssistantExperienceSettingsViewModel
    private lateinit var notificationReminderSettingsViewModel: NotificationReminderSettingsViewModel
    private lateinit var appearanceSettingsViewModel: AppearanceSettingsViewModel
    private lateinit var markdownImportViewModel: MarkdownKnowledgeImportViewModel
    private lateinit var markdownExportViewModel: MarkdownKnowledgeExportViewModel
    private lateinit var offlineEvalViewModel: OfflineEvalViewModel
    private lateinit var jsonKnowledgeImportViewModel: JsonKnowledgeImportViewModel
    private lateinit var jsonKnowledgeExportViewModel: JsonKnowledgeExportViewModel
    private lateinit var chatGptExportImportViewModel: ChatGptExportImportViewModel
    private lateinit var claudeExportImportViewModel: ClaudeExportImportViewModel
    private lateinit var p6kZipImportViewModel: P6KZipImportViewModel
    private lateinit var nanfengKnowledgeExportImportViewModel: NanfengKnowledgeExportImportViewModel
    private lateinit var pdfTextImportViewModel: PdfTextImportViewModel
    private lateinit var webTextSnapshotViewModel: WebTextSnapshotViewModel
    private lateinit var navigationViewModel: P5ANavigationViewModel
    private lateinit var privacyDataViewModel: PrivacyDataViewModel
    private lateinit var localBackupRestoreViewModel: LocalBackupRestoreViewModel
    private lateinit var dataStorageLocationViewModel: DataStorageLocationViewModel
    private lateinit var conversationExchangeExportViewModel: ConversationExchangeExportViewModel
    private lateinit var workspaceExchangeV2ExportViewModel: WorkspaceExchangeV2ExportViewModel
    private lateinit var workspaceExchangeV2RestoreViewModel: WorkspaceExchangeV2RestoreViewModel
    private lateinit var accountSyncViewModel: P7DAccountSyncViewModel
    private lateinit var dualPathConnectionViewModel: DualPathConnectionViewModel
    private lateinit var p8ControlledAgentViewModel: P8ControlledAgentViewModel
    private lateinit var scheduledMonitorViewModel: ScheduledMonitorViewModel
    private var normalChatExecutionReceiverRegistered = false
    private val normalChatExecutionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action !in setOf(NormalChatGenerationForegroundService.ACTION_EXECUTION_STATE_CHANGED, com.nanzhufeng.ai.background.ConversationCompletionWork.ACTION_METADATA_CHANGED)) return
            if ((intent.getStringExtra("dataArea") ?: "CHAT") != dataArea.name) return
            val conversationId = intent.getStringExtra(NormalChatGenerationForegroundService.EXTRA_CONVERSATION_ID)
                ?.takeIf(String::isNotBlank)
                ?.let(::ConversationId)
                ?: return
            if (intent.action == com.nanzhufeng.ai.background.ConversationCompletionWork.ACTION_METADATA_CHANGED) {
                conversationFoundationViewModel.onConversationCompletionMetadataChanged()
                return
            }
            conversationFoundationViewModel.onNormalChatBackgroundExecutionStateChanged(
                conversationId,
                intent.getBooleanExtra(NormalChatGenerationForegroundService.EXTRA_RUNNING, false),
                intent.getStringExtra(NormalChatGenerationForegroundService.EXTRA_SAFE_RESULT),
                intent.getBooleanExtra(NormalChatGenerationForegroundService.EXTRA_PROGRESS, false),
            )
        }
    }
    private lateinit var routePreferences: android.content.SharedPreferences
    private lateinit var appEntryPreferences: android.content.SharedPreferences
    private var startWithFreshChat = false
    private var entryConversationId: ConversationId? = null
    private lateinit var firstContentGate: com.nanzhufeng.ai.ui.MainContentDrawGate
    private var areaInitializationInProgress by androidx.compose.runtime.mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (!com.nanzhufeng.ai.domain.ProductScope.canOpen(dataArea)) {
            startActivity(Intent(this, NanfengAiActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            finish()
            return
        }
        firstContentGate = com.nanzhufeng.ai.ui.MainContentDrawGate(window.decorView)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        applyLightSystemBars()
        appEntryPreferences = getSharedPreferences(if (dataArea == com.nanzhufeng.ai.domain.ConversationSurface.CHAT) APP_ENTRY_PREFERENCES else "$APP_ENTRY_PREFERENCES-WORK", MODE_PRIVATE)
        entryConversationId = com.nanzhufeng.ai.domain.ConversationAppEntryPolicy.retainedId(
            appEntryPreferences.getString(APP_ENTRY_LAST_CONVERSATION_ID, null),
            appEntryPreferences.getLong(APP_ENTRY_LAST_BACKGROUND_AT_MILLIS, 0L),
            System.currentTimeMillis(),
            appEntryPreferences.getBoolean(APP_ENTRY_HAD_RUNNING_GENERATION, false),
        )
        startWithFreshChat = shouldStartWithFreshChat(intent)
        startAreaInitialization(savedInstanceState)
    }

    private fun startAreaInitialization(savedInstanceState: Bundle?) {
        if (areaInitializationInProgress) return
        areaInitializationInProgress = true
        lifecycleScope.launch {
            var initializationStage = "container"
            try {
                container=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AppContainer(applicationContext, dataArea=dataArea) }
                initializationStage = "views"
                startWithFreshChat = shouldStartWithFreshChat(intent)
                initializeAreaViews(savedInstanceState)
                initializationStage = "foreground"
                if(lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)) startAreaForeground()
                firstContentGate.release()
            } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
              catch(error: Exception) {
                android.util.Log.e("NanfengStartup", com.nanzhufeng.ai.app.startupFailureDiagnostic(initializationStage, error))
                showAreaInitializationFailure(savedInstanceState)
                firstContentGate.release()
            } finally {
                areaInitializationInProgress = false
            }
        }
    }

    private fun showAreaInitializationFailure(savedInstanceState: Bundle?) {
        setContent {
            androidx.compose.material3.MaterialTheme {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = {},
                    title = { androidx.compose.material3.Text("暂时无法打开") },
                    text = { androidx.compose.material3.Text("本地数据已保留，请重试。") },
                    confirmButton = {
                        androidx.compose.material3.TextButton(
                            enabled = !areaInitializationInProgress,
                            onClick = { startAreaInitialization(savedInstanceState) },
                        ) {
                            androidx.compose.material3.Text("重试")
                        }
                    },
                )
            }
        }
    }

    override fun onDestroy() {
        if (::firstContentGate.isInitialized) firstContentGate.dispose()
        super.onDestroy()
    }

    private fun initializeAreaViews(savedInstanceState: Bundle?) {
        textShareGate = AndroidTextShareIntentGate(savedInstanceState?.getString(TEXT_SHARE_FINGERPRINT))
        captureViewModel = ViewModelProvider(
            this,
            CaptureViewModel.Factory(
                container.gallerySelectionReader,
                container.captureGalleryImage,
                container.captureTextDraft,
                container.restoreLatestCaptureDraft,
                container.captureDraftRepository,
                container.confirmAiRequest,
                container.runAiTask,
                container.persistGeneratedCandidate,
                container.generatedCandidateRepository,
                container.invocationRepository,
                container.saveCandidateReview,
            ),
        )[CaptureViewModel::class.java]
        modelSettingsViewModel = ViewModelProvider(
            this,
            ModelSettingsViewModel.Factory(
                container.loadModelServiceConfiguration,
                container.saveModelServiceConfiguration,
                container.loadRegistryVerificationStatus,
                container.verifyOpenRouterRegistry,
                container.loadRealServiceAcceptanceStatus,
                container.p2mRealServiceReadiness,
                container.p2mRealServiceExecutor,
                container.directChatCallAudit,
                container.providerDiagnostics,
                container.contextSelectionAudits,
                container.loadChatRoutingPolicy,
                container.saveChatRoutingPolicy,
                container.providerConnectionProbe,
            ),
        )[ModelSettingsViewModel::class.java]
        glmOcrWorkspaceViewModel = ViewModelProvider(
            this,
            GlmOcrWorkspaceViewModel.Factory(
                container.glmOcrTaskOwner,
                container.glmOcrScheduler,
                container.documentSelectionReader,
                container.conversationAttachmentPreviewProjection,
                container.pdfPreviewPositionStore,
            ),
        )[GlmOcrWorkspaceViewModel::class.java]
        invocationLedgerViewModel = ViewModelProvider(
            this,
            InvocationLedgerViewModel.Factory(container.invocationRepository, container.glmOcrTaskOwner),
        )[InvocationLedgerViewModel::class.java]
        conversationCostLedgerViewModel = ViewModelProvider(
            this,
            ConversationCostLedgerViewModel.Factory(container.assistantResponseModelAttributions, container.reminderDraftGenerationRecords, container.conversationTitleGenerationRecords, container.scheduledMonitorRepository, container.directChatCallAudit, container.historyKnowledgeAutoCurationRunStore, container.invocationRepository),
        )[ConversationCostLedgerViewModel::class.java]
        knowledgeLibraryViewModel = ViewModelProvider(
            this,
            KnowledgeLibraryViewModel.Factory(container.readKnowledgeLibrary, container.manageKnowledge, container.manageKnowledgeRelationships, container.readHistoryKnowledgeCurationSource, container.qwenHistoryKnowledgeRefiner),
        )[KnowledgeLibraryViewModel::class.java]
        knowledgeExportViewModel = ViewModelProvider(
            this,
            KnowledgeExportViewModel.Factory(container.exportKnowledgePackage),
        )[KnowledgeExportViewModel::class.java]
        conversationFoundationViewModel = ViewModelProvider(
            this,
            ConversationFoundationViewModel.Factory(
                container.conversationRepository,
                container.createConversation,
                container.appendConversationMessage,
                container.editConversationUserMessage,
                container.saveConversationDraft,
                container.submitConversationDraft,
                container.messagePresentationRenderer,
                container.startLocalConversationRuntime,
                container.applyConversationRuntimeEvent,
                container.deterministicFixtureStreamingAdapter,
                container.conversationActionOrchestrator,
                container.switchConversationBranch,
                container.manageConversation,
                container.searchConversations,
                container.searchConversationAttachments,
                container.glmOcrTaskOwner,
                container.localSearchHistory,
                container.conversationReadMarkerStore,
                container.exportConversationPackage,
                container.gallerySelectionReader,
                container.documentSelectionReader,
                container.addConversationImageAttachment,
                container.removeConversationAttachment,
                container.deletePersistedConversationAttachment,
                container.conversationAttachmentPreviewProjection,
                container.pdfPreviewPositionStore,
                container.videoPreviewPositionStore,
                container.audioPreviewPositionStore,
                container.readConversationAttemptHistory,
                container.temporaryConversationDomain,
                container.addTemporaryConversationAttachment,
                container.clearTemporaryConversation,
                container.p6gModelSelection,
                container.conversationWebSearchOverrides,
                container.conversationStyleOverrides,
                container.loadAssistantExperienceSettings,
                container.invocationRepository,
                container.assistantResponseModelAttributions,
                container.cloudResponseModelUsages,
                container.contextSelectionAudits,
                container.normalChatOpenRouterExecutor,
                container.normalChatBackgroundExecution,
                startWithFreshChat,
                entryConversationId = entryConversationId.takeUnless { isExplicitAppLaunch(intent) },
                ownedSurface = dataArea,
                saveAppEntryCheckpoint = { conversationId, running ->
                    com.nanzhufeng.ai.data.AndroidConversationEntryCheckpoint(appEntryPreferences).remember(conversationId, running)
                },
                onReferenceMessage = { conversationId, messageId ->
                    lifecycleScope.launch {
                        val targetArea = if (dataArea == com.nanzhufeng.ai.domain.ConversationSurface.CHAT)
                            com.nanzhufeng.ai.domain.ConversationSurface.WORK else com.nanzhufeng.ai.domain.ConversationSurface.CHAT
                        val result = runCatching {
                            withContext(Dispatchers.IO) {
                                val source = container.conversationRepository.findById(conversationId) ?: error("源会话不可用")
                                val clock = java.time.Clock.systemUTC()
                                val draft = com.nanzhufeng.ai.domain.CrossAreaMessageReference.copyToNewDraft(
                                    source, messageId, targetArea, com.nanzhufeng.ai.domain.ConversationTreeService(clock), clock)
                                val target = AppContainer(applicationContext, dataArea = targetArea)
                                target.conversationRepository.save(draft).conversation.id
                            }
                        }
                        result.onSuccess { id ->
                            val destination = if (targetArea == com.nanzhufeng.ai.domain.ConversationSurface.WORK)
                                NanfengWorkActivity::class.java else NanfengAiActivity::class.java
                            startActivity(Intent(this@NanfengAiActivity, destination)
                                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                .putExtra(CONVERSATION_SHORTCUT_ID_EXTRA, id.value))
                        }.onFailure {
                            android.widget.Toast.makeText(this@NanfengAiActivity, "引用未能保存，原内容未改动。", android.widget.Toast.LENGTH_LONG).show()
                        }
                    }
                },
                onAreaRequested = { area ->
                    if (area == com.nanzhufeng.ai.domain.ConversationSurface.WORK) {
                        startActivity(Intent(this, NanfengWorkActivity::class.java))
                    } else startActivity(Intent(this, NanfengAiActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP))
                },
            ),
        )[ConversationFoundationViewModel::class.java]
        // AppContainer has reconciled orphaned local runs before this screen reads its state.
        // This Activity never replays or mutates an active foreground generation.
        lifecycleScope.launch { withContext(Dispatchers.IO) { container.taskRecoveryAudit.recoverOtherTasksAfterProcessStart() } }
        projectViewModel = ViewModelProvider(this, ProjectViewModel.Factory(container.projectRepository, container.manageProject))[ProjectViewModel::class.java]
        memoryViewModel = ViewModelProvider(this, MemoryViewModel.Factory(container.manageMemory))[MemoryViewModel::class.java]
        lifecycleScope.launch {
            val seeded = withContext(Dispatchers.IO) { container.ensureInitialMemorySummary() }
            if (seeded > 0) memoryViewModel.reload("已加入你的记忆摘要初始版本。")
        }
        contextBodySelectionViewModel = ViewModelProvider(this, ContextBodySelectionViewModel.Factory(container.readExplicitContextBody, container.readLocalContextPreview, container.readExplicitLocalActionTrace))[ContextBodySelectionViewModel::class.java]
        assistantExperienceSettingsViewModel = ViewModelProvider(
            this,
            AssistantExperienceSettingsViewModel.Factory(
                container.loadAssistantExperienceSettings,
                container.saveAssistantExperienceSettings,
                container.historyKnowledgeAutoCurationScheduler::onSettingChanged,
            ),
        )[AssistantExperienceSettingsViewModel::class.java]
        notificationReminderSettingsViewModel = ViewModelProvider(
            this,
            NotificationReminderSettingsViewModel.Factory(
                container.loadNotificationReminderSettings,
                container.saveNotificationReminderSettings,
            ),
        )[NotificationReminderSettingsViewModel::class.java]
        appearanceSettingsViewModel = ViewModelProvider(
            this,
            AppearanceSettingsViewModel.Factory(
                container.loadAppearanceSettings,
                container.saveAppearanceSettings,
            ),
        )[AppearanceSettingsViewModel::class.java]
        markdownImportViewModel = ViewModelProvider(this, MarkdownKnowledgeImportViewModel.Factory(container.manageMarkdownImport))[MarkdownKnowledgeImportViewModel::class.java]
        markdownExportViewModel = ViewModelProvider(this, MarkdownKnowledgeExportViewModel.Factory(container.manageKnowledge, container.exportMarkdownKnowledge))[MarkdownKnowledgeExportViewModel::class.java]
        offlineEvalViewModel = ViewModelProvider(this, OfflineEvalViewModel.Factory(container.runOfflineEval, container.offlineEvalRepository, container.exportOfflineEvalReport))[OfflineEvalViewModel::class.java]
        jsonKnowledgeImportViewModel = ViewModelProvider(this, JsonKnowledgeImportViewModel.Factory(container.manageJsonKnowledgeImport))[JsonKnowledgeImportViewModel::class.java]
        jsonKnowledgeExportViewModel = ViewModelProvider(this, JsonKnowledgeExportViewModel.Factory(container.manageKnowledge, container.exportJsonKnowledge))[JsonKnowledgeExportViewModel::class.java]
        chatGptExportImportViewModel = ViewModelProvider(this, ChatGptExportImportViewModel.Factory(container.manageChatGptExportImport))[ChatGptExportImportViewModel::class.java]
        claudeExportImportViewModel = ViewModelProvider(this, ClaudeExportImportViewModel.Factory(container.manageClaudeExportImport))[ClaudeExportImportViewModel::class.java]
        val conversationModel = conversationFoundationViewModel
        p6kZipImportViewModel = ViewModelProvider(
            this,
            P6KZipImportViewModel.Factory(container.p6kZipIntakeStore) {
                conversationModel.reload(keepSending = conversationModel.state.isSending)
            },
        )[P6KZipImportViewModel::class.java]
        nanfengKnowledgeExportImportViewModel = ViewModelProvider(this, NanfengKnowledgeExportImportViewModel.Factory(container.manageNanfengKnowledgeExportImport))[NanfengKnowledgeExportImportViewModel::class.java]
        pdfTextImportViewModel = ViewModelProvider(this, PdfTextImportViewModel.Factory(container.managePdfTextKnowledgeImport))[PdfTextImportViewModel::class.java]
        webTextSnapshotViewModel = ViewModelProvider(this, WebTextSnapshotViewModel.Factory(container.manageWebTextSnapshot))[WebTextSnapshotViewModel::class.java]
        privacyDataViewModel = ViewModelProvider(this, PrivacyDataViewModel.Factory(container.privacyDataManager))[PrivacyDataViewModel::class.java]
        localBackupRestoreViewModel = ViewModelProvider(this, LocalBackupRestoreViewModel.Factory(container.localBackupRestoreManager))[LocalBackupRestoreViewModel::class.java]
        dataStorageLocationViewModel = ViewModelProvider(this, DataStorageLocationViewModel.Factory(container.dataStorageLocationManager))[DataStorageLocationViewModel::class.java]
        conversationExchangeExportViewModel = ViewModelProvider(this, ConversationExchangeExportViewModel.Factory(container.conversationExchangeExportPort))[ConversationExchangeExportViewModel::class.java]
        workspaceExchangeV2ExportViewModel = ViewModelProvider(this, WorkspaceExchangeV2ExportViewModel.Factory(container.workspaceExchangeV2ExportPort))[WorkspaceExchangeV2ExportViewModel::class.java]
        workspaceExchangeV2RestoreViewModel = ViewModelProvider(this, WorkspaceExchangeV2RestoreViewModel.Factory(container.workspaceExchangeV2OpenDocumentRestorePort))[WorkspaceExchangeV2RestoreViewModel::class.java]
        accountSyncViewModel = ViewModelProvider(
            this,
            P7DAccountSyncViewModel.Factory(
                container.p7fGoogleAccountOwner,
                container.p7fManualConversationSyncOwner,
                container.p7fSelectedConversationSyncScheduler,
                conversationFoundationViewModel::reload,
            ),
        )[P7DAccountSyncViewModel::class.java]
        dualPathConnectionViewModel = ViewModelProvider(this, DualPathConnectionViewModel.Factory(container.readConnectionCapability))[DualPathConnectionViewModel::class.java]
        p8ControlledAgentViewModel = ViewModelProvider(this, P8ControlledAgentViewModel.Factory(container.p8CProductionLocalAgent))[P8ControlledAgentViewModel::class.java]
        scheduledMonitorViewModel = ViewModelProvider(
            this,
            ScheduledMonitorViewModel.Factory(
                container.scheduledMonitorRepository,
                AndroidScheduledMonitorScheduler(applicationContext, dataArea),
                container.qwenReminderDraftRefiner,
                java.time.Clock.systemUTC(),
            ),
        )[ScheduledMonitorViewModel::class.java]
        routePreferences = getSharedPreferences(if (dataArea == com.nanzhufeng.ai.domain.ConversationSurface.CHAT) "p5a_ui" else "p5a_ui-WORK", MODE_PRIVATE)
        navigationViewModel = ViewModelProvider(this)[P5ANavigationViewModel::class.java]
        restoreP5ARoute(intent)
        if (startWithFreshChat) selectP5ARoute(P5ARoute.CONVERSATION)
        setContent {
            NanfengAiApp(
                captureViewModel,
                modelSettingsViewModel,
                glmOcrWorkspaceViewModel,
                invocationLedgerViewModel,
                conversationCostLedgerViewModel,
                knowledgeLibraryViewModel,
                knowledgeExportViewModel,
                conversationFoundationViewModel,
                projectViewModel,
                memoryViewModel,
                contextBodySelectionViewModel,
                assistantExperienceSettingsViewModel,
                notificationReminderSettingsViewModel,
                appearanceSettingsViewModel,
                markdownImportViewModel,
                markdownExportViewModel,
                jsonKnowledgeImportViewModel,
                jsonKnowledgeExportViewModel,
                chatGptExportImportViewModel,
                claudeExportImportViewModel,
                p6kZipImportViewModel,
                nanfengKnowledgeExportImportViewModel,
                pdfTextImportViewModel,
                webTextSnapshotViewModel,
                offlineEvalViewModel,
                privacyDataViewModel,
                localBackupRestoreViewModel,
                dataStorageLocationViewModel,
                conversationExchangeExportViewModel,
                workspaceExchangeV2ExportViewModel,
                workspaceExchangeV2RestoreViewModel,
                accountSyncViewModel,
                dualPathConnectionViewModel,
                p8ControlledAgentViewModel,
                scheduledMonitorViewModel,
                navigationViewModel,
                ::selectP5ARoute,
                ::setConversationDrawerOpen,
                ::exitSettingsToConversationDrawer,
            )
        }
        consumeTextShareIntent(intent)
        consumeConversationShortcutIntent(intent)
        consumeScheduledMonitorIntent(intent)
    }

    override fun onStart() {
        super.onStart()
        com.nanzhufeng.ai.background.GenerationIslandRuntime.visibility(this, true)
        if (::conversationFoundationViewModel.isInitialized) startAreaForeground()
    }

    private fun startAreaForeground() {
        if (normalChatExecutionReceiverRegistered) return
        ContextCompat.registerReceiver(
            this,
            normalChatExecutionReceiver,
            IntentFilter(NormalChatGenerationForegroundService.ACTION_EXECUTION_STATE_CHANGED).apply { addAction(com.nanzhufeng.ai.background.ConversationCompletionWork.ACTION_METADATA_CHANGED) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        normalChatExecutionReceiverRegistered = true
        if (conversationFoundationViewModel.onAppForeground(SystemClock.elapsedRealtime())) {
            selectP5ARoute(P5ARoute.CONVERSATION)
        }
    }

    override fun onStop() {
        com.nanzhufeng.ai.background.GenerationIslandRuntime.visibility(this, false)
        if (normalChatExecutionReceiverRegistered) {
            unregisterReceiver(normalChatExecutionReceiver)
            normalChatExecutionReceiverRegistered = false
        }
        if (!isChangingConfigurations && ::conversationFoundationViewModel.isInitialized) {
            conversationFoundationViewModel.onAppBackground(SystemClock.elapsedRealtime())
            appEntryPreferences.edit()
                .putLong(APP_ENTRY_LAST_BACKGROUND_AT_MILLIS, System.currentTimeMillis())
                .putString(APP_ENTRY_LAST_CONVERSATION_ID, conversationFoundationViewModel.state.selectedConversationId?.value)
                .putBoolean(APP_ENTRY_HAD_RUNNING_GENERATION,
                    conversationFoundationViewModel.hasRunningGenerationForAppEntry())
                .apply()
        }
        super.onStop()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (!::navigationViewModel.isInitialized) return
        restoreP5ARoute(intent)
        consumeTextShareIntent(intent)
        consumeConversationShortcutIntent(intent)
        consumeScheduledMonitorIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        if (::textShareGate.isInitialized) outState.putString(TEXT_SHARE_FINGERPRINT, textShareGate.savedFingerprint())
        super.onSaveInstanceState(outState)
    }

    private fun consumeTextShareIntent(intent: android.content.Intent?) {
        textShareGate.consume(container.androidTextShareAdapter.read(intent))?.let(captureViewModel::onTextInput)
    }

    private fun shouldStartWithFreshChat(intent: android.content.Intent?): Boolean {
        if (isExplicitAppLaunch(intent)) return false
        return entryConversationId == null
    }

    private fun isExplicitAppLaunch(intent: android.content.Intent?): Boolean = when {
        intent == null -> false
        !intent.getStringExtra(CONVERSATION_SHORTCUT_ID_EXTRA).isNullOrBlank() -> true
        !intent.getStringExtra(P5A_ROUTE_EXTRA).isNullOrBlank() -> true
        intent.data != null -> true
        intent.action == Intent.ACTION_SEND || intent.action == Intent.ACTION_SEND_MULTIPLE -> true
        intent.action == ACTION_OPEN_SCHEDULED_MONITOR -> true
        else -> false
    }

    private fun consumeScheduledMonitorIntent(intent: Intent?) {
        if (intent?.action != ACTION_OPEN_SCHEDULED_MONITOR) return
        scheduledMonitorViewModel.open(intent.getStringExtra(EXTRA_SCHEDULED_MONITOR_TASK_ID)?.let { com.nanzhufeng.ai.domain.ScheduledMonitorTaskId(it) })
    }


    /** Opens the exact local conversation behind a user-approved pinned launcher shortcut. */
    private fun consumeConversationShortcutIntent(intent: android.content.Intent?) {
        val rawId = intent?.getStringExtra(CONVERSATION_SHORTCUT_ID_EXTRA)?.takeIf { it.isNotBlank() } ?: return
        selectP5ARoute(P5ARoute.CONVERSATION)
        conversationFoundationViewModel.openConversationShortcut(ConversationId(rawId))
    }

    private fun restoreP5ARoute(intent: android.content.Intent?) {
        navigationViewModel.restoreFromIntent(
            action = intent?.action,
            routeExtra = intent?.getStringExtra(P5A_ROUTE_EXTRA),
            deepLinkRoute = intent?.data?.lastPathSegment,
            persistedRoute = routePreferences.getString(P5A_ROUTE_PREFERENCE_KEY, null),
            persistedConversationDrawerOpen = routePreferences.getBoolean(P5A_CONVERSATION_DRAWER_PREFERENCE_KEY, false),
        )
        persistP5ANavigationState()
    }

    @Suppress("UseKtx") // Keep this UI-only preference write dependency-free in the single Android module.
    private fun selectP5ARoute(route: P5ARoute) {
        if (route.visibleRoute() != route) {
            selectP5ARoute(route.visibleRoute())
            return
        }
        if (dataArea == com.nanzhufeng.ai.domain.ConversationSurface.CHAT && route == P5ARoute.PROJECTS) {
            startActivity(Intent(this, NanfengWorkActivity::class.java).apply {
                putExtra(P5A_ROUTE_EXTRA, route.wireValue)
                addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            })
            return
        }
        navigationViewModel.select(route)
        persistP5ANavigationState()
    }

    private fun setConversationDrawerOpen(open: Boolean) {
        navigationViewModel.setConversationDrawerOpen(open)
        persistP5ANavigationState()
    }

    private fun exitSettingsToConversationDrawer() {
        navigationViewModel.exitSettingsToConversationDrawer()
        persistP5ANavigationState()
    }

    private fun persistP5ANavigationState() {
        routePreferences.edit()
            .putString(P5A_ROUTE_PREFERENCE_KEY, navigationViewModel.state.route.wireValue)
            .putBoolean(P5A_CONVERSATION_DRAWER_PREFERENCE_KEY, navigationViewModel.state.conversationDrawerOpen)
            .apply()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Appearance is owned by the Compose skin. Reapplying a light-only system-bar mode here
        // would turn the status and navigation glyphs dark again after returning to a deep skin.
        // The initial light request in onCreate remains a safe fallback until Compose is drawn.
    }

    private fun applyLightSystemBars() {
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = true
            isAppearanceLightNavigationBars = true
        }
    }

    companion object {
        const val TEXT_SHARE_FINGERPRINT = "handled_text_share_fingerprint"
        const val APP_ENTRY_PREFERENCES = "conversation_app_entry"
        const val APP_ENTRY_LAST_CONVERSATION_ID = com.nanzhufeng.ai.data.AndroidConversationEntryCheckpoint.LAST_CONVERSATION_ID
        const val APP_ENTRY_HAD_RUNNING_GENERATION = com.nanzhufeng.ai.data.AndroidConversationEntryCheckpoint.HAD_RUNNING_GENERATION
        const val APP_ENTRY_LAST_BACKGROUND_AT_MILLIS = com.nanzhufeng.ai.data.AndroidConversationEntryCheckpoint.LAST_BACKGROUND_AT_MILLIS
        const val FRESH_CHAT_AFTER_BACKGROUND_MS = com.nanzhufeng.ai.domain.ConversationAppEntryPolicy.RETENTION_MILLIS
        const val ACTION_OPEN_SCHEDULED_MONITOR = "com.nanzhufeng.ai.action.OPEN_SCHEDULED_MONITOR"
        const val EXTRA_SCHEDULED_MONITOR_TASK_ID = "com.nanzhufeng.ai.extra.SCHEDULED_MONITOR_TASK_ID"
    }
}
