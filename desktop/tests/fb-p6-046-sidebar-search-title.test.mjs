import assert from 'node:assert/strict';
import test from 'node:test';
import { readFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const [shell, css, app] = await Promise.all([
  readFile(new URL('src/chat-shell.mjs', root), 'utf8'),
  readFile(new URL('src/chat-shell.css', root), 'utf8'),
  readFile(new URL('src/app.mjs', root), 'utf8'),
]);

test('sidebar opens full search from one accessible footer action', () => {
  const navigation = shell.slice(shell.indexOf('const chatNavigation'), shell.indexOf('return `', shell.indexOf('const chatNavigation')));
  const footer = navigation.slice(navigation.indexOf('<footer'));
  assert.match(footer, /data-action="open-full-search" aria-label="搜索"/);
  assert.equal([...navigation.matchAll(/data-action="open-full-search"/g)].length, 1);
  assert.doesNotMatch(navigation, /id="chat-search"/);
  assert.match(app, /if \(action === 'open-full-search'\).*openFullSearch\(\)/);
});

test('search drill-down groups return, keyword and hit progress in the conversation header', () => {
  const tools = shell.slice(shell.indexOf('const searchHeader'), shell.indexOf('const findBar'));
  for (const token of ['return-to-search', 'relocate-conversation-find', 'data-conversation-find-progress', 'conversation-find-previous', 'conversation-find-next']) {
    assert.ok(tools.includes(token), token);
  }
  const header = shell.slice(shell.indexOf('const header = `'), shell.indexOf('const workspacePageHeader'));
  assert.ok(header.includes('${searchHeader}'));
  assert.ok(header.includes("searchKeyword ? ' class=\"sr-only\"'"));
  assert.doesNotMatch(css, /\.chat-message\.find-(?:match|active)\s*\{/);
});

test('selecting a left-sidebar conversation exits search drill-down instead of preserving its return route', () => {
  const owner = app.slice(app.indexOf('Search-result drill-down owns'), app.indexOf('async function saveLocalMessage'));
  for (const token of [
    'target?.closest(\'.chat-sidebar\')',
    'state.searchPanel = false',
    'state.searchReturnActive = false',
    'state.searchLocatedArchivedConversationId = null',
    'state.searchAnchorMessageId = null',
    'state.searchAnchorAttachmentId = null',
  ]) assert.ok(owner.includes(token), token);
});

test('sidebar conversation titles stay on one clipped line while the row keeps its date and actions', () => {
  assert.match(css, /\.chat-history-select \{[^}]*white-space: nowrap;/);
  assert.match(css, /\.chat-history-select \.chat-history-title-line \{[^}]*align-items: center;[^}]*overflow: hidden;/);
  assert.match(css, /\.chat-history-select \.chat-history-title \{[^}]*overflow: hidden;[^}]*text-overflow: ellipsis;[^}]*white-space: nowrap;/);
  assert.doesNotMatch(css, /\.chat-history-select \.chat-history-title \{[^}]*white-space: normal;/);
});
