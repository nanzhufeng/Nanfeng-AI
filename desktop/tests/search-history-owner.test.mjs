import assert from 'node:assert/strict';
import test from 'node:test';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';

const source = readFileSync(new URL('../src/app.mjs', import.meta.url), 'utf8');
const historyOwner = source.slice(source.indexOf('let searchHistoryQueue'), source.indexOf('async function runFullSearch('));
const advance = () => new Promise(setImmediate);

function harness() {
  const owner = { current: { summary: { id: 'chat-workspace' } }, searchPanel: true,
    searchHistoryOpen: true, searchHistory: ['older'], chatSearch: 'current query' };
  const pending = [];
  const paints = [];
  const context = vm.createContext({
    state: owner, native: true, document: { activeElement: null },
    invoke: (command, args) => new Promise(resolve => pending.push({ command, args, resolve })),
    bestSearchHistoryMatch: (query, rows) => rows.includes(query) ? query : null,
    render: () => paints.push([...owner.searchHistory]),
    focusSearchAfterHistoryClear: () => paints.push([...owner.searchHistory]),
  });
  vm.runInContext(historyOwner, context);
  return { context, owner, pending, paints, history: (...args) => context.updateFullSearchHistory(...args) };
}

test('recent search reads cannot overwrite a later save or restore entries after clear', async () => {
  const h = harness();
  h.history('read');
  await advance();
  h.history('record', 'current query');
  h.history('clear');
  const read = h.pending.shift();
  assert.equal(read.command, 'read_desktop_local_search_history');
  read.resolve(['older']);
  await advance();
  assert.deepEqual(h.paints, []);
  const save = h.pending.shift();
  assert.equal(save.command, 'record_desktop_local_search_history');
  assert.equal(save.args.query, 'current query');
  save.resolve(['current query', 'older']);
  await advance();
  assert.deepEqual(h.paints, []);
  const clear = h.pending.shift();
  assert.equal(clear.command, 'clear_desktop_local_search_history');
  clear.resolve();
  await advance();
  assert.deepEqual(h.paints, [[]]);
  assert.equal(h.owner.searchHistoryStatus, '');
});

test('a late history reply does not paint in a different workspace', async () => {
  const h = harness();
  h.history('read');
  await advance();
  h.owner.current = { summary: { id: 'new-workspace' } };
  h.history('read');
  h.pending.shift().resolve(['old workspace query']);
  await advance();
  assert.deepEqual(h.paints, []);
  const current = h.pending.shift();
  assert.equal(current.args.workspaceId, 'new-workspace');
  current.resolve(['new workspace query']);
  await advance();
  assert.deepEqual(h.paints, [['new workspace query']]);
});

test('deleting one search projects the remaining rows without submitting a new query', async () => {
  const h = harness();
  h.owner.searchHistoryWorkspaceId = h.owner.current.summary.id;
  h.owner.searchHistory = ['current query', 'other query'];
  h.history('delete', 'current query');
  await advance();
  const deletion = h.pending.shift();
  assert.equal(deletion.command, 'delete_desktop_local_search_history_entry');
  assert.equal(deletion.args.workspaceId, 'chat-workspace');
  assert.equal(deletion.args.query, 'current query');
  deletion.resolve(['other query']);
  await advance();
  assert.deepEqual(h.paints, [['other query']]);
  assert.equal(h.owner.chatSearch, 'current query');
  assert.equal(h.owner.searchHistoryOpen, true);
  assert.deepEqual(h.pending, []);
});

test('the desktop search capability permits recording history, cancellation and index repair', () => {
  const permissions = readFileSync(new URL('../src-tauri/permissions/default.toml', import.meta.url), 'utf8');
  const capability = JSON.parse(readFileSync(new URL('../src-tauri/capabilities/default.json', import.meta.url), 'utf8'));
  const searchPermission = permissions.split('[[permission]]').find(block => block.includes('identifier = "allow-search-desktop-local-index"'));
  assert.ok(capability.permissions.includes('allow-search-desktop-local-index'));
  for (const command of ['record_desktop_local_search_history', 'cancel_desktop_local_search', 'repair_desktop_local_search_index_if_stale']) {
    assert.ok(searchPermission.includes(`"${command}"`), `${command} must be allowed in the production renderer`);
  }
});

test('an explicit submit saves the committed term independently of the result request', async () => {
  const submitOwner = source.slice(source.indexOf('async function submitLocalSearch('), source.indexOf('function fullSearchHit('));
  const state = { chatSearch: '  中文搜索  ', searchHistoryOpen: true };
  const calls = [];
  const context = vm.createContext({
    state, composingFullSearchInput: null, app: { querySelector: () => null },
    updateFullSearchHistory: (...args) => calls.push(args),
    runFullSearch: () => calls.push(['results']),
  });
  vm.runInContext(submitOwner, context);
  await context.submitLocalSearch();
  assert.equal(state.searchSubmittedQuery, '中文搜索');
  assert.deepEqual(calls, [['record', '中文搜索'], ['results']]);
  context.composingFullSearchInput = { isConnected: true };
  await context.submitLocalSearch();
  assert.equal(calls.length, 2);
});
