function escapeAttributeValue(value) {
  const source = String(value ?? '');
  if (globalThis.CSS?.escape) return globalThis.CSS.escape(source);
  return source.replace(/[^A-Za-z0-9_-]/g, char => `\\${char.codePointAt(0).toString(16)} `);
}

export function searchPhrasePattern(query) {
  const needle = String(query || '').trim();
  if (!needle) return '';
  const literalPattern = text => text.split(/\s+/)
    .map(part => part.replace(/[.*+?^$(){}|[\]\\]/g, '\\$&')).join('\\s+');
  return [...new Set([needle, needle.toLowerCase()])].map(literalPattern).join('|');
}

export function resolveSearchPageButton(root, { entryId, workspaceId } = {}) {
  if (!entryId || !workspaceId) return null;
  const entry = escapeAttributeValue(entryId);
  const workspace = escapeAttributeValue(workspaceId);
  return root.querySelector?.(
    `[data-search-scroll-owner] button[data-entry-id="${entry}"][data-workspace-id="${workspace}"], [data-search-scroll-owner] [data-thumbnail-workspace-id="${workspace}"] > button[data-entry-id="${entry}"]`,
  ) || null;
}

function searchTextWalk(root) {
  const documentRoot = root.ownerDocument;
  const filters = documentRoot.defaultView.NodeFilter;
  return documentRoot.createTreeWalker(root, filters.SHOW_ELEMENT | filters.SHOW_TEXT, {
    acceptNode(node) {
      if (node.nodeType === 3) return filters.FILTER_ACCEPT;
      if (node.matches('button,summary,[aria-hidden="true"],[hidden],details:not([open])')) return filters.FILTER_REJECT;
      return node.matches('br') ? filters.FILTER_ACCEPT : filters.FILTER_SKIP;
    },
  });
}

// Keep text offsets stable when the selected match is wrapped and then restored.
export function* searchPhraseMatches(root, query) {
  const pattern = searchPhrasePattern(query);
  if (!root || !pattern) return;
  const blockSelector = 'p,div,li,td,th,blockquote,figcaption,pre,h1,h2,h3,h4,h5,h6';
  const walk = searchTextWalk(root);
  const pieces = [], offsets = [];
  let block = null, offset = 0;
  for (let node = walk.nextNode(); node; node = walk.nextNode()) {
    if (node.nodeType !== 3) {
      pieces.push(' ');
      offset += 1;
      continue;
    }
    const nextBlock = node.parentElement?.closest(blockSelector);
    if (block && nextBlock !== block) {
      pieces.push(' ');
      offset += 1;
    }
    block = nextBlock;
    const text = node.data;
    offsets.push({ node, from: offset, to: offset + text.length });
    pieces.push(text);
    offset += text.length;
  }
  let pieceIndex = 0;
  for (const match of pieces.join('').matchAll(new RegExp(pattern, 'giu'))) {
    const start = match.index;
    const end = start + match[0].length;
    while (offsets[pieceIndex]?.to <= start) pieceIndex += 1;
    const first = offsets[pieceIndex];
    while (offsets[pieceIndex]?.to < end) pieceIndex += 1;
    const last = offsets[pieceIndex];
    if (!first || !last || first.from > start || last.from >= end) continue;
    yield { startNode: first.node, startOffset: start - first.from, endNode: last.node, endOffset: end - last.from };
  }
}

export function searchPhraseRange({ startNode, startOffset, endNode, endOffset }) {
  const range = startNode.ownerDocument.createRange();
  range.setStart(startNode, startOffset);
  range.setEnd(endNode, endOffset);
  return range;
}

export function findSearchPhraseRange(root, query) {
  const { value } = searchPhraseMatches(root, query).next();
  return value ? searchPhraseRange(value) : null;
}

export function collectConversationSearchPositions(scroll, hit, { message: originMessage, target } = {}) {
  const positions = [];
  if (!hit.messageId) positions.push({ messageId: null, occurrence: null, anchor: null });
  let originIndex = 0;
  for (const message of scroll.querySelectorAll('.chat-thread .chat-message[data-message-id]')) {
    const messageId = message.dataset.messageId;
    const isOrigin = message === originMessage;
    if (isOrigin) {
      originIndex = positions.length;
      if (hit.attachmentId) positions.push({ messageId, occurrence: null, anchor: target });
    }
    const body = message.querySelector('.chat-message-body');
    let occurrence = 0;
    for (const match of searchPhraseMatches(body, hit.query)) {
      if (!searchPhraseRange(match).getClientRects().length) continue;
      positions.push({ messageId, occurrence: occurrence++, anchor: message, match });
    }
    if (isOrigin && !hit.attachmentId && !occurrence) {
      positions.push({ messageId, occurrence: null, anchor: target });
    }
  }
  return { positions, originIndex };
}

// Wrap just the matching text slices so the normal inline CSS works in WebView2.
// Keep the original nodes for removal and never move the surrounding formatting.
export function markSearchPhrase(range) {
  const { startContainer, startOffset, endContainer, endOffset, commonAncestorContainer } = range;
  const walk = searchTextWalk(commonAncestorContainer);
  const slices = [];
  for (let node = commonAncestorContainer; node; node = walk.nextNode()) {
    if (node.nodeType !== 3 || !range.intersectsNode(node)) continue;
    const start = node === startContainer ? startOffset : 0;
    const end = node === endContainer ? endOffset : node.length;
    if (end > start) slices.push({ node, start, end });
  }
  if (!slices.length) return null;
  const documentRoot = commonAncestorContainer.ownerDocument;
  const wrapped = slices.map(({ node, start, end }) => {
    const suffix = end < node.length ? node.splitText(end) : null;
    const matched = start > 0 ? node.splitText(start) : node;
    const mark = documentRoot.createElement('span');
    mark.className = 'chat-conversation-search-match';
    matched.replaceWith(mark);
    mark.append(matched);
    return { mark, node, matched, suffix };
  });
  const marks = wrapped.map(item => item.mark);
  const paintedRange = documentRoot.createRange();
  paintedRange.setStartBefore(marks[0]);
  paintedRange.setEndAfter(marks.at(-1));
  return {
    marks,
    range: paintedRange,
    clear() {
      for (const { mark, node, matched, suffix } of wrapped) {
        if (!mark.parentNode) continue;
        mark.replaceWith(matched);
        if (suffix && matched.nextSibling === suffix) {
          matched.appendData(suffix.data);
          suffix.remove();
        }
        if (node !== matched && node.nextSibling === matched) {
          node.appendData(matched.data);
          matched.remove();
        }
      }
    },
  };
}

/**
 * Search results carry an exact message ID and, for media/files, attachment ID. Keep the
 * attachment lookup scoped to its message so identical attachment IDs cannot select another
 * rendered surface. The attachment is preferred; message-level text and title hits fall back to
 * their message container.
 */
export function resolveSearchResultAnchor(documentRoot, { conversationId, messageId, attachmentId } = {}) {
  const safeMessageId = String(messageId || '');
  if (!documentRoot || !safeMessageId) return { message: null, attachment: null, target: null };
  const scope = conversationId
    ? documentRoot.querySelector?.(`.chat-scroll[data-conversation-id="${escapeAttributeValue(conversationId)}"]`)
    : documentRoot;
  const message = scope?.querySelector?.(`.chat-message[data-message-id="${escapeAttributeValue(safeMessageId)}"]`) || null;
  if (!message) return { message: null, attachment: null, target: null };
  const safeAttachmentId = String(attachmentId || '');
  const attachment = safeAttachmentId
    ? message.querySelector?.(`[data-attachment-id="${escapeAttributeValue(safeAttachmentId)}"]`) || null
    : null;
  return { message, attachment, target: attachment || message };
}
