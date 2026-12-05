// Read balanced delimiters rather than truncating a title at its first `]` or
// a Wikipedia-style destination at its first `)`. Never evaluates markup.
export function markdownLinkAt(text, start) {
  if (text[start] !== '[') return null;
  let cursor = start + 1;
  let depth = 1;
  for (; cursor < text.length; cursor += 1) {
    if (text[cursor] === '\\') { cursor += 1; continue; }
    if (text[cursor] === '[') depth += 1;
    if (text[cursor] === ']' && --depth === 0) break;
  }
  if (depth !== 0) return null;
  const label = text.slice(start + 1, cursor);
  cursor += 1;
  while (/\s/.test(text[cursor] || '') && cursor < text.length) cursor += 1;
  if (text[cursor++] !== '(') return null;
  const destinationStart = cursor;
  depth = 1;
  for (; cursor < text.length; cursor += 1) {
    if (text[cursor] === '\\') { cursor += 1; continue; }
    if (text[cursor] === '(') depth += 1;
    if (text[cursor] === ')' && --depth === 0) break;
  }
  if (depth !== 0) return null;
  const destination = text.slice(destinationStart, cursor).trim();
  const match = destination.match(/^(?:<([^<>\n]+)>|([^\s]+?))(?:\s+"[^"]*")?$/);
  return match ? { label, href: match[1] || match[2], end: cursor + 1 } : null;
}

export function replaceMarkdownLinks(text, replace) {
  let result = '';
  let cursor = 0;
  while (cursor < text.length) {
    const start = text.indexOf('[', cursor);
    if (start < 0) break;
    const link = markdownLinkAt(text, start);
    if (!link) { result += text.slice(cursor, start + 1); cursor = start + 1; continue; }
    result += text.slice(cursor, start) + replace(link);
    cursor = link.end;
  }
  return result + text.slice(cursor);
}

// Stop before prose punctuation and a pasted second URL. ASCII punctuation
// inside a destination remains available for paths, query strings and anchors.
const plainWebLink = /<https?:\/\/[^\s<>]+>|(?<![\w@\\/:])https?:\/\/(?:(?![,;]https?:\/\/)[^\s<>"'\x60*，。、；！？：（）【】《》〈〉「」『』“”‘’…])+/gi;

export function replacePlainWebLinks(text, replace) {
  return text.replace(plainWebLink, candidate => {
    const angled = candidate.startsWith('<');
    let address = angled ? candidate.slice(1, -1) : candidate;
    if (!angled) {
      const unpaired = { ')': 0, ']': 0 };
      for (const char of address) {
        if (char === '(') unpaired[')'] -= 1;
        else if (char === '[') unpaired[']'] -= 1;
        else if (Object.hasOwn(unpaired, char)) unpaired[char] += 1;
      }
      let end = address.length;
      while (end) {
        const char = address[end - 1];
        if (/[.,;:!?]/.test(char)) end -= 1;
        else if (unpaired[char] > 0) { unpaired[char] -= 1; end -= 1; }
        else break;
      }
      address = address.slice(0, end);
    }
    try {
      const url = new URL(address);
      if (!url.hostname || url.username || url.password || !['http:', 'https:'].includes(url.protocol)) return candidate;
      const rendered = replace(url.href, address);
      return rendered == null ? candidate : rendered + (angled ? '' : candidate.slice(address.length));
    } catch {
      return candidate;
    }
  });
}
