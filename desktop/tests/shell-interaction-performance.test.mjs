import test from 'node:test';
import assert from 'node:assert/strict';
import {existsSync} from 'node:fs';
import {mkdtemp,writeFile,readFile,rm} from 'node:fs/promises';
import {tmpdir} from 'node:os'; import {join,resolve,dirname,basename} from 'node:path'; import {pathToFileURL,fileURLToPath} from 'node:url'; import {spawn} from 'node:child_process';
const chrome=process.platform==='win32' ? 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe' : '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome';
test('shell controls keep long conversations connected and settings navigation stays error free', { skip: !existsSync(chrome), timeout: 40000 }, async () => {
const dir=await mkdtemp(join(tmpdir(),'nfai-click-'));
const baseline = process.env.NANFENG_INTERACTION_BASELINE === '1';
const src=fileURLToPath(new URL(baseline ? '../dist/' : '../src/',import.meta.url));
const script=`try {
 const errors=[];addEventListener('error',e=>errors.push(String(e.error||e.message)));addEventListener('unhandledrejection',e=>errors.push(String(e.reason)));
 await import(${JSON.stringify(pathToFileURL(src+'app.mjs').href)});
 await new Promise(r=>setTimeout(r,100));
 const state=globalThis.__nanfengDesktopWorkState;
 const conversation={id:'interaction-fixture',title:'点击性能样本',revision:1,createdAt:'2026-09-18T00:00:00Z',messages:Array.from({length:150},(_,i)=>({id:'message-'+i,role:i%2?'assistant':'user',createdAt:'2026-09-18T00:00:00Z',blocks:[{kind:'TEXT',text:'样本定位词。'+('第'+i+'段正文。').repeat(80)+'\\n\\n'+String.fromCharCode(96).repeat(3)+'js\\nconst example = 42;\\n'+String.fromCharCode(96).repeat(3)}]}))};
 state.current={summary:{id:'performance',name:'性能样本'},exchange:{conversations:[conversation],projects:[],knowledge:[],memory:[],relations:[],assets:[]}};state.selectedConversationId=conversation.id;state.pane='chat';
 const action=name=>{const button=document.querySelector('[data-action="'+name+'"]');if(!button)throw Error('missing '+name);button.click();};
 action('toggle-rail');await new Promise(r=>setTimeout(r,0));
 const scroll=document.querySelector('.chat-scroll');scroll.style.height='500px';scroll.style.flex='none';scroll.style.overflow='auto';scroll.getBoundingClientRect();scroll.scrollTop=600;const initialTop=scroll.scrollTop;
 let detachments=0;const observer=new MutationObserver(rs=>{for(const r of rs)for(const n of r.removedNodes)if(n===scroll||n.contains?.(scroll))detachments++});observer.observe(document.querySelector('#app'),{childList:true,subtree:true});
 const timing=[];for(const actionName of ['toggle-conversation-batch-edit','toggle-batch-conversation','request-batch-conversation-delete','close-dialog']){const start=performance.now();action(actionName);document.body.getBoundingClientRect();await new Promise(r=>setTimeout(r,0));timing.push({action:actionName,ms:performance.now()-start});}
 const retainedFacts={detachments,initialTop,same:scroll===document.querySelector('.chat-scroll'),top:scroll.scrollTop};
 const controls=[];
 const click=async selector=>{const button=document.querySelector(selector);if(!button)throw Error('missing '+selector);const start=performance.now();button.click();document.body.getBoundingClientRect();await new Promise(r=>setTimeout(r,0));controls.push({action:button.dataset.action,detail:button.dataset.page||button.dataset.picker||'',ms:performance.now()-start});};
 const act=name=>'[data-action="'+name+'"]';
 await click(act('toggle-batch-select-all'));await click(act('toggle-batch-select-all'));await click(act('toggle-conversation-batch-edit'));
 for(const name of ['toggle-composer-add','toggle-p6g-model-picker']){await click(act(name));await click(act(name));}
 await click(act('open-conversation-row-menu'));await click(act('context-menu-rename'));
 const titleInput=document.querySelector('[data-inline-conversation-rename]');if(!titleInput)throw Error('inline rename input missing');titleInput.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape',bubbles:true,cancelable:true}));await new Promise(r=>setTimeout(r,0));if(state.inlineConversationRename)throw Error('Escape must cancel inline rename');
 await click(act('open-conversation-row-menu'));await click(act('context-menu-delete'));await click(act('close-dialog'));
 const chatDetachments=detachments;observer.disconnect();
 state.settingsCapabilities={...state.settingsCapabilities,ordinaryChatPersonalization:true};
 await click(act('show-settings'));
 const inputText=(selector,value)=>{
  const element=document.querySelector(selector);if(!element)throw Error('missing '+selector);
  element.value=value;element.dispatchEvent(new Event('input',{bubbles:true}));
 };
 const saveAppearance=(name,pending)=>{
  const button=document.querySelector(act(name));if(!button)throw Error('missing '+name);
  const paint=document.createElement('span');
  paint.style.backgroundColor=pending?'var(--accent-orange-soft)':'var(--control-selected-surface)';
  paint.style.color=pending?'var(--control-accent-text)':'var(--secondary-text)';
  document.body.append(paint);
  const expected=getComputedStyle(paint).backgroundColor;
  const expectedColor=getComputedStyle(paint).color;paint.remove();
  const actual=getComputedStyle(button).backgroundColor;
  if(button.disabled===pending||actual!==expected||actual==='rgb(255, 255, 255)'||getComputedStyle(button).color!==expectedColor)throw Error(name+' state '+pending+' actual '+actual+' expected '+expected+' disabled='+button.disabled);
 };
 saveAppearance('save-personalization',false);
 const nickname=document.querySelector('#personalization-nickname').value;
 inputText('#personalization-nickname',nickname+'修改');
 saveAppearance('save-personalization',true);
 inputText('#personalization-nickname',nickname);
 saveAppearance('save-personalization',false);
 await click(act('open-custom-instructions-fullscreen'));
 saveAppearance('save-custom-instructions-fullscreen',false);
 const instructions=document.querySelector('#personalization-instructions-fullscreen').value;
 inputText('#personalization-instructions-fullscreen',instructions+'取消的修改');
 saveAppearance('save-custom-instructions-fullscreen',true);
 await click('.custom-instructions-fullscreen '+act('close-dialog'));
 saveAppearance('save-personalization',false);
 await click(act('open-custom-instructions-fullscreen'));
 inputText('#personalization-instructions-fullscreen',instructions+'保存的修改');
 saveAppearance('save-custom-instructions-fullscreen',true);
 await click(act('save-custom-instructions-fullscreen'));
 saveAppearance('save-personalization',false);
 await click(act('open-settings-page')+'[data-page="model"]');
 await click(act('open-settings-page')+'[data-page="model-configuration"]');
 saveAppearance('save-model-service-settings',false);
 inputText('#model-service-api-key','synthetic-fixture');
 saveAppearance('save-model-service-settings',true);
 inputText('#model-service-api-key','');
 saveAppearance('save-model-service-settings',false);
 await click(act('open-settings-page')+'[data-page="personalization"]');
 const seenPages=new Set(), queued=new Map();
 const collect=parent=>{for(const button of document.querySelectorAll('[data-action="open-settings-page"]'))if(!button.disabled&&!seenPages.has(button.dataset.page)&&!queued.has(button.dataset.page))queued.set(button.dataset.page,parent);};
 collect('personalization');
 for(let pass=0;queued.size&&pass<40;pass++){
  const [page,parent]=queued.entries().next().value;queued.delete(page);
  const selector=act('open-settings-page')+'[data-page="'+page+'"]';
  if(!document.querySelector(selector)&&parent)await click(act('open-settings-page')+'[data-page="'+parent+'"]');
  if(!document.querySelector(selector))throw Error('inaccessible settings page '+page);
  seenPages.add(page);await click(selector);collect(page);
 }
 for(const picker of ['mode','fontSize','themeColor']){await click(act('open-settings-picker')+'[data-picker="'+picker+'"]');await click(act('dismiss-settings-picker'));}
 await click(act('show-chat'));
 for(const name of ['show-reminders','show-transcription','show-work','show-projects','show-knowledge','show-memory','show-chat']){if(document.querySelector(act(name)))await click(act(name));}
 const history = Array.from({length:1188}, (_, index) => ({id:'history-'+index,
   title:'合成历史 '+index, revision:1, createdAt:conversation.createdAt, messages:[]}));
 state.current = {...state.current, exchange:{...state.current.exchange, conversations:[conversation,...history]}};
 if(!document.querySelector(act('show-chat'))) await click(act('toggle-rail'));
 await click(act('show-chat'));
 const historySize = document.querySelectorAll('[data-conversation-row]').length;
 const sidebarScroll = document.querySelector('.chat-sidebar-scroll');
 const lastRow = sidebarScroll.querySelector('[data-conversation-row]:last-child:last-of-type');
 lastRow.scrollIntoView({block:'center'});
 const rowBounds = lastRow.getBoundingClientRect();
 const listBounds = sidebarScroll.getBoundingClientRect();
 if(rowBounds.top >= listBounds.bottom || rowBounds.bottom <= listBounds.top) throw Error('offscreen history row is unreachable');
 sidebarScroll.scrollTop = 0;
 const large = [];
 const paint = () => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)));
 const measure = async (name, action) => {
  const start = performance.now();
  action();
  const syncMs = performance.now() - start;
  await paint();
  large.push({name,syncMs,frameMs:performance.now()-start});
 };
 const press = name => document.querySelector(act(name)).click();
 await measure('进入批量', () => press('toggle-conversation-batch-edit'));
 const selectedCheckbox = document.querySelector('.chat-batch-select');
 selectedCheckbox.focus();
 await measure('勾选一项', () => selectedCheckbox.click());
 const batchRetained = selectedCheckbox.isConnected && document.activeElement === selectedCheckbox;
 if(document.querySelectorAll('.chat-batch-select[aria-checked="true"]').length !== 1) throw Error('wrong single selection');
 await measure('全选', () => press('toggle-batch-select-all'));
 if(document.querySelectorAll('.chat-batch-select[aria-checked="true"]').length !== historySize) throw Error('wrong select all');
 await measure('取消全选', () => press('toggle-batch-select-all'));
 if(!document.querySelector(act('request-batch-conversation-delete')).disabled) throw Error('empty selection can delete');
 await measure('完成批量', () => press('toggle-conversation-batch-edit'));
 inputText('#chat-composer','性能验证草稿');
 const beforeSettings = document.querySelector('.chat-scroll');
 await measure('打开设置', () => press('show-settings'));
 await measure('设置返回聊天', () => press('show-chat'));
 const keptAfterSettings = document.querySelector('.chat-scroll') === beforeSettings;
 if(document.querySelector('#chat-composer').value !== '性能验证草稿') throw Error('draft lost after settings');
 await measure('打开搜索', () => document.querySelector('#chat-search').dispatchEvent(new FocusEvent('focusin',{bubbles:true})));
 if(!document.querySelector('#full-search-input')) throw Error('search page not visible');
 await measure('搜索返回聊天', () => press('close-search'));
 await measure('打开定时任务', () => press('show-reminders'));
 if(!document.querySelector('.utility-pane-panel')) throw Error('reminders not visible');
 await measure('打开转写', () => press('show-transcription'));
 if(!document.querySelector('.transcription-page')) throw Error('transcription not visible');
 await measure('转写返回聊天', () => press('show-chat'));
 await measure('打开会话内查找', () => document.dispatchEvent(new KeyboardEvent('keydown', {bubbles:true,ctrlKey:true,key:'f'})));
 inputText('#conversation-find-input','样本定位词');
 for(let attempt=0;!document.querySelector('.find-active') && attempt<80;attempt++) await new Promise(r=>setTimeout(r,25));
 const beforeFind = document.querySelector('.chat-scroll');
 const firstMatch = document.querySelector('.find-active')?.dataset.messageId;
 await measure('查找下一处', () => press('conversation-find-next'));
 const keptAfterFind = document.querySelector('.chat-scroll') === beforeFind;
 if(!firstMatch || firstMatch === document.querySelector('.find-active')?.dataset.messageId) throw Error('find did not move');
 await measure('关闭会话内查找', () => press('close-conversation-find'));
 press('show-settings');
 const updated = {...conversation, revision:2, messages:[{id:'updated-message',role:'user',createdAt:conversation.createdAt,
   blocks:[{kind:'TEXT',text:'设置打开期间更新的会话'}]}]};
 state.current = {...state.current, exchange:{...state.current.exchange, conversations:[updated,...history]}};
 press('show-chat');
 if(!document.querySelector('article[data-message-id="updated-message"]')) throw Error('return showed a stale chat snapshot');
 document.body.setAttribute('data-result',JSON.stringify({...retainedFacts,chatDetachments,timing,controls,pages:[...seenPages],large,historySize,batchRetained,keptAfterSettings,keptAfterFind,errors})); }
 catch(error){document.body.setAttribute('data-result',JSON.stringify({error:String(error),stack:error.stack}));}`;
const styles=['styles.css','chat-shell.css','image-preview.css'].map(x=>'<link rel="stylesheet" href="'+pathToFileURL(src+x).href+'">').join('');
await writeFile(join(dir,'index.html'),`<!doctype html><meta charset="utf-8">${styles}<main id="app" class="app-shell"></main><script type="module">${script}</script>`);
const child=spawn(chrome,['--headless=new','--allow-file-access-from-files','--disable-gpu','--no-first-run','--disable-background-networking','--disable-sync',`--user-data-dir=${dir}/profile`,'--remote-debugging-port=0','about:blank'],{stdio:'ignore'});
let ws;
try {
 let port; for(let i=0;i<100&&!port;i++){try{port=(await readFile(dir+'/profile/DevToolsActivePort','utf8')).split('\n')[0]}catch{await new Promise(r=>setTimeout(r,100))}}
 const tabs=await (await fetch('http://127.0.0.1:'+port+'/json/list')).json();
 ws=new WebSocket(tabs.find(t=>t.type==='page').webSocketDebuggerUrl);await new Promise((r,j)=>{ws.onopen=r;ws.onerror=j});let id=0;const pending=new Map();ws.onmessage=e=>{const m=JSON.parse(e.data);if(pending.has(m.id)){const [r,j]=pending.get(m.id);pending.delete(m.id);m.error?j(m.error):r(m.result)}};
 const call=(method,params={})=>new Promise((r,j)=>{pending.set(++id,[r,j]);ws.send(JSON.stringify({id,method,params}))});
 await call('Emulation.setCPUThrottlingRate',{rate:4});
 await call('Emulation.setDeviceMetricsOverride',{width:1280,height:900,deviceScaleFactor:1,mobile:false});
 await call('Page.navigate',{url:pathToFileURL(join(dir,'index.html')).href});
 let result;for(let i=0;i<150&&!result;i++){await new Promise(r=>setTimeout(r,100));result=(await call('Runtime.evaluate',{expression:'document.body?.getAttribute("data-result")',returnByValue:true})).result?.value;}
 assert.ok(result,'full application fixture must complete');
 const facts=JSON.parse(result);
 if(process.env.NANFENG_CLICK_REPORT)await writeFile(process.env.NANFENG_CLICK_REPORT,JSON.stringify(facts,null,2));
 assert.equal(facts.error,undefined);
 assert.deepEqual(facts.errors,[]);
 assert.equal(facts.chatDetachments,0);
 assert.ok(facts.pages.length>=17);
 assert.ok(facts.controls.length>=30);
 assert.equal(facts.detachments,0,'batch and dialog clicks must never detach the long transcript');
 assert.equal(facts.same,true);
 assert.equal(facts.top,facts.initialTop);
 assert.equal(facts.initialTop,600);
 assert.equal(facts.timing.length,4);
 assert.equal(facts.historySize,1189);
 if(!baseline) {
  assert.equal(facts.batchRetained,true,'selecting a row keeps the focused checkbox connected');
  assert.equal(facts.keptAfterSettings,true,'returning to unchanged chat reuses its transcript');
  assert.equal(facts.keptAfterFind,true,'moving to another match reuses its highlighted transcript');
 }
}finally{ws?.close();const exited=child.exitCode!==null||child.signalCode!==null?Promise.resolve():new Promise(r=>child.once('exit',r));child.kill('SIGTERM');await exited;const target=resolve(dir);if(dirname(target)!==resolve(tmpdir())||!basename(target).startsWith('nfai-click-'))throw Error('unsafe temporary profile path');await rm(target,{recursive:true,force:true})}

});
