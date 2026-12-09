import vm from 'node:vm';
import { MODEL_SERVICE_PREVIEW_SETTINGS } from '../src/android-settings-shell.mjs';
import { generationRefreshInterval } from '../src/generation-continuity.mjs';
import { renderSafeMarkdown } from '../src/safe-markdown.mjs';
import { icon as sharedIcon, icons as sharedIcons } from '../src/icon-source.mjs';
import { attachmentPreviewKey } from '../src/attachment-preview-key.mjs';
import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { resolve } from 'node:path';
import {
  activeConversations,
  conversationLocalDate,
  archivedConversations,
  deriveDesktopDualPathState,
  localMessagePathState,
  messagePlainText,
  transcriptLocalDateKey,
  pinnedConversations,
  renderChatFirstShell,
  resolveAssistantMessageMenuAnchor,
  resolveConversationMenuAnchor,
  resolveConversation,
  assistantWorkDuration,
  transcriptMetadata,
} from '../src/chat-shell.mjs';
import { beginConversationRecycle, completeConversationRecycle, failConversationRecycle } from '../src/recycle-confirmation.mjs';

const root = resolve(import.meta.dirname, '..');
const [source, shell, css, build, temporaryPermission, capability, tauriConfig, previewOwner] = await Promise.all([
  readFile(resolve(root, 'src/app.mjs'), 'utf8'),
  readFile(resolve(root, 'src/chat-shell.mjs'), 'utf8'),
  readFile(resolve(root, 'src/chat-shell.css'), 'utf8'),
  readFile(resolve(root, 'scripts/build.mjs'), 'utf8'),
  readFile(resolve(root, 'src-tauri/permissions/default.toml'), 'utf8'),
  readFile(resolve(root, 'src-tauri/capabilities/default.json'), 'utf8'),
  readFile(resolve(root, 'src-tauri/tauri.conf.json'), 'utf8'),
  readFile(resolve(root, 'src/desktop-attachment-preview-owner.mjs'), 'utf8'),
]);
const icons = await readFile(resolve(root, 'src/icon-source.mjs'), 'utf8');
const modelControllerSource=await readFile(resolve(root,'src/model-settings-controller.mjs'),'utf8');
const enabledModelSettings=MODEL_SERVICE_PREVIEW_SETTINGS.map(item=>({...item,enabled:true,credentialStored:true}));
// Frozen current catalog expectations, reviewed against pinned Mac protocol and Windows RelayCore labels.
const currentModelLabels=[['CLAUDE_OPUS_5_5', 'Claude Opus 5.5'], ['CLAUDE_SONNET_5_5', 'Claude Sonnet 5.5'], ['CLAUDE_HAIKU_5_5', 'Claude Haiku 5.5'], ['GPT_6_2_SOL', 'GPT-6.2 Sol'], ['GPT_6_LUNA', 'GPT-6 Luna'], ['GEMINI_4_NEON', 'Gemini 4 Neon'], ['MUSE_WONDER', 'Muse Wonder'], ['GEMINI_4_HYDROGEN', 'Gemini 4 Hydrogen'], ['DEEPSEEK_V4_PRO', 'DeepSeek V4 Pro'], ['DEEPSEEK_V4_FLASH', 'DeepSeek V4.1 Flash'], ['GLM_5_3', 'GLM-5.3'], ['GLM_5_3_FLASH', 'GLM-5.3 Flash'], ['QWEN_3_7_PLUS', 'Qwen3.7-Plus'], ['QWEN_4_MAX', 'Qwen4 Max'], ['QWEN_3_8_FLASH', 'Qwen3.8 Flash'], ['RELAYCORE_OPUS_5_5', 'Opus 5.5 · Kiro正价'], ['RELAYCORE_SONNET_5_5', 'Sonnet 5.5 · Kiro正价'], ['RELAYCORE_GPT_6_2_SOL', 'GPT-6.2 Sol · Pro3'], ['RELAYCORE_GPT_6_2_ASTRA', 'GPT-6.2 Astra · Pro3'], ['RELAYCORE_GEMINI_4_HYDROGEN', 'Gemini 4 Hydrogen'], ['RELAYCORE_GEMINI_4_CARBON', 'Gemini 4 Carbon']];


const fixture = {
  summary: { id: 'workspace-one' },
  exchange: {
    conversations: [
      { id: 'old', title: '旧会话', archived: false, updatedAt: '2026-08-12T00:00:00Z', revision: 1, messages: [] },
      { id: 'new', title: '新会话', archived: false, updatedAt: '2026-08-13T00:00:00Z', revision: 2, messages: [] },
      { id: 'hidden', title: '已归档', archived: true, updatedAt: '2026-08-14T00:00:00Z', revision: 1, messages: [] },
    ],
  },
};

test('chat-first navigation lists active local conversations without auto-selecting one', () => {
  assert.deepEqual(activeConversations(fixture).map(item => item.id), ['new', 'old']);
  assert.equal(resolveConversation(fixture, null), null);
  assert.equal(resolveConversation(fixture, 'new')?.title, '新会话');
  assert.equal(resolveConversation(fixture, 'missing'), null);
});

test('sidebar distinguishes pinned and recent conversations while keeping them in one scrolling list', () => {
  const sidebarFixture = {
    ...fixture,
    exchange: {
      conversations: [
        { id: 'ordinary', title: '普通会话', archived: false, pinned: false, updatedAt: '2026-08-12T00:00:00Z', revision: 1, messages: [] },
        { id: 'pinned', title: '置顶会话', archived: false, pinned: true, updatedAt: '2026-08-11T00:00:00Z', revision: 2, messages: [] },
        { id: 'archived', title: '归档会话', archived: true, pinned: false, updatedAt: '2026-08-13T00:00:00Z', revision: 3, messages: [] },
      ],
    },
  };
  assert.deepEqual(activeConversations(sidebarFixture).map(item => item.id), ['pinned', 'ordinary']);
  assert.deepEqual(pinnedConversations(sidebarFixture).map(item => item.id), ['pinned']);
  assert.deepEqual(archivedConversations(sidebarFixture).map(item => item.id), ['archived']);
  const active = renderChatFirstShell({ data: sidebarFixture, native: true, selectedConversationId: 'ordinary', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['chat-sidebar-scroll', 'chat-sidebar-functions', 'chat-history', 'chat-history-group', 'aria-label="置顶会话"', 'aria-label="最近会话"', '<p class="chat-history-label">置顶</p>', '<p class="chat-history-label">最近</p>', '普通会话', '置顶会话', 'set-conversation-pinned', 'open-conversation-rename', 'chat-row-action-icon', 'title="置顶会话"', 'aria-label="重命名"', '<title>重命名</title>']) assert.ok(active.includes(token));
  assert.ok(!active.includes('data-action="archive-conversation"'));
  assert.ok(!active.includes('class="chat-pinned"'));
  assert.ok(!active.includes('data-action="toggle-archived-conversations"'));
  assert.ok(!active.includes('data-action="toggle-deleted-conversations"'));
  assert.ok(!active.includes('>归档</button>'));
  assert.ok(!active.includes('>置顶</button>'));
  assert.ok(active.indexOf('chat-sidebar-footer') < active.indexOf('data-action="open-full-search"'));
  const settings = renderChatFirstShell({ data: sidebarFixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'settings', settingsSection: 'archived', status: '', error: '', connection: {} });
  for (const token of ['android-settings-main', 'aria-label="返回应用"', '对话管理', '已归档', 'data-lifecycle-action-disclosure="archived"', 'restore-conversation', '<title>恢复</title>']) assert.ok(settings.includes(token));
  for (const token of ['chat-row-actions', ':focus-within', 'toggle-rail', 'rail-collapsed', "'setPinned'", "'archive'", 'mutateConversationLifecycle']) assert.ok(`${shell}\n${css}\n${source}`.includes(token));
  assert.ok(!source.includes("action === 'toggle-archived-conversations'"));
  assert.ok(!source.includes("action === 'toggle-deleted-conversations'"));
});

test('pinned conversations share the single sidebar scroll flow above the bottom actions', () => {
  for (const token of ['.chat-sidebar-scroll { display: flex;', 'overflow-y: auto;', 'scrollbar-gutter: stable;', '@media (min-width: 901px)', 'margin-inline-end: -12px;', 'padding-inline-end: 12px;', '.chat-history { flex: 0 0 auto;', '.chat-sidebar-footer { position: absolute;', 'pointer-events: none;', '.chat-sidebar-footer button { pointer-events: auto;']) assert.ok(css.includes(token), token);
  const bottomPadding = css.match(/\.chat-sidebar-scroll \{[^}]*padding-bottom:\s*(\d+)px;/)?.[1];
  assert.ok(Number(bottomPadding) >= 68, 'retain at least the original footer clearance; native overlap is checked separately');
  for (const forbidden of ['.chat-pinned {', 'max-height: 156px', '置顶</p>', '最近</p>']) assert.ok(!css.includes(forbidden));
});

test('P6-E acceptance settings renders the fixed no-argument maintenance card and receipt', () => {
  const rendered = renderChatFirstShell({
    data: null,
    native: true,
    pane: 'settings',
    settingsSection: 'development',
    status: '',
    error: '',
    connection: {},
    p6eAcceptance: {
      enabled: true,
      receipt: {
        retainedAt23h59: true,
        removedAt24h: true,
        attachmentRemovedAt24h: true,
        messagePresentBeforeExpiry: true,
        modelOverridePresentBeforeExpiry: true,
        ordinarySurfacesClean: true,
      },
    },
  });
  for (const token of ['P6-E 验收维护', '仅 acceptance 启动显示', 'run-p6e-temporary-maintenance-acceptance', '23h59 保留=true', '24h 清理=true']) assert.ok(rendered.includes(token));
  const production = renderChatFirstShell({ data: null, native: true, pane: 'settings', status: '', error: '', connection: {}, p6eAcceptance: { enabled: false, receipt: null } });
  assert.ok(!production.includes('run-p6e-temporary-maintenance-acceptance'));
});

test('desktop compact actions use the shared pushpin and archive glyphs, never ambiguous text symbols', () => {
  for (const token of ['pushPin:', 'pushPinOff:', 'archive:', 'restore:', "import { icon, icons, settingsIcons } from './icon-source.mjs'"]) assert.ok(`${icons}\n${shell}`.includes(token));
  for (const forbidden of ['>⌁<', '>▤<', '>•<']) assert.ok(!shell.includes(forbidden));
});

test('drawer footer has only the settings entry, never a profile settings menu', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['settings:', 'data-action="show-settings"', 'aria-label="设置"']) assert.ok(`${icons}\n${rendered}`.includes(token));
  assert.ok(!rendered.includes('本机数据与默认行为'));
  for (const forbidden of ['chat-profile-menu', '模型与联网', '账号与加密同步']) assert.ok(!rendered.includes(forbidden));
});

test('FB-P6-038 and FB-P6-048 keep Settings independent while removing duplicated headings and decorative sidebar copy', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'settings', settingsSection: 'data', status: '', error: '', connection: {} });
  for (const token of ['android-settings-main', 'android-settings-primary', 'android-settings-secondary', 'data-action="show-chat"', '导入 ChatGPT JSON']) assert.ok(rendered.includes(token));
  for (const forbidden of ['chat-sidebar-footer', 'chat-sidebar-divider', 'chat-history']) assert.ok(!rendered.includes(forbidden));
  assert.ok(!rendered.includes('settings-center-main'));
  assert.ok(!rendered.includes('本机数据与默认行为'));
  assert.ok(source.includes("visiblePane === 'settings' ? 'settings-mode'"));
  assert.ok(css.includes('.app-shell.chat-first.settings-mode { display: block; min-height: 0; }'));
});

test('settings keeps the current Android workspace import and export surface', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'settings', settingsSection: 'data', status: '', error: '', connection: {} });
  for (const token of ['工作区', '导入工作区', 'data-action="start-import"', '导出工作区', 'data-action="start-export"']) assert.ok(rendered.includes(token));
  for (const forbidden of ['导入为独立工作区', '私有归档 v2 交换包', '导出当前工作区']) assert.ok(!rendered.includes(forbidden));
  assert.ok(rendered.indexOf('data-action="start-import"') < rendered.indexOf('data-action="start-export"'));
  assert.ok(!rendered.includes('data-action="select-v2-workspace-exchange"'));
  assert.ok(!rendered.includes('恢复备份'));
});

test('current Android data hierarchy presents JSON, ZIP, workspace, and backup groups in order', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'settings', settingsSection: 'data', status: '', error: '', connection: {} });
  const labels = ['导入 ChatGPT JSON', '导入 Claude JSON', '导入 ChatGPT ZIP', '导入 Claude ZIP', '导入工作区', '导出工作区', '本机备份与恢复', '备份', '恢复'];
  labels.forEach(label => assert.ok(rendered.includes(label)));
  for (let index = 1; index < labels.length; index += 1) assert.ok(rendered.indexOf(labels[index - 1]) < rendered.indexOf(labels[index]));
});

test('local backup and restore use the native owner, strict preflight, replacement gate, cancellation, and restart boundary', async () => {
  const base = { data: fixture, native: true, pane: 'settings', settingsSection: 'data', status: '', error: '', connection: {} };
  const ready = renderChatFirstShell(base);
  for (const token of ['data-action="export-local-backup"', 'data-action="import-local-backup"']) assert.ok(ready.includes(token));
  assert.ok(!ready.match(/data-action="(?:export|import)-local-backup"[^>]*disabled/));
  const preflight = { format: 'nanfeng-ai.local-backup', version: 1, schemaVersion: 22, tableCounts: { workspaces: 2 }, assetBytes: 4096, conflicts: ['本地已有业务数据；只能明确选择替换本地或取消，不支持合并。'], fingerprint: 'a'.repeat(64) };
  const gated = renderChatFirstShell({ ...base, localBackup: { preflight, replaceLocal: false } });
  for (const token of ['预检：格式 nanfeng-ai.local-backup v1', '取消，不替换本地', '选择替换本地（强确认）', '恢复并要求重启', '取消此次恢复']) assert.ok(gated.includes(token));
  assert.match(gated, /data-action="restore-local-backup" disabled/);
  const confirmed = renderChatFirstShell({ ...base, localBackup: { preflight, replaceLocal: true } });
  assert.ok(!confirmed.match(/data-action="restore-local-backup" disabled/));

  const appSource = await readFile(resolve(import.meta.dirname, '../src/app.mjs'), 'utf8');
  for (const token of ['export_desktop_local_backup', 'preflight_desktop_local_backup', 'restore_desktop_local_backup', 'cancel_desktop_local_restore', 'read_desktop_local_backup_status', "kind: 'local-backup-restart-required'", '请手动完全退出并重新打开 App；不会自动继续任何任务。']) assert.ok(appSource.includes(token));
  const nativeSource = await readFile(resolve(import.meta.dirname, '../src-tauri/src/desktop_local_backup_v1.rs'), 'utf8');
  for (const token of ['VACUUM INTO', 'manifest_sha256', 'PRESERVED_DEVICE_TABLES', 'INTERRUPTED', 'RESTORED_RESTART_REQUIRED', 'recover_interrupted_switch', 'checkpoint']) assert.ok(nativeSource.includes(token));
  const capability = await readFile(resolve(import.meta.dirname, '../src-tauri/capabilities/default.json'), 'utf8');
  const permission = await readFile(resolve(import.meta.dirname, '../src-tauri/permissions/default.toml'), 'utf8');
  assert.ok(capability.includes('allow-desktop-local-backup-restore'));
  assert.ok(permission.includes('commands.allow = ["export_desktop_local_backup", "preflight_desktop_local_backup", "restore_desktop_local_backup", "cancel_desktop_local_restore", "read_desktop_local_backup_status"]'));
});

test('P6 v2 picker preserves the content-free native rejection instead of replacing it with a generic success-like status', () => {
  const picker = source.slice(source.indexOf('async function pickV2WorkspaceExchange'), source.indexOf('async function pickNanfengKnowledgeExport'));
  assert.ok(picker.includes("extensions: ['nfai-exchange', 'zip']"));
  assert.ok(picker.includes('owner.status = owner.error;'));
  assert.ok(!picker.includes("state.status = '未创建可见工作区或导入记录。'"));
});

test('P6 v2 re-export owner remains private while the latest Android settings surface does not invent a second row', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'settings', settingsSection: 'data', status: '', error: '', connection: {}, v2CommittedExchanges: [{ workspaceId: 'workspace-v2-safe', rootCounts: { projects: 1 }, assetCount: 0 }] });
  assert.ok(!rendered.includes('reexport-v2-workspace-exchange'));
  const reexport = source.slice(source.indexOf('async function reexportV2WorkspaceExchange'), source.indexOf('async function pickNanfengKnowledgeExport'));
  for (const token of ["dialogInvoke('save'", 'reexport_desktop_workspace_exchange_v2_selected', "extensions: ['nfai-exchange']", 'owner.status = owner.error']) assert.ok(reexport.includes(token));
  for (const forbidden of ['Composer', 'show-chat', 'start-export']) assert.ok(!reexport.includes(forbidden));
});

test('P6-K exposes current ZIP imports and keeps recovery controls inside ZIP import results', () => {
  const dataPage = renderChatFirstShell({ data: fixture, native: true, pane: 'settings', settingsSection: 'data', status: '', error: '', connection: {} });
  for (const token of ['data-action="select-p6k-chatgpt-zip"', 'data-action="select-p6k-claude-zip"', 'data-page="zip-import-results"']) assert.ok(dataPage.includes(token));
  const results = renderChatFirstShell({ data: fixture, native: true, pane: 'settings', settingsSection: 'zip-import-results', status: '', error: '', connection: {}, p6kTask: { provider: 'CHATGPT', status: 'PARTIAL', importedCount: 2, failedCount: 1, skippedCount: 0 } });
  for (const token of ['ZIP 导入结果', '已导入 2', '失败 1', '按 ChatGPT / Claude 官方身份去重', '不会复活', 'data-action="retry-p6k-zip"', 'data-action="skip-p6k-zip-failures"', 'data-action="delete-p6k-zip-batch"']) assert.ok(results.includes(token));
  for (const token of ["kind: 'p6k-batch-delete'", '删除标记会长期保留', 'data-action="confirm-delete-p6k-zip-batch"', "invoke('delete_p6k_zip_import_batch'"]) assert.ok(source.includes(token));
  assert.match(temporaryPermission, /identifier = "allow-p6k-zip-import"[\s\S]*commands\.allow = \[[^\]]*"link_p6k_zip_manual_asset"/);
});

test('settings primary menu keeps the Android hierarchy and the current Windows feature review', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, pane: 'settings', settingsSection: 'personalization', status: '', error: '', connection: {} });
  const labels = ['个性化', '模型与联网', '提醒', '对话管理', '外观', '字体大小', '主题色', 'Google 账号与同步', '导入与导出', '本机数据', '关于', '工作区', '项目与知识', '开发与诊断', '功能审阅'];
  labels.forEach(label => assert.ok(rendered.includes(label)));
  for (const retired of ['搜索设置', 'AI 模型服务', '基础</p>']) assert.ok(!rendered.includes(retired));
});

test('current workspace settings route preserves existing project and knowledge owners', () => {
  const control = renderChatFirstShell({ data: fixture, native: true, pane: 'settings', settingsSection: 'workspace', status: '', error: '', connection: {} });
  for (const token of ['项目与知识', 'data-action="show-projects"', 'data-action="show-knowledge"', '管理 Projects', '管理知识库']) assert.ok(control.includes(token));
  for (const forbidden of ['chat-composer', 'data-action="save-local-message"']) assert.ok(!control.includes(forbidden));
});

test('FB-P6-039 keeps attachment previews as role-aligned siblings of text surfaces', () => {
  const data = {
    summary: { id: 'workspace-attachments' },
    exchange: { conversations: [{
      id: 'attachment-conversation', title: '附件布局', archived: false, updatedAt: '2026-08-14T00:00:00Z', revision: 1,
      messages: [
        { id: 'user-mixed', role: 'user', createdAt: '2026-08-14T00:00:00Z', blocks: [{ kind: 'TEXT', text: '用户正文' }, { kind: 'ASSET_REF', asset: { id: 'user-pdf', displayName: '用户文件.pdf', mimeType: 'application/pdf' } }] },
        { id: 'assistant-mixed', role: 'assistant', createdAt: '2026-08-14T00:01:00Z', blocks: [{ kind: 'TEXT', text: '助手正文' }, { kind: 'ASSET_REF', asset: { id: 'assistant-pdf', displayName: '助手文件.pdf', mimeType: 'application/pdf' } }] },
        { id: 'user-text-only', role: 'user', createdAt: '2026-08-14T00:02:00Z', blocks: [{ kind: 'TEXT', text: '仅用户文本' }] },
        { id: 'assistant-attachment-only', role: 'assistant', createdAt: '2026-08-14T00:03:00Z', blocks: [{ kind: 'ASSET_REF', asset: { id: 'assistant-image', displayName: '助手图片.png', mimeType: 'image/png' } }, { kind: 'ASSET_REF', asset: { id: 'assistant-audio', displayName: '助手音频.mp3', mimeType: 'audio/mpeg' } }] },
      ],
    }] },
  };
  const rendered = renderChatFirstShell({ data, native: true, selectedConversationId: 'attachment-conversation', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'chat', status: '', error: '', connection: {} });
  const user = rendered.slice(rendered.indexOf('data-message-id="user-mixed"'), rendered.indexOf('data-message-id="assistant-mixed"'));
  const assistant = rendered.slice(rendered.indexOf('data-message-id="assistant-mixed"'), rendered.indexOf('data-message-id="user-text-only"'));
  const userTextOnly = rendered.slice(rendered.indexOf('data-message-id="user-text-only"'), rendered.indexOf('data-message-id="assistant-attachment-only"'));
  const assistantAttachmentOnly = rendered.slice(rendered.indexOf('data-message-id="assistant-attachment-only"'));
  for (const segment of [user, assistant]) {
    assert.ok(segment.includes('chat-message-bubble'));
    assert.ok(segment.includes('chat-message-attachments'));
    assert.ok(segment.indexOf('chat-message-attachments') < segment.indexOf('chat-message-bubble'));
    assert.ok(!segment.slice(segment.indexOf('chat-message-attachments'), segment.indexOf('chat-message-bubble')).includes('chat-message-body'));
  }
  assert.ok(rendered.includes('<article class="chat-message user"'));
  assert.ok(rendered.includes('<article class="chat-message assistant"'));
  assert.ok(userTextOnly.includes('chat-message-bubble'));
  assert.ok(!userTextOnly.includes('chat-message-attachments'));
  assert.ok(!assistantAttachmentOnly.includes('chat-message-bubble'));
  assert.ok(assistantAttachmentOnly.includes('chat-message-attachments'));
  assert.equal((assistantAttachmentOnly.match(/chat-(?:image|audio)-attachment/g) || []).length, 2);
  for (const token of ['.chat-message.user .chat-message-attachments { align-self: flex-end', '.chat-message.assistant .chat-message-attachments { justify-content: flex-start']) assert.ok(css.includes(token));
  assert.ok(css.includes('margin-bottom: 8px'));
  assert.ok(shell.includes('chat-attachment-info-overlay'));
});

test('conversation omits empty text bubbles and keeps attachment-only messages actionable', () => {
  const file = { kind: 'ASSET_REF', asset: { id: 'photo', displayName: '截图.png', mimeType: 'image/png' } };
  const text = value => ({ kind: 'TEXT', text: value });
  const messages = [
    { id: 'photo-with-empty-text', role: 'user', blocks: [text(''), file] },
    { id: 'blank-only', role: 'user', blocks: [text(' \r\n\t　')] },
    { id: 'photo-with-caption', role: 'user', blocks: [text(''), file, text('请查看截图')] },
    { id: 'assistant-blank-with-photo', role: 'assistant', blocks: [file, text('\n')] },
  ].map(message => ({ ...message, createdAt: '2026-08-14T00:00:00Z' }));
  const data = {
    summary: { id: 'workspace-attachments' },
    exchange: { conversations: [{ id: 'imported-chat', title: '附件会话', revision: 1, importedFrom: 'CHATGPT_ZIP', messages }] },
  };
  const rendered = renderChatFirstShell({ data, native: true, selectedConversationId: 'imported-chat', pane: 'chat' });
  const article = id => rendered.split(`data-message-id="${id}"`)[1].split('</article>')[0];
  assert.doesNotMatch(article('photo-with-empty-text'), /chat-message-bubble/);
  assert.match(article('photo-with-empty-text'), /chat-image-attachment[^>]*data-action="open-image-preview"/);
  assert.doesNotMatch(article('blank-only'), /chat-message-bubble/);
  assert.match(article('photo-with-caption'), /class="chat-message-body[^"]*"><p>请查看截图<\/p><\/div>/);
  assert.doesNotMatch(article('assistant-blank-with-photo'), /chat-message-bubble/);
  assert.match(article('assistant-blank-with-photo'), /chat-image-attachment/);
});

test('desktop composer keeps the textarea visually borderless in every interaction state', () => {
  for (const token of ['.chat-composer {', 'border: 0;', '.chat-composer:focus-within { border-color: transparent; outline: 0;', '.chat-composer #chat-composer,', '.chat-composer #chat-composer:hover,', '.chat-composer #chat-composer:focus,', '.chat-composer #chat-composer:focus-visible {', 'resize: none;', 'border: 0 !important;', 'outline: 0 !important;', 'box-shadow: none !important;', 'appearance: none;', '-webkit-appearance: none;']) assert.ok(css.includes(token));
  for (const forbidden of ['.chat-composer:focus-within { border-color: var(--accent-orange)', '.chat-composer:focus-within { border-color: var(--accent-subtle-border)', '0 0 0 3px', 'border: 5px']) assert.ok(!css.includes(forbidden));
});

test('desktop composer add control keeps a circular interactive surface in hover, press and open states', () => {
  for (const token of ['.chat-composer-icon {', 'border-radius: 50% !important;', '.chat-composer-add:hover', '.chat-composer-add:active', '.chat-composer-add[aria-expanded="true"]']) assert.ok(css.includes(token), token);
});

test('desktop send glyph is optically reduced inside its unchanged circular target', () => {
  assert.ok(css.includes('.chat-composer-actions .chat-send svg { position: relative; z-index: 1; width: 16px; height: 16px;'), 'send glyph should be 20 percent smaller than its former 20px size');
});

test('desktop accent tokens route primary interaction without recoloring success semantics', () => {
  for (const token of ['--accent-orange: #e97128', '--accent-orange-hover: #d86520', '--accent-orange-pressed: #c2581a', '--accent-subtle-border: #efbd94', '--accent-orange-soft: #fff1e5', '--accent-disabled: #f4c8aa', 'rgb(233 113 40 / 22%)', 'rgb(233 113 40 / 18%)', 'data-action="new-chat"', 'background: var(--accent-orange)', 'background: var(--accent-orange-soft)']) assert.ok(css.includes(token));
  assert.ok(!css.includes('--chat-green'));
});

test('FB-P6-028 desktop conversation rows release the date column before reserving room for three actions', () => {
  for (const token of ['.chat-history-label', 'position: relative', 'grid-template-columns: minmax(0, 1fr) auto', '.chat-history-select', 'font-size: 12px', 'text-overflow: ellipsis', '.chat-history-date', 'justify-self: end', 'text-align: right', 'white-space: nowrap', '.chat-row-actions { position: absolute; z-index: 4', 'isolation: isolate', '.chat-history-row:hover .chat-history-title-line', 'padding-right: 96px', '.chat-history-row:focus-within .chat-history-date', 'display: none']) assert.ok(css.includes(token));
  assert.equal(conversationLocalDate({ updatedAt: '2026-08-14T00:00:00Z' }), '2026/08/14');
  assert.equal(conversationLocalDate({ updatedAt: '2026-08-15T00:00:00Z' }), '2026/08/15');
  assert.equal(conversationLocalDate({ createdAt: '2026-08-10T00:00:00Z', updatedAt: '2026-08-15T00:00:00Z' }), '2026/08/10');
  for (const forbidden of ["return '昨天'", "hour: '2-digit'", '<small>${escapeHtml(conversationLocalDate(item))}</small>']) assert.ok(!shell.includes(forbidden));
  assert.ok(!css.includes('.chat-history-select { display: block !important; min-width: 0; flex: 1 1 auto; overflow: hidden; padding: 7px !important; font-size: 14px'));
});

test('sidebar conversation titles keep the current single-line ellipsis contract', () => {
  const titleLine = css.slice(css.indexOf('.chat-history-select .chat-history-title-line'), css.indexOf('.chat-history-conversation-icon'));
  const sidebarSelect = css.match(/^\.chat-history-select \{[^}]*\}/m)?.[0];
  assert.ok(sidebarSelect, 'check the sidebar row, not the unrelated work-thread card override');
  assert.match(sidebarSelect, /white-space: nowrap;/);
  assert.match(titleLine, /overflow: hidden;/);
  assert.match(titleLine, /white-space: nowrap;/);
  assert.match(titleLine, /text-overflow: ellipsis;/);
  assert.doesNotMatch(titleLine, /overflow-wrap: anywhere;/);
});

test('FB-P6-026 keeps divider diagnostics acceptance-only while exposing pointer, keyboard and reset owners', () => {
  assert.match(shell, /<button type="button" class="chat-sidebar-divider" role="separator"[\s\S]*aria-orientation="vertical"[\s\S]*aria-valuemin="220"[\s\S]*aria-valuemax="440"/);
  for (const token of ['p6hDiagnosticsEnabled', "event.target.closest?.('.chat-sidebar-divider')", 'P6-H acceptance divider ${event.type}: ${state.sidebarWidth}px', 'divider.focus({ preventScroll: true })', 'setPointerCapture', 'pointermove', "event.key === 'ArrowRight'", "event.key === 'Home'", "event.key === 'End'", 'dblclick', 'persistSidebarWidth']) assert.ok(source.includes(token), token);
  assert.ok(!source.includes('P6-H acceptance divider ${event.type}: ${state.sidebarWidth}px`\n;'));
});

test('FB-P6-036 keeps every visible desktop separator at 1px with an 8px interaction target', () => {
  for (const token of ['--chat-sidebar-divider-hit: 8px', '--chat-sidebar-divider-idle-stroke: 1px', '--chat-sidebar-divider-active-stroke: 1px', 'border-right: 1px solid var(--desktop-sidebar-divider-color)', 'width: var(--chat-sidebar-divider-hit)', 'width: var(--chat-sidebar-divider-active-stroke)', 'background: transparent !important', 'outline: 0 !important', 'box-shadow: none !important', 'setPointerCapture', "event.key === 'ArrowRight'", 'dblclick', 'persistSidebarWidth']) assert.ok(`${css}\n${source}`.includes(token), token);
  assert.match(css, /chat-sidebar-divider:hover::after[\s\S]*chat-sidebar-divider\.dragging::after \{ width: var\(--chat-sidebar-divider-active-stroke\)/);
});

test('desktop supplements hover actions with the same compact context-menu format as Android and registered local attachment picker', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '草稿不应丢失', chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, showDeleted: false, contextMenu: { id: 'new', revision: 2, pinned: false, archived: false }, composerAddOpen: true, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['chat-context-menu', 'context-menu-pin', 'context-menu-share', 'context-menu-find', 'context-menu-delete', 'chat-menu-action-icon', 'chat-context-menu-item danger', 'composer-add-sheet', 'composer-add-anchor', 'pick-composer-image', 'pick-composer-file', '添加图片', '添加文件']) assert.ok(rendered.includes(token));
  for (const forbidden of ['危险操作', 'chat-context-menu-danger']) assert.ok(!rendered.includes(forbidden));
  for (const forbidden of ['选择后立即私有复制', '添加到草稿</strong><p>']) assert.ok(!rendered.includes(forbidden));
  assert.ok(rendered.includes('context-menu-archive'));
  for (const token of ['contextmenu', 'createConversationLongPressController', "closest?.('[data-conversation-row]')", 'conversationLongPress.pointerMove', 'conversationLongPress.pointerUp', 'conversationLongPress.pointerCancel', 'conversationLongPress.consumeClick', "conversationLongPress.cancel('scroll')", 'setProject', 'softDelete', 'restoreDeleted', 'conversation-delete', 'data-positioned="false"']) assert.ok(`${source}\n${shell}`.includes(token), token);
});

test('desktop composer gives draft images the same in-composer thumbnail treatment as Android', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '', composerAttachments: [{ id: 'image-1', displayName: '示例图片.png', mimeType: 'image/png', sha256: 'a'.repeat(64) }], imageThumbnails: { [attachmentPreviewKey(fixture.summary.id, 'image-1')]: { dataUrl: 'data:image/png;base64,AA==' } }, chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['chat-composer-image-preview', 'chat-composer-image-open', 'data-action="open-image-preview"', 'data-attachment-id="image-1"', 'data-image-thumbnail="image-1"', 'aria-label="预览图片：示例图片.png"', '示例图片.png 草稿缩略图', 'remove-composer-attachment']) assert.ok(rendered.includes(token), token);
  for (const token of ['.chat-composer-image-preview', '.chat-composer-image-open', 'width: 62px', 'object-fit: cover', '.chat-composer-image-name']) assert.ok(css.includes(token), token);
});

test('desktop composer camera is a real private-capture path before image and file pickers', async () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '', composerAddOpen: true, chatSearch: '', profileOpen: false, sidebarOpen: false, railCollapsed: false, showArchived: false, pane: 'chat', status: '', error: '', connection: {} });
  const camera = rendered.indexOf('data-action="open-composer-camera"');
  const image = rendered.indexOf('data-action="pick-composer-image"');
  const file = rendered.indexOf('data-action="pick-composer-file"');
  assert.ok(camera >= 0 && camera < image && image < file, 'camera/image/file order must match Android');
  assert.match(rendered, />相机<\/span>/);

  const source = await readFile(resolve(import.meta.dirname, '../src/app.mjs'), 'utf8');
  for (const token of [
    'navigator.mediaDevices.getUserMedia',
    "video: { facingMode: 'environment' }",
    "canvas.toDataURL('image/png')",
    'import_desktop_camera_capture',
    'import_desktop_temporary_camera_capture',
    '停止相机',
  ]) assert.ok(source.includes(token), token);
});

test('context menu retains the clicked trigger rectangle through the replacement render', () => {
  for (const token of ['function menuAnchorRect(target)', 'function openConversationContextMenu(row, trigger = row)', 'anchorRect: menuAnchorRect(trigger)', 'const storedAnchor = state.contextMenu.anchorRect', 'storedAnchor ?? headerTrigger?.getBoundingClientRect()', "openConversationContextMenu(row, event.target)", "openConversationContextMenu(target.closest('[data-conversation-row]'), target)", "menu.style.left = `${position.x}px`", "menu.style.top = `${position.y}px`", "menu.style.right = 'auto'", "requestAnimationFrame(() =>", "menu.dataset.positioned = 'true'", 'positionConversationContextMenu();']) assert.ok(source.includes(token));
  for (const token of ['.chat-context-menu {', 'visibility: hidden;', '.chat-context-menu[data-positioned="true"] { visibility: visible; }']) assert.ok(css.includes(token));
  assert.ok(!shell.includes('style="left:${menu.x}px;top:${menu.y}px"'));
});

test('conversation context menu uses the standard compact text and icon density', () => {
  assert.match(css, /\.chat-context-menu \{[^}]*width: 180px[^}]*padding: 5px[^}]*border-radius: 18px/);
  assert.match(css, /\.chat-context-menu \.chat-context-menu-item \{[^}]*min-height: 42px[^}]*gap: 12px[^}]*font-size: 13px[^}]*font-weight: 600[^}]*line-height: 18px/);
  assert.match(css, /\.chat-menu-action-icon \{[^}]*width: 18px[^}]*min-width: 18px/);
  assert.match(css, /\.chat-menu-action-icon svg, \.chat-menu-action-trailing svg \{ width: 18px; height: 18px; \}/);
  const menu = shell.slice(shell.indexOf('function conversationContextMenu'), shell.indexOf('function assistantMessageMenu'));
  assert.ok(menu.includes("item('context-menu-rename', icon(icons.edit, '重命名'), '重命名')"));
  assert.ok(menu.indexOf("item('context-menu-favorite'") < menu.indexOf("item('context-menu-rename'"));
  assert.ok(menu.indexOf("item('context-menu-rename'") < menu.indexOf("item('context-menu-share'"));
});

test('FB-P6-067 desktop rename dialog keeps the field and actions without a redundant heading', () => {
  for (const token of ["state.dialog?.kind === 'conversation-rename'", '会话标题<input id="conversation-rename"', 'save-conversation-rename', 'data-action="close-dialog">取消']) assert.ok(source.includes(token));
  assert.ok(!source.includes("kind === 'conversation-rename') return `<div class=\"scrim\"><section class=\"dialog\" role=\"dialog\" aria-modal=\"true\"><h2>重命名会话</h2>"));
});

test('FB-P6-024 gives only user messages an orange bounded bubble while assistant stays open', () => {
  for (const token of ['.chat-message.user .chat-message-content', 'max-width: min(82%, 530px)', 'background: var(--accent-orange-soft)', '.chat-message.assistant .chat-message-content { max-width: 100%; }', '.chat-message.system .chat-message-content', '.chat-message.tool .chat-message-content', '.chat-attachment-chip']) assert.ok(css.includes(token));
  assert.ok(!css.includes('.chat-message.assistant { background: var(--assistant-surface)'));
});

test('FB-P6-034 keeps USER tools low-noise while assistant controls and factual metadata stay visibly outside the body', () => {
  const local = transcriptMetadata({ id: 'local', createdAt: '2026-08-14T00:00:00Z', role: 'assistant', blocks: [{ kind: 'TEXT', text: '本地内容' }] });
  assert.equal(local.source, null);
  assert.equal(local.model, null);
  assert.ok(local.timestamp);
  const provider = transcriptMetadata({
    id: 'provider', role: 'assistant', createdAt: '2026-08-14T00:00:00Z', source: 'PROVIDER',
    modelSnapshot: { displayName: '已冻结模型', modelId: 'model-v1', providerId: 'provider-a', registrySnapshotId: 'registry-v1' },
    actualModelId: 'deepseek-flash',
    run: { startedAt: '2026-08-14T00:00:00Z', completedAt: '2026-08-14T00:00:02Z' },
  });
  assert.equal(provider.model, '已冻结模型');
  assert.equal(provider.workDuration, '用时 2 秒');
  const voice = { role: 'assistant', importedModel: 'bidi' };
  assert.equal(transcriptMetadata(voice, 'CHATGPT_ZIP').model, 'ChatGPT 语音');
  assert.equal(transcriptMetadata(voice, 'CHATGPT_EXPORT').model, 'ChatGPT 语音');
  assert.equal(transcriptMetadata(voice).model, 'bidi');
  assert.equal(transcriptMetadata({ ...voice, modelSnapshot: { displayName: '已记录模型' } }, 'CHATGPT_ZIP').model, '已记录模型');
  assert.equal(voice.importedModel, 'bidi');
  assert.equal(messagePlainText({ blocks: [{ kind: 'TEXT', text: '可复制正文' }, { kind: 'ASSET_REF', asset: { displayName: '附件.txt', mimeType: 'text/plain', privatePath: '/not-visible' } }] }), '可复制正文\n附件.txt · text/plain');
  assert.ok(transcriptLocalDateKey({ createdAt: '2026-08-14T00:00:00Z' }).includes('2026'));
  const rendered = renderChatFirstShell({ data: { summary: { id: 'one' }, exchange: { conversations: [{ id: 'one', title: 'P6-F', messages: [{ id: 'message-one', role: 'assistant', createdAt: '2026-08-14T00:00:00Z', blocks: [{ kind: 'TEXT', text: '本地内容' }] }] }] } }, native: true, selectedConversationId: 'one', copiedMessageId: 'message-one', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['data-action="copy-message"', 'data-copy-action', 'data-action="share-message"', 'data-action="open-assistant-message-menu"', 'chat-date-divider', 'tabindex="0"']) assert.ok(rendered.includes(token));
  assert.ok(!rendered.includes('export-assistant-markdown'));
  for (const token of ['chat-message-bubble', 'chat-message-tools']) assert.ok(rendered.includes(token));
  for (const forbidden of ['LOCAL_RECORD', '模型未知', '用时未知', 'GMT+8', 'chat-message-role']) assert.ok(!rendered.includes(forbidden));
  for (const token of ['.chat-message:hover .chat-message-tools', '.chat-message:focus-within .chat-message-tools', '.chat-message.assistant .chat-message-tools { opacity: 1; pointer-events: auto; }', '.chat-message.user .chat-message-bubble', '.chat-message.user .chat-message-tools { justify-content: flex-end;', 'navigator.share', 'navigator.clipboard.writeText']) assert.ok(`${css}\n${source}`.includes(token));
  assert.ok(!css.includes('.chat-message.user .chat-message-tools { opacity: 1'));
  assert.ok(source.includes("action === 'copy-message'"));
  assert.ok(source.includes('navigator.clipboard.writeText'));
  for (const token of ["const COPY_SUCCESS_DURATION_MS = 1200", "button.innerHTML = icon(icons.check, '已复制')", "setAttribute('aria-label', '已复制')", 'showMessageCopyFeedback', 'showCopyIconFeedback', 'window.setTimeout']) assert.ok(`${rendered}\n${source}`.includes(token), token);
  assert.ok(!source.includes("button.insertAdjacentElement('beforebegin', feedback)"), 'copy success must replace the clicked icon instead of inserting an offset indicator');
  assert.ok(css.includes('[data-copy-action].is-copy-success'), 'every marked copy control must receive the shared green check state');
  assert.ok(source.includes("action: 'branchFromMessage'"));
});

test('FB-P6-044 renders only persisted assistant run or import duration above its open body', () => {
  assert.equal(assistantWorkDuration({ role: 'user', run: { durationMs: 2000 } }), null);
  assert.equal(assistantWorkDuration({ role: 'assistant', createdAt: '2026-08-14T00:00:00Z' }), null);
  assert.equal(assistantWorkDuration({ role: 'assistant', run: { durationMs: 0 } }), null);
  assert.equal(assistantWorkDuration({ role: 'assistant', import: { durationMs: 65000 } }), '用时 1 分 5 秒');
  const rendered = renderChatFirstShell({ data: { summary: { id: 'duration' }, exchange: { conversations: [{ id: 'duration', title: 'Duration', messages: [
    { id: 'assistant-duration', role: 'assistant', createdAt: '2026-08-14T00:00:00Z', run: { startedAt: '2026-08-14T00:00:00Z', completedAt: '2026-08-14T00:00:02Z' }, blocks: [{ kind: 'TEXT', text: '有真实时长的正文' }] },
    { id: 'user-duration', role: 'user', createdAt: '2026-08-14T00:00:03Z', run: { durationMs: 2000 }, blocks: [{ kind: 'TEXT', text: '用户消息' }] },
  ] }] } }, native: true, selectedConversationId: 'duration', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  assert.ok(rendered.includes('chat-message-work-duration'));
  assert.ok(rendered.indexOf('用时 2 秒') < rendered.indexOf('有真实时长的正文'));
  assert.equal((rendered.match(/chat-message-work-duration/g) || []).length, 1);
  assert.ok(css.includes('.chat-message-work-duration'));
});

test('context menu anchors to the selected row, flips, clamps, and closes on scroll or keyboard dismissal', () => {
  assert.deepEqual(resolveConversationMenuAnchor({ left: 22, right: 250, top: 120, bottom: 150 }, { viewportWidth: 1200, viewportHeight: 800, sidebarRect: { left: 0, top: 0, right: 256, bottom: 800 }, menuWidth: 192, menuHeight: 204 }), { x: 22, y: 156 });
  const flipped = resolveConversationMenuAnchor({ left: 220, right: 252, top: 690, bottom: 720 }, { viewportWidth: 1200, viewportHeight: 800, sidebarRect: { left: 0, top: 0, right: 256, bottom: 800 }, menuWidth: 192, menuHeight: 204 });
  assert.equal(flipped.x, 58);
  assert.equal(flipped.y, 480);
  assert.deepEqual(resolveConversationMenuAnchor({ left: 22, right: 250, top: 120, bottom: 150 }, { viewportWidth: 1200, viewportHeight: 800, sidebarRect: { left: 900, top: 0, right: 900, bottom: 0 }, menuWidth: 192, menuHeight: 204 }), { x: 22, y: 156 });
  for (const token of ['resolveConversationMenuAnchor', 'getBoundingClientRect()', "row.querySelector('.chat-history-select > span')", 'document.documentElement.clientWidth', 'document.documentElement.clientHeight', "event.key === 'ContextMenu'", "event.shiftKey && event.key === 'F10'", "window.addEventListener('scroll'", "window.addEventListener('resize'", "document.addEventListener('pointerdown'", "document.addEventListener('keydown'", 'closeConversationContextMenu']) assert.ok(`${shell}\n${source}`.includes(token));
});

test('desktop app-owned overlays share a topmost cancel-only dismiss owner', () => {
  for (const token of ['function closeTopOverlay', 'function openTransientOverlay', 'pointerdown', 'event.target.classList?.contains(\'scrim\')', 'A scrim is always cancel-only', 'restoreOverlayFocus', 'document.addEventListener(\'keydown\'', 'event.key === \'Escape\' && closeTopOverlay({ navigateComposerLayerBack: true })', 'state.contextMenu = kind === \'context\' ? value : null']) assert.ok(source.includes(token));
  for (const forbidden of ['clear_desktop_temporary_conversation();', 'confirm-conversation-delete();']) assert.ok(!source.includes(forbidden));
});

test('FB-P6-037 recycle confirmation state machine guards duplicates, keeps failures recoverable, and clears only after receipt', () => {
  const original = { kind: 'conversation-delete', id: 'conversation-1', revision: 7 };
  assert.deepEqual(beginConversationRecycle(original, 'conversation-1'), { ...original, submitting: true, failure: null });
  assert.equal(beginConversationRecycle({ ...original, submitting: true }, 'conversation-1'), null, 'double-submit is blocked');
  assert.equal(beginConversationRecycle(original, 'conversation-other'), null, 'stale target is blocked');
  assert.deepEqual(failConversationRecycle(original, 'revision conflict'), { ...original, submitting: false, failure: '操作未完成：revision conflict' });
  assert.deepEqual(completeConversationRecycle(), { dialog: null, status: '会话已移入回收站；消息树未物理删除。', focusAction: 'new-chat' });
  for (const token of ['async function confirmConversationDelete', 'beginConversationRecycle', 'action: \'softDelete\'', 'state.selectedConversationId === dialog.id', 'completeConversationRecycle', 'state.dialog = null;', 'await refresh()', 'focusAction', 'failConversationRecycle']) assert.ok(source.includes(token), token);
  assert.match(source, /data-action="confirm-conversation-delete"[\s\S]*\$\{busy \? 'disabled' : ''\}/);
  assert.match(source, /data-action="close-dialog" \$\{busy \? 'disabled' : ''\}/);
});

test('local composer truthfully distinguishes native, missing workspace and web preview', () => {
  assert.equal(localMessagePathState({ native: true, hasWorkspace: true }).enabled, true);
  assert.equal(localMessagePathState({ native: true, hasWorkspace: false }).label, '需要本地工作区');
  assert.equal(localMessagePathState({ native: false, hasWorkspace: true }).label, 'Web 预览');
});

test('dual-path status remains separate and consumes the native capability snapshot', () => {
  const blocked = deriveDesktopDualPathState({ connection: { providerConfiguration: 'NOT_CONFIGURED', syncCapability: 'ENCRYPTED_SYNC_NOT_CONFIGURED' } });
  assert.equal(blocked.local.label, '本地可用');
  assert.equal(blocked.provider.label, '联网未配置');
  assert.equal(blocked.sync.label, '云端同步未配置');
  const configured = deriveDesktopDualPathState({ connection: { providerConfiguration: 'READY_FOR_GUARD', syncCapability: 'ENCRYPTED_SYNC_READY' } });
  assert.equal(configured.provider.label, '已配置，仍需逐次确认');
  assert.equal(configured.sync.label, '配置已发现，等待已验证账号');
});

test('startup caption uses the persisted provider projections instead of the isolated dual-path contract', () => {
 const a=source.indexOf('function modelServiceConfigurationStatus('),b=source.indexOf('function resetModelServiceDraft(',a);
 const status=vm.runInNewContext('('+source.slice(a,b).trim()+')');
 assert.match(status([]),/尚未启用联网模型/);
 assert.match(status([{enabled:false,credentialStored:true}]),/尚未启用联网模型/);
 assert.match(status([{enabled:true,credentialStored:false}]),/已有 1 个联网服务商启用，尚未检测到已保存凭据/);
 assert.match(status([{enabled:true,credentialStored:true},{enabled:false,credentialStored:true}]),/联网模型已配置：1 个服务商已启用且凭据已保存/);
 assert.ok(source.includes('updateStatus: owner => { owner.status = modelServiceConfigurationStatus(owner.modelServiceSettings); }'));
 assert.ok(!source.includes("status: native ? '本地工作区已就绪；联网模型尚未配置。'"));
});

test('default desktop shell is chat-first and local save uses the existing typed Rust mutation', () => {
  for (const token of ["pane: 'chat'", 'renderChatFirstShell', 'saveLocalMessage', "action: 'appendMessage'", "action: 'create'", "role: 'user'"]) assert.ok(source.includes(token));
  assert.ok(!source.includes("navigation.insertAdjacentHTML('beforeend'"));
  assert.ok(!source.includes("pane: 'connection'"));
});

test('rendered first screen follows the lightweight sidebar, single canvas and fixed composer contract', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, runtimeInfo: { platform: 'windows' }, selectedConversationId: null, composerDraft: '', profileOpen: false, pane: 'chat', status: '本地就绪', error: '', connection: {} });
  for (const token of ['chat-sidebar', '新对话', 'chat-main', 'chat-empty-canvas', 'chat-composer', '对话']) assert.ok(html.includes(token));
  assert.doesNotMatch(html, /data-action="show-work"/);
  assert.ok(!html.includes('今天想一起做什么？'));
  for (const token of ['title="选择模型 · 配置模型"', 'aria-label="发送消息"', 'title="发送消息"']) assert.ok(html.includes(token));
  assert.doesNotMatch(html,/data-action="toggle-p6g-model-picker"[^>]*disabled/);
  assert.ok(!html.includes('open-compare-confirmation'));
  for (const removed of ['发送时自动保存到当前工作区', '不调用模型', '配置模型后可生成回答']) assert.ok(!html.includes(removed));
  assert.ok(!html.includes('>发送</button>'));
  assert.ok(!html.includes('>保存</button>'));
  const settings = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', profileOpen: false, pane: 'settings', settingsSection: 'data', status: '导入任务待处理', error: '', connection: {} });
  for (const token of ['android-settings-primary', 'aria-label="返回应用"', '设置一级菜单', '导入与导出', '导入 ChatGPT JSON', '导入任务待处理']) assert.ok(settings.includes(token));
  const settingsError = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', profileOpen: false, pane: 'settings', settingsSection: 'personalization', status: '旧状态', error: '设置 revision 冲突', connection: {} });
  assert.ok(settingsError.includes('设置 revision 冲突'));
  assert.ok(!settingsError.includes('旧状态'));
  for (const token of ['grid-template-columns: var(--chat-sidebar-width', 'chat-sidebar-divider', '.chat-composer-wrap', '#fff', 'overflow: hidden']) assert.ok(css.includes(token));
  for (const token of ['chat-shell.mjs', 'conversation-long-press.mjs', 'chat-shell.css', 'nanfeng-ai-icon.png']) assert.ok(build.includes(token));
  assert.ok(!build.includes('desktop-compare-execution-owner.mjs'));
});

test('FB-P6-070 removes persistent Composer implementation copy while preserving send semantics', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '', profileOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const removed of ['发送时自动保存到当前工作区', '不调用模型', '配置模型后可生成回答']) assert.ok(!html.includes(removed));
  assert.ok(html.includes('aria-label="发送消息"'));
});

test('FB-P6-071 removes the redundant Desktop sidebar brand subtitle', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '', profileOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  assert.ok(html.includes('<button data-action="show-chat"><strong>南枫 AI</strong></button>'));
  assert.ok(!html.includes('对话与工作'));
});

test('P6-G composer mirrors the Android Auto Daily Deep hierarchy while preserving the selected model fact', () => {
 const selection={conversationOverride:{revision:2,modelId:'CLAUDE_OPUS_5_5'},lastRoute:{reason:'MANUAL_OVERRIDE',displayName:'Claude Opus 5.5'}};
 const before=JSON.stringify(selection);
 const html=renderChatFirstShell({data:fixture,native:true,selectedConversationId:'new',pane:'chat',status:'',error:'',connection:{},modelServiceSettings:enabledModelSettings,p6gSelection:selection,p6gModelPickerOpen:true});
 for(const token of ['选择模型 · Claude Opus 5.5','composer-model-sheet','composer-model-sheet-scrim','select-p6g-auto','select-p6g-tier','日常问答与轻量任务','复杂推理与专业分析','RelayCore'])assert.ok(html.includes(token),token);
 for(const forbidden of ['p6g-conversation-model','当前会话模型','MANUAL_OVERRIDE','最近路由','temporary-model-override'])assert.ok(!html.includes(forbidden),forbidden);
 assert.equal(JSON.stringify(selection),before,'rendering cannot rewrite persisted selection or route');
});

test('unconfigured composer offers setup while preserving previous route metadata', () => {
  const selection = { catalog: { snapshot: { candidates: [{ providerId: 'deepseek', modelId: 'deepseek-flash', displayName: 'DeepSeek V4.1 Flash', available: true, tiers: ['FAST'] }] } }, conversationOverride: { revision: 1, modelId: null }, lastRoute: { displayName: 'DeepSeek V4.1 Flash' } };
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '', pane: 'chat', status: '', error: '', connection: {}, p6gModelPickerOpen: true, p6gSelection: selection });
  assert.match(html, /aria-label="选择模型：配置模型"/);
  assert.match(html, /配置模型服务/);
  assert.equal(selection.lastRoute.displayName, 'DeepSeek V4.1 Flash');
  const configured = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '', pane: 'chat', connection: {}, p6gModelPickerOpen: true, p6gSelection: selection, modelServiceSettings: enabledModelSettings });
  assert.match(configured, /上次：DeepSeek V4.1 Flash · 发送时确定模型/);
  const fresh = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '', pane: 'chat', status: '', error: '', connection: {}, p6gModelPickerOpen: true, p6gSelection: { ...selection, lastRoute: null } });
  assert.match(fresh, /请先配置并启用模型服务/);
  assert.doesNotMatch(fresh, /上次：DeepSeek V4.1 Flash/);
});

test('Desktop composer preserves ordinary catalog labels and uses Mac RelayCore model plus multiplier labels', () => {
 assert.equal(currentModelLabels.length,21);
 const relayLabels={RELAYCORE_OPUS_5_5:'Opus 5.5 · 0.35×',RELAYCORE_SONNET_5_5:'Sonnet 5.5 · 0.35×',RELAYCORE_GPT_6_2_SOL:'GPT-6.2 Sol · 0.25×',RELAYCORE_GPT_6_2_ASTRA:'6.2 Astra · 0.25×',RELAYCORE_GEMINI_4_HYDROGEN:'Gemini 4 Hydrogen · 0.28×',RELAYCORE_GEMINI_4_CARBON:'Gemini 4 Carbon · 0.28×'};
 for(const [modelId,displayName] of currentModelLabels){
  const selection={conversationOverride:{revision:1,modelId},lastRoute:{displayName}};
  const html=renderChatFirstShell({data:fixture,native:true,selectedConversationId:'new',pane:'chat',status:'',error:'',connection:{},modelServiceSettings:enabledModelSettings,p6gCatalog:{snapshot:{candidates:[{providerId:'QWEN',modelId:'QWEN_3_8_FLASH',displayName:'Qwen3.8 Flash',available:true,tiers:['FAST']}]}},p6gSelection:selection});
  assert.ok(html.includes(`aria-label="选择模型：${relayLabels[modelId] || displayName}"`),displayName);assert.equal(selection.conversationOverride.modelId,modelId);
 }
});

test('empty new-chat canvas keeps the Android Auto Daily Deep picker available before a conversation exists', () => {
 const render=extra=>renderChatFirstShell({data:fixture,native:true,selectedConversationId:null,pane:'chat',status:'',error:'',connection:{},modelServiceSettings:enabledModelSettings,p6gModelPickerOpen:true,...extra});
 const root=render({});for(const token of ['发送时确定模型','select-p6g-auto','select-p6g-tier','日常','深度','RelayCore'])assert.ok(root.includes(token),token);
 assert.doesNotMatch(root,/data-action="toggle-p6g-model-picker"[^>]*disabled/);
 const saved=render({p6gGlobalDefault:{modelId:'QWEN_3_7_PLUS'}});assert.match(saved,/aria-label="选择模型：Qwen3.7-Plus"/);
 const pending=render({p6gGlobalDefault:{modelId:'QWEN_3_7_PLUS'},pendingNewConversationModelId:'GEMINI_4_NEON'});assert.match(pending,/aria-label="选择模型：Gemini 4 Neon"/);
 const automatic=render({p6gGlobalDefault:{modelId:'QWEN_3_7_PLUS'},pendingNewConversationModelId:null});assert.doesNotMatch(automatic,/aria-label="选择模型：Qwen3.7-Plus"/);assert.match(automatic,/data-action="select-p6g-auto"[^>]*aria-selected="true"/);
});

test('P6-G Daily and Deep groups open a complete manual candidate list instead of silently picking the first model', () => {
 const render=tier=>renderChatFirstShell({data:fixture,native:true,selectedConversationId:'new',pane:'chat',status:'',error:'',connection:{},modelServiceSettings:enabledModelSettings,p6gModelPickerOpen:true,p6gSelection:{conversationOverride:{revision:1,modelId:null},pickerTier:tier}});
 const daily=render('DAILY'),deep=render('DEEP'),relay=render('RELAYCORE');
 const dailyIds=['CLAUDE_SONNET_5_5','CLAUDE_HAIKU_5_5','DEEPSEEK_V4_FLASH','GPT_6_LUNA','GLM_5_3_FLASH','QWEN_3_7_PLUS','GEMINI_4_HYDROGEN'];
 for(const id of dailyIds)assert.ok(daily.includes(`data-model-id="${id}"`),id);
 for(const id of ['CLAUDE_OPUS_5_5','GPT_6_2_SOL','DEEPSEEK_V4_PRO','MUSE_WONDER','GEMINI_4_NEON','GLM_5_3','QWEN_4_MAX'])assert.ok(deep.includes(`data-model-id="${id}"`),id);
 for(const [id] of currentModelLabels.filter(([id])=>id.startsWith('RELAYCORE_')))assert.ok(relay.includes(`data-model-id="${id}"`),id);
 for(const html of [daily,deep,relay]){assert.ok(html.includes('p6g-picker-back'));assert.doesNotMatch(html,/data-action="select-p6g-model"[^>]*aria-selected="true"/);assert.doesNotMatch(html,/data-model-id="(?:CLAUDE_FABLE_5_1|GPT_5_6_TERRA)"/);}
});

test('Compare execution is absent while historical native Compare branches remain readable', async () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '对比内容', profileOpen: false, pane: 'chat', status: '', error: '', connection: {}, p6gModelPickerOpen: true });
  assert.equal((html.match(/open-compare-confirmation/g) || []).length, 0);
  for (const token of ['对比 ChatGPT 与 Claude', 'OpenRouter · GPT-5.6 Terra + Claude Sonnet 5']) assert.ok(!html.includes(token));
  assert.ok(!html.includes('data-compare-long-press'));
  const appSource = await readFile(resolve(root, 'src/app.mjs'), 'utf8');
  for (const token of ['async function executeDesktopCompare()', "invoke('submit_desktop_compare'", "invoke('retry_desktop_compare_branch'", 'open-compare-confirmation']) assert.ok(!appSource.includes(token), token);
  for (const removed of ['DesktopCompareExecutionOwner', 'desktopCompareExecutionOwner.requestDirectCompare', 'compareLongPressTimer']) assert.ok(!appSource.includes(removed));
  assert.ok(!appSource.includes("kind: 'compare'"));
});

test('FB-P6-040 keeps the full Desktop model label immediately left of send with a matching hover pill and unchanged hit target', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '', profileOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  const actions = html.substring(html.indexOf('<div class="chat-composer-actions">'), html.indexOf('</div>\n      </div>\n    </section>', html.indexOf('<div class="chat-composer-actions">')));
  assert.ok(actions.includes('<div class="chat-composer-primary-actions">'));
  assert.ok(actions.indexOf('p6g-model-trigger') < actions.indexOf('chat-send'));
  for (const token of ['.chat-composer-primary-actions { display: flex; align-items: center; gap: 4px; margin-left: auto; }', 'min-width: 176px', 'max-width: 224px', 'width: 40px', 'min-height: 40px', 'width: calc(100% - 8px)', 'height: 32px', 'border-radius: 999px', 'background: #f1f3f1', 'border: 1px solid transparent', 'opacity: 0', 'opacity: 1', 'scale(.96)', 'font-size: 12px', '.p6g-model-trigger:focus-visible::before']) assert.ok(css.includes(token));
  assert.match(html, /data-action="toggle-p6g-model-picker"[^>]*aria-expanded="false"/);
  assert.doesNotMatch(html, /data-action="toggle-p6g-model-picker"[^>]*disabled/);
});

test('FB-P6-056 keeps Desktop composer menus minimal, button-anchored and visually truthful', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '', profileOpen: false, pane: 'chat', status: '', error: '', connection: {}, composerAddOpen: true, conversationPreferences: { revision: 2, toneOverride: 'professional', webSearchOverride: true } });
  for (const token of ['composer-add-anchor', 'composer-add-sheet', '添加图片', '添加文件', '基础风格和语气', '专业可靠', '实时网页搜索', 'aria-checked="true"']) assert.ok(html.includes(token), token);
  for (const token of ['p6g-model-anchor', 'composer-model-sheet', 'composer-model-sheet-scrim', 'select-p6g-auto', 'select-p6g-tier', 'icons.addPhotoAlternate', 'icons.attachFile', 'icons.publicIcon', 'icons.check', 'open-composer-tone-picker', 'toggle-conversation-web-search']) assert.ok(shell.includes(token));
  for (const forbidden of ['选择后立即私有复制', '当前会话模型', '手动选择只影响当前普通会话', '最近路由', '<strong>添加到草稿</strong>']) assert.ok(!html.includes(forbidden));
  for (const token of ['.composer-add-anchor, .p6g-model-anchor { position: relative; display: inline-flex; }', 'bottom: calc(100% + 8px)', '.composer-add-sheet { left: 8px;', '.composer-transient-sheet { position: absolute;', '.composer-model-sheet-card {', '.composer-model-sheet-card[aria-selected="true"] { background: var(--accent-orange-soft) !important;']) assert.ok(css.includes(token));
});

test('composer tone picker exposes default before the five explicit Android styles', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '保留草稿', profileOpen: false, pane: 'chat', status: '', error: '', connection: {}, composerAddOpen: true, composerAddPage: 'tone', conversationPreferences: { revision: 3, toneOverride: 'efficient', webSearchOverride: null }, productSettings: { tone: 'friendly', webSearchEnabled: false } });
  for (const [id, label] of [['default', '默认'], ['direct', '直言不讳'], ['professional', '专业可靠'], ['friendly', '亲和友善'], ['efficient', '高效务实'], ['humorous', '风趣搞笑']]) {
    assert.match(html, new RegExp(`data-action="select-conversation-tone" data-tone="${id}"`));
    assert.ok(html.includes(label), label);
  }
  assert.equal((html.match(/data-action="select-conversation-tone"/g) || []).length, 6);
  assert.ok(html.includes('data-tone="default"'));
  for (const token of ["action === 'open-composer-tone-picker'", "action === 'select-conversation-tone'", "action === 'toggle-conversation-web-search'", "invokeConversationChoiceOwner('set_desktop_conversation_preferences'", 'state.composerAddPage =']) assert.ok(source.includes(token), token);
});

test('FB-P6-052 makes the conversation and work switch a single segmented pill', () => {
  for (const token of ['.chat-mode-switch { position: absolute;', 'padding: 3px', 'border-radius: 999px', 'background: #f1f3f1', '.chat-mode-switch button { min-height: 34px', '.chat-mode-switch button.selected { background: var(--foreground-surface, #fff)']) assert.ok(css.includes(token));
  assert.ok(shell.includes('class="${activeWorkMode ? \'\' : \'selected\'}" data-action="show-chat"'));
  assert.ok(shell.includes('class="${activeWorkMode ? \'selected\' : \'\'}" data-action="show-work"'));
});

test('latest model settings shows the Android provider order without exposing the retired fixture control', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '', profileOpen: false, pane: 'settings', settingsSection: 'model', status: '', error: '', connection: {}, p6gCatalog: { revision: 4, snapshot: { catalogVersion: 'local-unconfigured-v1', policyVersion: 1, candidates: [] } } });
  for (const token of ['OpenAI / Claude / Gemini', 'Qwen', 'DeepSeek', '智谱 GLM', '实时网页搜索', '模型设置', '费用与用量', '上下文记录', '运行诊断']) assert.ok(html.includes(token));
  assert.ok(!html.includes('install-p6g-local-fixture'));
  for (const removed of ["async function installP6GLocalFixture", "upsert_desktop_p6g_catalog_candidate", "providerFamily: 'LOCAL'", "knownCostMicros: 0", "action === 'install-p6g-local-fixture'"]) assert.ok(!source.includes(removed), removed);
  for (const forbidden of ['endpoint:', 'requestBody:']) assert.ok(!source.includes(forbidden));
  for (const token of ['read_desktop_model_service_settings', 'save_desktop_model_service_settings', 'delete_desktop_model_service_credential', 'reveal_desktop_model_service_credential', 'test_desktop_model_service_connection']) assert.ok((source+modelControllerSource).includes(token),token);
});

test('model configuration exposes the reviewed platform tabs and current OpenRouter models', () => {
 const html=renderChatFirstShell({data:fixture,native:true,pane:'settings',settingsSection:'model-configuration',status:'',error:'',connection:{}});
 const tabs=[...html.matchAll(/<button[^>]*data-action="select-model-service-provider"[^>]*data-provider-id="([^"]+)"[^>]*>/g)];
 assert.deepEqual(tabs.map(item=>item[1]),['OPENROUTER','RELAYCORE_CLAUDE','DEEPSEEK','ZHIPU','QWEN']);
 for(const [i,tab] of tabs.entries()){assert.match(tab[0],/role="tab"/);assert.ok(tab[0].includes(`aria-selected="${i===0}"`));}
 for(const token of ['OpenRouter','RelayCore','DeepSeek','智谱','Qwen','Claude Opus 5.5','测试连接','API Key','显示 API Key','保存'])assert.ok(html.includes(token),token);
 for(const forbidden of ['GPT-5.6 Terra','Grok 4.1','Grok 4.5','Grok 4.6','Authorization','save-api-key','检查钥匙串'])assert.ok(!html.includes(forbidden),forbidden);
});

test('C15 work management modules use a dedicated workspace shell without borrowing chat navigation', () => {
  const workPanel = '<section>工作面板内容</section>';
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', profileOpen: false, workPanel, pane: 'knowledge', status: '', error: '', connection: {} });
  for (const token of ['workspace-shell', 'workspace-sidebar', 'workspace-sidebar-pages', '工作区', '返回', '工作面板内容', '>项目</button>', '>知识</button>', '>记忆</button>']) assert.ok(html.includes(token));
  for (const forbidden of ['workspace-sidebar-projects', 'data-action="new-project"', 'data-action="select-work-project"']) assert.ok(!html.includes(forbidden), forbidden);
  for (const forbidden of ['chat-sidebar', 'chat-sidebar-scroll', 'id="chat-search"', 'chat-pinned']) assert.ok(!html.includes(forbidden), forbidden);
  assert.ok(!html.includes('class="chat-mode-switch"'));
  assert.ok(!html.includes('chat-temporary-button'));
  assert.ok(shell.includes('renderWorkspaceSidebar'));
  assert.ok(!shell.includes('navigation.insertAdjacentHTML'));
});

test('C15 work mode rejects an unscoped ordinary conversation and opens its own empty state', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, workMode: true, workspaces: [fixture.summary], workPanel: null, pane: 'work', status: '', error: '', connection: {} });
  for (const token of ['还没有项目工作对话', 'workspace-shell', 'workspace-sidebar', 'work-root-canvas']) assert.ok(html.includes(token));
  assert.ok(!html.includes('从“项目”页面创建或打开一条对话。'));
  for (const forbidden of ['chat-transcript-stage', 'data-scroll-owner="message-list"', 'id="chat-composer"', '>新会话<']) assert.ok(!html.includes(forbidden));
  assert.ok(!html.includes('工作面板内容'));
  for (const token of ["state.pane = 'work'", 'selectedWorkProjectId', 'resolveWorkConversationState']) assert.ok(`${source}\n${shell}`.includes(token));
  assert.ok(!source.includes("state.pane = 'work-home'"));
});

test('minimum-width chat fallback uses a recoverable drawer without defining a second product layout', () => {
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: true, pane: 'chat', status: '', error: '', connection: {} });
  const wideHtml = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['toggle-chat-sidebar', 'chat-sidebar-close', 'chat-sidebar-scrim', 'aria-expanded="true"', 'aria-label="关闭导航"', 'data-action="toggle-chat-sidebar"']) assert.ok(html.includes(token));
  assert.ok(!html.includes('>关闭</button>'));
  assert.ok(!wideHtml.includes('chat-sidebar-close'));
  for (const token of ['@media (max-width: 900px)', '.fallback-sidebar-open .chat-sidebar', '.fallback-sidebar-open .chat-sidebar-close', 'position: absolute', 'right: 0', '.fallback-sidebar-open .chat-sidebar-scrim', 'pointer-events: auto']) assert.ok(css.includes(token));
  for (const token of ['sidebarOpen: false', "action === 'toggle-chat-sidebar'", 'state.sidebarOpen = false', 'state.sidebarOpen = !state.sidebarOpen']) assert.ok(source.includes(token));
});

test('long conversation keeps its own scroll owner and restoring a wide window closes the sidebar fallback', () => {
  const longConversation = {
    ...fixture,
    exchange: {
      conversations: [{ id: 'long', title: '长会话', archived: false, revision: 1, messages: Array.from({ length: 48 }, (_, index) => ({ id: `message-${index}`, role: index % 2 ? 'assistant' : 'user', blocks: [{ kind: 'TEXT', text: `第 ${index + 1} 条本地消息` }] })) }],
    },
  };
  const html = renderChatFirstShell({ data: longConversation, native: true, selectedConversationId: 'long', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: true, pane: 'chat', status: '', error: '', connection: {} });
  assert.equal((html.match(/<article class="chat-message /g) || []).length, 48);
  for (const token of ['chat-scroll', 'data-scroll-owner="message-list"', 'data-conversation-id="long"', 'tabindex="0"']) assert.ok(html.includes(token));
  for (const token of ['min-height: 0; overflow: auto', 'scrollbar-gutter: stable', 'function rememberChatScroll', 'function restoreChatScroll', 'chatScrollPositions', 'function rememberSidebarScroll', 'function restoreSidebarScroll', 'state.sidebarScrollTop', "window.addEventListener('resize'", 'wasSidebarFallbackViewport && !isSidebarFallbackViewport', 'state.sidebarOpen = false']) assert.ok(`${css}\n${source}`.includes(token));
});

test('conversation title click restores its saved waterline or opens at latest, never implicit top', () => {
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: true, railCollapsed: false, showArchived: false, pane: 'chat', status: '', error: '', connection: {} });
  const title = rendered.indexOf('<span class="chat-history-title">');
  const selector = rendered.lastIndexOf('data-action="select-chat"', title);
  assert.ok(selector >= 0 && selector < title, 'drawer title must be inside the real conversation selector');
  for (const token of [
    'if (!owner.chatScrollPositions.has(conversationId)) owner.pendingChatScrollToLatestId = conversationId',
    'state.chatScrollPositions.set(conversationId, scroll.scrollTop)',
    "scroll.scrollTo({ top: scroll.scrollHeight, behavior: 'smooth' })",
    'scroll.scrollTop = state.chatScrollPositions.get(conversation.id) || 0',
  ]) assert.ok(source.includes(token), token);
});

test('chat-first work mode directly imports a selected typed exchange after strict preflight', () => {
  for (const token of ['stage_preflight_selected_exchange', 'import_staged_exchange_as_new_workspace', "workspaceTitle: '导入工作区'", '严格预检并直接导入']) assert.ok(source.includes(token));
  assert.ok(!source.includes('预检已通过；请明确确认导入。'));
});

test('ordinary send durably submits one native streaming attempt and retains the draft only on pre-submit rejection', () => {
  for (const token of ['function sendLocalMessage', "invokeForAuthorizedDataAreaOperation(tauriBridge, 'submit_desktop_ordinary_chat'", 'egressAuthorization', "disclosureVersion: 'normal-chat-egress-v2'", 'sentDraft', 'sentAttachments', '正在等待模型回复', "result.state === 'UNKNOWN'", '未自动重发']) assert.ok(source.includes(token), token);
  const ordinarySend = source.slice(source.indexOf('async function sendLocalMessage()'), source.indexOf('saveLocalMessage = sendLocalMessage'));
  assert.ok(!ordinarySend.includes('localStorage'), 'ordinary send must clear only the native draft transaction');
  for (const token of ['发送即授权给', '按量计费', 'chat-composer-egress-disclosure']) assert.ok(!`${shell}\n${css}`.includes(token), token);
  for (const forbidden of ["action: 'appendMessage'", "action: 'create'", '消息已本地记录。']) assert.ok(!ordinarySend.includes(forbidden), forbidden);
});

test('ordinary Composer recovery is owned by native SQLite and cleared only by the committed send transaction', async () => {
  const rust = await readFile(new URL('../src-tauri/src/lib.rs', import.meta.url), 'utf8');
  for (const token of ['save_desktop_conversation_draft', 'read_desktop_conversation_draft', 'flushOrdinaryComposerDraft', 'loadOrdinaryComposerDraft']) assert.ok(source.includes(token), token);
  for (const token of ['desktop_conversation_drafts_v1', 'desktop_conversation_draft_attachments_v1', 'clear_conversation_draft_in_transaction', 'ordinary_composer_draft_survives_reopen_and_is_atomically_consumed_by_send']) assert.ok(rust.includes(token), token);
  for (const token of ['allow-desktop-conversation-draft-recovery', 'read_desktop_conversation_draft', 'save_desktop_conversation_draft']) assert.ok(`${temporaryPermission}\n${capability}`.includes(token), token);
});

test('FB-P6-068 Desktop composer send restores the transcript directly to its newest message only once', () => {
  for (const token of ['pendingChatSendScrollToLatestId', 'pendingChatSubmission', 'createChatSubmissionId', 'clientSubmissionId', 'claimSubmittedChatRoute({ workspaceId, conversationId: result.conversationId, clientSubmissionId }, owner)', 'const restoreSubmittedLatest = state.pendingChatSendScrollToLatestId === conversation.id', 'scroll.scrollTop = scroll.scrollHeight', 'state.pendingChatSendScrollToLatestId = null']) assert.ok(source.includes(token));
  assert.ok(!source.includes('if (state.selectedConversationId === payload.conversationId) state.pendingChatSendScrollToLatestId = payload.conversationId || null;'));
  assert.ok(!source.includes("if (restoreSubmittedLatest) {\n      scroll.scrollTo({ top: scroll.scrollHeight, behavior: 'smooth' })"));
});

test('model credential drafts are erased whenever the configuration editor is no longer visible', () => {
  for (const token of ['function clearModelCredentialDraftOutsideEditor', "state.modelCredentialDraft = '';", 'clearModelCredentialDraftOutsideEditor(true)']) assert.ok(source.includes(token), token);
  assert.match(source, /function renderUnified\(\) \{[\s\S]*?const runtimeRefresh = arguments\[0\]\?\.runtimeRefresh === true;\r?\n  clearModelCredentialDraftOutsideEditor\(\);/);
});

test('ordinary assistant messages expose persisted running stop failure unknown retry and provider cost facts', () => {
  const rendered = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'runtime', title: '流式', revision: 2, messages: [{ id: 'assistant-runtime', role: 'assistant', delivery: 'UNKNOWN', attemptId: 'attempt-runtime', source: 'PROVIDER', modelSnapshot: { displayName: 'GPT-5.6 Terra' }, chargeMicros: 8, currencyCode: 'USD', blocks: [{ kind: 'TEXT', text: '已保留增量' }] }] }] } }, native: true, selectedConversationId: 'runtime', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['chat-runtime-state unknown', '连接结果未知', 'retry-ordinary-chat', 'attempt-runtime', '从断点继续', '5.6 Terra', '¥0.0001']) assert.ok(rendered.includes(token), token);
  const imported={id:'money',role:'assistant',delivery:'COMPLETE',chargeMicros:8,modelSnapshot:{displayName:'GPT-5.6 Terra'},blocks:[{kind:'TEXT',text:'合成历史回答'}]};
  const renderMoney=message=>renderChatFirstShell({data:{...fixture,exchange:{conversations:[{id:'money-c',title:'合成',messages:[message]}]}},native:true,selectedConversationId:'money-c',pane:'chat',status:'',error:'',connection:{}});
  const before=JSON.stringify(imported);assert.match(renderMoney(imported),/>金额未知<\/span>/,'missing frozen currency remains unknown, not free');assert.doesNotMatch(renderMoney(imported),/>¥0\.0000<\/span>/);assert.equal(JSON.stringify(imported),before);
  assert.match(renderMoney({...imported,currencyCode:'CNY'}),/>¥0\.0000<\/span>/,'known tiny CNY uses the approved four-decimal footer without mutating accounting');

  for (const token of ["action === 'stop-ordinary-chat'", "'cancel_desktop_ordinary_chat'", "action === 'retry-ordinary-chat'", "invokeForAuthorizedDataAreaOperation(tauriBridge, 'retry_desktop_ordinary_chat'"]) assert.ok(source.includes(token), token);
  for (const token of ['allow-desktop-ordinary-chat', 'submit_desktop_ordinary_chat', 'retry_desktop_ordinary_chat', 'cancel_desktop_ordinary_chat', 'read_latest_desktop_ordinary_chat_attempt']) assert.ok(`${temporaryPermission}\n${capability}`.includes(token), token);
});

test('only a live Attempt can show generating controls; stale PARTIAL is rendered as an honest unknown result', () => {
  const running = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'live-runtime', title: '实时生成', revision: 2, messages: [{ id: 'assistant-live', role: 'assistant', delivery: 'PARTIAL', runtimeState: 'RUNNING', attemptId: 'attempt-live', source: 'PROVIDER', blocks: [{ kind: 'TEXT', text: '已收到增量' }] }] }] } }, native: true, selectedConversationId: 'live-runtime', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['正在生成回复', '正在接收模型输出', '停止生成', 'chat-runtime-spinner', 'chat-send-stop', 'chat-send-stop-mark', 'data-action="stop-ordinary-chat"']) assert.ok(running.includes(token), token);
  const stale = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'stale-runtime', title: '旧生成', revision: 2, messages: [{ id: 'assistant-stale', role: 'assistant', delivery: 'PARTIAL', source: 'PROVIDER', blocks: [{ kind: 'TEXT', text: '旧增量' }] }] }] } }, native: true, selectedConversationId: 'stale-runtime', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['生成已中断', 'LOCAL_RUNTIME_STATE_MISSING']) assert.ok(stale.includes(token), token);
  assert.ok(!stale.includes('正在生成回复'));
  assert.ok(!stale.includes('chat-send-stop'));
  for (const token of ['runtimeState === \'RUNNING\'', 'chat-runtime-spin', 'ordinaryChatUnknownCopy']) assert.ok(`${shell}\n${css}`.includes(token) || source.includes(token), token);
});

test('failed ordinary replies remain as an actionable answer-incomplete card after reload', () => {
  const rendered = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'failed-runtime', title: '联网失败', revision: 2, messages: [{ id: 'assistant-failed', role: 'assistant', delivery: 'FAILED', attemptId: 'attempt-failed', source: 'PROVIDER', safeErrorCode: 'PROVIDER_NOT_ENABLED', blocks: [{ kind: 'TEXT', text: '' }] }] }] } }, native: true, selectedConversationId: 'failed-runtime', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['chat-runtime-state failed', '回答未完成', '本次实际接收服务商未启用', '重新生成', 'attempt-failed']) assert.ok(rendered.includes(token), token);
  assert.ok(!rendered.includes('>PROVIDER_NOT_ENABLED<'));
  const changed = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'settings-race', title: '设置变化', revision: 2, messages: [{ id: 'assistant-settings-race', role: 'assistant', delivery: 'FAILED', attemptId: 'attempt-settings-race', source: 'PROVIDER', safeErrorCode: 'MODEL_SETTINGS_CHANGED', blocks: [{ kind: 'TEXT', text: '' }] }] }] } }, native: true, selectedConversationId: 'settings-race', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  assert.ok(changed.includes('模型设置已变化，本次未形成完整回答'));
  assert.ok(changed.includes('核对模型与调用记录后手动重试'));
  assert.ok(!changed.includes('未向服务商发送'), 'a generic persisted failure must not invent zero prior network calls');
  assert.ok(!changed.includes('>MODEL_SETTINGS_CHANGED<'));
});

test('usage ledger does not mislabel absent provider usage as a missing price table', () => {
  const rendered = renderChatFirstShell({
    data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'ledger-conversation', title: '原始用量缺失', revision: 1, messages: [] }] } },
    native: true,
    pane: 'settings',
    settingsSection: 'conversation-cost',
    usageLedger: { inputTokens: 0, outputTokens: 0, cachedInputTokens: 0, records: [{
      entryId: 'usage-absent-provider-usage', conversationId: 'ledger-conversation', modelId: 'openai/gpt-5.6-terra',
      inputTokens: null, outputTokens: null, cachedInputTokens: null, chargeMicros: null, currencyCode: null, costSource: null, occurredAtMs: 1789240000000,
    }] },
    status: '', error: '', connection: {},
  });
  assert.ok(rendered.includes('Token 用量未返回'));
  assert.ok(!rendered.includes('服务商未返回可核验 Token 用量，不能估算'));
  assert.ok(!rendered.includes('输入 0 / 输出 0 Token · 缺少可用估算价目表'));
});

test('partial ordinary replies continue from the durable answer instead of replacing it with an empty retry branch', () => {
  const rendered = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'continued-runtime', title: '续写', revision: 3, messages: [
    { id: 'user', role: 'user', blocks: [{ kind: 'TEXT', text: '请完整说明' }] },
    { id: 'partial', parentId: 'user', role: 'assistant', delivery: 'UNKNOWN', attemptId: 'attempt-partial', continuationState: 'CONTINUED', blocks: [{ kind: 'TEXT', text: '已保存的前半段。' }] },
    { id: 'continuation', parentId: 'partial', continuationOf: 'partial', role: 'assistant', delivery: 'PARTIAL', runtimeState: 'RUNNING', attemptId: 'attempt-partial', blocks: [{ kind: 'TEXT', text: '' }] },
  ] }] } }, native: true, selectedConversationId: 'continued-runtime', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['此处内容已保留，后续回答见下方', '正在从断点继续生成', '已保留前段内容，仅生成缺失部分。']) assert.ok(rendered.includes(token), token);
  for (const token of ['generationRefreshInterval', 'queueOrdinaryChatRuntimeRefresh', 'ordinaryChatRuntimeRefreshInFlight']) assert.ok(source.includes(token), token);
  assert.equal(generationRefreshInterval({},false),80);assert.equal(generationRefreshInterval({pdfPreview:{}},false),500);assert.equal(generationRefreshInterval({},true),1000);

});

test('a saved partial answer does not claim its continuation is still running after completion', () => {
  const rendered = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'continued-complete', title: '续写完成', revision: 4, messages: [
    { id: 'user', role: 'user', blocks: [{ kind: 'TEXT', text: '请完整说明' }] },
    { id: 'partial', parentId: 'user', role: 'assistant', delivery: 'UNKNOWN', attemptId: 'attempt-partial', continuationState: 'CONTINUED', blocks: [{ kind: 'TEXT', text: '已保存的前半段。' }] },
    { id: 'continuation', parentId: 'partial', continuationOf: 'partial', role: 'assistant', delivery: 'COMPLETE', attemptId: 'attempt-continuation', blocks: [{ kind: 'TEXT', text: '后半段已完成。' }] },
  ] }] } }, native: true, selectedConversationId: 'continued-complete', pane: 'chat', connection: {} });
  assert.match(rendered, /此处内容已保留，后续回答见下方/);
  assert.doesNotMatch(rendered, /此处已保存内容；正在从断点继续/);
  assert.match(rendered, /后半段已完成。/);
});

test('temporary chat uses the isolated owner and the Ghost directly toggles back to NORMAL', () => {
  const temporary = {
    temporaryId: 'temporary-fixture-01',
    draft: '仅本地草稿',
    messages: [],
    attachments: [],
    draftAttachmentIds: [],
  };
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: temporary.draft, temporaryConversation: temporary, chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['临时聊天', 'toggle-temporary-chat', 'aria-pressed="true"']) assert.ok(html.includes(token));
  assert.ok(!html.includes('context-menu-pin'));
  for (const token of ['enter_or_restore_desktop_temporary_conversation', 'read_desktop_temporary_conversation', 'restoreTemporaryChat', 'update_desktop_temporary_conversation', 'append_desktop_temporary_message', 'import_desktop_temporary_attachment', 'import_desktop_temporary_clipboard_attachment', 'TEMPORARY_SESSION', 'function leaveTemporaryChat()', "action === 'toggle-temporary-chat'", '发现可恢复的临时聊天']) assert.ok(source.includes(token));
  for (const forbidden of ['show-temporary-menu', 'temporary-exit-confirm', 'confirm-temporary-clear', 'confirm-temporary-exit', 'clear-temporary-now', '确认退出']) assert.ok(!source.includes(forbidden));
  for (const forbidden of ['ConversationRepository', 'workspace exchange']) assert.ok(!source.includes(forbidden));
  for (const token of ['allow-desktop-temporary-conversation', 'enter_or_restore_desktop_temporary_conversation', 'read_desktop_temporary_conversation', 'update_desktop_temporary_conversation', 'append_desktop_temporary_message', 'import_desktop_temporary_attachment', 'import_desktop_temporary_clipboard_attachment', 'clear_desktop_temporary_conversation', 'remove_desktop_temporary_attachment']) assert.ok(temporaryPermission.includes(token));
  assert.ok(capability.includes('allow-desktop-temporary-conversation'));
});

test('Composer accepts pasted and dropped concrete files through private attachment commands', () => {
  for (const token of ['pastedComposerFiles', 'clipboardFileBase64', 'importPastedComposerClipboardFiles', 'PREFERRED_CLIPBOARD_IMAGE_TYPES', 'navigator.clipboard?.read', 'importComposerClipboardFiles', "import_desktop_conversation_clipboard_attachment", "import_desktop_temporary_clipboard_attachment", "app.addEventListener('paste'", "app.addEventListener('dragover'", "app.addEventListener('drop'", 'event.preventDefault()', 'Web 预览不能私有复制粘贴附件']) assert.ok(source.includes(token), token);
  for (const token of ["navigator.userAgentData?.platform || navigator.platform", "/^mac/i.test(clipboardPlatform)", 'Promise.race([', '剪贴板读取超时']) assert.ok(source.includes(token), token);
  for (const token of ['allow-import-desktop-conversation-attachment', 'import_desktop_conversation_clipboard_attachment', 'allow-desktop-temporary-conversation', 'import_desktop_temporary_clipboard_attachment']) assert.ok(`${temporaryPermission}\n${capability}`.includes(token), token);
  assert.ok(css.includes('.chat-composer.composer-file-drop-active'));
  assert.ok(shell.includes('可直接粘贴或拖入图片、PDF、视频和文件'));
});

test('temporary model override remains a local recovery field while using the normal model picker form', () => {
  const temporary = { temporaryId: 'temporary-fixture-02', draft: '', messages: [], attachments: [], draftAttachmentIds: [], modelOverrideId: 'local.fixture-v1' };
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', temporaryConversation: temporary, temporaryModelOpen: true, chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['toggle-temporary-model', 'p6g-model-trigger', 'composer-model-sheet', 'select-temporary-auto', '临时模型标识']) assert.ok(html.includes(token));
  for (const token of ['temporaryModelOpen', 'updateTemporaryModelOverride', 'modelOverrideId', 'closeTopOverlay', 'select-temporary-auto', 'select-temporary-model']) assert.ok(source.includes(token));
  for (const forbidden of ['temporary-model-popover', 'temporary-model-override', 'save-temporary-model', 'clear-temporary-model', 'p6g-model-popover']) assert.ok(!`${shell}\n${source}\n${html}`.includes(forbidden));
  assert.ok(!source.includes('OpenRouterInferenceAdapter'));
});

test('composer keeps shared semantic glyphs and unchanged Desktop interaction surfaces', () => {
  const temporary = { temporaryId: 'temporary-fixture-03', draft: '', messages: [], attachments: [], draftAttachmentIds: [], modelOverrideId: 'local.fixture-v1' };
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', temporaryConversation: temporary, chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['icons.plus', 'icons.send', 'p6g-model-trigger', '选择模型：local.fixture-v1']) assert.ok(`${shell}\n${html}`.includes(token));
  for (const token of ['width: 26px', 'height: 26px', 'width: 40px', 'min-height: 40px', 'width: 30px', 'height: 30px', '.chat-composer-icon:disabled']) assert.ok(css.includes(token));
  for (const forbidden of ['data-action="toggle-composer-add" data-overlay-trigger aria-label="添加到草稿" title="添加到草稿" aria-expanded="${composerAddOpen}"><span', 'data-action="toggle-temporary-model" data-overlay-trigger aria-label="临时模型标识"><span', 'data-action="save-local-message" aria-label="发送消息" title="发送消息" ${path.enabled && (String(composerDraft || \'\').trim() || visibleAttachments.length) ? \'\' : \'disabled\'}><span']) assert.ok(!shell.includes(forbidden));
});

test('FB-P6-076 normal work and temporary modes share the transcript and composer geometry', () => {
  const temporary = {
    temporaryId: 'temporary-fixture-04',
    draft: '',
    messages: [{ id: 'temporary-message', text: '临时消息使用同一右侧气泡', attachmentIds: ['temporary-file'] }],
    attachments: [{ id: 'temporary-file', displayName: 'temporary.md', mimeType: 'text/markdown' }],
    draftAttachmentIds: [],
  };
  const workFixture = {
    ...fixture,
    exchange: {
      ...fixture.exchange,
      projects: [{ id: 'project-work', title: '工作项目', archived: false, revision: 1 }],
      conversations: fixture.exchange.conversations.map(item => item.id === 'new' ? { ...item, projectId: 'project-work' } : item),
    },
  };
  const normal = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', composerDraft: '', pane: 'chat', status: '', error: '', connection: {} });
  const work = renderChatFirstShell({ data: workFixture, native: true, selectedConversationId: 'new', selectedWorkProjectId: 'project-work', composerDraft: '', workMode: true, pane: 'work', status: '', error: '', connection: {} });
  const temporaryHtml = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: null, composerDraft: '', temporaryConversation: temporary, pane: 'chat', status: '', error: '', connection: {} });
  for (const html of [normal, work, temporaryHtml]) {
    for (const token of ['chat-main-header', 'chat-transcript-stage', 'chat-scroll', 'chat-thread', 'chat-composer-wrap', 'chat-composer']) assert.ok(html.includes(token));
  }
  for (const token of ['chat-message user', 'chat-message-bubble', 'chat-message-attachments', 'data-temporary-transcript="true"']) assert.ok(temporaryHtml.includes(token));
  for (const forbidden of ['chat-empty-stage', 'chat-work-panel', 'chat-attachment-chip']) assert.ok(!temporaryHtml.includes(forbidden));
  for (const token of ['function temporaryTranscript', 'function messageList', 'interactive: !temporaryConversation', "const workPanel = state.pane === 'projects'"]) assert.ok(`${shell}\n${source}`.includes(token));
});

test('P6-F2-A renders a local-only history overlay, shared result panel and stable local date', () => {
  const hit = { entryId: 'search-ordinary-message-1', workspaceId: 'workspace-local', conversationId: 'ordinary', messageId: 'message-1', branchLeafId: 'message-1', title: '普通会话', snippet: '本地 fixture', contentKind: 'TEXT', timestamp: '2026-08-14T01:02:00Z', byteCount: 12, conversationRevision: 1 };
  const html = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'ordinary', composerDraft: '', chatSearch: 'fixture', searchHistory: ['fixture'], searchHistoryOpen: true, searchHistoryHighlighted: 'fixture', searchPage: { hits: [hit], textCount: 1, attachmentCount: 0, truncated: false }, searchPanel: true, profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['最近搜索', 'clear-search-history', '全屏搜索', 'open-search-result', 'read_desktop_local_search_history', 'clear_desktop_local_search_history', 'query_desktop_local_index', 'searchHistoryOpen']) assert.ok(`${html}\n${source}`.includes(token));
  assert.match(source, /document\.querySelector\('#full-search-input'\)/);
  assert.match(source, /operation === 'clear'\) focusSearchAfterHistoryClear\(\)/);
  assert.equal(conversationLocalDate({ updatedAt: '2026-08-14T01:02:00Z' }, new Intl.DateTimeFormat('zh-CN', { year: 'numeric', month: '2-digit', day: '2-digit', timeZone: 'UTC' })), '2026/08/14');
  for (const forbidden of ['content://', 'storageKey']) assert.ok(!html.includes(forbidden));
});

test('P6-F2-B renders a lazy local image thumbnail and keeps original reads behind an explicit preview action', async () => {
  const imageFixture = {
    summary: { id: 'workspace-image' },
    exchange: { conversations: [{ id: 'conversation-image', title: '图片会话', archived: false, messages: [{ id: 'message-image', role: 'user', createdAt: '2026-08-14T00:00:00Z', blocks: [{ kind: 'ASSET_REF', asset: { id: 'attachment-image', mimeType: 'image/png', displayName: 'local.png', byteCount: 68, sha256: 'a'.repeat(64) } }] }] }] },
  };
  const html = renderChatFirstShell({ data: imageFixture, native: true, selectedConversationId: 'conversation-image', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {}, imageThumbnails: { [attachmentPreviewKey(imageFixture.summary.id, 'attachment-image')]: { dataUrl: 'data:image/png;base64,AA==' } } });
  for (const token of ['data-action="open-image-preview"', 'data-image-thumbnail="attachment-image"', 'data-attachment-id="attachment-image"', 'data:image/png;base64,AA==']) assert.ok(html.includes(token));
  for (const token of ['read_desktop_image_preview', 'fullSize: false', 'fullSize: true', 'allow-read-desktop-image-preview', 'state.imagePreview', 'closeTopOverlay', 'data-image-preview-viewport', 'image-preview-previous', 'image-preview-next']) assert.ok(`${source}\n${temporaryPermission}\n${capability}`.includes(token));
  assert.ok(!source.includes('缩放和滚动只改变当前视口'));
  for (const forbidden of ['privatePath', 'content://', 'file://', 'selectedPath']) assert.ok(!html.includes(forbidden));
  for (const token of ['chat-attachment-info-overlay', 'opacity:0', 'chat-image-attachment:hover .chat-attachment-info-overlay']) assert.ok(`${html}\n${await readFile(resolve(root, 'src/image-preview.css'), 'utf8')}`.includes(token));
});

test('FB-P6-030 places text attachment metadata after the preview and shows the actual file format', () => {
  const localFile = { id: 'file-one', displayName: 'private-notes.txt', mimeType: 'application/octet-stream', byteCount: 9 };
  const rendered = renderChatFirstShell({ data: { summary: { id: 'workspace-one' }, exchange: { conversations: [{ id: 'one', title: '附件', messages: [{ id: 'message-file', role: 'user', blocks: [{ kind: 'ASSET_REF', asset: localFile }] }] }] } }, native: true, selectedConversationId: 'one', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  assert.match(rendered, /class="chat-document-attachment chat-text-attachment" data-action="open-text-preview"[\s\S]*chat-text-content-preview[\s\S]*>TXT<\/b><\/span><\/span><span class="chat-text-attachment-info"><b>private-notes\.txt<\/b><small>application\/octet-stream<\/small><\/span>/);
  assert.ok(!rendered.includes('private-notes.txt · application/octet-stream'));
  assert.ok(!rendered.includes('chat-attachment-preview-glyph'));
});

test('FB-P6-031 gives each main attachment type its phone-reference content surface', async () => {
  const fixture = type => ({ id: `${type}-one`, displayName: `private.${type}`, mimeType: type === 'pdf' ? 'application/pdf' : type === 'video' ? 'video/mp4' : type === 'audio' ? 'audio/mpeg' : 'application/vnd.openxmlformats-officedocument.wordprocessingml.document' });
  const render = asset => renderChatFirstShell({ data: { summary: { id: 'workspace-one' }, exchange: { conversations: [{ id: 'one', title: '附件', messages: [{ id: 'message-file', role: 'user', blocks: [{ kind: 'ASSET_REF', asset }] }] }] } }, native: true, selectedConversationId: 'one', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  assert.match(render(fixture('pdf')), /chat-document-attachment[\s\S]*open-pdf-preview[\s\S]*chat-pdf-content-preview/);
  assert.match(render(fixture('docx')), /chat-document-attachment[\s\S]*chat-file-format-label[\s\S]*>DOCX</);
  assert.match(render(fixture('video')), /chat-video-attachment[\s\S]*open-video-preview[\s\S]*chat-video-play/);
  assert.match(render(fixture('audio')), /chat-audio-attachment[\s\S]*open-audio-preview[\s\S]*chat-audio-track/);
  const imageCss = await readFile(resolve(root, 'src/image-preview.css'), 'utf8');
  for (const token of ['.chat-attachment-visual', 'aspect-ratio: 16 / 10', '.chat-video-play', '.chat-audio-player', 'background: var(--attachment-media-canvas);', '.chat-text-content-preview pre', 'font-size:8px']) assert.ok(imageCss.includes(token));
});

test('FB-P6-181 gives main-chat attachments the same real-content previews as the phone reference', async () => {
  const assets = [
    { id: 'image-real', displayName: 'photo.png', mimeType: 'image/png', byteCount: 68 },
    { id: 'video-real', displayName: 'clip.mp4', mimeType: 'video/mp4', byteCount: 1024 },
    { id: 'pdf-real', displayName: 'paper.pdf', mimeType: 'application/pdf', byteCount: 2048 },
    { id: 'text-real', displayName: 'notes.md', mimeType: 'text/markdown', byteCount: 128 },
    { id: 'audio-real', displayName: 'voice.mp3', mimeType: 'audio/mpeg', byteCount: 4096 },
    { id: 'office-real', displayName: 'report.docx', mimeType: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document', byteCount: 8192 },
  ];
  const data = {
    summary: { id: 'workspace-real-previews' },
    exchange: { conversations: [{ id: 'real-previews', title: '真实预览', messages: [{ id: 'message-real-previews', role: 'user', blocks: assets.map(asset => ({ kind: 'ASSET_REF', asset })) }] }] },
  };
  const html = renderChatFirstShell({
    data,
    native: true,
    selectedConversationId: 'real-previews',
    composerDraft: '',
    pane: 'chat',
    status: '',
    error: '',
    connection: {},
    imageThumbnails: { [attachmentPreviewKey(data.summary.id, 'image-real')]: { dataUrl: 'data:image/png;base64,IMAGE' } },
    videoThumbnails: { [attachmentPreviewKey(data.summary.id, 'video-real')]: { dataUrl: 'data:image/png;base64,VIDEO' } },
    searchAttachmentPreviews: {
      [attachmentPreviewKey(data.summary.id, 'pdf-real')]: { dataUrl: 'data:image/png;base64,PDF' },
      [attachmentPreviewKey(data.summary.id, 'text-real')]: { text: '# 本机 Markdown\n正文预览' },
      [attachmentPreviewKey(data.summary.id, 'audio-real')]: { durationMillis: 92_000 },
    },
  });
  for (const token of [
    'data:image/png;base64,IMAGE',
    'data:image/png;base64,VIDEO',
    'data:image/png;base64,PDF',
    '# 本机 Markdown',
    '1:32',
    'chat-video-play',
    'chat-audio-track',
    'chat-file-format-label',
    '>DOCX<',
  ]) assert.ok(html.includes(token), token);
  assert.ok(!html.includes('chat-attachment-preview-glyph'));
  const appSource = await readFile(resolve(root, 'src/app.mjs'), 'utf8');
  assert.match(appSource, /scheduleAttachmentCardPreviewReads\(\)/);
  assert.match(appSource, /read_desktop_search_attachment_preview/);
});

test('chat transcript cache and composer previews keep the workspace owner when IDs collide', () => {
  const asset = { id: 'shared', displayName: 'scope.txt', mimeType: 'text/plain', byteCount: 12 };
  const conversation = { id: 'shared-conversation', title: 'Scope', messages: [{ id: 'shared-message', role: 'user', blocks: [{ kind: 'ASSET_REF', asset }] }] };
  const previews = {
    [attachmentPreviewKey('a', 'shared')]: { text: 'ONLY A PREVIEW' },
    [attachmentPreviewKey('b', 'shared')]: { text: 'ONLY B PREVIEW' },
  };
  const render = workspaceId => renderChatFirstShell({
    data: { summary: { id: workspaceId }, exchange: { conversations: [conversation] } },
    selectedConversationId: conversation.id, pane: 'chat', native: true,
    composerDraft: '', composerAttachments: [asset], searchAttachmentPreviews: previews,
  });
  const first = render('a'), second = render('b');
  assert.match(first, /ONLY A PREVIEW/); assert.doesNotMatch(first, /ONLY B PREVIEW/);
  assert.match(second, /ONLY B PREVIEW/); assert.doesNotMatch(second, /ONLY A PREVIEW/);
  assert.match(second, /data-chat-attachment-preview="shared" data-thumbnail-workspace-id="b"/);
});

test('FB-P6-032 places message actions before metadata in DOM and keyboard order', () => {
 const data={...fixture,exchange:{...fixture.exchange,conversations:[{id:'actions-order',title:'合成',revision:1,messages:[{id:'a',role:'assistant',delivery:'COMPLETE',modelSnapshot:{displayName:'GPT-6.1 Sol'},blocks:[{kind:'TEXT',text:'合成回答'}]}]}]}};
 const html=renderChatFirstShell({data,native:true,pane:'chat',selectedConversationId:'actions-order',status:'',error:'',connection:{}});
 const start=html.indexOf('class="chat-message-actions"'),metadata=html.indexOf('class="chat-message-metadata"');assert.ok(start>=0&&metadata>start);
 const actions=html.slice(start,metadata);assert.ok(actions.indexOf('data-action="copy-message"')>=0);assert.ok(actions.indexOf('data-action="copy-message"')<actions.indexOf('data-action="share-message"'));assert.ok(actions.indexOf('data-action="share-message"')<actions.indexOf('data-action="open-assistant-message-menu"'));
 assert.match(html.slice(metadata),/tabindex="0"/);const toolsCss=css.slice(css.indexOf('.chat-message-tools'),css.indexOf('.chat-scroll-to-latest'));assert.ok(!toolsCss.includes('order:'));
});

test('USER footer puts its timestamp before copy and keeps the Windows cross-area menu', () => {
  const conversation = { id: 'footer-order', title: '消息底栏', messages: [
    { id: 'user-footer', role: 'user', createdAt: '2026-09-24T08:00:00Z', blocks: [{ kind: 'TEXT', text: '用户内容' }] },
    { id: 'assistant-footer', role: 'assistant', createdAt: '2026-09-24T08:01:00Z', blocks: [{ kind: 'TEXT', text: '回答内容' }] },
  ] };
  const rendered = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [conversation] } }, native: true, selectedConversationId: conversation.id, pane: 'chat', connection: {} });
  const user = rendered.match(/<article class="chat-message user[^]*?data-message-id="user-footer"[^]*?<\/article>/)?.[0] || '';
  const assistant = rendered.match(/<article class="chat-message assistant[^]*?data-message-id="assistant-footer"[^]*?<\/article>/)?.[0] || '';
  assert.ok(user.indexOf('chat-message-metadata') < user.indexOf('data-action="copy-message"'));
  assert.ok(user.indexOf('data-action="copy-message"') < user.indexOf('data-action="open-assistant-message-menu"'));
  assert.doesNotMatch(user, /data-action="share-message"/);
  assert.ok(assistant.indexOf('data-action="copy-message"') < assistant.indexOf('data-action="share-message"'));
  assert.ok(assistant.indexOf('data-action="share-message"') < assistant.indexOf('data-action="open-assistant-message-menu"'));
  assert.ok(assistant.indexOf('data-action="open-assistant-message-menu"') < assistant.indexOf('chat-message-metadata'));
});

test('Desktop shares assistant replies through the same Markdown save path as Android', () => {
  assert.match(source, /String\(message\?\.role \|\| ''\)\.trim\(\)\.toLocaleLowerCase\(\) === 'assistant'/);
  assert.match(source, /assistantMessageMarkdown\(conversation, message\.id\)/);
  assert.match(source, /safeMarkdownName\(`\$\{conversation\.title \|\| '南枫 AI'\}-\$\{sequence\}`\)/);
  assert.match(source, /if \(!native && typeof navigator\.share === 'function'\) await navigator\.share\(\{ text: payload \}\);/);
});

test('inline Markdown code uses the latest Desktop neutral reading surface', () => {
  assert.match(css, /--markdown-inline-code-surface: #f7f8f8;/);
  assert.match(css, /\.chat-markdown-body code \{[^}]*background: var\(--markdown-inline-code-surface\);/s);
  assert.match(css, /:root\[data-appearance-mode="dark"\] \{[^}]*--markdown-inline-code-surface: #242925;/s);
  assert.doesNotMatch(css, /\.chat-markdown-body code \{[^}]*background: #edf0ed;/s);
});

test('Markdown code blocks stay one type step smaller than assistant body text', () => {
  assert.match(css, /\.chat-message-body \{[^}]*font-size: calc\(15px \* var\(--app-font-scale, 1\)\);/s);
  assert.match(css, /\.chat-markdown-code \{[^}]*font-size: 13px;[^}]*line-height: 1\.6;/s);
});

test('assistant footer retains an unknown amount for unpriced replies in every delivery state', () => {
  for (const delivery of ['PARTIAL', 'COMPLETE', 'UNKNOWN', 'FAILED']) {
    const rendered = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'cost-check', title: '费用', revision: 1, messages: [{ id: 'answer', role: 'assistant', delivery, blocks: [{ kind: 'TEXT', text: '回答' }] }] }] } }, native: true, selectedConversationId: 'cost-check', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
    assert.match(rendered, /chat-message-metadata-cost">金额未知<\/span>/, delivery);
  }
});

test('assistant footer preserves its time model and RMB projection in a keyboard reachable footer', () => {
 const message={id:'footer',role:'assistant',createdAt:'2026-10-16T08:00:00Z',modelSnapshot:{displayName:'GPT-6.1 Sol'},chargeMicros:1000000,currencyCode:'CNY',blocks:[{kind:'TEXT',text:'合成回答'}]};
 const before=JSON.stringify(message),meta=transcriptMetadata(message);
 const data={...fixture,exchange:{...fixture.exchange,conversations:[{id:'footer-c',title:'合成',messages:[message]}]}};
 const html=renderChatFirstShell({data,native:true,selectedConversationId:'footer-c',pane:'chat',status:'',error:'',connection:{}});
 const footer=html.match(/<p class="chat-message-metadata"[^>]*>[\s\S]*?<\/p>/)?.[0];assert.ok(footer);for(const text of [meta.timestamp,'GPT-6.1 Sol','¥1.0000'])assert.ok(footer.includes(text),text);assert.match(footer,/tabindex="0"/);assert.match(footer,/chat-message-metadata-separator/);assert.equal(JSON.stringify(message),before);
 assert.match(css,/\.chat-message-metadata \{[^}]*white-space: nowrap;[^}]*overflow: visible;/s);assert.match(css,/@container \(max-width: 470px\)[\s\S]*chat-message-metadata-cost[\s\S]*grid-row: 2;/);assert.match(html,/chat-message-action-more/);
});

test('Desktop keeps the header capsule geometry and full-width conversation edge fades', () => {
  for (const token of ['.chat-header-content-actions { position: relative;', 'box-shadow: 0 3px 54px rgb(0 0 0 / 5.295%)', 'left: 44px;', 'width: 22px; height: 22px;']) assert.ok(css.includes(token), token);
  for (const token of ['--conversation-edge-color: var(--page-background)', '::before { top: 0; height: min(148px, 46%);', 'height: min(148px, 46%)', 'var(--conversation-edge-color) 34%', 'var(--conversation-edge-color) 72%', 'var(--conversation-edge-color) 94%', 'var(--conversation-edge-color) 100%', '.chat-sidebar::after']) assert.ok(css.includes(token), token);
  assert.doesNotMatch(css, /::before \{ display: none; \}/);
  assert.doesNotMatch(css, /\.chat-transcript-stage::before|\.chat-transcript-stage::after|\.chat-sidebar-footer::before/);
  assert.match(css, /\.chat-transcript-stage > \.chat-scroll \{[^}]*padding-top: 80px;[^}]*padding-bottom: 190px;/s);
});

test('Desktop header actions exactly retain the phone capsule grouping and icon semantics', () => {
  const header = shell.slice(shell.indexOf('class=\"chat-header-content-actions\"'), shell.indexOf('const workspacePageHeader'));
  assert.match(header, /icon\(icons\.filePen, '新对话'\)/);
  assert.match(header, /icon\(icons\.moreVertical, '对话更多操作'\)/);
  assert.doesNotMatch(header, /icon\(icons\.more, '对话更多操作'\)/);
  assert.match(css, /\.chat-header-content-actions::after \{[^}]*top: 11px;[^}]*left: 44px;[^}]*width: 1px;[^}]*height: 22px;/s);
});

test('source dialog uses the Android source list with no explanatory copy and an explicit close action', () => {
  const sourceDialog = source.slice(source.indexOf("state.dialog?.kind === 'source-links'"), source.indexOf("state.dialog?.kind === 'model-credential-saved'"));
  assert.match(sourceDialog, />关闭<\/button>/);
  assert.match(sourceDialog, /data-action="open-source-link"/);
  assert.match(sourceDialog, /<a class="source-link-row" href=/);
  assert.match(sourceDialog, /data-href="\$\{escape\(href\)\}"/);
  assert.doesNotMatch(sourceDialog, /target="_blank"/);
  assert.match(sourceDialog, /<small>\$\{escape\(href\)\}<\/small>/);
  assert.doesNotMatch(sourceDialog, /与手机端一致：/);
  assert.doesNotMatch(sourceDialog, />完成<\/button>/);
  assert.ok(source.includes("action === 'open-source-link'"));
  assert.ok(source.includes("invoke('open_desktop_source_link'"));
});

test('assistant more menu is a compact trigger-owned popup that keeps answer information and branching', () => {
  for (const token of ['open-assistant-message-menu', "openTransientOverlay('assistant-message-menu'", 'resolveAssistantMessageMenuAnchor', 'show-assistant-answer-information', '创建分支', 'renderAnswerInformation(state.dialog.record)']) assert.ok(source.includes(token), token);
  assert.match(source, /branch: 'M5 4v4c0 1\.1\.9 2 2 2h12/);
  const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', pane: 'chat', connection: {}, assistantMessageMenu: { messageId: 'assistant-one' } });
  assert.match(rendered, /<div class="assistant-message-menu" role="menu" aria-label="更多操作"/);
  assert.match(rendered, /data-action="branch-from-message" data-message-id="assistant-one"/);
  assert.match(rendered, /data-action="show-conversation-branches" data-message-id="assistant-one"/);
  assert.match(css, /\.assistant-message-menu \{[^}]*width: min\(208px, calc\(100vw - 16px\)\)[^}]*border-radius: 18px/s);
  assert.match(css, /\.assistant-message-menu > button \{[^}]*min-height: 48px[^}]*gap: 12px/s);
  assert.ok(!source.includes("kind: 'assistant-message-actions'"));
  assert.ok(!css.includes('.assistant-message-actions'));
  assert.deepEqual(resolveAssistantMessageMenuAnchor({ left: 120, top: 420, bottom: 450 }, { viewportWidth: 1280, viewportHeight: 800 }), { x: 120, y: 456 });
  assert.deepEqual(resolveAssistantMessageMenuAnchor({ left: 1218, top: 720, bottom: 750 }, { viewportWidth: 1280, viewportHeight: 800 }), { x: 1066, y: 602 });
  assert.ok(!source.includes("action === 'message-provenance'"));
  assert.ok(!css.includes('.chat-provenance-badge'));
  assert.ok(!source.includes("action === 'export-assistant-markdown'"));
});

test('a running assistant reply waits for a cost before showing an unknown amount', () => {
  const message = { id: 'answer', role: 'assistant', delivery: 'PARTIAL', runtimeState: 'RUNNING', blocks: [{ kind: 'TEXT', text: '正在回答' }] };
  const data = { ...fixture, exchange: { ...fixture.exchange, conversations: [{ id: 'running-cost', title: '费用', revision: 1, messages: [message] }] } };
  const rendered = renderChatFirstShell({ data, native: true, selectedConversationId: 'running-cost', pane: 'chat', connection: {} });
  assert.match(rendered, /正在生成回复/);
  assert.doesNotMatch(rendered, /chat-message-metadata-cost">金额未知<\/span>/);
  assert.match(renderChatFirstShell({ data: { ...data, exchange: { ...data.exchange, conversations: [{ ...data.exchange.conversations[0], messages: [{ ...message, delivery: 'COMPLETE', runtimeState: 'COMPLETED' }] }] } }, native: true, selectedConversationId: 'running-cost', pane: 'chat', connection: {} }), /chat-message-metadata-cost">金额未知<\/span>/);
});

test('cross-area text reference is reachable for selected user and assistant messages without sending', () => {
  const areaFixture = {
    ...fixture,
    dataArea: 'CHAT',
    exchange: { conversations: [{ id: 'reference-source', title: '来源会话', revision: 4, messages: [
      { id: 'chosen-user', role: 'user', delivery: 'COMPLETE', blocks: [{ kind: 'TEXT', text: '所选用户文字' }] },
      { id: 'chosen-assistant', role: 'assistant', delivery: 'COMPLETE', blocks: [{ kind: 'TEXT', text: '所选回答文字' }] },
    ] }] },
  };
  const renderArea = (data, menu) => renderChatFirstShell({
    data, native: true, selectedConversationId: 'reference-source', pane: data.dataArea === 'WORK' ? 'work' : 'chat',
    connection: {}, assistantMessageMenu: menu,
  });
  const userHtml = renderArea(areaFixture, { messageId: 'chosen-user', role: 'user' });
  const menu = userHtml.match(/<div class="assistant-message-menu"[^>]*>(.*?)<\/div>/s)?.[1] || '';
  assert.match(userHtml, /data-action="open-assistant-message-menu" data-message-id="chosen-user"/);
  assert.match(menu, /data-action="reference-message-to-other-area" data-message-id="chosen-user"/);
  assert.match(menu, /引用文字到工作区/);
  assert.match(menu, /分支历史/);
  assert.doesNotMatch(menu, /编辑消息/);
  const editableUserHtml = renderArea(areaFixture, { messageId: 'chosen-user', role: 'user', editable: true });
  assert.match(editableUserHtml, /data-action="edit-conversation-user-message" data-message-id="chosen-user"/);
  const unansweredUserHtml = renderArea(areaFixture, { messageId: 'chosen-user', role: 'user', editable: true, canGenerateAnswer: true });
  assert.match(unansweredUserHtml, /data-action="generate-answer-for-saved-user" data-message-id="chosen-user"/);
  assert.doesNotMatch(menu, /本次回答信息|创建分支/);
  const assistantHtml = renderArea({ ...areaFixture, dataArea: 'WORK' }, { messageId: 'chosen-assistant', role: 'assistant' });
  assert.match(assistantHtml, /data-action="reference-message-to-other-area" data-message-id="chosen-assistant"/);
  assert.match(assistantHtml, /引用文字到对话区/);
  assert.match(source, /expectedConversationRevision: Number\(conversation\.revision\)/);
  assert.match(source, /await loadOrdinaryComposerDraft\(\)/);
  assert.match(temporaryPermission, /allow-desktop-manual-area-reference[\s\S]*reference_desktop_message_to_other_area/);
  assert.match(capability, /allow-desktop-manual-area-reference/);
});

test('P6-F2-C opens only workspace-owned PDFs as inert page pixels in the app reader with durable page navigation', () => {
  const localPdf = { id: 'pdf-one', displayName: 'local.pdf', mimeType: 'application/pdf' };
  const rendered = renderChatFirstShell({ data: { summary: { id: 'workspace-one' }, exchange: { conversations: [{ id: 'one', title: 'PDF', messages: [{ id: 'message-pdf', role: 'user', blocks: [{ kind: 'ASSET_REF', asset: localPdf }] }] }] } }, native: true, selectedConversationId: 'one', composerDraft: '', chatSearch: '', profileOpen: false, sidebarOpen: false, pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['open-pdf-preview', '阅读 PDF', 'PDF']) assert.ok(rendered.includes(token));
  for (const token of ['read_desktop_pdf_preview', 'pdfPreviewDialog', '<img class="pdf-preview-frame"', 'pdf-page-previous', 'pdf-page-next']) assert.ok(source.includes(token));
  const pdfDialog = source.slice(source.indexOf('function pdfPreviewDialog()'), source.indexOf('function videoPreviewDialog()'));
  assert.doesNotMatch(pdfDialog, /本机私有副本|不会外发|脚本、表单动作、外部资源和自动链接均不执行/);
  assert.ok(source.includes("event.target.closest?.('.dialog, .chat-context-menu"));
  assert.ok(!source.includes('tauri-plugin-http'));
});

test('model picker remains dismissible without darkening its chat background', () => {
  assert.match(shell, /composer-model-sheet-scrim[\s\S]*data-action="\$\{closeAction\}"/);
  assert.match(css, /\.composer-model-sheet-scrim \{ background: transparent !important; \}/);
  assert.ok(!css.includes('.composer-model-sheet-scrim { background: rgb(0 0 0 / 16%) !important; }'));
});

test('P6-F2-D keeps MP4 preview local, auto-playing and attachment-ID scoped', async () => {
  for (const token of ['read_desktop_video_preview', 'save_desktop_video_preview_position', 'openVideoPreview', 'closeVideoPreview', 'data-video-preview', 'video.play()', 'positionMillis', 'lastPlaybackPositionMillis', 'mediaUrl']) assert.ok(source.includes(token), token);
  assert.match(source, /timeupdate[\s\S]+lastPlaybackPositionMillis/);
  // Escape/outside cancellation for active and pending players is executed in video-resume-owner.test.mjs.

  assert.match(source, /videoResumeWrite[\s\S]+invokePreviewOwner\(owner, 'save_desktop_video_preview_position'/);
  assert.match(source, /owner\.videoPreview = null;[\s\S]*video\.pause\(\);[\s\S]*video\.removeAttribute\('src'\);[\s\S]*video\.load\(\);[\s\S]*render\(\)/);
  assert.match(tauriConfig, /media-src 'self' data: blob: nfai-media:/);
  const videoDialog = source.slice(source.indexOf('function videoPreviewDialog()'), source.indexOf('function audioPreviewDialog()'));
  assert.match(videoDialog, /video-preview-stage[\s\S]*<video class="video-preview-frame" autoplay playsinline preload="auto"[\s\S]*video-preview-controls/);
  assert.match(videoDialog, /video-preview-error" role="alert"/);
  assert.match(videoDialog, /data-video-preview-duration-note[\s\S]*preview\.durationMillis \? formatDuration\(preview\.durationMillis\) : '--:--'/);
  assert.doesNotMatch(videoDialog, /<video[^>]+controls/);
  assert.doesNotMatch(videoDialog, /start-video-preview|开始本地播放|本地视频播放控制|本地视频预览|<h2>/);
  assert.match(videoDialog, /\$\{escape\(preview\.displayName\)\} · \$\{bytes\(preview\.byteCount\)\} · <span data-video-preview-duration-note>/);
  assert.doesNotMatch(videoDialog, /仅在明确点击后播放|仅从本机私有副本播放|不会自动播放、上传或外发|不会外发/);
  assert.doesNotMatch(source, /function localVideoBlobUrl|data:video\/mp4;base64|Uint8Array\.from\(raw/);
  for (const token of ['video/mp4', 'open-video-preview', '播放视频']) assert.ok(`${shell}\n${previewOwner}`.includes(token), token);
  const rust = await readFile(new URL('../src-tauri/src/lib.rs', import.meta.url), 'utf8');
  for (const token of ['DesktopVideoPreviewArgs', 'desktop_video_preview_positions', 'mp4_duration_millis', 'video_preview']) assert.ok(rust.includes(token), token);
});

test('P6-F2 image preview leaves the image unobstructed by redundant zoom controls', () => {
  const imageDialog = source.slice(source.indexOf('function imagePreviewDialog()'), source.indexOf('function pdfPreviewDialog()'));
  assert.match(imageDialog, /data-image-preview-content/);
  assert.doesNotMatch(imageDialog, /image-preview-tools|image-zoom-out|image-zoom-reset|image-zoom-in|>缩小<|>适应<|>放大|本机私有副本|不会外发|本地图片预览|<h2>/);
});

test('FB-P6-180 keeps media on one dark canvas while text uses a white reading surface', async () => {
  const previewCss = await readFile(resolve(root, 'src/image-preview.css'), 'utf8');
  for (const token of [
    '.scrim.attachment-preview-overlay { background: var(--attachment-media-canvas);',
    'background: var(--attachment-media-canvas); color: #f2f5f2;',
    '.attachment-preview-overlay .image-preview-dialog figure { background: var(--attachment-media-canvas);',
    '.attachment-preview-overlay .image-preview-viewport { background: var(--attachment-media-canvas);',
    '.attachment-preview-overlay .video-preview-frame { background: var(--attachment-media-canvas);',
    '.attachment-preview-overlay .image-preview-dialog > .close { color: #f2f5f2;',
  ]) assert.ok(previewCss.includes(token), token);
  assert.ok(css.includes('--attachment-media-canvas: #303330;'));
  for (const token of [
    '.scrim.attachment-preview-overlay.text-preview-overlay',
    '.attachment-preview-overlay > .text-preview-surface',
    'background: #fff;',
    '.text-preview-overlay .text-preview-header',
    'align-items: center;',
    '.text-preview-overlay .file-preview-action',
  ]) assert.ok(previewCss.includes(token), token);
  assert.match(source, /<video class="video-preview-frame"[\s\S]*data-video-preview/);
  assert.match(source, /video\.addEventListener\('error', handleVideoError, \{ once: true \}\)/);
  assert.match(source, /if \(video\.error\) handleVideoError\(\)/);
  assert.match(source, /owner\.videoPreview = \{ \.\.\.preview, mediaUrl: '', error: '当前系统无法解码此视频。' \}/);
  assert.match(source, /if \(durationNote\) durationNote\.textContent = formatDuration\(durationMillis\)/);
  for (const token of ['previewProgressRange', 'previewVolumeControl', 'data-video-preview-volume', 'data-audio-preview-volume', 'toggle-video-volume', 'toggle-audio-volume']) assert.ok(source.includes(token), token);
  for (const token of ['.preview-progress-range::-webkit-slider-runnable-track', '.preview-progress-range::-webkit-slider-thumb', 'linear-gradient(to right, #fff 0 var(--preview-progress)', '.preview-volume-popover', '.audio-preview-progress-row']) assert.ok(previewCss.includes(token), token);
  assert.match(source, /data-image-preview-content/);
});

test('P6-F2-E keeps audio closeable without replaying its byte payload and text bounded/inert behind attachment-ID owners', async () => {
  for (const token of ['read_desktop_audio_preview', 'save_desktop_audio_preview_position', 'openAudioPreview', 'closeAudioPreview', 'data-audio-preview', 'mediaUrl', '当前系统无法解码此音频。', 'lastPlaybackPositionMillis', 'read_desktop_text_preview', 'openTextPreview', 'local-text-preview', 'copy-text-preview', 'save-preview-attachment', 'share-preview-attachment', "invokePreviewOwner(owner, 'export_desktop_attachment_to_selected_path'"]) assert.ok(source.includes(token), token);
  assert.ok(!source.includes('start-audio-preview'));
  const audioDialog = source.slice(source.indexOf('function audioPreviewDialog()'), source.indexOf('function textPreviewDialog()'));
  assert.match(audioDialog, /audio-preview-overlay[\s\S]*audio-preview-dialog[\s\S]*audio-preview-header/);
  assert.match(audioDialog, /<audio autoplay preload="auto"[\s\S]*audio-preview-toggle/);
  assert.match(audioDialog, /audio-preview-error" role="alert"/);
  assert.match(audioDialog, /const identity = preview\.attachmentId && preview\.displayName/);
  assert.doesNotMatch(audioDialog, /<audio[^>]+controls/);
  assert.doesNotMatch(audioDialog, /pdf-preview-note|开始本地播放|仅在明确点击后播放|仅从本机私有副本播放|本地音频播放|<h2>/);
  const textDialog = source.slice(source.indexOf('function textPreviewDialog()'), source.indexOf('function previewBoundaryDialog()'));
  assert.doesNotMatch(textDialog, /本地安全文本预览|本机私有副本|不会执行内容|不会渲染 HTML、执行链接、脚本或 Markdown 指令|<h2>/);
  for (const token of ['text-preview-overlay', 'text-preview-surface', 'text-preview-header', 'text-preview-facts', 'local-text-preview', 'text-preview-menu-item']) assert.ok(textDialog.includes(token), token);
  const actions = source.slice(source.indexOf('function previewTopActions('), source.indexOf('function imagePreviewDialog()'));
  assert.match(actions, /class="file-preview-top-actions \$\{copy \? 'text-preview-actions' : 'media-preview-actions'\}"[\s\S]+data-action="save-preview-attachment"[\s\S]+data-action="share-preview-attachment"[\s\S]+data-action="copy-text-preview"[\s\S]+data-action="\$\{closeAction\}"/);
  assert.match(actions, /data-action="save-preview-attachment"[^>]+aria-label="下载文件"[^>]*>[\s\S]*?icon\(icons\.download/);
  assert.match(actions, /data-action="share-preview-attachment"[^>]+aria-label="分享文件"[^>]*>[\s\S]*?<span>分享<\/span>/);
  assert.match(actions, /data-action="copy-text-preview" data-copy-action[^>]+aria-label="复制文本"[^>]*>[\s\S]*?icon\(icons\.copy/);
  const previewCss = await readFile(resolve(root, 'src/image-preview.css'), 'utf8');
  for (const token of ['.file-preview-top-actions', '.file-preview-action', '.audio-preview-overlay', '.attachment-preview-overlay.audio-preview-overlay .image-preview-dialog .audio-preview-error', 'background: var(--accent-orange-soft);', 'color: #74401f;', 'background: var(--attachment-media-canvas);', '.text-preview-overlay', 'background: #fff', 'border-radius: 999px']) assert.ok(previewCss.includes(token), token);
  for (const dialog of [
    source.slice(source.indexOf('function imagePreviewDialog()'), source.indexOf('function pdfPreviewDialog()')),
    source.slice(source.indexOf('function pdfPreviewDialog()'), source.indexOf('function videoPreviewDialog()')),
    source.slice(source.indexOf('function videoPreviewDialog()'), source.indexOf('function audioPreviewDialog()')),
    audioDialog,
  ]) assert.doesNotMatch(dialog, /copy:\s*true|copy-text-preview/);
  for (const token of ['audio/mpeg', 'audio/wav', 'audio/mp4', 'open-audio-preview', 'open-text-preview', '预览文本']) assert.ok(`${shell}\n${previewOwner}`.includes(token), token);
  for (const token of ['allow-read-desktop-audio-preview', 'allow-save-desktop-audio-preview-position', 'allow-read-desktop-text-preview', 'allow-export-desktop-attachment-to-selected-path']) assert.ok(`${temporaryPermission}\n${capability}`.includes(token), token);
  const rust = await readFile(new URL('../src-tauri/src/lib.rs', import.meta.url), 'utf8');
  for (const token of ['DesktopAudioPreviewArgs', 'desktop_audio_preview_positions', 'DesktopTextPreviewArgs', 'MAX_INERT_TEXT_PREVIEW_BYTES', 'from_utf8', 'audio_preview', 'text_preview']) assert.ok(rust.includes(token), token);
});

test('search previews restore the exact list offset instead of recentering the prior card', () => {
  for (const token of ['entryOffset', 'target.offsetTop - state.searchScrollSnapshot.entryOffset', 'owner.scrollTop = state.searchScrollSnapshot.top']) assert.ok(source.includes(token), token);
  assert.ok(!source.includes("target.scrollIntoView({ block: 'center' })"));
});

test('utility pages retain the chat sidebar and render in the right work pane', () => {
  for (const pane of ['reminders', 'transcription']) {
    const html = renderChatFirstShell({ data: fixture, native: true, pane, workMode: true, workPanel: '<div>utility-content</div>' });
    assert.ok(html.includes('utility-content'));
    assert.ok(html.includes('class="chat-sidebar'));
    assert.ok(html.includes('aria-label="对话导航"'));
    assert.ok(html.includes('data-action="open-full-search"'));
    assert.ok(html.includes('utility-pane-main'));
    assert.ok(html.includes('utility-pane-panel'));
    for (const forbidden of ['utility-standalone', 'workspace-sidebar', 'aria-label="工作导航"']) assert.ok(!html.includes(forbidden), forbidden);
  }
});

test('header and sidebar menus both expose all eight mobile conversation actions for the target row', () => {
  for (const menuSource of ['header', 'sidebar']) {
    const rendered = renderChatFirstShell({ data: fixture, native: true, selectedConversationId: 'new', pane: 'chat', connection: {}, contextMenu: { id: 'old', revision: 3, title: '目标对话', source: menuSource } });
    const menu = rendered.slice(rendered.indexOf('<div class="chat-context-menu"'));
    for (const action of ['pin', 'unread', 'favorite', 'share', 'sync', 'find', 'archive', 'delete']) assert.ok(menu.includes(`data-action="context-menu-${action}"`), `${menuSource}: ${action}`);
    assert.ok(menu.includes('data-id="old"'));
    assert.ok(menu.includes('目标对话'));
    assert.ok(menu.includes(`data-menu-source="${menuSource}"`));
  }
});

test('header conversation menu ignores sidebar bounds and aligns to its trigger', () => {
  const options = { source: 'header', viewportWidth: 1280, viewportHeight: 800, sidebarRect: { left: 0, top: 0, right: 286, bottom: 800 }, menuWidth: 192, menuHeight: 380 };
  assert.deepEqual(resolveConversationMenuAnchor({ left: 1218, right: 1256, top: 32, bottom: 70 }, options), { x: 1064, y: 76 });
  assert.deepEqual(resolveConversationMenuAnchor({ left: 280, right: 318, top: 600, bottom: 638 }, { ...options, viewportWidth: 320 }), { x: 122, y: 214 });
});

test('missing public search evidence keeps saved text but offers regeneration instead of continuation', () => {
  for (const code of ['WEB_SEARCH_NO_SOURCES', 'WEB_SEARCH_NO_VERIFIED_SOURCES']) {
    const conversation = { id: `missing-${code}`, title: '来源核验', messages: [
      { id: 'question', role: 'user', blocks: [{ kind: 'TEXT', text: '问题' }] },
      { id: 'answer', role: 'assistant', delivery: 'FAILED', safeErrorCode: code, attemptId: 'attempt', blocks: [{ kind: 'TEXT', text: '保留的原回答' }] },
    ] };
    const rendered = renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [conversation] } }, native: true, selectedConversationId: conversation.id, pane: 'chat', connection: {} });
    const failure = rendered.match(/<div class="chat-runtime-state failed"[\s\S]*?<\/div>/)?.[0] || '';
    assert.match(rendered, /保留的原回答/);
    assert.match(failure, /<strong>联网搜索未完成<\/strong>/);
    assert.match(failure, />重新生成<\/button>/);
    assert.doesNotMatch(failure, /回答未完成|从断点继续/);
  }
});

test('ChatGPT import history omits the unknown amount but later local replies keep their cost status', () => {
  const history = {
    id: 'import-history', role: 'assistant', delivery: 'COMPLETE', importedAtEpochMs: 1762000000000,
    importedModel: 'gpt-6-pro', createdAt: '2025-11-01T14:13:20Z',
    blocks: [{ kind: 'TEXT', text: '历史导入正文' }],
  };
  const continued = { id: 'local-followup', parentId: history.id, role: 'assistant',
    delivery: 'COMPLETE', source: 'PROVIDER', attemptId: 'local-attempt',
    blocks: [{ kind: 'TEXT', text: '新生成的回答' }] };
  const render = (origin, first, followup) => {
    const conv = { id: 'import-footer', title: '历史聊天', importedFrom: origin,
      currentLeafId: followup.id, messages: [first, followup] };
    return renderChatFirstShell({ data: { ...fixture, exchange: { ...fixture.exchange, conversations: [conv] } },
      native: true, selectedConversationId: conv.id, pane: 'chat', connection: {} });
  };
  const article = (html, id) => html.match(new RegExp('<article[^>]*data-message-id="' + id + '"[\\s\\S]*?</article>'))?.[0];
  for (const origin of ['CHATGPT_ZIP', 'CHATGPT_EXPORT']) {
    const html = render(origin, history, continued);
    const old = article(html, history.id);
    assert.match(old, /<strong>gpt-6-pro<\/strong>/);
    assert.doesNotMatch(old, /金额未知|chat-message-metadata-cost-separator/);
    assert.match(article(html, continued.id), />金额未知<\/span>/);
    const paid = render(origin, history, { ...continued, chargeMicros: 120000, currencyCode: 'CNY' });
    assert.match(article(paid, continued.id), />¥0\.1200<\/span>/);
  }
  assert.match(article(render('CLAUDE_EXPORT', history, continued), history.id), />金额未知<\/span>/);
});
