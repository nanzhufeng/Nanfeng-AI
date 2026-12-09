import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import vm from 'node:vm';

const source = await readFile(resolve(import.meta.dirname, '../src/app.mjs'), 'utf8');

test('native boot publishes the restored conversation and draft before optional workspace reads resolve', { timeout: 2000 }, async () => {
  const current = { summary: { id: 'local-chat' } };
  const state = { dataArea: 'CHAT', current: null, p6eAcceptance: {}, productSettings: { historyLibraryEnabled: false } };
  const paints = [];
  const requested = [];
  const firstFrame = [];
  let releasePresentation;
  const presentation = new Promise(resolve => { releasePresentation = resolve; });
  let releaseImport;
  const pendingImport = new Promise(resolve => { releaseImport = resolve; });
  let recordOptionalStart;
  const optionalStarted = new Promise(resolve => { recordOptionalStart = resolve; });
  const readbacks = {
    read_desktop_runtime_info: { automaticWorkSuppressed: true },
    read_desktop_startup_workspace_index: [current.summary],
    list_desktop_workspaces: [current.summary],
    read_desktop_workspace: current,
    read_p6e_temporary_maintenance_acceptance_status: { enabled: false },
    read_latest_p6k_zip_import_task: pendingImport,
  };
  const noop = () => {};
  const context = vm.createContext({
    state, native: true, composerDraftRouteGeneration: 0, desktopEntryRouteGeneration: 0,
    cloudOpenAreaGeneration: 0, desktopWorkspaceRefreshGeneration: 0,
    startupUiStage: 'pending', queuedStartupAreaRoute: null,
    desktopAppEntry: { read: () => ({ workspaceId: 'local-chat', conversationId: 'previous-chat' }) },
    resolveConversation: () => true,
    invoke: async command => {
      requested.push(command);
      if (command === 'present_desktop_main_content') {
        firstFrame.push(paints.at(-1));
        return presentation;
      }
      if (command === 'read_latest_p6k_zip_import_task') recordOptionalStart();
      return readbacks[command] ?? null;
    },
    app: { getBoundingClientRect: noop },
    window: { sessionStorage: { getItem: () => null }, setTimeout, clearTimeout }, console,
    workspaceUiEnabled: () => false, retainNewerConversationSelection: () => null,
    installComposerDraftCloseGuard: noop, reloadFavoriteConversationIds: noop, recomputeConversationFind: noop,
    loadMarkdownKnowledgeTask: async () => {}, loadJsonKnowledgeTask: async () => {},
    pdfKnowledge: { load: async () => {} }, webKnowledge: { load: async () => {} },
    loadConversationReadState: noop, loadTranscriptionState: noop,
    loadOrdinaryComposerDraft: async () => { state.composerDraft = '已有草稿'; },
    parseC16Preview: noop, applyC16Preview: noop, c16ThemePreview: '', c16PreviewState: null,
    loadDesktopLocalBackupStatus: noop, loadDesktopAppSettings: noop, loadDesktopReminders: noop,
    loadDesktopBackgroundRuntime: noop, loadModelServiceSettings: noop, loadDesktopHistoryKnowledge: noop,
    loadDesktopUsageLedger: noop, loadDesktopContextRecords: noop, loadDesktopDiagnosticRecords: noop,
    loadDesktopPrivacyInventory: noop, loadDesktopAccountSync: noop, restoreCachedCloudConversationList: noop,
    historyKnowledgeWakeup: { start: noop, wake: noop },
    requestAnimationFrame: callback => setImmediate(callback),
    render: () => paints.push({ chat: state.selectedConversationId, draft: state.composerDraft, stage: context.startupUiStage }),
  });
  const refresh = source.slice(source.indexOf('async function readDesktopWorkspaceSupplement'), source.indexOf('async function runP6eTemporaryMaintenanceAcceptance'));
  const boot = source.slice(source.indexOf('async function presentDesktopStartup'), source.indexOf('void bootDesktopShell();'));
  const running = vm.runInContext(refresh + boot + '\nbootDesktopShell()', context);
  try {
    await new Promise(setImmediate);
    assert.deepEqual(paints, [{ chat: 'previous-chat', draft: '已有草稿', stage: 'ready' }]);
    assert.deepEqual(firstFrame, paints);
    assert.ok(requested.includes('read_desktop_startup_workspace_index'));
    assert.ok(!requested.includes('list_desktop_workspaces'), 'do not read the full catalog before presentation');
    assert.ok(!requested.includes('read_latest_p6k_zip_import_task'), 'optional ZIP results should start after the first paint');
    releasePresentation(false);
    await optionalStarted;
    assert.ok(requested.includes('read_latest_p6k_zip_import_task'), 'optional ZIP results should still be read');
  } finally {
    releasePresentation(false);
    releaseImport(null);
    await running;
  }
});

test('Windows native window starts hidden and the document contains no startup interstitial', async () => {
  const config = JSON.parse(await readFile(resolve(import.meta.dirname, '../src-tauri/tauri.windows.conf.json'), 'utf8'));
  const html = await readFile(resolve(import.meta.dirname, '../src/index.html'), 'utf8');
  assert.equal(config.app.windows.find(window => window.label === 'main').visible, false);
  assert.match(html, /<main id="app"[^>]*><\/main>/);
});

test('P6-K Desktop boot refreshes the shell and renders a data-safe startup failure state', () => {
  const boot = source.slice(source.indexOf('async function bootDesktopShell'), source.indexOf('void bootDesktopShell();') + 'void bootDesktopShell();'.length);
  assert.match(boot, /startupStage = 'DRAFT_CLOSE_GUARD';\s*await installComposerDraftCloseGuard\(\);\s*startupStage = 'WORKSPACE_READBACK';\s*const loadWorkspaceSupplement = await refresh\(\{ startup: native \}\);/s);
  assert.match(boot, /if \(native && !state\.current && !state\.runtimeInfo\?\.automaticWorkSuppressed\) \{\s*startupStage = 'LOCAL_WORKSPACE_INITIALIZATION';\s*state\.current = await invoke\('ensure_desktop_local_workspace'\)/s);
  assert.match(boot, /state\.error = `本地工作区启动读取未完成（\$\{startupStage\}）；请重新打开应用后再试。`;/);
  // Normal startup now initializes a genuinely empty local container. Later read
  // failure must not falsely claim that no local data was committed.
  assert.match(boot, /state\.status = `启动未完成（\$\{startupStage\}）；已提交的本机数据保留。`;\s*render\(\);/s);
  assert.match(boot, /startupStage = 'REMINDER_NOTIFICATION_LISTENER';\s*await installReminderNotificationActionListener\(\);/s);
  assert.match(boot, /void bootDesktopShell\(\);/);
  const startupFailureStart = boot.indexOf("startupUiStage = 'failed';");
  assert.ok(startupFailureStart >= 0);
  const startupFailure = boot.slice(startupFailureStart);
  assert.doesNotMatch(startupFailure, /String\(error\)/);
});
