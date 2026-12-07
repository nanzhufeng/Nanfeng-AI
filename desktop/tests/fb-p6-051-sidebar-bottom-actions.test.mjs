import assert from 'node:assert/strict';
import test from 'node:test';
import { readFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const [shell, css] = await Promise.all([
  readFile(new URL('src/chat-shell.mjs', root), 'utf8'),
  readFile(new URL('src/chat-shell.css', root), 'utf8'),
]);

test('expanded sidebar uses one 120px width for new chat and search/settings', () => {
  const footer = shell.slice(shell.indexOf('<footer class="chat-sidebar-footer">'), shell.indexOf('</footer>', shell.indexOf('<footer class="chat-sidebar-footer">')));
  assert.match(footer, /data-action="new-chat" aria-label="新对话"/);
  assert.match(footer, /class="chat-sidebar-utilities" role="group"[\s\S]*data-action="open-full-search"[\s\S]*data-action="show-settings"/);
  assert.match(css, /\.chat-sidebar-bottom-actions \{ --chat-sidebar-action-width: 120px;/);
  assert.match(css, /\.chat-sidebar-bottom-actions \.chat-sidebar-function\[data-action="new-chat"\] \{[^}]*width: var\(--chat-sidebar-action-width\);/);
  assert.match(css, /\.chat-sidebar-utilities \{[^}]*width: var\(--chat-sidebar-action-width\);/);
});

test('collapsed sidebar keeps independent circular actions that fit the rail', () => {
  assert.match(css, /\.chat-sidebar\.rail-collapsed \.chat-sidebar-utilities \{[^}]*flex-direction: column;/);
  assert.match(css, /\.chat-sidebar\.rail-collapsed \.chat-sidebar-utilities > button \{ width: 44px;/);
});

test('FB-P6-051 collapsed brand icon is the only expand control', () => {
  assert.match(shell, /railCollapsed\s*\?\s*'<button class="chat-rail-toggle chat-rail-brand-toggle" data-action="toggle-rail" aria-label="展开导航栏" aria-expanded="false" title="展开导航栏"><img src="\.\/nanfeng-ai-icon\.png" alt=""><\/button>'/);
  assert.match(shell, /\$\{railCollapsed \? '' : `<button class="chat-rail-toggle" data-action="toggle-rail" aria-label="折叠导航栏"/);
  for (const token of ['.chat-sidebar.rail-collapsed .chat-brand { width: 100%; justify-content: center;', '.chat-sidebar.rail-collapsed .chat-rail-brand-toggle { width: 48px;', '.chat-sidebar.rail-collapsed .chat-rail-brand-toggle > img { width: 44px; height: 44px;']) assert.ok(css.includes(token), token);
});
