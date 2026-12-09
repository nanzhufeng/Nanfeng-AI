import assert from 'node:assert/strict';
import test from 'node:test';
import { readFile } from 'node:fs/promises';

const root = new URL('../', import.meta.url);
const [shell, css] = await Promise.all([
  readFile(new URL('src/chat-shell.mjs', root), 'utf8'),
  readFile(new URL('src/chat-shell.css', root), 'utf8'),
]);

test('FB-P6-051 keeps new chat separate from the bottom search and settings group', () => {
  const footer = shell.slice(shell.indexOf('<footer class="chat-sidebar-footer">'), shell.indexOf('</footer>', shell.indexOf('<footer class="chat-sidebar-footer">')));
  assert.match(footer, /chat-sidebar-bottom-actions/);
  assert.match(footer, /data-action="new-chat" aria-label="新对话"[\s\S]*class="chat-sidebar-utilities" role="group"[\s\S]*data-action="open-full-search" aria-label="搜索"[\s\S]*data-action="show-settings" aria-label="设置"/);
  assert.match(css, /\.chat-sidebar-bottom-actions \{[^}]*justify-content: space-between/);
  assert.match(css, /\.chat-sidebar-utilities \{[^}]*border-radius: 999px;[^}]*background: var\(--foreground-surface\)/);
});

test('FB-P6-051 collapsed sidebar stacks the shared search/settings group under new chat', () => {
  for (const token of [
    'grid-template-columns: 72px 2px minmax(0, 1fr);',
    'flex-flow: column nowrap; justify-content: flex-end; gap: 10px; padding: 0;',
    'flex: 0 0 44px; width: 44px; min-width: 44px; min-height: 44px;',
    'border-radius: 50%;',
    '.chat-sidebar.rail-collapsed .chat-sidebar-utilities { flex: 0 0 auto; width: 44px; min-width: 44px; flex-direction: column; margin: 0; padding: 0; }',
  ]) assert.ok(css.includes(token), token);
});

test('FB-P6-051 collapsed brand icon is the only expand control', () => {
  assert.match(shell, /railCollapsed\s*\?\s*'<button class="chat-rail-toggle chat-rail-brand-toggle" data-action="toggle-rail" aria-label="展开导航栏" aria-expanded="false" title="展开导航栏"><img src="\.\/nanfeng-ai-icon\.png" alt=""><\/button>'/);
  assert.match(shell, /\$\{railCollapsed \? '' : `<button class="chat-rail-toggle" data-action="toggle-rail" aria-label="折叠导航栏"/);
  for (const token of ['.chat-sidebar.rail-collapsed .chat-brand { width: 100%; justify-content: center;', '.chat-sidebar.rail-collapsed .chat-rail-brand-toggle { width: 48px;', '.chat-sidebar.rail-collapsed .chat-rail-brand-toggle > img { width: 44px; height: 44px;']) assert.ok(css.includes(token), token);
});
