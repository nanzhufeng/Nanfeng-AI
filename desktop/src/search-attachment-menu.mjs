import { icon, icons } from './icon-source.mjs';
import { formatSearchTimestamp } from './desktop-search-page.mjs';

const escape = value => String(value ?? '').replace(/[&<>"']/g, char => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' })[char]);
export function attachmentMenuAnchor(element) {
  const rect = element?.getBoundingClientRect?.();
  return rect ? { x: rect.left + 12, y: rect.top + Math.min(rect.height, 64) } : { x: 24, y: 96 };
}
export function renderChatAttachmentMenu(item, anchor = {}) {
  const x = Number.isFinite(anchor.x) ? anchor.x : 24;
  const y = Number.isFinite(anchor.y) ? anchor.y : 96;
  return `<div class="scrim search-attachment-menu-backdrop"><section class="dialog search-attachment-menu chat-attachment-menu" style="--menu-x:${x}px;--menu-y:${y}px" role="dialog" aria-modal="true" aria-labelledby="attachment-actions-title"><header><h2 id="attachment-actions-title">${escape(item.displayName)}</h2><button data-action="close-dialog" aria-label="关闭">${icon(icons.close, '关闭')}</button></header><p>${escape(item.details)}</p><p>${escape(item.sentAt)}</p><div class="chat-attachment-menu-actions"><button data-action="chat-attachment-search">${icon(icons.search, '搜索定位')}<span>搜索定位</span></button><button data-action="chat-attachment-save">${icon(icons.download, '下载')}<span>下载</span></button><button data-action="chat-attachment-share">${icon(icons.share, '分享')}<span>分享</span></button></div></section></div>`;
}
export function renderSearchAttachmentMenu(hit, anchor = {}) {
  const x = Number.isFinite(anchor.x) ? anchor.x : 24;
  const y = Number.isFinite(anchor.y) ? anchor.y : 96;
  const entryId = escape(hit.entryId);
  const sources = hit.attachmentSourceCount > 1
    ? `<button data-action="show-search-attachment-sources">${icon(icons.externalLink, '查看来源')}<span>查看 ${Number(hit.attachmentSourceCount)} 处来源</span></button>`
    : `<button data-action="locate-search-attachment" data-entry-id="${entryId}">${icon(icons.externalLink, '快速定位')}<span>快速定位</span></button>`;
  const remove = !(hit.attachmentSourceCount > 1) && hit.messageId && hit.attachmentId
    ? `<button class="danger" data-action="ask-delete-search-attachment" data-entry-id="${entryId}">${icon(icons.trash, '删除')}<span>删除</span></button>` : '';
  return `<div class="scrim search-attachment-menu-backdrop"><section class="dialog search-attachment-menu" style="--menu-x:${x}px;--menu-y:${y}px" role="dialog" aria-modal="true" aria-labelledby="attachment-actions-title"><h2 id="attachment-actions-title">${escape(hit.displayName || '附件')}</h2>${sources}${remove}</section></div>`;
}

export function renderSearchAttachmentSources({ hit, items, loading, error, hasMore }, workspaces) {
  const workspaceNames = new Map(workspaces.map(item => [item.id, item.title]));
  const rows = items.map((item, index) => {
    const title = escape(item.title || item.displayName || '本地附件');
    const filename = item.displayName && item.displayName !== item.title ? item.displayName : '';
    const details = [filename, workspaceNames.get(item.workspaceId), item.sourceLabel, item.archived ? '已归档' : '', formatSearchTimestamp(item.timestamp)].filter(Boolean).join(' · ');
    const remove = item.messageId && item.attachmentId
      ? `<button class="icon-button search-attachment-source-delete" data-action="delete-search-attachment-source" data-source-index="${index}" aria-label="删除 ${title} 中的附件引用" title="删除此处引用">${icon(icons.trash, '删除此处引用')}</button>` : '';
    return `<div class="search-attachment-source-row"><button class="source-link-row" data-action="locate-search-attachment-source" data-source-index="${index}"><span><strong>${title}</strong><small>${escape(details)}</small></span>${icon(icons.chevronRight, '定位来源')}</button>${remove}</div>`;
  }).join('');
  const status = error ? `<p role="status">${escape(error)}</p>`
    : loading ? '<p role="status">正在读取本机来源…</p>'
      : !items.length ? '<p role="status">当前结果已变化，请重新搜索。</p>' : '';
  return `<div class="scrim"><section class="dialog source-links-dialog" role="dialog" aria-modal="true" aria-labelledby="search-attachment-sources-title"><h2 id="search-attachment-sources-title">附件来源</h2><p>${escape(hit.displayName || '本地附件')}</p><div class="source-links-list">${rows}${status}${(hasMore || error) && !loading ? '<button data-action="load-search-attachment-sources">继续读取来源</button>' : ''}</div><div class="dialog-actions"><button data-action="close-dialog">关闭</button></div></section></div>`;
}
