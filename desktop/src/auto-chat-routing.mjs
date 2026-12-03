import { attachmentReadingRecipients } from "./attachment-input-policy.mjs";
import { ATTACHMENT_DOCUMENT_MIME_TYPES } from "./attachment-document-types.mjs";
import { relayCoreNeedsCompanion } from "./relaycore-models.mjs";
export const AUTO_PLANS = Object.freeze({"DEFAULT_TEXT": ["RELAYCORE_GPT_6_2_SOL", "RELAYCORE_GEMINI_4_HYDROGEN", "DEEPSEEK_V4_FLASH", "RELAYCORE_SONNET_5_5", "QWEN_3_7_PLUS", "GLM_5_3_FLASH", "QWEN_3_8_FLASH", "RELAYCORE_GEMINI_4_CARBON", "DEEPSEEK_V4_PRO", "GLM_5_3", "QWEN_4_MAX", "RELAYCORE_OPUS_5_5", "RELAYCORE_GPT_6_2_ASTRA", "CLAUDE_SONNET_5_5", "GPT_6_LUNA", "CLAUDE_HAIKU_5_5", "GPT_6_2_SOL", "CLAUDE_OPUS_5_5", "GEMINI_4_HYDROGEN"], "COMPLEX_REASONING": ["RELAYCORE_GPT_6_2_ASTRA", "RELAYCORE_OPUS_5_5", "RELAYCORE_GPT_6_2_SOL", "DEEPSEEK_V4_PRO", "QWEN_4_MAX", "GLM_5_3", "RELAYCORE_GEMINI_4_CARBON", "RELAYCORE_SONNET_5_5", "RELAYCORE_GEMINI_4_HYDROGEN", "DEEPSEEK_V4_FLASH", "QWEN_3_7_PLUS", "GLM_5_3_FLASH", "QWEN_3_8_FLASH", "CLAUDE_OPUS_5_5", "GPT_6_2_SOL", "CLAUDE_SONNET_5_5", "GPT_6_LUNA", "CLAUDE_HAIKU_5_5", "GEMINI_4_HYDROGEN"], "ATTACHMENT": ["QWEN_3_7_PLUS", "DEEPSEEK_V4_FLASH", "QWEN_3_8_FLASH", "QWEN_4_MAX", "GLM_5_3_FLASH", "DEEPSEEK_V4_PRO", "GLM_5_3", "GEMINI_4_HYDROGEN", "GPT_6_LUNA", "CLAUDE_SONNET_5_5", "GPT_6_2_SOL", "CLAUDE_OPUS_5_5", "CLAUDE_HAIKU_5_5"]});
export function autoTask(text = '', mimeTypes = []) {
  return mimeTypes.length ? 'ATTACHMENT' : text.length >= 2400 || /深入分析|深度分析|系统分析|完整方案|方案设计|架构设计|重构|代码审计|根因|权衡|情景分析|风险传导|投资分析|估值分析|长期规划|多步骤推理|复杂推理|调试|复杂项目|报错|\b(?:debug|bug|stacktrace|exception|compile|architecture|root[ -]?cause|audit|trade[ -]?offs?|migration|refactor|deep analysis|multi[ -]?step reasoning)\b/i.test(text) ? 'COMPLEX_REASONING' : 'DEFAULT_TEXT';
}
export function autoCandidate(settings = [], {text = '', mimeTypes = [], webSearchEnabled = false} = {}) {
  const enabled = settings.filter(service => service.enabled && (service.credentialStored === true || service.credentialStatus === 'STORED'));
  const presets = enabled.flatMap(service => (service.presets || []).filter(p => p.chatSelectable !== false).map(p => ({...p, providerId: service.providerId, modelId: p.id})));
  const compatible = p => mimeTypes.every(m => ATTACHMENT_DOCUMENT_MIME_TYPES.includes(m) || m === 'application/zip' || ['image/jpeg','image/png','image/webp','image/gif','application/pdf','audio/mpeg','audio/mp3','audio/wav','audio/x-wav','audio/mp4','audio/aac','audio/ogg','audio/flac','audio/webm','video/mp4','video/mpeg','video/quicktime','video/mov','video/webm'].includes(m)) && (!attachmentReadingRecipients(settings,p.id,mimeTypes.map(mimeType=>({mimeType})),webSearchEnabled).length || enabled.some(service=>service.providerId==='OPENROUTER'));

  return AUTO_PLANS[autoTask(text,mimeTypes)].map(id => presets.find(p => p.id === id)).filter(Boolean).sort((a,b)=>attachmentReadingRecipients(settings,a.id,mimeTypes.map(mimeType=>({mimeType})),webSearchEnabled).length-attachmentReadingRecipients(settings,b.id,mimeTypes.map(mimeType=>({mimeType})),webSearchEnabled).length).find(p => p && compatible(p) && (!relayCoreNeedsCompanion(p.id,webSearchEnabled,mimeTypes.length>0) || enabled.some(service => service.providerId === 'OPENROUTER'))) || null;
}

export function conversationAutoMimeTypes(conversation, attachments = []) {
  const mimes = attachments.map(a => a.mimeType || 'application/octet-stream');
  const byId = new Map((conversation?.messages || []).map(m => [m.id,m]));
  let id = conversation?.currentLeafId; const visited = new Set();
  while (id && !visited.has(id)) {
    visited.add(id); const message = byId.get(id); if (!message) break;
    for (const block of message.blocks || []) if (block.kind === 'ASSET_REF') mimes.push(block.asset?.mimeType || 'application/octet-stream');
    id = message.parentId;
  }
  return mimes;
}
