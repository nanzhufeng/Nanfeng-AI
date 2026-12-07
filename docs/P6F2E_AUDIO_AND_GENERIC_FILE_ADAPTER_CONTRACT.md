# P6-F2-E Audio & Generic File Adapter 合同

<!-- contract-governance:start -->
> **合同口径：领域／模块限定合同。** 领域入口：[ 本地搜索与安全预览 ](P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md)；[全项目口径与维护索引](contracts/CONTRACT_INDEX.md)。本文的独立owner／格式边界不因归类改变；阶段状态、Schema与验收记录只适用于注明的范围，不能覆盖其他领域或推断整机当前能力。
> **适用范围：** P6-F2-E Audio & Generic File Adapter 合同
<!-- contract-governance:end -->

状态：完成（2026-08-14）。本合同是 P6-F2-E 的唯一正文；它是一个 Adapter，包含两个不可互相替代的子路径：Audio 与 Generic File。最终事实见 `P6F2E_AUDIO_AND_GENERIC_FILE_ADAPTER_EVIDENCE.md`；此完成不授权 P6-G、Provider、Key/HTTP、OPPO、图标或发布。

## 范围与唯一所有者

- 两端复用既有 Conversation/Message/Attachment private-copy owner。UI 只传 `workspaceId + attachmentId`（Android 仅 `AttachmentId`）给 typed owner；不接收或显示 source path、URI、Key、隐藏 metadata 或媒体字节的持久化副本。
- Audio 仅允许受控、magic-verified 的 MP3、WAV 与 M4A。卡片显示安全文件名、类型、大小、真实时长与“点击播放 · 仅本地”；仅显式点击才开始，关闭/Back/Escape/外点统一保存实际非零未结束位置，重启后按同一 owner 恢复。没有第二层媒体中心、自动播放、扫描、上传或 Prompt 输入。
- Generic File 复用平台的安全类型和解码 owner。Android 的安全文本、Markdown 和受控 Office 抽取见 [Android 会话合同](ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md#7-全屏搜索与本地预览)，Desktop 的全屏预览及边界见 [P6-F2](P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md)。未知、超限或校验失败的内容保留安全失败说明，不执行文档内指令、脚本、工具或远端资源。
- 选择与预览分别按附件和平台能力判定。不支持的本机预览保留安全失败出口。显式下载和分享由已有原件 owner 执行。

## 共同安全与状态

- import 继续使用[P6-D2附件合同](P6D2_CROSS_PLATFORM_COMPOSER_ATTACHMENT_ADAPTER_CONTRACT.md)指定的各平台／类型容量、SHA-256、普通文件/非符号链接与真实magic owner；本预览Adapter不另设容量或缩窄当前可选择格式。只保存安全名、MIME、大小、摘要和opaque owner reference，能选取不等于此预览器已能播放／解码。
- card metadata 惰性读取；仅用户打开的 audio/text 项读取已校验的 private copy。单项失败隔离，不阻塞 transcript。TEMP、已清理项、路径/URI/Key、原始正文、播放字节与任何 Provider payload 不进入搜索索引、历史、导出或同步。
- 必须覆盖取消、重复、损坏/缺失、超限、跨 workspace/会话拒绝、关闭前保存失败、重启读回与中文可执行提示。P6-F2-E 不读 Key、不发 HTTP、不外发附件、不操作 OPPO、不改图标，也不进入 P6-G。

## 退出门

验证覆盖正常选择、私有资产、草稿、消息卡、显式播放和重开读回。各平台的测试分层、签名和设备授权见 [测试交付](../.agents/skills/nanfeng-ai-testing-delivery/SKILL.md)。

## 完成记录

2026-08-14 的全部退出门已满足；证据、最终包 hash 和 emulator 限制见 `P6F2E_AUDIO_AND_GENERIC_FILE_ADAPTER_EVIDENCE.md`。
