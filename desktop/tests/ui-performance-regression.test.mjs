import assert from 'node:assert/strict';
import test from 'node:test';
import { readFile } from 'node:fs/promises';
import { renderChatFirstShell, resolveConversation, transcriptLocalDateKey, transcriptMetadata } from '../src/chat-shell.mjs';
import { installMessageMenuLayerOwner } from '../src/modal-layer-owner.mjs';

const root = new URL('../', import.meta.url);
const app = await readFile(new URL('src/app.mjs', root), 'utf8');
const chatShell = await readFile(new URL('src/chat-shell.mjs', root), 'utf8');
const rust = (await readFile(new URL('src-tauri/src/lib.rs', root), 'utf8')).replaceAll('\r\n', '\n');

function rustCommand(name) {
  const asyncMarker = rust.indexOf(`#[tauri::command]\nasync fn ${name}`);
  const syncMarker = rust.indexOf(`#[tauri::command]\nfn ${name}`);
  const marker = asyncMarker === -1 ? syncMarker : asyncMarker;
  assert.notEqual(marker, -1, `${name} command must exist`);
  const start = marker;
  const end = rust.indexOf('\n#[tauri::command]', marker + 1);
  return rust.slice(start, end === -1 ? rust.length : end);
}

const data = { summary: { id: 'performance' }, exchange: { conversations: [{
  id: 'long-chat', title: '长对话', archived: false, revision: 1,
  messages: Array.from({ length: 80 }, (_, index) => ({
    id: `message-${index}`, role: index % 2 ? 'assistant' : 'user', createdAt: '2026-09-12T00:00:00Z',
    blocks: [{ kind: 'TEXT', text: `第 ${index} 条消息` }],
  })),
}] } };

test('opening one local conversation does not read the order of unrelated history rows', () => {
  const active = { id: 'active' };
  const archived = { id: 'archived', archived: true };
  const deleted = { id: 'deleted', deleted: true };
  const unrelated = { id: 'another', get pinned() { throw new Error('Unrelated sidebar sort'); } };
  const workspace = { exchange: { conversations: [unrelated, active, archived, deleted] } };
  assert.equal(resolveConversation(workspace, active.id), active);
  assert.equal(resolveConversation(workspace, archived.id), null);
  assert.equal(resolveConversation(workspace, deleted.id), null);
});

test('transcript dates reuse formatters across long conversations', () => {
  const message = { createdAt: '2026-09-12T00:00:00Z', role: 'assistant' };
  const expected = [transcriptLocalDateKey(message), transcriptMetadata(message).timestamp];
  const original = Intl.DateTimeFormat;
  let formatterCreations = 0;
  Intl.DateTimeFormat = new Proxy(original, {
    construct(target, args) {
      formatterCreations += 1;
      return Reflect.construct(target, args);
    },
  });
  try {
    for (let index = 0; index < 80; index += 1) {
      assert.deepEqual([transcriptLocalDateKey(message), transcriptMetadata(message).timestamp], expected);
    }
    assert.equal(formatterCreations, 0);
  } finally {
    Intl.DateTimeFormat = original;
  }
});

test('settings pages do not read the hidden chat history or transcript', () => {
  const guardedData = { summary: { id: 'performance' }, exchange: {
    get conversations() { throw new Error('Settings must not read the hidden history'); },
  } };
  for (const settingsSection of ['personalization', 'model-configuration', 'account', 'data', 'about']) {
    const html = renderChatFirstShell({ data: guardedData, native: true, selectedConversationId: 'long-chat',
      runtimeInfo: { platform: 'windows' }, pane: 'settings', settingsSection, status: '', error: '', connection: {} });
    assert.ok(html.includes(`data-settings-scroll-key="settings-page-${settingsSection}"`));
    assert.doesNotMatch(html, /class="chat-sidebar|data-conversation-row|chat-scroll data-conversation-id/);
  }
});

test('reminders and transcription keep the sidebar without preparing the hidden chat body', () => {
  let bodyReads = 0;
  const conversation = { id: 'long-chat', title: '长对话', messages: [{
    id: 'message-1', role: 'assistant', get blocks() { bodyReads += 1; return [{ kind: 'TEXT', text: '历史正文' }]; },
  }] };
  const workspace = { summary: { id: 'performance' }, exchange: { conversations: [conversation] } };
  for (const pane of ['reminders', 'transcription']) {
    const html = renderChatFirstShell({ data: workspace, native: true, selectedConversationId: conversation.id,
      runtimeInfo: { platform: 'windows' }, pane, workPanel: `<p>${pane}-content</p>` });
    assert.match(html, new RegExp(`${pane}-content`));
    assert.match(html, /data-conversation-row/);
    assert.doesNotMatch(html, /data-scroll-owner="message-list"/);
  }
  assert.equal(bodyReads, 0);
});

test('steady shell interactions retain an unchanged transcript instead of serializing it again', () => {
  const normal = renderChatFirstShell({ data, native: true, selectedConversationId: 'long-chat', pane: 'chat', status: '', error: '', connection: {} });
  const retained = renderChatFirstShell({ data, native: true, selectedConversationId: 'long-chat', pane: 'chat', status: '', error: '', connection: {}, preserveTranscript: true });
  assert.match(normal, /data-message-id="message-79"/);
  assert.match(normal, /data-message-index="79"/);
  assert.doesNotMatch(normal, /data-preserved-transcript-slot/);
  assert.match(retained, /data-preserved-transcript-slot/);
  assert.doesNotMatch(retained, /data-message-id="message-79"/);
  assert.match(retained, /chat-transcript-rail/);
});

test('steady shell interactions retain an unchanged sidebar instead of serializing every history row again', () => {
  const retained = renderChatFirstShell({ data, native: true, selectedConversationId: 'long-chat', pane: 'chat', status: '', error: '', connection: {}, preserveSidebar: true });
  assert.match(retained, /data-preserved-sidebar-slot/);
  assert.doesNotMatch(retained, /data-conversation-row/);
  assert.match(app, /function currentSidebarRetention/);
  assert.match(app, /function canRetainSidebar/);
  assert.match(app, /function sameSetExceptId/);
  assert.match(app, /function patchRetainedSidebarRows/);
  assert.match(app, /sidebarConversationList: state\.sidebarConversationList/);
  assert.match(app, /cloudConversations: state\.cloudConversations/);
  assert.match(app, /previous\.sidebarConversationList === next\.sidebarConversationList/);
  assert.match(app, /previous\.cloudConversations === next\.cloudConversations/);
  assert.match(app, /sameSetExceptId\(previous\.unreadConversationIds, next\.unreadConversationIds, next\.selectedConversationId\)/);
  assert.match(app, /sameMapEntries\(previous\.manualUnreadAtMs, next\.manualUnreadAtMs\)/);
  assert.match(app, /retained-sidebar/);
  assert.match(app, /preserveSidebar: Boolean\(retainedSidebar\)/);
  assert.match(chatShell, /const conversationList = preserveSidebar \? '' : \(\(\) => \{/);
});

test('high-frequency inputs and transcript tracking avoid a full render per native event', () => {
  const inputOwner = app.slice(app.lastIndexOf("app.addEventListener('input'", app.indexOf('function composerHasFileTransfer')), app.indexOf('function composerHasFileTransfer'));
  assert.match(app, /let settingsSearchRenderFrame = null/);
  assert.match(inputOwner, /scheduleSettingsSearchRender\(\)/);
  assert.match(inputOwner, /scheduleConversationFindRender\(\)/);
  assert.doesNotMatch(inputOwner, /event\.target\.id === 'settings-search'[\s\S]{0,120}render\(\)/);
  assert.doesNotMatch(inputOwner, /event\.target\.id === 'conversation-find-input'[\s\S]{0,180}render\(\)/);
  assert.match(app, /function canRetainTranscript/);
  assert.match(app, /retained-transcript/);
  assert.match(app, /preserveTranscript: Boolean\(retainedTranscript\)/);
  assert.match(app, /scheduleImageThumbnailReads\(\{ composerOnly: retainedInPlace, retainObserved: retainedInPlace \}\)/);
  assert.match(app, /if \(!retainedInPlace\) \{\s*scheduleVideoThumbnailReads\(\);\s*scheduleAttachmentCardPreviewReads\(\);/);
  assert.match(app, /function scheduleTranscriptRailSync/);
  const retentionOwner = app.slice(app.indexOf('function currentTranscriptRetention'), app.indexOf('function canRetainTranscript'));
  assert.doesNotMatch(retentionOwner, /imageThumbnails/);
  const scrollOwner = app.slice(app.indexOf("app.addEventListener('scroll'"), app.indexOf('let sidebarDragPointerId'));
  assert.match(scrollOwner, /scheduleTranscriptRailSync\(scroll\)/);
  assert.doesNotMatch(scrollOwner, /syncTranscriptRailToScroll\(scroll\)/);
});

test('destructive confirmation, sidebar drag, image zoom and retained shells stay off the full-render hot path', () => {
  const privacyInput = app.slice(app.indexOf("if (event.target?.id !== 'privacy-confirmation'"), app.indexOf("app.addEventListener('click'", app.indexOf("if (event.target?.id !== 'privacy-confirmation'")));
  assert.match(privacyInput, /confirm\.disabled = event\.target\.value !== '删除全部本地业务数据'/);
  assert.doesNotMatch(privacyInput, /render\(\)/);
  const sidebarOwner = app.slice(app.indexOf('let sidebarDragPointerId'), app.indexOf("app.addEventListener('click', event => {\n  if (event.target.closest('[data-action]')?.dataset.action !== 'scroll-to-latest')"));
  assert.match(sidebarOwner, /function finishSidebarDrag/);
  assert.match(sidebarOwner, /app\.addEventListener\('pointercancel', finishSidebarDrag\)/);
  assert.match(sidebarOwner, /function updateSidebarWidth\(width\)[\s\S]{0,100}const persist = Boolean\(arguments\[1\]\?\.persist\)/);
  assert.doesNotMatch(sidebarOwner, /renderMessageCopyFeedback/);
  const wheelOwner = app.slice(app.indexOf("app.addEventListener('wheel'"), app.indexOf('async function openPdfPreview'));
  assert.match(wheelOwner, /applyImagePreviewTransform\(viewport\)/);
  assert.doesNotMatch(wheelOwner, /render\(\)/);
  assert.match(app, /function scheduleImageThumbnailReads\(\{ composerOnly = false, retainObserved = false \} = \{\}\)/);
  assert.match(app, /if \(!retainObserved\) \{\s*imageThumbnailObserver\?\.disconnect\(\);/);
});

test('composer typing batches local persistence and preserves the current draft before submit', () => {
  const ordinaryOwner = app.slice(app.indexOf('const ordinaryComposerDraftQueue'), app.indexOf('async function enterTemporaryChat'));
  assert.match(ordinaryOwner, /let ordinaryComposerDraftTimer = null/);
  assert.match(ordinaryOwner, /void persistOrdinaryComposerDraft\(scheduled\)\.then\(draft => \{[\s\S]{0,180}armNewConversationDraftExpiry\(draft\?\.expiresAtMs\);/);
  assert.match(ordinaryOwner, /\}, 180\);/);
  const flushOwner = ordinaryOwner.slice(ordinaryOwner.indexOf('async function flushOrdinaryComposerDraft()'), ordinaryOwner.indexOf('async function loadOrdinaryComposerDraft('));
  assert.match(flushOwner, /await pending\.finished/);
  assert.match(flushOwner, /await persistOrdinaryComposerDraft\(scheduled\)/);
  const writeOwner = ordinaryOwner.slice(ordinaryOwner.indexOf('function writeChatDraft'), ordinaryOwner.indexOf('async function enterTemporaryChat'));
  assert.doesNotMatch(writeOwner, /localStorage\.(setItem|removeItem)/);
  assert.doesNotMatch(writeOwner, /persistOrdinaryComposerDraft\(/);
  const temporaryOwner = app.slice(app.indexOf('const temporaryDraftQueue'), app.indexOf('async function updateTemporaryModelOverride'));
  assert.match(temporaryOwner, /let temporaryDraftTimer = null/);
  assert.match(temporaryOwner, /const temporaryDraftQueue = createDraftWriteQueue\(\{/);
  assert.match(ordinaryOwner, /await ordinaryComposerDraftQueue\.flush\(\)/);
  assert.match(temporaryOwner, /await temporaryDraftQueue\.flush\(\)/);
  assert.match(temporaryOwner, /async function flushTemporaryDraft\(\)/);
  const composerPersistenceInput = app.slice(app.lastIndexOf("app.addEventListener('input'"), app.indexOf("app.addEventListener('change'", app.lastIndexOf("app.addEventListener('input'")));
  assert.match(composerPersistenceInput, /scheduleTemporaryDraft\(state\.composerDraft\)/);
  assert.doesNotMatch(composerPersistenceInput, /updateTemporaryDraft\(state\.composerDraft\)/);
});

test('closed row menus do not make ordinary scrolling scan every card', async () => {
  const layer = await readFile(new URL('../src/modal-layer-owner.mjs', import.meta.url), 'utf8');
  assert.match(layer, /const openMenus = new Set\(\)/);
  assert.match(layer, /for \(const menu of openMenus\)/);
  const start = layer.indexOf("document.addEventListener('scroll'");
  const scrollOwner = layer.slice(start, layer.indexOf('  }, true);', start));
  assert.doesNotMatch(scrollOwner, /root\.querySelectorAll\(selector\)/);
  assert.match(layer, /if \(resizeFrame !== null\) return/);
});

test('assistant answer menu survives residual transcript scroll and closes on a fresh wheel gesture', () => {
  const scrollOwner = app.slice(app.indexOf("window.addEventListener('scroll'"), app.indexOf('restoreTemporaryChat()', app.indexOf("window.addEventListener('scroll'")));
  assert.doesNotMatch(scrollOwner, /state\.assistantMessageMenu/);
  const wheelStart = app.indexOf("document.addEventListener('wheel'");
  const wheelOwner = app.slice(wheelStart, app.indexOf("document.addEventListener('keydown'", wheelStart));
  assert.match(wheelOwner, /state\.assistantMessageMenu/);
  assert.match(wheelOwner, /\.chat-scroll\[data-conversation-id\]/);
  assert.match(wheelOwner, /closeTopOverlay\(\{ restoreFocus: false \}\)/);
  const renderStart = app.indexOf('function renderUnified()');
  const renderEnd = app.indexOf('function cameraCaptureDialog', renderStart);
  assert.ok(renderStart >= 0 && renderEnd > renderStart, 'the active render owner must be present');
  const renderOwner = app.slice(renderStart, renderEnd);
  assert.match(renderOwner, /if \(\(!retainedTranscript && !runtimePatched\) \|\| state\.pendingChatScrollToLatestId \|\| state\.pendingChatSendScrollToLatestId\) restoreChatScroll\(\)/);
});

test('opening the assistant answer menu never scrolls the preserved transcript to reveal its focused item', () => {
  const originalObserver = globalThis.MutationObserver;
  const originalCss = globalThis.CSS;
  let paint;
  const listeners = new Map();
  const doc = { activeElement: null, addEventListener: (type, fn) => listeners.set(type, fn), removeEventListener: type => listeners.delete(type) };
  const transcript = { scrollTop: 731, scrollLeft: 42 };
  const focusCalls = [];
  const control = action => ({
    action, getClientRects: () => [{}], closest: () => null,
    hasAttribute: name => name === 'data-action', getAttribute: () => action,
    focus(options) {
      focusCalls.push({ action, options }); doc.activeElement = this;
      if (!options?.preventScroll) transcript.scrollTop = 0;
    },
  });
  let controls = [control('copy-message'), control('find-message')];
  const layer = {
    querySelectorAll: () => controls,
    contains: node => controls.includes(node),
    querySelector: selector => controls.find(node => selector === `[data-action="${node.action}"]`),
  };
  const root = { ownerDocument: doc, querySelector: selector => selector.split(',').some(value => value.trim() === '.assistant-message-menu') ? layer : null };
  globalThis.MutationObserver = class { constructor(fn) { paint = fn; } observe() {} disconnect() {} };
  globalThis.CSS = { escape: value => value };
  let dispose;
  try {
    dispose = installMessageMenuLayerOwner(root, () => {});
    paint();
    assert.equal(doc.activeElement, controls[0]);
    controls[1].focus({ preventScroll: true }); listeners.get('focusin')();
    controls = [control('copy-message'), control('find-message')];
    paint();
    assert.equal(doc.activeElement, controls[1], 'late render restores the selected menu action');
    assert.deepEqual(transcript, { scrollTop: 731, scrollLeft: 42 });
    assert.ok(focusCalls.every(call => call.options?.preventScroll === true));
    assert.match(app, /installMessageMenuLayerOwner\(app,/);
  } finally {
    dispose?.();
    if (originalObserver === undefined) delete globalThis.MutationObserver; else globalThis.MutationObserver = originalObserver;
    if (originalCss === undefined) delete globalThis.CSS; else globalThis.CSS = originalCss;
  }
});

test('assistant answer menu opens on primary pointerdown while click is keyboard-only fallback', async () => {
  assert.match(app, /const assistantMessageMenuTriggers = new WeakSet\(\)/);
  assert.match(app, /function bindAssistantMessageMenuTriggers\(\)/);
  assert.match(app, /button\.addEventListener\('pointerdown', event => \{[\s\S]*?event\.button !== 0[\s\S]*?toggleAssistantMessageMenu\(button\);/);
  assert.match(app, /button\.addEventListener\('click', event => \{[\s\S]*?event\.detail === 0[\s\S]*?toggleAssistantMessageMenu\(button\);/);
  const renderStart = app.indexOf('const nextShellHtml = renderChatFirstShell');
  const renderCall = app.slice(renderStart, app.indexOf('const runtimePatched', renderStart));
  assert.match(renderCall, /assistantMessageMenu: state\.assistantMessageMenu/);
  const css = await readFile(new URL('src/chat-shell.css', root), 'utf8');
  assert.match(css, /\.chat-message-action-more svg \{[^}]*pointer-events: none;/);
});

test('search, startup, read markers and preview operations keep blocking work off the window thread', () => {
  assert.match(rust, /async fn run_desktop_store_blocking/);
  assert.match(rust, /tauri::async_runtime::spawn_blocking/);
  for (const name of ['list_desktop_workspaces', 'read_desktop_workspace', 'read_desktop_search_conversation']) {
    const command = rustCommand(name);
    assert.match(command, new RegExp(`async fn ${name}`));
    assert.match(command, /run_desktop_(?:area_)?store_paths_blocking/);
    assert.doesNotMatch(command, /run_desktop_store_blocking\(/);
  }
  for (const name of [
    'search_desktop_local_index',
    'catalog_desktop_local_index',
    'read_desktop_local_search_history',
    'read_desktop_local_backup_status',
    'read_desktop_privacy_inventory',
  ]) {
    const command = rustCommand(name);
    assert.match(command, new RegExp(`async fn ${name}`));
    assert.match(command, /run_desktop_store_blocking/);
  }
  for(const name of ['read_desktop_pdf_preview','read_desktop_audio_preview','read_desktop_text_preview']){
    const command=rustCommand(name);
    assert.match(command,new RegExp(`async fn ${name}`));
    assert.match(command,/run_desktop_preview_paths_blocking/);
  }
  const previewWorker=rust.slice(rust.indexOf('async fn run_desktop_preview_paths_blocking'),rust.indexOf('\nfn read_bounded_preview_asset',rust.indexOf('async fn run_desktop_preview_paths_blocking')));
  assert.match(previewWorker,/DESKTOP_PREVIEW_LANE\.acquire\(\)\.await/);
  assert.match(previewWorker,/tauri::async_runtime::spawn_blocking\(move \|\|/);
  assert.match(previewWorker,/let _permit = permit;[\s\S]*operation\(paths\)/);
  const localIndexQuery = rustCommand('query_desktop_local_index');
  assert.match(localIndexQuery, /run_desktop_store_paths_blocking/);
  assert.doesNotMatch(localIndexQuery, /run_desktop_store_blocking\(/);
  assert.match(localIndexQuery, /query_local_index_at_cancellable\(\s*&paths\.root,\s*&paths\.database/);
  assert.match(rustCommand('read_desktop_usage_ledger'), /async fn read_desktop_usage_ledger[\s\S]*spawn_blocking/);
  for (const name of [
    'read_desktop_conversation_draft',
    'read_desktop_workbench_history',
    'read_desktop_p6g_selection',
    'read_desktop_conversation_read_state',
    'mark_desktop_conversation_opened',
    'mark_desktop_conversation_unread',
    'read_latest_p6k_zip_import_task',
  ]) {
    const command = rustCommand(name);
    assert.match(command, new RegExp(`async fn ${name}`));
    assert.match(command, /run_desktop_store_blocking/);
  }
  assert.match(rust, /async fn run_desktop_store_paths_blocking/);
  const imagePreview = rustCommand('read_desktop_image_preview');
  assert.match(imagePreview, /run_desktop_preview_paths_blocking/);
  assert.match(imagePreview, /read_desktop_image_preview_from_paths/);
  assert.doesNotMatch(imagePreview, /run_desktop_store_blocking\(/);
  const videoPreview = rustCommand('read_desktop_video_preview');
  assert.match(videoPreview, /run_desktop_store_paths_blocking/);
  assert.match(videoPreview, /read_desktop_video_preview_from_paths/);
  assert.doesNotMatch(videoPreview, /run_desktop_store_blocking\(/);
  const videoThumbnail = rustCommand('read_desktop_video_thumbnail');
  assert.match(videoThumbnail, /run_desktop_store_paths_blocking/);
  assert.doesNotMatch(videoThumbnail, /run_desktop_store_blocking\(/);
  const searchOwner = app.slice(app.indexOf('async function runFullSearch('), app.indexOf('function scheduleFullSearch()'));
  assert.match(searchOwner, /withFullSearchDeadline\(pending, requestId\)/);
});

test('video thumbnail hydration is bounded so background previews cannot starve imported chat actions', () => {
  const owner = app.slice(app.indexOf('let videoThumbnailObserver'), app.indexOf('function hydrateVideoThumbnail'));
  assert.match(owner, /const MAX_VIDEO_THUMBNAIL_READS = 2/);
  assert.match(owner, /videoThumbnailReadQueue/);
  assert.match(owner, /videoThumbnailReadsInFlight < MAX_VIDEO_THUMBNAIL_READS/);
  assert.match(owner, /videoThumbnailGeneration/);
});
