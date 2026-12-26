import assert from 'node:assert/strict';
import test from 'node:test';
import { parseRetrievalGrant } from '../src/retrieval-budget.mjs';

test('only an explicit positive decimal authorizes a retrieval grant', () => {
  for (const value of ['', '0', '0.001', '-2', '+2', '1e6', '9000000000.01', '1,234', 'Infinity']) {
    assert.equal(parseRetrievalGrant(value), null);
  }
  assert.equal(parseRetrievalGrant(' 1.01 '), 1_010_000);
  assert.equal(parseRetrievalGrant('0.10'), 100_000);
  assert.equal(parseRetrievalGrant('5'), 5_000_000);
});
import { assistantMessageMarkdown, conversationFindMatches } from '../src/desktop-parity-preferences.mjs';
import { messagePlainText, renderAssistantDetail, renderChatFirstShell } from '../src/chat-shell.mjs';

test('failed receipt is local text with scope and mixed charges, never a completed answer', () => {
  const message = { id:'a', role:'assistant', delivery:'UNKNOWN', blocks:[], createdAt:'2026-12-20T00:00:00Z',
    accountingCalls:[{callId:'first',role:'RETRIEVAL',chargeMicros:1000000,currencyCode:'CNY',costSource:'PROVIDER_RESPONSE'},
      {callId:'second',role:'RETRIEVAL',status:'STREAM_PENDING'}] };
  const data = { summary:{id:'w',title:'w'}, exchange:{projects:[],knowledge:[],memory:[],relations:[],
    conversations:[{id:'c',title:'回读',revision:1,messages:[message]}]},
    localRetrievalReceipts:{a:{budget:'检索预算 ¥3 · 已用 ¥1 + 未知 · 剩余待确认',planned:8,covered:1,evidence:['发布日期 <script>bad()</script>\n来源：https://python.org/']}} };
  const render = () => renderChatFirstShell({data,native:true,selectedConversationId:'c',pane:'chat',status:'',error:'',connection:{}});
  const html = render();
  const details = () => renderAssistantDetail(message, data.localRetrievalReceipts.a, 'retrieval');
  assert.match(html, /data-action="open-assistant-retrieval".*aria-label="查看检索 1\/8 项"/);
  assert.doesNotMatch(html, /chat-reasoning|retry-ordinary-chat|发布日期|检索预算 ¥3|https:\/\/python.org/);
  assert.match(html, /¥1\.0+ \+ 未知/);
  assert.match(details(), /检索预算 ¥3 · 已用 ¥1 \+ 未知 · 剩余待确认/);
  assert.match(details(), /发布日期 &lt;script&gt;/);
  assert.match(details(), /https:\/\/python.org\//);
  assert.doesNotMatch(details(), /<script>bad/);
  for (const delivery of ['RUNNING','COMPLETE','CANCELLED']) {
    message.delivery=delivery;
    data.localRetrievalReceipts={a:{planned:8,covered:4,evidence:['A4 证据'],batches:[{callId:'first',ids:['A4'],evidence:['A4 证据']}]}};
    assert.match(details(),/第 1 批.*¥1/);
    assert.match(details(),/A4 证据/);
  }
  data.localRetrievalReceipts={a:{planned:null,evidence:[]}};
  assert.match(details(),/没有可回读的完整检索证据/);
  assert.doesNotMatch(details(),/发布日期/);
  assert.equal(message.blocks.length,0);
});

test('a paused answer keeps its retry action while details and sources stay in the dialog', () => {
  const message = {id:'m',attemptId:'task',role:'assistant',delivery:'FAILED',safeErrorCode:'WEB_SEARCH_SCOPE_INCOMPLETE',
    createdAt:'2026-12-20T00:00:00Z',blocks:[{type:'text',text:'原模型保留的回答'}]};
  const data={summary:{id:'w',title:'w'},exchange:{projects:[],knowledge:[],memory:[],relations:[],
    conversations:[{id:'c',title:'合成',revision:1,messages:[message]}]},
    localRetrievalReceipts:{m:{planned:7,covered:6,remaining:'待确认范围 A6',pauseReason:'部分事项缺少匹配的编号或来源',
      batches:[{ids:['A5','A7'],evidence:['A7 主题\n已检索：**已检索**：资料摘要。\n来源：https://example.org/report']} ]}}};
  for (const delivery of ['FAILED','COMPLETE','CANCELLED','RUNNING','FAILED']) {
    message.delivery=delivery;
    const html=renderChatFirstShell({data,native:true,selectedConversationId:'c',pane:'chat',status:'',error:'',connection:{}});
    const detail = renderAssistantDetail(message, data.localRetrievalReceipts.m, 'retrieval');
    assert.match(html, /data-action="open-assistant-retrieval".*查看检索 6\/7 项/);
    assert.ok(html.indexOf('原模型保留的回答') > html.indexOf('chat-process-row'));
    assert.doesNotMatch(html, /部分事项缺少|资料摘要|待确认范围|chat-reasoning/);
    assert.match(detail, /检索 6\/7 项 · 部分事项缺少匹配的编号或来源/);
    assert.match(detail, /待确认范围 A6/);
    assert.match(detail, /已检索：资料摘要。/);
    assert.match(detail, /data-action="open-source-links"/);
    assert.doesNotMatch(detail, /已检索：\*\*|<p>来源：https|retry-ordinary-chat/);
    if (delivery==='FAILED') {
      assert.doesNotMatch(html,/回答未完成|联网搜索未完成/);
      assert.match(html,/继续检索（可能收费）/);
    }
  }
});

test('process controls are scoped to their message and never add detail text to copy, share or find', () => {
  const a = { id:'a', role:'assistant', blocks:[
    {kind:'REASONING', text:'第一段思考'}, {kind:'TEXT', text:'回答正文'}, {kind:'REASONING', text:'第二段思考'}
  ] };
  const b = { id:'b', role:'assistant', blocks:[{kind:'REASONING', text:'另一个思考'}] };
  const c = { id:'c', role:'assistant', blocks:[{kind:'REASONING', text:'   '}, {kind:'TEXT', text:'普通回答'}] };
  const conversation = {id:'chat',title:'合成',messages:[a,b,c]};
  const receipt = {planned:8,covered:1,batches:[{reused:true,ids:['A1'],evidence:['合成证据']}]};
  const data = { summary:{id:'w'}, exchange:{projects:[],knowledge:[],memory:[],relations:[], conversations:[conversation]},
    localRetrievalReceipts:{a:receipt} };
  const html = renderChatFirstShell({data,native:true,selectedConversationId:'chat',pane:'chat',status:'',error:'',connection:{}});
  assert.equal(html.match(/class="chat-process-row"/g)?.length, 2);
  assert.equal(html.match(/class="chat-process-button"/g)?.length, 3);
  assert.match(html, /open-assistant-reasoning" data-message-id="a"[^]*open-assistant-retrieval" data-message-id="a"[^]*回答正文/);
  assert.doesNotMatch(html, /第一段思考|第二段思考|合成证据|另一个思考/);
  const reasoning = renderAssistantDetail(a, receipt, 'reasoning');
  assert.match(reasoning, /role="dialog"[^]*关闭思考过程[^]*第一段思考[^]*第二段思考/);
  assert.doesNotMatch(reasoning, /合成证据|另一个思考|回答正文/);
  const retrieval = renderAssistantDetail(a, receipt, 'retrieval');
  assert.match(retrieval, /关闭检索详情[^]*复用 · 原费用[^]*金额未知[^]*合成证据/);
  assert.doesNotMatch(retrieval, /第一段思考|回答正文/);
  assert.equal(renderAssistantDetail(b, null, 'retrieval'), '');
  assert.equal(renderAssistantDetail(c, null, 'reasoning'), '');
  assert.equal(messagePlainText(a), '回答正文');
  assert.equal(messagePlainText(b), '');
  assert.doesNotMatch(assistantMessageMarkdown(conversation, 'a'), /思考|合成证据/);
  assert.deepEqual(conversationFindMatches(conversation, '思考'), []);
});
