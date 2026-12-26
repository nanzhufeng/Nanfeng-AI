// Keep the bridge in exact integer micro-yuan. Empty is never a spending grant.
export function parseRetrievalGrant(value) {
  const match = /^([0-9]{1,10})(?:\.([0-9]{1,2}))?$/.exec(value.trim());
  if (!match) return null;
  const micros = Number(match[1]) * 1_000_000 + Number((match[2] || '').padEnd(2, '0')) * 10_000;
  return micros > 0 && micros <= 9_000_000_000_000_000 ? micros : null;
}

export async function requestRetrievalBudget(receipt = null, initialGrant = 0) {
  if (document.querySelector('dialog.retrieval-budget')) return null;
  const dialog = document.createElement('dialog');
  dialog.className = 'retrieval-budget';
  dialog.setAttribute('aria-labelledby', 'retrieval-budget-title');
  dialog.innerHTML = `<form method="dialog">
    <h3 id="retrieval-budget-title"></h3>
    <p class="balance"></p>
    <p>预算可选。暂停检索时由原模型结合附件和已有资料回答。续查只处理剩余事项。</p>
    <label><span></span><input type="text" inputmode="decimal" autocomplete="off" autofocus></label>
    <small role="status"></small>
    <p>按服务实报控制下一批，单批实收可能超出预算。识读、清点和最终回答另计。</p>
    <footer><button type="button">取消</button><button value="accept" type="submit" disabled></button></footer>
  </form>`;
  const input = dialog.querySelector('input');
  const submit = dialog.querySelector('button[type=submit]');
  const status = dialog.querySelector('small');
  const retry = Boolean(receipt?.budget);
  const optional = !retry || receipt.canSearch;
  if (!retry && initialGrant) input.value = (initialGrant / 1_000_000).toFixed(2);
  dialog.querySelector('h3').textContent = retry ? '继续检索' : '附件检索预算';
  dialog.querySelector('.balance').textContent = receipt?.budget || '';
  dialog.querySelector('label span').textContent = retry ? '追加金额（元）' : '预算金额（元）';
  input.placeholder = !retry ? '可留空，不设预算' : optional ? '可留空，使用剩余预算' : '请输入金额，最多两位小数';
  let grant = null;
  function update() {
    grant = optional && !input.value.trim() ? 0 : parseRetrievalGrant(input.value);
    const short = grant != null && grant < (receipt?.minimumExtra || 0);
    submit.disabled = short || grant == null || grant + (receipt?.grantedMicros || 0) > 9_000_000_000_000_000;
    submit.textContent = !retry ? (grant === 0 ? '不设预算' : '保存') : grant === 0 ? '使用余额续查' : '追加并续查';
    status.textContent = short ? '余额不足以预留下一批费用，请调整追加金额。' : input.value && submit.disabled ? '请输入有效的正数，最多两位小数。'
      : retry && grant ? '追加后预算 ¥' + ((receipt.grantedMicros + grant) / 1_000_000).toFixed(2) : '';
  }
  input.addEventListener('input', update);
  dialog.querySelector('button[type=button]').onclick = () => dialog.close();
  update();
  document.body.append(dialog);
  try {
    dialog.showModal();
    await new Promise(resolve => dialog.addEventListener('close', resolve, { once: true }));
    return dialog.returnValue === 'accept' && !submit.disabled ? grant : null;
  } finally {
    dialog.remove();
  }
}
