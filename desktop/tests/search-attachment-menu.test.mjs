import test from 'node:test';
import assert from 'node:assert/strict';
import { renderSearchAttachmentMenu, renderChatAttachmentMenu, attachmentMenuAnchor } from '../src/search-attachment-menu.mjs';
test('anchor comes from the actual attachment, including when no pointer coordinates exist', () => {
  assert.deepEqual(attachmentMenuAnchor({ getBoundingClientRect: () => ({left:800,top:240,height:180}) }), { x:812, y:304 });
});
test('main conversation menu exposes search, save and share with real metadata', () => {
  const html = renderChatAttachmentMenu({displayName:'sample.mp4',details:'视频 · 5:50 · 11.9 MB',sentAt:'发送于 8月24日 21:18'}, {x:800,y:300});
  for (const action of ['chat-attachment-search','chat-attachment-save','chat-attachment-share']) assert.match(html, new RegExp(action));
  assert.match(html, /5:50/);
  assert.doesNotMatch(html, /undefined/);
});
test('attachment menu follows the reference: filename and two actions at the pointer', () => {
  const html = renderSearchAttachmentMenu({ entryId: 'entry1', messageId: 'message1', attachmentId: 'attachment1', displayName: '<video>.mp4', mimeType: 'video/mp4', byteCount: 300 }, { x: 415, y: 288 });
  assert.match(html, /--menu-x:415px;--menu-y:288px/);
  assert.match(html, /&lt;video&gt;.mp4/);
  assert.equal((html.match(/<button/g) || []).length, 2);
  assert.match(html, /快速定位/);
  assert.match(html, /ask-delete-search-attachment/);
  assert.doesNotMatch(html, /undefined|附件操作|video\/mp4|打开预览|KiB/);
});
test('a transcription source can be located without offering a conversation attachment deletion', () => {
  const html = renderSearchAttachmentMenu({
    entryId: 'task1:source', conversationId: 'transcription-task:task1', messageId: null,
    attachmentId: 'attachment1', displayName: 'document.png',
  });
  assert.match(html, /locate-search-attachment/);
  assert.doesNotMatch(html, /ask-delete-search-attachment/);
});

test('a grouped attachment opens its sources before a specific reference can be located or deleted', () => {
  const html = renderSearchAttachmentMenu({
    entryId: 'reference1', messageId: 'message1', attachmentId: 'asset1',
    displayName: 'document.png', attachmentSourceCount: 3,
  });
  assert.match(html, /show-search-attachment-sources/);
  assert.match(html, /3 处来源/);
  assert.doesNotMatch(html, /(?:locate|ask-delete)-search-attachment/);
});
