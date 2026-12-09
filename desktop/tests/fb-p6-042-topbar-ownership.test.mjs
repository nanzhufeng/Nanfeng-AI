import assert from 'node:assert/strict';
import test from 'node:test';
import { renderChatFirstShell } from '../src/chat-shell.mjs';

test('FB-P6-042 keeps Desktop Settings exclusively in the sidebar while the header keeps mode and temporary actions', () => {
  const html = renderChatFirstShell({ runtimeInfo: { platform: 'macos' }, pane: 'chat' });
  const header = html.match(/<header class="chat-main-header">[\s\S]*?<\/header>/)?.[0];
  const sidebar = html.match(/<aside class="chat-sidebar[^\"]*"[\s\S]*?<\/aside>/)?.[0];
  assert.match(header, /data-action="show-chat"/);
  assert.match(header, /data-action="show-work"/);
  assert.match(header, /data-action="toggle-temporary-chat"/);
  assert.doesNotMatch(header, /data-action="show-settings"/);
  assert.match(sidebar, /data-action="show-settings"/);
});
