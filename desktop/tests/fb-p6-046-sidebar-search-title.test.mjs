import assert from 'node:assert/strict';
import test from 'node:test';
import { readFile } from 'node:fs/promises';
import { renderChatFirstShell } from '../src/chat-shell.mjs';

const root = new URL('../', import.meta.url);
const [shell, css, app] = await Promise.all([
  readFile(new URL('src/chat-shell.mjs', root), 'utf8'),
  readFile(new URL('src/chat-shell.css', root), 'utf8'),
  readFile(new URL('src/app.mjs', root), 'utf8'),
]);

test('sidebar has one accessible footer search button and the search page handles text input', () => {
  const navigation = shell.slice(shell.indexOf('const chatNavigation'), shell.indexOf('return `', shell.indexOf('const chatNavigation')));
  assert.equal((navigation.match(/data-action="open-full-search"/g) || []).length, 1);
  assert.match(navigation, /<footer class="chat-sidebar-footer">[\s\S]*data-action="open-full-search" aria-label="搜索"/);
  assert.doesNotMatch(navigation, /<input[^>]*type="search"/);
  assert.match(app, /action === 'open-full-search'\) \{ event\.preventDefault\(\); openFullSearch\(\); return; \}/);
});

test('search drill-down shows the keyword next to its return in the title slot', () => {
  const conversation = { id: 'chat-result', title: '对话原标题', revision: 1, messages: [] };
  const header = extra => renderChatFirstShell({
    data: { summary: { id: 'workspace-search' },
      exchange: { conversations: [conversation], projects: [], knowledge: [], memory: [], relations: [] } },
    native: true, pane: 'chat', selectedConversationId: conversation.id, composerDraft: '', connection: {}, ...extra,
  }).match(/<header class="chat-main-header[^"]*">([\s\S]*?)<\/header>/)?.[1];
  const ordinary = header();
  assert.match(ordinary, /<div class="chat-title"><h1>对话原标题<\/h1>/);
  assert.doesNotMatch(ordinary, /return-to-search/);

  const searchSelectedHit = { workspaceId: 'workspace-search', conversationId: conversation.id, query: '原<标题' };
  const located = header({ searchReturnActive: true, searchSelectedHit });
  assert.match(located, /<div class="chat-title chat-title-search">\s*<button[^>]*data-action="return-to-search"/);
  assert.equal((located.match(/data-action="return-to-search"/g) || []).length, 1);
  assert.match(located, /<h1[^>]*class="sr-only"[^>]*>对话原标题<\/h1>/);
  assert.doesNotMatch(located, /<h1>对话原标题<\/h1>/);
  assert.match(located, /<button type="button" class="chat-search-keyword" data-action="jump-to-search-keyword" aria-label="定位关键词：原&lt;标题"[^>]*>原&lt;标题<\/button>/);
  assert.doesNotMatch(header({ searchReturnActive: true, searchSelectedHit: { ...searchSelectedHit, workspaceId: 'elsewhere' } }), /chat-search-keyword/);

  const editing = header({ searchReturnActive: true, inlineRename: { id: conversation.id, surface: 'header', draft: '改名' } });
  assert.match(editing, /<h1><[^>]+class="chat-inline-title-editor"/);
  assert.match(editing, /data-action="return-to-search"/);
});

test('selecting a left-sidebar conversation exits search drill-down instead of preserving its return route', () => {
  const owner = app.slice(app.indexOf('Search-result drill-down owns'), app.indexOf('async function saveLocalMessage'));
  for (const token of [
    'target?.closest(\'.chat-sidebar\')',
    'state.searchPanel = false',
    'state.searchReturnActive = false',
    'state.searchLocatedArchivedConversationId = null',
    'state.searchSelectedHit = null',
  ]) assert.ok(owner.includes(token), token);
});

test('sidebar conversation titles stay on one clipped line while the row keeps its date and actions', () => {
  assert.match(css, /\.chat-history-select \{[^}]*white-space: nowrap;/);
  assert.match(css, /\.chat-history-select \.chat-history-title-line \{[^}]*align-items: center;[^}]*overflow: hidden;/);
  assert.match(css, /\.chat-history-select \.chat-history-title \{[^}]*overflow: hidden;[^}]*text-overflow: ellipsis;[^}]*white-space: nowrap;/);
  assert.doesNotMatch(css, /\.chat-history-select \.chat-history-title \{[^}]*white-space: normal;/);
});
