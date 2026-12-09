// Static projection of archived ChatGPT components. No provider code or callbacks run.
const MAX_EXPRESSION = 4096;
const MAX_ITEMS = 120;
const MAX_DEPTH = 24;
const MAX_VALUE_TEXT = 16384;
const MAX_COMPONENT_TEXT = 524288;
const rejectedKeys = new Set(['__proto__', 'constructor', 'prototype']);
const syntax = /\s*(?:("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`(?:\\.|[^`\\])*`)|((?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?)|([A-Za-z_$][\w$]*)|(===|!==|==|!=|>=|<=|&&|\|\||\?\?|[()[\]{}.,:?+*%/!<>-]))/y;
const precedence = new Map([
  ['??', 1], ['||', 1], ['&&', 2], ['===', 3], ['!==', 3], ['==', 3], ['!=', 3],
  ['<', 4], ['>', 4], ['<=', 4], ['>=', 4], ['+', 5], ['-', 5], ['*', 6], ['/', 6], ['%', 6],
]);

function invalid() { throw new Error('Unsupported archived component'); }

export function readDilBrace(source, from, limit = source.length) {
  if (source[from] !== '{') return null;
  let depth = 1;
  let quote = '';
  for (let index = from + 1; index < limit; index += 1) {
    const char = source[index];
    if (quote) {
      if (char === '\\') index += 1;
      else if (char === quote) quote = '';
    } else if (char === '"' || char === "'" || char === '`') quote = char;
    else if (char === '{') depth += 1;
    else if (char === '}' && --depth === 0) return { text: source.slice(from + 1, index).trim(), end: index + 1 };
  }
  return null;
}

const scalar = value => value === null || ['string', 'number', 'boolean'].includes(typeof value);
function number(value) {
  if (!scalar(value) || !Number.isFinite(Number(value))) invalid();
  return Number(value);
}
function own(value, key) {
  if (!scalar(key) || rejectedKeys.has(String(key)) || value == null) invalid();
  if (typeof value === 'string' && key === 'length') return value.length;
  if (typeof value !== 'object' || !Object.hasOwn(value, key)) invalid();
  return value[key];
}

const math = Object.freeze({ abs: Math.abs, ceil: Math.ceil, floor: Math.floor, max: Math.max,
  min: Math.min, round: Math.round, sqrt: Math.sqrt, pow: Math.pow });
const wholeNumber = new Intl.NumberFormat('en-US');
function callMember(value, key, args) {
  if (value === math && Object.hasOwn(math, key)) return number(math[key](...args.map(number)));
  if (typeof value === 'number' && key === 'toFixed') {
    const digits = args.length ? number(args[0]) : 0;
    if (!Number.isInteger(digits) || digits < 0 || digits > 12) invalid();
    return value.toFixed(digits);
  }
  if (typeof value === 'number' && key === 'toLocaleString') {
    const locale = args[0];
    if (args.length > 1 || (locale !== undefined && !['en-US', 'zh-CN'].includes(locale))) invalid();
    return locale === 'zh-CN' ? new Intl.NumberFormat('zh-CN').format(value) : wholeNumber.format(value);
  }
  if ((typeof value === 'string' || Array.isArray(value)) && key === 'includes' && args.length === 1 && scalar(args[0])) return value.includes(args[0]);
  if (typeof value === 'string' && key === 'startsWith' && args.length === 1 && scalar(args[0])) return value.startsWith(args[0]);
  if (Array.isArray(value) && key === 'join' && args.length <= 1 && value.every(scalar) && args.every(scalar)) return boundedText(value.join(args[0]));
  invalid();
}

function binary(op, a, b) {
  if (op === '===') return a === b;
  if (op === '!==') return a !== b;
  if (!scalar(a) || !scalar(b)) invalid();
  // The archive sometimes uses == on a picker string and a numeric literal.
  if (op === '==' || op === '!=') {
    const equals = a === b || (a !== null && b !== null && typeof a !== typeof b && Number(a) === Number(b));
    return op === '==' ? equals : !equals;
  }
  if (op === '+') return typeof a === 'string' || typeof b === 'string' ? boundedText(String(a) + String(b)) : number(number(a) + number(b));
  if (op === '-') return number(number(a) - number(b));
  if (op === '*') return number(number(a) * number(b));
  if (op === '/') return number(number(a) / number(b));
  if (op === '%') return number(number(a) % number(b));
  if (op === '>') return a > b;
  if (op === '<') return a < b;
  if (op === '>=') return a >= b;
  if (op === '<=') return a <= b;
  invalid();
}

function unquote(raw) {
  if (raw[0] === '"') return JSON.parse(raw);
  return raw.slice(1, -1).replace(/\\(['"`\\nrt$])/g, (_, char) => ({ n: '\n', r: '\r', t: '\t' }[char] ?? char));
}

function interpolateTemplate(raw, scope) {
  let result = '';
  for (let index = 1; index < raw.length - 1;) {
    if (raw[index] === '\\') { result += unquote('`' + raw.slice(index, index + 2) + '`'); index += 2; continue; }
    if (raw[index] === '$' && raw[index + 1] === '{') {
      const part = readDilBrace(raw, index + 1, raw.length - 1);
      if (!part) invalid();
      result += requireText(evaluateDil(part.text, scope));
      index = part.end;
    } else result += raw[index++];
  }
  return boundedText(result);
}

function boundedText(value) {
  if (value.length > MAX_VALUE_TEXT) invalid();
  return value;
}

function requireText(value) {
  if (!scalar(value)) invalid();
  return value == null ? '' : boundedText(String(value));
}

function compile(source) {
  if (!source || source.length > MAX_EXPRESSION) invalid();
  const tokens = [];
  let offset = 0;
  while (offset < source.length) {
    syntax.lastIndex = offset;
    const token = syntax.exec(source);
    if (!token) invalid();
    const [, quoted, numeric, name, symbol] = token;
    tokens.push(quoted ? { quoted } : numeric ? { numeric } : name ? { name } : { symbol });
    offset = syntax.lastIndex;
  }
  let cursor = 0;
  const at = symbol => tokens[cursor]?.symbol === symbol;
  const take = symbol => { if (!at(symbol)) return false; cursor += 1; return true; };
  const expect = symbol => { if (!take(symbol)) invalid(); };
  const delimited = (end, read) => {
    const items = [];
    if (take(end)) return items;
    do {
      if (items.length >= MAX_ITEMS) invalid();
      items.push(read());
    } while (take(',') && !at(end));
    expect(end);
    return items;
  };
  function primary(depth) {
    if (depth > MAX_DEPTH) invalid();
    if (take('(')) { const value = expression(0, depth + 1); expect(')'); return value; }
    if (take('[')) { const items = delimited(']', () => expression(0, depth + 1)); return scope => items.map(item => item(scope)); }
    if (take('{')) {
      const entries = delimited('}', () => {
        const key = tokens[cursor++];
        const name = key?.name ?? (key?.quoted ? unquote(key.quoted) : key?.numeric);
        if (name == null || rejectedKeys.has(name)) invalid();
        expect(':');
        return [name, expression(0, depth + 1)];
      });
      return scope => Object.assign(Object.create(null), Object.fromEntries(entries.map(([key, value]) => [key, value(scope)])));
    }
    const token = tokens[cursor++];
    if (!token) invalid();
    if (token.quoted) return token.quoted[0] === '`' ? scope => interpolateTemplate(token.quoted, scope) : () => unquote(token.quoted);
    if (token.numeric) return () => number(token.numeric);
    if (token.name === 'true') return () => true;
    if (token.name === 'false') return () => false;
    if (token.name === 'null') return () => null;
    if (token.name === 'Math') return () => math;
    if (!token.name || rejectedKeys.has(token.name)) invalid();
    if (at('(')) {
      if (!['Number', 'String', 'Boolean'].includes(token.name)) invalid();
      expect('(');
      const arg = expression(0, depth + 1);
      expect(')');
      return scope => token.name === 'Number' ? number(arg(scope)) : token.name === 'Boolean' ? Boolean(arg(scope)) : requireText(arg(scope));
    }
    return scope => {
      if (!scope.has(token.name)) invalid();
      return scope.get(token.name);
    };
  }
  function operand(depth) {
    if (depth > MAX_DEPTH) invalid();
    if (take('!')) { const value = operand(depth + 1); return scope => !value(scope); }
    if (take('-')) { const value = operand(depth + 1); return scope => -number(value(scope)); }
    if (take('+')) { const value = operand(depth + 1); return scope => number(value(scope)); }
    let value = primary(depth);
    let steps = 0;
    while (at('.') || at('[')) {
      if (++steps > MAX_DEPTH) invalid();
      const base = value;
      if (take('[')) {
        const key = expression(0, depth + 1);
        expect(']');
        value = scope => own(base(scope), key(scope));
        continue;
      }
      expect('.');
      const key = tokens[cursor++]?.name;
      if (!key || rejectedKeys.has(key)) invalid();
      if (take('(')) {
        const args = delimited(')', () => expression(0, depth + 1));
        value = scope => callMember(base(scope), key, args.map(arg => arg(scope)));
      } else value = scope => own(base(scope), key);
    }
    return value;
  }
  function expression(min, depth) {
    if (depth > MAX_DEPTH) invalid();
    let result = operand(depth);
    for (let steps = 0; steps < 80; steps += 1) {
      const op = tokens[cursor]?.symbol;
      const priority = precedence.get(op);
      if (!priority || priority < min) break;
      cursor += 1;
      const left = result;
      const right = expression(priority + 1, depth + 1);
      result = scope => {
        const a = left(scope);
        if (op === '&&') return a && right(scope);
        if (op === '||') return a || right(scope);
        if (op === '??') return a ?? right(scope);
        return binary(op, a, right(scope));
      };
    }
    if (min === 0 && take('?')) {
      const test = result;
      const yes = expression(0, depth + 1);
      expect(':');
      const no = expression(0, depth + 1);
      result = scope => test(scope) ? yes(scope) : no(scope);
    }
    return result;
  }
  const evaluate = expression(0, 0);
  if (cursor !== tokens.length) invalid();
  return evaluate;
}

function evaluateDil(source, scope) {
  return compile(source.trim())(scope);
}

// Declaration scope belongs to a single reply body. Only literal declarations and
// the saved first argument of DIL.useState are projected. Setters are never bound.
export function readDilDeclarations(source, from, scope) {
  const part = readDilBrace(source, from, Math.min(source.length, from + 32768));
  if (!part || !part.text.startsWith('@body ')) return null;
  const statements = part.text.slice(6).trim().split(/;\s*(?=(?:const|let)\s)|\n\s*(?=(?:const|let)\s)/);
  const unsupported = [];
  for (const statement of statements) {
    const declared = /^(?:const|let)\s+(?:\[\s*([\w$]+)\s*,\s*[\w$]+\s*\]|([\w$]+))\s*=\s*([\s\S]+?)\s*;?$/.exec(statement.trim());
    if (!declared) { unsupported.push(statement); continue; }
    const [, state, variable, initializer] = declared;
    const seed = state ? /^DIL\.useState\(([\s\S]*)\)$/.exec(initializer)?.[1] : initializer;
    scope.delete(state || variable);
    try {
      if (!seed) invalid();
      scope.set(state || variable, evaluateDil(seed, scope));
    } catch { unsupported.push(statement); }
  }
  return { end: part.end, unsupported: unsupported.join('\n') };
}

function templateTokens(children) {
  const tokens = [];
  for (const child of children) {
    if (typeof child !== 'string') { tokens.push({ node: child }); continue; }
    let segment = 0;
    for (let index = 0; index < child.length; index += 1) {
      if (child[index] === '\\') { index += 1; continue; }
      if (child[index] === '`') {
        const ticks = /^`+/.exec(child.slice(index))[0];
        const end = child.indexOf(ticks, index + ticks.length);
        index = end < 0 ? index + ticks.length - 1 : end + ticks.length - 1;
        continue;
      }
      if (child[index] !== '{') continue;
      const part = readDilBrace(child, index);
      if (!part) invalid();
      if (index > segment) tokens.push({ text: child.slice(segment, index) });
      tokens.push({ expression: part.text });
      segment = part.end;
      index = part.end - 1;
    }
    if (segment < child.length) tokens.push({ text: child.slice(segment) });
  }
  return tokens;
}

function template(children) {
  const tokens = templateTokens(children);
  let cursor = 0;
  function section(depth) {
    if (depth > MAX_DEPTH) invalid();
    const nodes = [];
    while (cursor < tokens.length) {
      const token = tokens[cursor];
      const marker = token.expression;
      if (marker?.startsWith('/') || marker === ':else') break;
      cursor += 1;
      if (!marker?.startsWith('#')) { nodes.push(token); continue; }
      if (marker.startsWith('#each ')) {
        const match = /^#each\s+([\s\S]+)\s+as\s+([A-Za-z_$][\w$]*)(?:\s*,\s*([A-Za-z_$][\w$]*))?$/.exec(marker);
        if (!match) invalid();
        const body = section(depth + 1);
        if (tokens[cursor++]?.expression !== '/each') invalid();
        nodes.push({ each: compile(match[1].trim()), valueName: match[2], indexName: match[3], body });
      } else if (marker.startsWith('#if ')) {
        const yes = section(depth + 1);
        const other = tokens[cursor]?.expression === ':else' ? (cursor += 1, section(depth + 1)) : [];
        if (tokens[cursor++]?.expression !== '/if') invalid();
        nodes.push({ when: compile(marker.slice(4).trim()), yes, other });
      } else invalid();
    }
    return nodes;
  }
  const nodes = section(0);
  if (cursor !== tokens.length) invalid();
  return nodes;
}

const structuralAttributes = new Set(['content', 'options', 'query', 'points']);
const displayAttributes = new Set([
  'align', 'background', 'border', 'checked', 'color', 'columns', 'content', 'direction', 'emoji',
  'flex', 'gap', 'height', 'href', 'justify', 'language', 'max', 'min', 'name', 'options', 'points',
  'query', 'ref', 'refs', 'rel', 'size', 'tabularNums', 'title', 'url', 'value', 'weight', 'width',
  'x', 'y', 'x1', 'y1', 'x2', 'y2', 'rx', 'ry', 'cx', 'cy', 'r', 'opacity', 'fill', 'stroke',
  'stroke-width', 'fill-opacity', 'stroke-opacity', 'font-size', 'font-weight', 'viewBox', 'd', 'text-anchor',
]);
function stringifyAttribute(value) {
  let budget = MAX_VALUE_TEXT;
  return boundedText(JSON.stringify(value, (key, entry) => {
    budget -= key.length + 1 + (typeof entry === 'string' ? entry.length : 0);
    if (budget < 0) invalid();
    return entry;
  }));
}

function expandedAttributes(node, scope) {
  const result = Object.assign(Object.create(null), node.attributes);
  for (const key of node.expressions || []) {
    if (!displayAttributes.has(key)) { delete result[key]; continue; }
    const value = evaluateDil(result[key], scope);
    result[key] = typeof value === 'object' && value !== null && structuralAttributes.has(key)
      ? stringifyAttribute(value) : typeof value === 'boolean' ? value : requireText(value);
  }
  return result;
}

export function expandDilTree(root, scope) {
  let budget = 7000;
  let remainingText = MAX_COMPONENT_TEXT;
  const plans = new WeakMap();
  function accountText(value) {
    if (typeof value === 'string') remainingText -= value.length;
    if (remainingText < 0) invalid();
    return value;
  }
  function apply(nodes, env) {
    const output = [];
    for (const part of nodes) {
      if (--budget < 0) invalid();
      if (part.node) {
        const node = part.node;
        const attributes = expandedAttributes(node, env);
        Object.values(attributes).forEach(accountText);
        if (node.name === 'codeblock' || node.name === 'writingblock') {
          node.children.forEach(accountText);
          output.push({ ...node, attributes });
          continue;
        }
        if (!plans.has(node)) plans.set(node, template(node.children));
        output.push({ ...node, attributes, children: apply(plans.get(node), env) });
      } else if (part.each) {
        const values = part.each(env);
        if (!Array.isArray(values) || values.length > MAX_ITEMS) invalid();
        values.forEach((value, index) => {
          const local = new Map(env);
          local.set(part.valueName, value);
          if (part.indexName) local.set(part.indexName, index);
          output.push(...apply(part.body, local));
        });
      } else if (part.when) {
        output.push(...apply(part.when(env) ? part.yes : part.other, env));
      } else if (part.text !== undefined) output.push(accountText(part.text));
      else output.push({ literal: accountText(requireText(evaluateDil(part.expression, env))) });
    }
    return output;
  }
  try { return apply([{ node: root }], scope)[0] ?? null; } catch { return null; }
}
