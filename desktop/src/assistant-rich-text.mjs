import { renderAssistantChart } from './assistant-chart.mjs';
import { expandDilTree, readDilBrace } from './assistant-dil.mjs';

const blockNames = new Set(['box', 'card', 'row', 'grid', 'grid-item', 'title', 'text', 'caption',
  'badge', 'divider', 'list', 'list-item', 'table', 'table-row', 'table-cell', 'chart', 'svg', 'col',
  'mapwidgetv2', 'writingblock', 'codeblock', 'radio-group']);
const inlineNames = new Set(['cite', 'filecite', 'memorycite', 'link', 'icon', 'button', 'entity', 'asyncimage',
  'asyncimagegroup', 'favicon', 'label', 'slider', 'segmented-control', 'messagereaction', 'radio', 'checkbox', 'spacer']);
const inlineLayout = new Set(['text', 'title', 'badge']);
const layoutWrappers = new Set(['box', 'card', 'row', 'col', 'grid', 'grid-item']);
const rawBodyNames = new Set(['codeblock', 'writingblock']);
const svgInlineAttributes = new Set(['viewBox', 'fill', 'stroke', 'd', 'points', 'text-anchor']);
const svgNames = new Set(['svg', 'g', 'rect', 'path', 'circle', 'line', 'polyline', 'polygon', 'text', 'title', 'defs', 'marker', 'ellipse', 'tspan']);
const nameAt = /<(\/?)([A-Za-z][\w-]*)(?=[\s/>])/y;
const attributeAt = /\s+([A-Za-z][\w-]*)\s*(=)?/y;
const tagEndAt = /\s*(\/?)>/y;
const referenceId = /^turn[\w.-]{1,127}$/;
const numeric = /^-?(?:\d+(?:\.\d*)?|\.\d+)(?:e[+-]?\d+)?$/i;
const rgb = /^rgba?\(\s*\d{1,3}\s*,\s*\d{1,3}\s*,\s*\d{1,3}(?:\s*,\s*(?:0?(?:\.\d+)?|1(?:\.0+)?))?\s*\)$/i;
const color = value => typeof value === 'string' && (/^#(?:[0-9a-f]{3,4}|[0-9a-f]{6}|[0-9a-f]{8})$/i.test(value) || rgb.test(value)
  || /^(?:none|currentColor|transparent|black|white|gray|grey)$/i.test(value)) ? value : '';

function cardTint(value) {
  if (typeof value !== 'string') return '';
  if (rgb.test(value)) {
    const [r, g, b, alpha = 0.12] = value.match(/\d*\.?\d+/g).map(Number);
    return 'rgba(' + [r, g, b, Math.min(alpha, 0.09)].join(',') + ')';
  }
  if (!value.startsWith('#') || !color(value)) return '';
  const hex = value.slice(1);
  const bytes = hex.length <= 4 ? [...hex.slice(0, 3)].map(digit => digit.repeat(2)) : hex.match(/../g).slice(0, 3);
  return 'rgba(' + bytes.map(byte => parseInt(byte, 16)).join(',') + ',0.08)';
}

function attributeValue(source, start, limit) {
  const opener = source[start];
  if (opener !== '"' && opener !== "'" && opener !== '{') {
    const bare = /^[A-Za-z\d_#.-]+(?=[\s/>])/.exec(source.slice(start, Math.min(limit, start + 128)));
    return bare ? { value: bare[0], end: start + bare[0].length } : null;
  }
  let quote = opener === '{' ? '' : opener;
  let depth = opener === '{' ? 1 : 0;
  for (let i = start + 1; i < limit; i += 1) {
    const char = source[i];
    if (quote) {
      if (char === '\\') i += 1;
      else if (char === quote) {
        if (!depth) return { value: source.slice(start + 1, i), end: i + 1 };
        quote = '';
      }
    } else if (char === '"' || char === "'" || char === '\x60') quote = char;
    else if (char === '{') depth += 1;
    else if (char === '}' && --depth === 0) return { value: source.slice(start + 1, i).trim(), end: i + 1 };
  }
  return null;
}

function readTag(source, start, limit) {
  nameAt.lastIndex = start;
  const tag = nameAt.exec(source);
  if (!tag) return null;
  const name = tag[2].toLowerCase();
  const attributes = Object.create(null);
  const expressions = [];
  let cursor = nameAt.lastIndex;
  while (cursor < limit) {
    tagEndAt.lastIndex = cursor;
    const end = tagEndAt.exec(source);
    if (end && tagEndAt.lastIndex <= limit) return { name, attributes, expressions, closing: Boolean(tag[1]), single: Boolean(end[1]), end: tagEndAt.lastIndex };
    if (tag[1]) return null;
    attributeAt.lastIndex = cursor;
    const attr = attributeAt.exec(source);
    if (!attr) return null;
    const key = attr[1];
    if (!attr[2]) {
      cursor += attr[0].trimEnd().length;
      attributes[key] = true;
      continue;
    }
    cursor = attributeAt.lastIndex;
    while (cursor < limit && /\s/.test(source[cursor])) cursor += 1;
    const value = attributeValue(source, cursor, limit);
    if (!value) return null;
    if (source[cursor] === '{') expressions.push(key);
    attributes[key] = value.value;
    cursor = value.end;
  }
  return null;
}

const richStart = /^[ \t]*<([a-z][\w-]*)(?=[\s/>])/i;
export function startsAssistantRichBlock(line) {
  const name = richStart.exec(line)?.[1].toLowerCase();
  return blockNames.has(name);
}

function readRawBody(node, source, limit) {
  const closing = '</' + node.name + '>';
  const end = source.slice(node.end, limit).toLowerCase().indexOf(closing);
  if (end < 0) return false;
  node.children.push(source.slice(node.end, node.end + end));
  node.end += end + closing.length;
  return true;
}

// This parser reads an allowlisted provider subtree without executing HTML or JSX.
function readTree(source, start, limit) {
  const root = readTag(source, start, limit);
  if (!root || root.closing || !(blockNames.has(root.name) || inlineNames.has(root.name))) return null;
  root.children = [];
  if (root.single) return root;
  if (rawBodyNames.has(root.name)) return readRawBody(root, source, limit) ? root : null;
  const stack = [root];
  let cursor = root.end;
  let segment = cursor;
  let tagBudget = 4096;
  while (cursor < limit && tagBudget > 0) {
    const char = source[cursor];
    if (char === '\\') { cursor += 2; continue; }
    if (char === '{' && '#/:'.includes(source[cursor + 1] ?? ' ')) {
      const expression = readDilBrace(source, cursor, Math.min(limit, cursor + 8192));
      if (expression) { cursor = expression.end; continue; }
    }
    if (char === '\x60') {
      const opening = /^\x60+/.exec(source.slice(cursor, limit))[0];
      const end = source.indexOf(opening, cursor + opening.length);
      if (end >= 0 && end < limit && source[end - 1] !== opening[0] && source[end + opening.length] !== opening[0]) {
        cursor = end + opening.length;
        continue;
      }
      cursor += opening.length;
      continue;
    }
    if (char !== '<') { cursor += 1; continue; }
    const node = readTag(source, cursor, limit);
    if (!node) { cursor += 1; continue; }
    tagBudget -= 1;
    const parent = stack.at(-1);
    const insideSvg = stack.some(item => item.name === 'svg');
    const recognized = insideSvg ? svgNames.has(node.name) : blockNames.has(node.name) || inlineNames.has(node.name);
    if (!recognized) {
      if (insideSvg) return null;
      cursor = node.end;
      continue;
    }
    if (cursor > segment) parent.children.push(source.slice(segment, cursor));
    cursor = node.end;
    segment = cursor;
    if (node.closing) {
      if (parent.name !== node.name) return null;
      parent.end = cursor;
      stack.pop();
      if (!stack.length) {
        if (root.name === 'table' && !root.children.some(child => typeof child === 'string'
          ? child.includes('{#each ') : child.name === 'table-row')) return null;
        return root;
      }
    } else {
      node.children = [];
      parent.children.push(node);
      if (!node.single) {
        if (rawBodyNames.has(node.name)) {
          if (!readRawBody(node, source, limit)) return null;
          cursor = node.end;
          segment = cursor;
        } else {
          if (stack.length >= 32) return null;
          stack.push(node);
        }
      }
    }
  }
  return null;
}

function citeIds(attributes) {
  if (referenceId.test(attributes.ref || '')) return [attributes.ref];
  if (typeof attributes.refs !== 'string') return [];
  try {
    const ids = JSON.parse(attributes.refs);
    if (Array.isArray(ids)) return [...new Set(ids.filter(id => typeof id === 'string' && referenceId.test(id)))];
  } catch { /* Malformed syntax falls back to literal text. */ }
  return [];
}

function renderCitation(ids, references, label, citeControl) {
  return ids.map(id => {
    if (!references.has(id)) references.set(id, references.size + 1);
    const number = label + ' ' + references.get(id);
    return citeControl([id], number)
      ?? '<span class="chat-rich-cite" title="原对话未提供可打开的来源地址">' + number + '</span>';
  }).join('');
}

const inlineTagAt = new RegExp('<(?:' + [...inlineNames, ...inlineLayout].join('|') + ')(?=[\\s/>])', 'ig');
// A stopped export can end in the middle of a FileCite component.
const incompleteFileCite = /^<filecite\s+ref\s*=\s*["'](turn[\w.-]{1,127})["'](?:\s+line_range_(?:start|end)\s*=\s*\{\d+\})*\s*$/i;

export function replaceAssistantRichInline(source, render, token) {
  let cursor = 0;
  let output = '';
  while (cursor < source.length) {
    inlineTagAt.lastIndex = cursor;
    const match = inlineTagAt.exec(source);
    if (!match) break;
    const start = match.index;
    const slashes = /\\+$/.exec(source.slice(cursor, start));
    const escaped = slashes?.[0].length % 2;
    let root = escaped ? null : readTree(source, start, Math.min(source.length, start + 16384));
    if (!root && !escaped && match[0].toLowerCase() === '<filecite') {
      const unfinished = incompleteFileCite.exec(source.slice(start));
      if (unfinished) root = { name: 'filecite', attributes: { ref: unfinished[1] }, single: true, children: [], end: source.length };
    }
    if (!root) {
      output += source.slice(cursor, start + match[0].length);
      cursor = start + match[0].length;
      continue;
    }
    output += source.slice(cursor, start) + token(render(root, source.slice(start, root.end), true));
    cursor = root.end;
  }
  return output + source.slice(cursor);
}

export function readAssistantRichBlock(source, start, lineEnd, dilScope = null) {
  const opening = /^[ \t]*/.exec(source.slice(start, lineEnd))[0];
  const from = start + opening.length;
  const limit = Math.min(source.length, from + 65536);
  const root = readTree(source, from, limit);
  if (root) {
    const raw = source.slice(from, root.end);
    const dynamic = /\{[#/:](?:each|if|else|await|key)\b/.test(raw)
      || (dilScope && root.name === 'card');
    if (!dynamic) return { root, raw };
    const expanded = expandDilTree(root, dilScope ?? new Map());
    return expanded ? { root: expanded, raw } : { root, raw, unsupportedDil: true };
  }
  const openingTag = readTag(source, from, lineEnd);
  // A standalone unfinished layout wrapper cannot swallow the remaining prose.
  if (openingTag && !openingTag.closing && layoutWrappers.has(openingTag.name)
      && Object.keys(openingTag.attributes).length && !source.slice(openingTag.end, lineEnd).trim()) {
    return { root: { ...openingTag, omittedWrapper: true } };
  }
  return null;
}

function jsonValue(value) {
  if (typeof value !== 'string') return undefined;
  try { return JSON.parse(value); } catch { return undefined; }
}

const isRecord = value => value !== null && typeof value === 'object' && !Array.isArray(value);
const readableValue = value => typeof value === 'string' || typeof value === 'number' && Number.isFinite(value) ? String(value) : '';

function contentChildren(children) {
  return children.filter(child => typeof child !== 'string' || child.trim());
}

function progressTrack(node) {
  const children = contentChildren(node.children);
  const standalone = !children.length;
  const bar = standalone ? node : children.length === 1 ? children[0] : null;
  if (bar?.name !== 'box' || contentChildren(bar.children).length || !node.attributes.background || !bar.attributes.background) return '';
  const width = /^(\d{1,3}(?:\.\d+)?)%$/.exec(bar.attributes.width || '');
  const height = /^(\d+(?:\.\d+)?)(?:px)?$/.exec(String(node.attributes.height || bar.attributes.height || ''));
  if (!width || !height || Number(width[1]) > 100 || Number(height[1]) <= 0 || Number(height[1]) > 24) return '';
  const tint = standalone ? color(bar.attributes.background) : '';
  if (standalone && !tint) return '';
  const style = '--rich-progress:' + Number(width[1]) + '%' + (tint ? ';--rich-bar-color:' + tint + ';--rich-bar-height:' + Number(height[1]) + 'px' : '');
  return '<div class="chat-rich-progress' + (standalone ? ' chat-rich-progress-standalone' : '') + '" role="meter" aria-label="比例" aria-valuemin="0" aria-valuemax="100" aria-valuenow="'
    + Number(width[1]) + '" style="' + style + '"><i></i></div>';
}

function shareTrack(node) {
  const children = contentChildren(node.children);
  const horizontalBox = node.attributes.direction === 'row';
  const row = horizontalBox ? node : children.length === 1 ? children[0] : null;
  const height = /^(\d+(?:\.\d+)?)(?:px)?$/.exec(node.attributes.height || '');
  if (row?.attributes?.gap !== '0' || !height || Number(height[1]) <= 0 || Number(height[1]) > 24) return '';
  if (!horizontalBox && (row.name !== 'row' || row.attributes.height !== '100%' || !node.attributes.background)) return '';
  const boxes = contentChildren(row.children);
  if (boxes.length < 2 || boxes.length > 4) return '';
  const segments = [];
  for (const box of boxes) {
    if (box.name !== 'box' || contentChildren(box.children).length) return '';
    const { background, width, flex } = box.attributes;
    const tint = color(background);
    if (!tint || !(tint.startsWith('#') || rgb.test(tint))) return '';
    const percent = /^(\d{1,3}(?:\.\d{1,4})?)%$/.exec(width || '');
    if (percent && !flex && Number(percent[1]) <= 100) segments.push({ tint, share: Number(percent[1]) });
    else if (width === undefined && flex === '1') segments.push({ tint, share: null });
    else return '';
  }
  const remainder = segments.filter(segment => segment.share === null);
  const assigned = Number(segments.reduce((sum, segment) => sum + (segment.share ?? 0), 0).toFixed(4));
  if (remainder.length > 1 || assigned > 100 || (!remainder.length && assigned !== 100)) return '';
  if (remainder.length) remainder[0].share = Number((100 - assigned).toFixed(4));
  const label = segments.map(segment => segment.share + '%').join('、');
  const fills = segments.map(segment => '<i style="--rich-share:' + segment.share + '%;--rich-share-color:' + segment.tint + '"></i>');
  return '<div class="chat-rich-share-track" role="img" aria-label="比例分布 ' + label + '">' + fills.join('') + '</div>';
}

function choice(value, label, current) {
  const selected = current !== undefined && String(value) === String(current);
  return '<span class="chat-rich-choice"' + (selected ? ' aria-current="true"' : '') + '>' + label + '</span>';
}

function savedChoices(attributes, plain) {
  const items = jsonValue(attributes.options);
  if (!Array.isArray(items) || !items.length || items.length > 20) return plain(readableValue(attributes.value));
  const choices = items.map(item => isRecord(item)
    ? [readableValue(item.value), readableValue(item.label) || readableValue(item.value)]
    : [readableValue(item), readableValue(item)]);
  return choices.every(([value, label]) => value && label)
    ? '<span class="chat-rich-choice-group">' + choices.map(([value, label]) => choice(value, plain(label), attributes.value)).join('') + '</span>'
    : plain(readableValue(attributes.value));
}

function savedSlider(attributes, plain) {
  const saved = readableValue(attributes.value);
  const limits = [attributes.min, attributes.max, saved];
  if (!limits.every(entry => numeric.test(entry || ''))) return plain(saved);
  const [min, max, value] = limits.map(Number);
  const range = max - min;
  if (!Number.isFinite(range) || range <= 0 || value < min || value > max) return plain(saved);
  const position = ((value - min) / range * 100).toFixed(3);
  return '<span class="chat-rich-slider"><span class="chat-rich-progress" role="meter" aria-label="已保存的数值" aria-valuemin="'
    + min + '" aria-valuemax="' + max + '" aria-valuenow="' + value + '" style="--rich-progress:' + position
    + '%"><i></i></span><span class="chat-rich-number">' + plain(saved) + '</span></span>';
}

const svgNumbers = new Set(['x', 'y', 'x1', 'x2', 'y1', 'y2', 'rx', 'ry', 'cx', 'cy', 'r', 'width', 'height',
  'stroke-width', 'opacity', 'fill-opacity', 'stroke-opacity', 'font-size', 'font-weight']);
function svgAttribute(key, value) {
  if (typeof value !== 'string') return '';
  if (!svgNumbers.has(key) && !svgInlineAttributes.has(key)) return '';
  if (key === 'fill' || key === 'stroke') return color(value);
  if (svgNumbers.has(key) && numeric.test(value)) return value;
  if (key === 'viewBox' || key === 'points') {
    const numbers = value.trim().split(/[\s,]+/);
    if ((key !== 'viewBox' || numbers.length === 4) && numbers.every(number => numeric.test(number))) return numbers.join(' ');
  }
  if (key === 'd' && /^[aAcChHlLmMqQsStTvVzZ0-9.,+\sEe-]+$/.test(value)) return value;
  if (key === 'text-anchor' && /^(start|middle|end)$/.test(value)) return value;
  return '';
}

function renderSvg(node, escape) {
  if (typeof node === 'string') return escape(node);
  if (node.literal !== undefined) return escape(node.literal);
  const attributes = Object.entries(node.attributes).map(([key, value]) => {
    const safe = svgAttribute(key, value);
    return safe ? ' ' + key + '="' + escape(safe) + '"' : '';
  }).join('');
  const role = node.name === 'svg' ? ' class="chat-rich-svg" role="img" aria-label="示意图"' : '';
  const opening = '<' + node.name + attributes + role;
  return node.single ? opening + '/>' : opening + '>' + node.children.map(child => renderSvg(child, escape)).join('') + '</' + node.name + '>';
}

function placeList(attributes, plain) {
  const points = jsonValue(attributes.points);
  const title = readableValue(attributes.title) || '地点';
  const rows = Array.isArray(points) ? points.filter(isRecord).map(point => {
    const name = readableValue(point.name) || readableValue(point.label);
    const address = readableValue(point.address);
    return name || address ? '<li>' + plain([name, address].filter(Boolean).join(' · ')) + '</li>' : '';
  }).join('') : '';
  return '<div class="chat-rich-box chat-rich-card"><div class="chat-rich-title">' + plain(title)
    + '</div>' + (rows ? '<ul class="chat-rich-list">' + rows + '</ul>' : '') + '</div>';
}

function missingMedia(label, detail, plain) {
  return '<span class="chat-rich-caption">' + label + (detail ? ' · ' + plain(detail) : '') + '</span>';
}

const components = {
  box: 'div', row: 'div', col: 'div', grid: 'div', 'grid-item': 'div', title: 'div', text: 'div', caption: 'div',
  badge: 'span', list: 'ul', 'list-item': 'li', table: 'table', 'table-row': 'tr', 'table-cell': 'td',
  button: 'span', label: 'span', 'radio-group': 'div', radio: 'span',
};

export function renderAssistantRichNode(node, options, raw, inlineContext = false) {
  if (node.omittedWrapper) return '';
  const { inline, plain, escape, safeHref, references, inert, markdown, code, citeControl, collectSource } = options;
  const { name: sourceName, attributes, children } = node;
  const name = sourceName === 'card' ? 'box' : sourceName;
  if (name === 'spacer') return '<span class="chat-rich-spacer" aria-hidden="true"></span>';
  if (name === 'cite' || name === 'filecite') {
    const ids = node.single ? citeIds(attributes) : [];
    return ids.length ? renderCitation(ids, references, name === 'filecite' ? '附件来源' : '来源', name === 'filecite' ? () => null : citeControl)
      : escape(raw || children.join(''));
  }
  if (name === 'memorycite') return missingMedia('记忆来源', '', plain);
  if (name === 'entity') return plain(readableValue(attributes.value));
  if (name === 'asyncimage' || name === 'asyncimagegroup') {
    const list = jsonValue(attributes.query);
    const detail = Array.isArray(list) ? list.filter(item => typeof item === 'string').join('、') : readableValue(attributes.query);
    return missingMedia('原图未随对话保存', detail, plain);
  }
  if (name === 'icon') {
    const direction = attributes.name === 'arrow-down' ? 'down' : attributes.name === 'arrow-right' ? 'right' : '';
    if (!direction) return '';
    return '<span class="chat-rich-flow-arrow chat-rich-flow-arrow-' + direction + '" aria-hidden="true">'
      + (direction === 'down' ? '↓' : '→') + '</span>';
  }
  if (name === 'favicon') return '';
  if (name === 'mapwidgetv2') return placeList(attributes, plain);
  if (name === 'writingblock') return '<div class="chat-rich-box">' + markdown(children.join('').trim()) + '</div>';
  if (name === 'codeblock') return code(children.join('').replace(/^\n|\n$/g, ''), readableValue(attributes.language));
  if (name === 'slider') return savedSlider(attributes, plain);
  if (name === 'segmented-control') return savedChoices(attributes, plain);
  if (name === 'checkbox') {
    const checked = attributes.checked === true || attributes.checked === 'true';
    const content = children.filter(child => typeof child === 'string').join('').trim();
    return (checked ? '☑' : '☐') + (content ? ' ' + inline(content) : '');
  }
  if (name === 'messagereaction') return plain(readableValue(attributes.emoji));
  if (name === 'divider') return '<hr class="chat-rich-divider">';
  if (name === 'svg') return renderSvg(node, escape);
  if (name === 'chart') return renderAssistantChart(jsonValue(attributes.content), options) ?? escape(raw || attributes.content || '');
  if (name === 'box') {
    const progress = sourceName === 'box' && (progressTrack(node) || shareTrack(node));
    if (progress) return progress;
  }
  const renderChild = child => {
    if (typeof child !== 'string' && child.literal !== undefined) return plain(child.literal);
    if (typeof child !== 'string') return renderAssistantRichNode(child, options);
    if (!child.trim()) return /^[ \t]+$/.test(child) ? ' ' : '';
    const line = child.replace(/\n[ \t]*/g, ' ');
    const text = inline(line.trim());
    return (/^[ \t]/.test(child) ? ' ' : '') + text + (/[ \t]$/.test(child) ? ' ' : '');
  };
  if (name === 'radio-group') {
    const choices = contentChildren(children);
    if (choices.length && choices.every(child => child.name === 'radio' && child.attributes.value !== undefined)) {
      const items = choices.map(child => choice(child.attributes.value,
        child.children.map(renderChild).join('') || plain(readableValue(child.attributes.value)), attributes.value));
      return '<div class="chat-rich-choice-group">' + items.join('') + '</div>';
    }
  }
  const childrenHtml = children.map(renderChild).join('');
  if (name === 'link') {
    if (attributes.rel && !attributes.url && !attributes.ref) return escape(raw || children.join(''));
    const title = typeof attributes.title === 'string' ? plain(attributes.title) : '';
    const href = safeHref(attributes.url || attributes.href);
    const label = title || childrenHtml;
    const url = href && new URL(href);
    if (!inert && url && (url.protocol === 'https:' || url.protocol === 'http:') && !url.username && !url.password) {
      if (collectSource) {
        collectSource(href, readableValue(attributes.title));
        return label;
      }
      const address = escape(href);
      return '<a class="chat-rich-link" href="' + address + '" data-action="open-source-link" data-href="'
        + address + '">' + (label || plain(href)) + '</a>';
    }
    if (!inert && referenceId.test(attributes.ref || '')) {
      const control = citeControl([attributes.ref], typeof attributes.title === 'string' ? attributes.title : '来源链接');
      if (control !== null) return control || label;
    }
    if (label) return '<span class="chat-rich-caption">' + label + '</span>';
    if (attributes.ref) return missingMedia('来源链接', '', plain);
    return '';
  }
  const styles = [];
  const columns = /^(?:2|3|4)$/.test(attributes.columns) ? attributes.columns : '2';
  if (name === 'grid') styles.push('--rich-columns:' + columns);
  const background = name === 'box' ? cardTint(attributes.background) : '';
  if (name === 'box' && background) styles.push('--rich-tint:' + background);
  const classes = ['chat-rich-' + name];
  if (name === 'box' && (sourceName === 'card' || attributes.border === true || background)) classes.push('chat-rich-card');
  if (name === 'title' && /^(?:lg|xl|2xl|3xl)$/.test(attributes.size)) classes.push('chat-rich-title-large');
  if (['title', 'text'].includes(name) && [true, 'true'].includes(attributes.tabularNums)) classes.push('chat-rich-number');
  if (name === 'text' && /^(?:bold|semibold|medium)$/.test(attributes.weight)) classes.push('chat-rich-text-strong');
  if (name === 'text' && /^(?:3xs|2xs|xs|sm)$/.test(attributes.size)) classes.push('chat-rich-text-small');
  if (['title', 'text', 'badge'].includes(name) && /^(?:secondary|tertiary|success|danger|warning)$/.test(attributes.color)) {
    classes.push('chat-rich-tone-' + attributes.color);
  }
  if (name === 'row' && attributes.justify === 'between') classes.push('chat-rich-row-between');
  if (name === 'row' && attributes.justify === 'center') classes.push('chat-rich-row-center');
  if (name === 'row' && /^(?:start|baseline|end)$/.test(attributes.align)) classes.push('chat-rich-row-align-' + attributes.align);
  if (name === 'box' && attributes.align === 'center') classes.push('chat-rich-box-center');
  if (name === 'table-cell' && attributes.align === 'end') classes.push('chat-rich-cell-number');
  const tag = inlineContext && inlineLayout.has(name) ? 'span' : components[name];
  if (!tag) return escape(raw || '');
  const style = styles.length ? ' style="' + styles.join(';') + '"' : '';
  const html = '<' + tag + ' class="' + classes.join(' ') + '"' + style + '>' + childrenHtml + '</' + tag + '>';
  return name === 'table' ? '<div class="chat-markdown-table-wrap">' + html + '</div>' : html;
}
