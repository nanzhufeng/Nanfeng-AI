"""Maintenance-tool tests; no application behavior, Provider, device or fixture mutation."""
import importlib.util
import json
import unittest
from pathlib import Path
from unittest.mock import patch

ROOT=Path(__file__).resolve().parents[2]
SPEC=importlib.util.spec_from_file_location('contract_consistency',ROOT/'protocol/scripts/audit-contract-consistency.py')
AUDIT=importlib.util.module_from_spec(SPEC);SPEC.loader.exec_module(AUDIT)

class ContractConsistencyTests(unittest.TestCase):
    def test_current_contract_owner_coverage(self):
        self.assertEqual([],AUDIT.audit(ROOT)['errors'])
    def test_history_includes_children_but_current_sibling_reopens_rules(self):
        text='## 历史旧阶段\nold\n### 子项\nold child\n## 当前规则\nnew\n'
        self.assertEqual(['## 当前规则','new'],[l for _,l in AUDIT.active_lines(text)])
    def test_numbered_history_contains_children_but_keeps_current_siblings(self):
        for title in ['6. 历史旧阶段','5. 2026-09-03 历史边界']:
            with self.subTest(title=title):
                text='## '+title+'\nold\n### 验收\nold child\n## 当前规则\nnew\n'
                self.assertEqual(['## 当前规则','new'],[l for _,l in AUDIT.active_lines(text)])

    def test_history_product_topics_and_current_gap_order_are_active(self):
        for title in ['历史模式入口矩阵','历史资料库管理','3. 历史缺口与当前顺序']:
            with self.subTest(title=title):
                text='## '+title+'\ncurrent obligation\n'
                self.assertIn('current obligation',[l for _,l in AUDIT.active_lines(text)])

    def test_date_alone_does_not_hide_current_obligation(self):
        self.assertIn('still current',[l for _,l in AUDIT.active_lines('## 2026-10-10 当前规则\nstill current')])
    def test_old_helper_in_a_current_section_is_rejected(self):
        original=Path.read_text
        def altered(path,*args,**kwargs):
            text=original(path,*args,**kwargs)
            if path.name=='P6G_MODEL_SELECTION_AUTO_ROUTER_CONTRACT.md':text+='\n## 当前路由\n开启联网须同时具备Sol检索配置。\n'
            return text
        with patch.object(Path,'read_text',altered):
            self.assertTrue(any('known active semantic drift' in e for e in AUDIT.audit(ROOT)['errors']))
    def test_post_delivery_stale_current_obligations_are_rejected(self):
        cases = [
            ('C12_MODEL_NETWORK_PARITY_CONTRACT.md', '整项任务最多48次检索调用。'),
            ('C12_MODEL_NETWORK_PARITY_CONTRACT.md', '多项缺证要转成单项查询。'),
            ('RELAYCORE_MODEL_CURRENT_CONTRACT.md', '模型选择与发送入口简洁披露实际Luna接收方及费用。'),
            ('C12_MODEL_NETWORK_PARITY_CONTRACT.md', 'RC辅助检索才归属GPT分组。'),
            ('P6D2_CROSS_PLATFORM_COMPOSER_ATTACHMENT_ADAPTER_CONTRACT.md', '180个Unicode码点是单段拆分粒度。'),
            ('P6D_DESKTOP_SIDEBAR_INFORMATION_ARCHITECTURE_CONTRACT.md', 'Desktop 当前只存在交换包系统选择器。'),
            ('P6_WORKSPACE_EXCHANGE_V2_FIELD_FIDELITY_CONTRACT.md', 'Android 的未注册 `NfaiExchangeV2PackageWriter`。'),
            ('P3_PROVIDER_TRANSPORT_BOUNDARY_CONTRACT.md', '当前唯一 production transport 是 `DisabledNoNetworkProviderTransport`。'),
            ('P6F_CONVERSATION_TRANSCRIPT_PRESENTATION_AND_MESSAGE_ACTIONS_CONTRACT.md', '消息下方常驻信息只允许用户友好本地时间与真实模型。'),
            ('ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md', '扫描 PDF／图片可经 GLM-OCR。'),
            ('ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md', '该预设的每次文本请求必须发送reasoning_effort=max。'),
        ]
        original = Path.read_text
        for filename, obligation in cases:
            with self.subTest(contract=filename):
                def altered(path, *args, **kwargs):
                    text = original(path, *args, **kwargs)
                    return text + '\n## 当前规则\n' + obligation + '\n' if path.name == filename else text
                with patch.object(Path, 'read_text', altered):
                    self.assertTrue(any('known active semantic drift' in e for e in AUDIT.audit(ROOT)['errors']))

    def test_old_disclosure_remains_readable_inside_history(self):
        original = Path.read_text
        def altered(path, *args, **kwargs):
            text = original(path, *args, **kwargs)
            if path.name == 'RELAYCORE_MODEL_CURRENT_CONTRACT.md':
                text += '\n## 历史旧包\n### 发送入口\n模型选择与发送入口简洁披露实际Luna接收方及费用。\n'
            return text
        with patch.object(Path, 'read_text', altered):
            self.assertEqual([], AUDIT.audit(ROOT)['errors'])

    def test_scoped_default_transport_does_not_claim_global_production(self):
        original = Path.read_text
        def altered(path, *args, **kwargs):
            text = original(path, *args, **kwargs)
            if path.name == 'P3_PROVIDER_TRANSPORT_BOUNDARY_CONTRACT.md':
                text += '\n## 当前模块默认\n本P3类型边界默认采用 `DisabledNoNetworkProviderTransport`，普通生产发送由另一已注册owner持有。\n'
            return text
        with patch.object(Path, 'read_text', altered):
            self.assertEqual([], AUDIT.audit(ROOT)['errors'])

    def test_missing_source_owner_is_rejected(self):
        original=Path.read_text
        def altered(path,*args,**kwargs):
            text=original(path,*args,**kwargs)
            if path.name=='contract-owner-map-v1.json':
                value=json.loads(text);value['domains'][0]['owners'][0]='app/nonexistent-owner.kt';return json.dumps(value)
            return text
        with patch.object(Path,'read_text',altered):
            self.assertTrue(any('missing/unsafe source owner' in e for e in AUDIT.audit(ROOT)['errors']))
    def test_multiline_scope_cannot_corrupt_the_generated_index(self):
        registry=AUDIT.GATE.load_registry(ROOT);registry['contracts'][0]['scope']='first\nsecond'
        self.assertTrue(any('table-safe' in e for e in AUDIT.GATE.validate(ROOT,registry)))
    def test_malformed_owner_rows_return_diagnostics(self):
        original=Path.read_text
        for invalid in [None, {'schemaVersion':1,'domains':None},
                        {'schemaVersion':1,'domains':[None]},
                        {'schemaVersion':1,'domains':[{'domain':[], 'authority':'x',
                         'owners':[], 'reviewScope':'x'}]}]:
            with self.subTest(invalid=invalid):
                def altered(path,*args,**kwargs):
                    if path.name=='contract-owner-map-v1.json':return json.dumps(invalid)
                    return original(path,*args,**kwargs)
                with patch.object(Path,'read_text',altered):
                    self.assertEqual('FAILED',AUDIT.audit(ROOT)['state'])

    def test_explicit_history_markers_and_fences_preserve_real_current_rules(self):
        for title in ['1. 2026-09-03 Android 历史事实', '初期P6-D2输入与失败关闭记录（历史范围）', '历史2026-08-15 实施检查点']:
            with self.subTest(title=title):
                text = '## ' + title + '\nold\n### Child\nold child\n## 当前规则\ncurrent\n'
                self.assertEqual(['## 当前规则', 'current'], [line for _, line in AUDIT.active_lines(text)])
        for fence in ['~~~', '````']:
            text = fence + '\n## 历史伪标题\n```\n' + fence + '\ncurrent obligation\n'
            self.assertIn('current obligation', [line for _, line in AUDIT.active_lines(text)])

    def test_newly_reviewed_obsolete_claims_are_rejected(self):
        cases = [
            ('P3B_RUNTIME_EVENT_STATE_MACHINE_CONTRACT.md', '生产 OpenRouter egress 固定 `Disabled`。'),
            ('P0_USAGE_LEDGER_CONTRACT.md', '当前没有 production caller。'),
            ('P8A_CONTROLLED_AGENT_LOCAL_RUNTIME_CONTRACT.md', '因此 App 诚实地保持“无 Provider、无外部工具”。'),
            ('P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md', 'P6-F2-E、P6-G 仍未实施，须独立启动。'),
            ('ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md', '当前查询在当前会话正文的每个可见命中处以主题色文字突出显示。'),
            ('ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md', '输入防抖只刷新本地结果，选择历史项即提交。'),
            ('DESKTOP_CHAT_FIRST_UI_CONTRACT.md', '底部搜索／设置胶囊为 96 px。'),
            ('P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md', '搜索框获得焦点时，只在触发器附近打开轻量历史浮层。'),
            ('P6K_CHATGPT_CLAUDE_ZIP_IMPORT_ADOPTION_CONTRACT.md', 'Desktop 仍保持其现有人工精确关联边界，不得由 Android 结论冒充已同步。'),
            ('P7B_ACCOUNT_KEY_STATE_MACHINE_CONTRACT.md', 'Android 最小 Settings 仅可显示尚未连接。'),
            ('P5A_ADAPTIVE_ACCESSIBILITY_BASELINE_CONTRACT.md', 'connected/instrumentation 只在 当次隔离模拟器。'),
            ('P4E_LOCAL_KNOWLEDGE_RETRIEVAL_CONTRACT.md', 'Knowledge 在 Context 中默认关闭，不自动检索或注入。'),
            ('ANDROID_SETTINGS_UI_CURRENT_CONTRACT.md', '| 工作区 | 项目与知识、开发与诊断 | 必须置底 |'),
        ]
        original = Path.read_text
        for filename, claim in cases:
            with self.subTest(contract=filename):
                def altered(path, *args, **kwargs):
                    text = original(path, *args, **kwargs)
                    return text + '\n## 当前规则\n' + claim + '\n' if path.name == filename else text
                with patch.object(Path, 'read_text', altered):
                    self.assertTrue(any('known active semantic drift' in error for error in AUDIT.audit(ROOT)['errors']))

if __name__=='__main__':unittest.main()
