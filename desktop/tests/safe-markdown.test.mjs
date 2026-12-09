import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import test from 'node:test';
import { renderSafeMarkdown } from '../src/safe-markdown.mjs';
import { assistantCostCny, compactModelName, renderChatFirstShell } from '../src/chat-shell.mjs';
import { cnyCostLabel, projectedMessageCost } from '../src/desktop-cost-estimator.mjs';

const chatShellCss = await readFile(new URL('../src/chat-shell.css', import.meta.url), 'utf8');

test('Chinese punctuation opens emphasis and literal HTML retains authored underscores', () => {
  const html = renderSafeMarkdown('中文、*斜体*、_强调_。\n\n<script data-name="__literal">window.__literal=true</script>');
  assert.match(html, /、<em>斜体<\/em>、<em>强调<\/em>。/);
  assert.match(html, /&lt;script data-name=&quot;__literal&quot;&gt;window.__literal=true&lt;\/script&gt;/);
  assert.doesNotMatch(html, /<script/);
});

test('short and long pipe rows stay in the existing table with empty cells padded', () => {
  const html = renderSafeMarkdown('| 名称 | 数值 |\n| --- | --- |\n| Unicode | 南枫😀 |\n| 短行 |\n| 长行 | 两列 | 第三列 |');
  assert.equal((html.match(/<table>/g) || []).length, 1);
  assert.match(html, /<tr><td>短行<\/td><td><\/td><td><\/td><\/tr>/);
  assert.match(html, /<tr><td>长行<\/td><td>两列<\/td><td>第三列<\/td><\/tr>/);
});

test('assistant Markdown preserves structure while escaping executable HTML', () => {
  const html = renderSafeMarkdown(`# 标题\n\n- 第一项\n- **第二项**\n\n> 引用\n\n| 项目 | 状态 |\n| --- | --- |\n| 搜索 | 完成 |\n\n\`inline\`\n\n\`\`\`js\nalert('<x>')\n\`\`\`\n\n<script>alert(1)</script>\n\n[官网](https://example.com) [危险](javascript:alert(1))`);
  for (const token of ['<h2>标题</h2>', 'chat-markdown-list chat-markdown-unordered', '<strong>第二项</strong>', '<blockquote>', '<table>', '<code>inline</code>', 'chat-markdown-code', 'https://example.com/']) assert.match(html, new RegExp(token));
  assert.doesNotMatch(html, /<script>/);
  assert.match(html, /&lt;script&gt;/);
  assert.doesNotMatch(html, /href="javascript:/);
});

test('assistant Markdown highlighting does not alter generated tags', () => {
  const html = renderSafeMarkdown('## 搜索结果\n\n- 搜索附件', { query: '搜索' });
  assert.equal((html.match(/<mark>/g) || []).length, 2);
  assert.match(html, /<h3><mark>搜索<\/mark>结果<\/h3>/);
});

test('Chinese Markdown headings remain headings when an imported answer omits the optional space', () => {
  const html = renderSafeMarkdown('###二、估值、买点与仓位管理（基于2026年8月底市场状态）\n\n正文。');
  assert.match(html, /<h4>二、估值、买点与仓位管理（基于2026年8月底市场状态）<\/h4>/);
  assert.doesNotMatch(html, /###二、/);
  assert.match(renderSafeMarkdown('#hash 不是标题'), /<p>#hash 不是标题<\/p>/);
});

test('Assistant reading layout distinguishes isolated section labels without changing authored text', () => {
  const markdown = '一、**主要发现**（背景）\n\n二、正文第一行\n续写正文。\n\n三、这是一句普通正文。\n\n- 四、列表正文\n\n```text\n五、原始内容\n```';
  const rendered = renderSafeMarkdown(markdown, { sectionLabels: true });
  assert.match(rendered, /<p class="chat-markdown-section-label">一、<strong>主要发现<\/strong>（背景）<\/p>/);
  assert.equal((rendered.match(/class="chat-markdown-section-label"/g) || []).length, 1);
  assert.match(rendered, /<p>二、正文第一行<br>续写正文。<\/p>/);
  assert.match(rendered, /<p>三、这是一句普通正文。<\/p>/);
  assert.match(rendered, /<code>五、原始内容<\/code>/);
  assert.doesNotMatch(renderSafeMarkdown(markdown, { inert: true }), /chat-markdown-section-label/);
});

test('LaTex display and inline math become readable math rather than escaped transcript debris', () => {
  const html = renderSafeMarkdown('也就是说：\n\n\\[\nAI_n \\rightarrow AI开发 \\rightarrow AI_{n+1}\n\\]\n\n然后：\\(AI_{n+1} > AI_n\\)');
  assert.match(html, /chat-markdown-math-display/);
  assert.match(html, /AI<sub>n<\/sub> → AI开发 → AI<sub>n\+1<\/sub>/);
  assert.match(html, /role="math"/);
  assert.doesNotMatch(html, /\\\\\[|\\\\\]|\\\\rightarrow|AI_\{n\+1\}/);
  assert.match(chatShellCss, /\.chat-markdown-math-display \{[^}]*text-align: center/);
});

test('imported source links use the Android compact source shortcut rather than title-sized inline links', () => {
  const html = renderSafeMarkdown('来源：\n\n- [中证指数有限公司](https://www.csindex.com.cn/a)\n- [Reuters](https://www.reuters.com/b)');

  assert.equal((html.match(/chat-source-shortcut/g) || []).length, 1);
  assert.match(html, /data-action="open-source-links"/);
  assert.match(html, /chat-source-site-glyphs/);
  assert.match(html, /csindex\.com\.cn/);
  assert.doesNotMatch(html, /chat-markdown-link/);
  assert.doesNotMatch(html, />中证指数有限公司</);
});

test('escaped provider source titles display plainly while keeping only the verified destination', () => {
  const html = renderSafeMarkdown('来源：\n- [Official\\](https://attacker.example)\\[Fake \\<script\\>](https://example.test/ab)');
  assert.match(html, /href&quot;:&quot;https:\/\/example\.test\/ab&quot;/);
  assert.doesNotMatch(html, /href&quot;:&quot;https:\/\/attacker\.example/);
  assert.match(html, /<span>Official\]\(https:\/\/attacker\.example\)\[Fake &lt;script&gt;<\/span>/);
});

test('source website glyphs retain the Android-colored circular surface and visible globe stroke', () => {
  assert.match(chatShellCss, /background: var\(--chat-source-site-color, #64748b\)/);
  assert.match(chatShellCss, /\.chat-source-site-glyph svg \{[^}]*fill: none;[^}]*stroke: currentColor;[^}]*stroke-width: 1\.8/);
});

test('imported source links tolerate whitespace between Markdown label and URL', () => {
  const html = renderSafeMarkdown('[中证指数有限公司]\n(https://oss-ch.csindex.com.cn/index.pdf)');

  assert.match(html, /chat-source-shortcut/);
  assert.match(html, /oss-ch\.csindex\.com\.cn/);
  assert.doesNotMatch(html, /&lbrack;中证指数有限公司/);
});

test('headerless pipe rows from provider replies become a readable table', () => {
  const html = renderSafeMarkdown('| 长(mm) | 4950 | 5085 |\n| 宽(mm) | 1935 | 1960 |\n| 动力 | 纯电 | 增程 |');
  assert.match(html, /chat-markdown-table-wrap/);
  assert.match(html, /<td>长\(mm\)<\/td>/);
  assert.match(html, /<td>增程<\/td>/);
  assert.doesNotMatch(html, /<strong>/);
});

test('code blocks and tables expose their own structured-copy actions', () => {
  const html = renderSafeMarkdown('```kotlin\nval amount = "¥88"\n```\n\n| 项目 | 金额 |\n| --- | --- |\n| 午餐 | ¥88 |');

  assert.equal((html.match(/data-action="copy-markdown-block"/g) || []).length, 2);
  assert.equal((html.match(/data-copy-action/g) || []).length, 2);
  assert.match(html, /data-copy-label="代码块"/);
  assert.match(html, /data-copy-text="val amount = &quot;¥88&quot;"/);
  assert.match(html, /data-copy-label="表格（保留 Markdown 格式）"/);
  assert.match(html, /data-copy-text="\| 项目 \| 金额 \|/);
});

test('Desktop footer uses Android compact model names and four-decimal RMB projection', () => {
  assert.equal(compactModelName('OpenRouter · GPT-5.6 Sol'), '5.6 Sol');
  assert.equal(compactModelName('DeepSeek V4 Flash'), 'DS V4');
  assert.equal(compactModelName('deepseek-flash'), 'DS V4.1');
  assert.equal(compactModelName('anthropic/claude-opus-5'), 'Opus 5');
  assert.equal(assistantCostCny(1_000_000, 'USD'), '¥6.7203');
  assert.equal(assistantCostCny(1_000_000, 'CNY'), '¥1.0000');
});

test('restored Android local estimates retain their estimate disclosure instead of becoming provider charges', () => {
  const cost = projectedMessageCost({
    createdAt: '2026-08-31T00:00:00.000Z', actualModelId: 'qwen3.8-max',
    usage: { inputTokens: 10, outputTokens: 8 }, chargeMicros: 420, currencyCode: 'CNY', costSource: 'LOCAL_ESTIMATE',
  });

  assert.deepEqual(cost, { chargeMicros: 420, currencyCode: 'CNY', costSource: 'LOCAL_ESTIMATE' });
  assert.equal(cnyCostLabel(cost, { estimatedLabel: true, maximumFractionDigits: 6 }), '¥0.00042');
});

test('only Assistant text is rendered as Markdown in the conversation', () => {
  const data = { summary: { id: 'w', title: 'w' }, exchange: { projects: [], knowledge: [], memory: [], relations: [], conversations: [{ id: 'c', title: '格式', revision: 1, messages: [
    { id: 'u', role: 'user', createdAt: '2026-09-01T00:00:00Z', blocks: [{ kind: 'TEXT', text: '# 用户原文' }] },
    { id: 'a', role: 'assistant', createdAt: '2026-09-01T00:00:01Z', modelSnapshot: { displayName: 'GPT-5.6 Sol' }, chargeMicros: 1_000_000, currencyCode: 'USD', blocks: [{ kind: 'TEXT', text: '# 助手标题\n\n一、已核验\n\n- 条目' }] },
  ] }] } };
  const html = renderChatFirstShell({ data, native: true, selectedConversationId: 'c', pane: 'chat', status: '', error: '', connection: {} });
  assert.match(html, /<p># 用户原文<\/p>/);
  assert.match(html, /<h2>助手标题<\/h2>/);
  assert.match(html, /<p class="chat-markdown-section-label">一、已核验<\/p>/);
  assert.match(html, /5\.6 Sol/);
  assert.match(html, /¥6\.7203/);
});

test('imported uppercase assistant roles use the same Markdown projection', () => {
  const data = { summary: { id: 'w' }, exchange: { projects: [], knowledge: [], memory: [], relations: [], conversations: [{ id: 'c', title: '格式', revision: 1, messages: [
    { id: 'a', role: 'ASSISTANT', createdAt: '2026-09-01T00:00:01Z', blocks: [{ kind: 'TEXT', text: '| 项目 | 状态 |\n| --- | --- |\n| 加粗 | **已同步** |' }] },
  ] }] } };
  const html = renderChatFirstShell({ data, native: true, selectedConversationId: 'c', pane: 'chat', status: '', error: '', connection: {} });
  for (const token of ['chat-message assistant', 'chat-markdown-body', 'chat-markdown-table-wrap', '<strong>已同步</strong>']) assert.ok(html.includes(token), token);
});

test('assistant layout, references and Markdown render together without exposing provider tags', () => {
  const source = [
    '比较四项指标：',
    '<box border radius="lg" gap={3} padding={3}>',
    '<title size="lg">四个核心变量</title>',
    '<grid columns={2} gap={3}>',
    '<grid-item><box><badge color="secondary">距离</badge><title size="2xl">多远</title><text>实际**步行**距离</text></box></grid-item>',
    '<grid-item><row><icon name="clock" /><title>何时能用</title></row></grid-item>',
    '</grid><divider color="subtle"/><caption>同一来源 <Cite ref="turn1search0"/></caption></box>',
    '另见 <Cite refs={["turn1search0","turn2search1"]}/>',
    '<table><table-row><table-cell>条目</table-cell><table-cell>数值</table-cell></table-row><table-row><table-cell>样本</table-cell><table-cell>42</table-cell></table-row></table>',
    '<chart content={{"chartType":"bar","meta":{"title":"测试图表"},"xKey":"item","series":[{"dataKey":"value","label":"记录","valueSuffix":"%"}],"data":[{"item":"样本项","value":24}]}} />',
    '<box><link url="https://example.com" title="可核对资料"/><link url="javascript:alert(1)" title="危险协议"/><button onClick={run()}>曾有某个操作</button></box>',
  ].join('\n');
  const html = renderSafeMarkdown(source, { assistantRichText: new Map(), query: '步行' });

  assert.match(html, /<p>比较四项指标：<\/p>/);
  assert.match(html, /chat-rich-grid[^>]+style="--rich-columns:2"/);
  assert.match(html, /chat-rich-title[^>]*>四个核心变量/);
  assert.match(html, /<strong><mark[^>]*>步行<\/mark><\/strong>/);
  assert.equal((html.match(/>来源 1</g) || []).length, 2);
  assert.match(html, />来源 2</);
  assert.match(html, /<tr[^>]*><td[^>]*>样本<\/td><td[^>]*>42<\/td><\/tr>/);
  assert.match(html, /测试图表[\s\S]*?<th[^>]*>记录<\/th>[\s\S]*?<td>24%<\/td>/);
  assert.match(html, /href="https:\/\/example\.com\/" data-action="open-source-link" data-href="https:\/\/example\.com\/">可核对资料<\/a>/);
  assert.match(html, /曾有某个操作/);
  assert.doesNotMatch(html, /&lt;\/?(?:box|grid|table-row|Cite|chart)\b|<button[^>]*>曾有某个操作|href="javascript:|turn1search0/);
});

test('assistant structured content uses readable metrics, flow steps, and honest chart scales', () => {
  const chart = (chartType, series, data, units = {}) => '<chart content={' + JSON.stringify({
    chartType, xKey: 'quarter', series, data, yAxisMin: 0, yAxisMax: 100, ...units,
  }) + '} />';
  const amount = [{ dataKey: 'amount', label: '自由现金流', valueSuffix: ' 亿' }];
  const html = renderSafeMarkdown([
    '<box border><row align=start><title size="2xl" tabularNums color="success">+68.7%</title></row>',
    '<text color="secondary" size="xs">对比上一季</text>',
    '<row justify="center"><icon name="arrow-down"/></row>',
    '<box height="8px" background="#eeeeee"><box width="68%" background="#087c6f"/></box></box>',
    '<radio-group value="8"><radio value="3">3年</radio><radio value="8">8年</radio></radio-group>',
    '留存位置 <slider min={0} max={4} value={3} onChange={setValue}/>',
    chart('bar', amount, [{ quarter: 'Q1', amount: -25 }, { quarter: 'Q2', amount: 100 }]),
    chart('line', amount, [{ quarter: 'Q1', amount: 70 }, { quarter: 'Q2', amount: -25 }]),
  ].join('\n'), { assistantRichText: new Map() });
  assert.match(html, /class="chat-rich-title[^"]*chat-rich-number[^"]*chat-rich-tone-success[^"]*"/);
  assert.match(html, /chat-rich-flow-arrow[^>]*>↓/);
  assert.match(html, /role="meter"[^>]*aria-valuenow="68"/);
  assert.match(html, /aria-current="true">8年/);
  assert.match(html, /chat-rich-slider[\s\S]*aria-valuenow="3" style="--rich-progress:75\.000%"/);
  assert.doesNotMatch(html, /setValue/);
  assert.match(html, /--chart-zero:20%/);
  assert.match(html, /--chart-start:0%;--chart-length:20%/);
  assert.match(html, /chat-chart-line[\s\S]*?<polyline/);
  assert.equal((html.match(/<summary>查看数据<\/summary>/g) || []).length, 2);
  assert.match(html, /<td data-chart-sign="negative">-25 亿<\/td>/);

  const missing = renderSafeMarkdown(chart('line', amount, [{ quarter: 'Q1', amount: 70 }, { quarter: 'Q2', amount: null }]), { assistantRichText: new Map() });
  assert.match(missing, /<td><\/td>/);
  assert.doesNotMatch(missing, /<polyline|查看数据/);
  const mixed = renderSafeMarkdown(chart('bar', [...amount, { dataKey: 'share', valueSuffix: '%' }],
    [{ quarter: 'Q1', amount: 70, share: 30 }]), { assistantRichText: new Map() });
  assert.match(mixed, /<td>30%<\/td>/);
  assert.doesNotMatch(mixed, /chat-chart-bar-fill/);
  const sharedUnits = renderSafeMarkdown(chart('bar', [{ dataKey: 'amount' }], [{ quarter: 'Q1', amount: 23 }],
    { valueSuffix: ' 件' }), { assistantRichText: new Map() });
  assert.match(sharedUnits, /chat-chart-bar-value">23 件/);
  assert.match(sharedUnits, /<td>23 件<\/td>/);
});

test('assistant preserves proportional segments only when their widths describe a complete track', () => {
  const render = fills => renderSafeMarkdown(
    '<box height="13px" background="surface-secondary"><row height="100%" gap={0}>' + fills + '</row></box>',
    { assistantRichText: new Map() },
  );
  const first = '<box width="35.8%" background="#7D85DA"/>';
  const second = '<box flex="1" background="#48A9A6"/>';
  const shared = render(first + second);
  assert.match(shared, /role="img" aria-label="比例分布 35\.8%、64\.2%"/);
  assert.match(shared, /--rich-share:35\.8%;--rich-share-color:#7D85DA/);
  assert.match(shared, /--rich-share:64\.2%;--rich-share-color:#48A9A6/);
  assert.match(render(first + second.replace('flex="1"', 'width="64.2%"')), /比例分布 35\.8%、64\.2%/);
  assert.doesNotMatch(render(first + second + second), /chat-rich-share-track/);
  assert.doesNotMatch(render(first + second.replace('flex="1"', 'width="80%"')), /chat-rich-share-track/);
  assert.doesNotMatch(render(first + second.replace('#48A9A6', 'url(https://example.com/fill)')),
    /chat-rich-share-track|url\(/);
  assert.doesNotMatch(render(first + second.replace('/>', '>文字</box>')), /chat-rich-share-track/);
});

test('archived compact bars preserve standalone and stacked proportions', () => {
  const html = renderSafeMarkdown([
    '<card gap={3}>',
    '<box direction="row" height={3} radius="full" clip={true} gap={0}>',
    '<box width="3.182%" background="#3b82f6"/>',
    '<box width="16.752%" background="#ef4444"/>',
    '<box width="80.066%" background="#94a3b8"/></box>',
    '{#each [50,100] as percent}<row><text>{percent}%</text>',
    '<box height={23} background="#0d9488" width={percent+"%"}/></row>{/each}',
    '</card>',
  ].join('\n'), { assistantRichText: new Map() });
  assert.match(html, /比例分布 3\.182%、16\.752%、80\.066%/);
  assert.match(html, /aria-valuenow="50" style="--rich-progress:50%;--rich-bar-color:#0d9488;--rich-bar-height:23px"/);
  assert.match(html, /aria-valuenow="100" style="--rich-progress:100%/);
  assert.doesNotMatch(html, /\{#each|percent\+"/);
});

test('assistant rich-text opt-in preserves code, unknown markup and text after incomplete blocks', () => {
  const source = [
    '示例：',
    '`<Cite ref="turn1search0"/>` 和 \\<Cite ref="turn2search0"/>',
    '',
    '```jsx', '<box><title>示例代码</title></box>', '```',
    '',
    '<box onmouseover="alert(1)"><text>保留 <script>alert(1)</script> 以及符号 &lt;</text>',
    '<svg viewBox="0 0 16 16" onload="alert(1)"><rect width="16" height="16" fill="url(https://example.com)"/><text x="1" y="12">示意</text></svg></box>',
    '<box border>',
    '未闭合之后的正文',
    '',
    '## 后续标题',
  ].join('\n');
  const html = renderSafeMarkdown(source, { assistantRichText: new Map() });

  assert.match(html, /<code>&lt;Cite/);
  assert.match(html, /\\&lt;Cite/);
  assert.match(html, /<pre[\s\S]*?示例代码[\s\S]*?<\/pre>/);
  assert.match(html, /保留 &lt;script&gt;alert\(1\)&lt;\/script&gt;/);
  assert.match(html, /<svg[^>]*viewBox="0 0 16 16"[^>]*><rect width="16" height="16"\/><text x="1" y="12">示意<\/text><\/svg>/);
  assert.doesNotMatch(html, /<script|onmouseover=|onload=|url\(/);
  assert.match(html, /未闭合之后的正文/);
  assert.match(html, /<h3>后续标题<\/h3>/);
  assert.match(renderSafeMarkdown('<box><title>示例</title></box>'), /&lt;box&gt;/);
  const authoredTable = renderSafeMarkdown('<table><tr><td>HTML 示例</td></tr></table>', { assistantRichText: new Map() });
  assert.match(authoredTable, /&lt;table&gt;/);
  assert.doesNotMatch(authoredTable, /<table/);
});

test('assistant rich text recovers truncated cards and file cites while preserving authored code', () => {
  const source = [
    '<box gap={2}>',
    '<row align=start gap={1}><text>保留内容</text></row>',
    '',
    '示例 <text weight="bold">请看 `<Cite ref="turn2search1"/>`</text>。',
    '',
    '<codeblock language="text"><row align=start>完整示例</row></codeblock>',
    '<writingblock id="report" variant="draft">',
    '## 已保存的草稿标题',
    '',
    '草稿正文',
    '</writingblock>',
    '附件 <FileCite ref="turn1file0" line_range_start={12}',
  ].join('\n');
  const html = renderSafeMarkdown(source, { assistantRichText: new Map() });

  assert.match(html, /class="chat-rich-row(?:[\s"])/);
  assert.match(html, /保留内容/);
  assert.match(html, /<code>&lt;Cite ref=/);
  assert.match(html, /<pre[\s\S]*?&lt;row align=start&gt;完整示例&lt;\/row&gt;[\s\S]*?<\/pre>/);
  assert.match(html, /<h3>已保存的草稿标题<\/h3><p>草稿正文<\/p>/);
  assert.match(html, />附件来源 1</);
  assert.doesNotMatch(html, /&lt;box|NFMARKDOWNTOKEN/);
});

test('assistant bare URLs share the existing compact source shortcut and preserve destinations', () => {
  const text = '参考：https://prices.example/stocks/a/、https://docs.example/wiki/Item_(test)?from=a&to=b、[公告](https://docs.example/official)、https://prices.example/stocks/a/。';
  const html = renderSafeMarkdown(text);
  assert.match(html, /^<p>参考：<button[^>]*data-action="open-source-links"/);
  assert.match(html, /<\/button>。<\/p>$/);
  assert.match(html, /aria-label="查看3个来源网站"/);
  assert.match(html, /<span>来源<\/span>/);
  assert.doesNotMatch(html.replace(/<[^>]*>/g, ''), /https?:\/\/|、/);
  const payload = html.match(/data-sources="([^"]+)"/)[1].replaceAll('&quot;', '"').replaceAll('&amp;', '&');
  assert.deepEqual(JSON.parse(payload).map(source => source.href), [
    'https://prices.example/stocks/a/', 'https://docs.example/wiki/Item_(test)?from=a&to=b', 'https://docs.example/official',
  ]);
});

test('bare URL formatting respects punctuation, code, inert readers and browser link rules', () => {
  const markdown = [
    '见（https://docs.example/路径?q=a#section）、以及 <https://video.example/info?id=3>。',
    '另见 (https://docs.example/a_(b)).',
    '',
    '\x60https://raw.example/inline\x60',
    '\x60\x60\x60text', 'https://raw.example/fence', '\x60\x60\x60',
    'https://user:pass@bad.example/page 与 \\https://raw.example/escaped',
    '<a href="https://raw.example/attribute">原始 HTML</a>',
  ].join('\n');
  const html = renderSafeMarkdown(markdown);
  assert.match(html, /https:\/\/docs\.example\/%E8%B7%AF%E5%BE%84\?q=a#section/);
  assert.match(html, /https:\/\/video\.example\/info\?id=3/);
  assert.match(html, /https:\/\/docs\.example\/a_\(b\)&quot;/);
  assert.match(html, /<code>https:\/\/raw\.example\/inline<\/code>/);
  assert.match(html, /&lt;a href=&quot;https:\/\/raw\.example\/attribute/);
  for (const attrs of html.matchAll(/data-sources="([^"]+)"/g)) {
    assert.doesNotMatch(attrs[1], /raw\.example|bad\.example/);
  }
  const inert = renderSafeMarkdown('保留 https://raw.example/inert', { inert: true });
  assert.match(inert, /https:\/\/raw\.example\/inert/);
  assert.doesNotMatch(inert, /data-action="open-source-links"/);
});

test('consecutive bare reference lines collect in one compact source shortcut', () => {
  const html = renderSafeMarkdown('正文结束。\n参考：\n- https://a.example/data\n- https://b.example/report。\n\n后续正文。');
  assert.equal((html.match(/data-action="open-source-links"/g) || []).length, 1);
  assert.match(html, /aria-label="查看2个来源网站"/);
  assert.match(html, /后续正文。/);
  assert.doesNotMatch(html.replace(/<[^>]*>/g, ''), /https?:\/\//);
});

test('imported ChatGPT cite controls recover exact reference ids without exposing raw widget markup', () => {
  const marker = '\uE200genui\uE202{"citation":{"ref":"turn7view0"}}\uE201';
  const line = '来自原文 ' + marker + ' 与 <Cite refs={["turn4search4","turn12search1"]}/>。';
  const options = { assistantRichText: new Map(), recoverImportedCitations: true };
  const html = renderSafeMarkdown(line, options);
  assert.equal((html.match(/data-action="resolve-imported-citation"/g) || []).length, 3);
  for (const ref of ['turn7view0', 'turn4search4', 'turn12search1']) {
    assert.ok(html.includes('data-references="[&quot;' + ref + '&quot;]"'), ref);
  }
  assert.match(html, />来源 1<\/button>/);
  assert.doesNotMatch(renderSafeMarkdown(line, { ...options, inert: true }), /resolve-imported-citation/);
  assert.doesNotMatch(renderSafeMarkdown('\x60' + marker + '\x60', options), /resolve-imported-citation/);
});

test('assistant reply combines naked, labeled, widget and retained citations into one footer', async () => {
  const { renderReplySourcesFooter } = await import('../src/safe-markdown.mjs');
  const replySources = { links: [], references: new Set() };
  const options = { assistantRichText: new Map(), recoverImportedCitations: true, replySources };
  const first = renderSafeMarkdown(
    '核对过的正文 [公告](https://docs.example/a)\n\n参考：\n- https://source.example/one\n- https://docs.example/a',
    options);
  const second = renderSafeMarkdown(
    '仍保留标签 <Link url="https://extras.example/two" title="公开说明"/>，引用 <Cite ref="turn7view0"/>。\n\n' +
    '\uE200genui\uE202{"citation":{"ref":"turn4search4"}}\uE201', options);
  assert.doesNotMatch(first + second, /data-action="(?:resolve-imported-citation|open-source-links|open-source-link)"|chat-rich-cite/);
  assert.match(second, /公开说明/);
  const footer = renderReplySourcesFooter(replySources);
  assert.equal((footer.match(/class="chat-source-shortcut chat-reply-source-trigger"/g) || []).length, 1);
  assert.match(footer, /data-references="\[&quot;turn7view0&quot;,&quot;turn4search4&quot;\]"/);
  assert.match(footer, /<span>来源<\/span>/);
  assert.equal((footer.match(/https:\/\/docs\.example\/a/g) || []).length, 1);
  assert.match(footer, /source\.example\/one/);
  assert.match(footer, /extras\.example\/two/);
  assert.equal(renderReplySourcesFooter({ links: [], references: new Set() }), '');
});

test('ChatGPT URL and navigation markers use the one reply source footer', async () => {
  const { renderReplySourcesFooter } = await import('../src/safe-markdown.mjs');
  const marker = (kind, label, value) => '\uE200' + kind + '\uE202' + label + '\uE202' + value + '\uE201';
  const direct = marker('url', '原帖', 'https://forum.example/posts/42?start=1&view=all');
  const referenced = marker('url', '官方说明', 'turn93search4');
  const list = marker('navlist', '更多报道', 'turn93search4,turn94news0\uE205附注');
  const unsafe = marker('url', '外部资料', 'https://user:secret@unsafe.example/');
  const replySources = { links: [], references: new Set() };
  const opts = { assistantRichText: new Map(), recoverImportedCitations: true, replySources };
  const html = renderSafeMarkdown(['保留引用前的原文', '', direct, '', referenced + list, '', unsafe,
    '\x60' + direct + '\x60'].join('\n'), opts);
  assert.doesNotMatch(html, /访问链接|相关链接|data-action="open-source-links"/);
  assert.match(html, /<p>保留引用前的原文<\/p>/);
  assert.match(html, /<code>[\s\S]*forum\.example\/posts\/42/);
  assert.deepEqual(replySources.links, [{ href: 'https://forum.example/posts/42?start=1&view=all', label: '原帖' }]);
  assert.deepEqual([...replySources.references], ['turn93search4', 'turn94news0']);
  const footer = renderReplySourcesFooter(replySources);
  assert.equal((footer.match(/chat-reply-source-trigger/g) || []).length, 1);
  assert.match(footer, />来源<\/span>/);
  assert.doesNotMatch(footer, /unsafe\.example|user:secret/);
});
test('signed chart marks and exact values share the sign, while ordinary data keeps its series colors', () => {
  const renderChart = (chartType, values, bounds = {}) => renderSafeMarkdown('<chart content={' + JSON.stringify({
    chartType, xKey: 'quarter', series: [{ dataKey: 'value', valueSuffix: ' 亿' }],
    data: values.map((value, index) => ({ quarter: 'Q' + index, value })), ...bounds,
  }) + '} />', { assistantRichText: new Map() });

  const cashFlow = renderChart('bar', [147.88, '-76.04', 0], { yAxisMin: -450, yAxisMax: 200 });
  assert.match(cashFlow, /class="chat-chart-bar-row chat-chart-series-0" data-chart-sign="positive"[^>]*>.*?147\.88 亿/);
  assert.match(cashFlow, /class="chat-chart-bar-row chat-chart-series-0" data-chart-sign="negative"[^>]*>.*?-76\.04 亿/);
  assert.match(cashFlow, /class="chat-chart-bar-row chat-chart-series-0" data-chart-sign="zero"[^>]*>.*?>0 亿/);
  assert.match(cashFlow, /<td data-chart-sign="negative">-76\.04 亿<\/td>/);
  assert.match(cashFlow, /<span data-chart-sign="positive">200 亿<\/span>/);
  assert.doesNotMatch(renderChart('bar', [0, 12, 64]), /data-chart-sign/);
  assert.match(renderChart('bar', [-5, -3]), /data-chart-sign="negative"/);
  assert.match(renderChart('bar', ['+5', '−2']), /<td data-chart-sign="negative">−2 亿<\/td>/);
  assert.match(renderChart('bar', [3, 12], { yAxisMin: -20 }), /data-chart-sign="positive"/);

  const trend = renderChart('line', [10, -10, 0]);
  assert.match(trend, /<polyline data-chart-sign="positive" points="10,10 165,108"/);
  assert.match(trend, /<polyline data-chart-sign="negative" points="165,108 320,206 630,108"/);
  assert.match(trend, /<circle data-chart-sign="zero"/);
  assert.doesNotMatch(renderChart('line', [40, 60]), /data-chart-sign/);
});
test('imported ChatGPT templates show repeated rows and saved calculations without source syntax', () => {
  const html = renderSafeMarkdown([
    '{@body const [price,setPrice]=DIL.useState(200)}',
    '<card gap={3}>',
    '<title>情景测算</title>',
    '<slider min={150} max={300} value={price} onChange={setPrice}/>',
    '<table><table-row><table-cell>情景</table-cell><table-cell>金额</table-cell></table-row>',
    '{#each [{name:"持平",p:0},{name:"下跌8%",p:-8}] as item,index}',
    '<table-row><table-cell>{item.name}</table-cell><table-cell>{(price*(1+item.p/100)).toFixed(1)}万</table-cell></table-row>',
    '{/each}</table>',
    '{#each [{name:"修改",n:155},{name:"未跟踪",n:3900}] as item,i}',
    '{#if i>0}<divider/>{/if}<row><text>{item.name}</text><spacer/><text>{item.n.toLocaleString("en-US")}</text><text>{(item.n/4871*100).toFixed(1)}%</text></row>',
    '{/each}</card>',
    '',
    '卡片之后的正文。',
  ].join('\n'), { assistantRichText: new Map() });
  assert.match(html, /class="chat-rich-box chat-rich-card"/);
  assert.match(html, />持平</);
  assert.match(html, />200\.0万</);
  assert.match(html, />184\.0万</);
  assert.match(html, />3,900</);
  assert.match(html, />80\.1%</);
  assert.match(html, /卡片之后的正文/);
  assert.doesNotMatch(html, /\{@body|\{#each|item\.name|setPrice/);
});

test('archived templates escape literal markup and keep unsupported instructions behind a source disclosure', () => {
  const html = renderSafeMarkdown([
    '{@body const [title,setTitle]=DIL.useState("<img src=x onerror=alert(1)>")}',
    '<card><text>{title}</text></card>',
    '',
    '<card>{#if Math.constructor("return 1")()}<text>不应显示</text>{/if}</card>',
    '',
    '这里讨论代码 `{#each items as item}`。',
  ].join('\n'), { assistantRichText: new Map() });
  assert.match(html, /&lt;img src=x onerror=alert\(1\)&gt;/);
  assert.doesNotMatch(html, /<img|<script/);
  assert.match(html, /<details class="chat-chart-data chat-rich-source"><summary>查看原始组件<\/summary>/);
  assert.doesNotMatch(html.replace(/<details[\s\S]*?<\/details>/g, ''), /Math\.constructor|不应显示/);
  assert.match(html, /<code>\{#each items as item\}<\/code>/);
});

test('archived template expansion limits repeated computed text', () => {
  const seed = 'a'.repeat(1000);
  const declarations = ['const a0="' + seed + '"'];
  for (let index = 1; index <= 12; index += 1) {
    declarations.push('const a' + index + '=a' + (index - 1) + '+a' + (index - 1));
  }
  const html = renderSafeMarkdown('{@body ' + declarations.join(';') + '}\n<card><text>{a12}</text></card>',
    { assistantRichText: new Map() });
  assert.ok(html.length < 4096);
  assert.match(html, /查看原始组件/);
});
