# Project Status

## Current

- 2026-12-20 Android 与 macOS 1.0.55 已下架 Claude Haiku 5.5。双端同签名覆盖、启动和数据连续性回读通过。[交付说明](CURRENT_HANDOFF.md#2026-12-20-android-与-macos-1055) · [GitHub 1.0.55](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.55)

- 2026-12-20 Android 和 macOS 1.0.54 在原 OpenRouter 日常位置使用 Gemini Helium。Android 侧栏随拖动渐显渐隐，松手后按速度收尾。双端正式包均已同签名覆盖安装，启动与数据回读通过。 [交付说明](CURRENT_HANDOFF.md#2026-12-20-android-与-macos-1054)

- 2026-12-19 Mac 1.0.53 修复搜索分页、输入和附件预览，并将内容相同的附件按一张卡片显示，保留各处来源。原签名覆盖、冷启动、数据指纹和实际图片及文件搜索已核对。[Mac 搜索复盘与验收](verification/2026-12-19-mac-search-review/REPORT.md)

- 2026-12-07 Mac 与 OPPO 已同签名保数据覆盖至 1.0.52（OPPO 116），冷启动与可读数据指纹核对通过。[双端覆盖回执](verification/2026-12-07-windows-parity-cover/REPORT.md#1052-双端同签名覆盖)
- 当前 checkout 已纳入双端搜索、Mac 侧栏、ZIP 导入和回复结构的既有实现。现行规则分别进入 [P6-F2](P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md)、[Mac 会话界面](DESKTOP_CHAT_FIRST_UI_CONTRACT.md)、[P6-K](P6K_CHATGPT_CLAUDE_ZIP_IMPORT_ADOPTION_CONTRACT.md)和 [P3-D](P3D_PRESENTATION_VIRTUALIZATION_DRAFT_RECOVERY_CONTRACT.md)。1.0.48–1.0.51 的中间口径和各端隔离证据见[原差异对齐报告](verification/2026-12-07-windows-parity-cover/REPORT.md)。
- 全合同复核与代码 checkpoint 的底层基线为 `98b5927766ca81241fa27a2a08e7902768352aaf` 加冻结工作树。提交范围、哈希与回归见[合同审计与 checkpoint 回执](verification/2026-12-07-contract-checkpoint/REPORT.md)。

- 2026-12-03 [GitHub Android 1.0.47](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.47) 对应同签名 OPPO 覆盖验收的冻结正式 APK 和本次 Android 源码。README Android 预览取自该 APK 在隔离模拟器的运行画面。macOS 下载仍为 1.0.44。

- 2026-12-03 本地加宽 Android 普通侧栏右下的搜索／设置胶囊。两个独立点击区均为 64dp × 48dp，胶囊总宽 136dp。开发 APK 和 90 项定向测试通过，隔离模拟器在 413dp、320dp 窗口均实点两项外缘，进入各自页面。OPPO 已同签名保数据覆盖至 1.0.47（111）并正常启动。[覆盖回执](verification/2026-12-03-android-drawer-controls-cover/REPORT.md)。

- 2026-12-03 本地降低侧栏磨砂中性盖层不透明度（88% → 64%）。在同一合成会话和视口对比 1.0.46 正式包与开发包，展开后底页模糊轮廓更明显，采样区域灰度差由 3 提升至 10。开发 APK、JVM 1,610 通过／12 跳过。这项透底改动已随 1.0.47 覆盖到 OPPO。

- 2026-12-03 Android 侧栏动效修正在工作树。滑出时列表先模糊后聚焦，聊天底页沿左至右连续加深磨砂，移动边缘没有独立底色。浅色磨砂移除橙色光晕。本轮修改已在隔离模拟器验证，OPPO 已同签名保数据覆盖 1.0.46（110）并正常启动。[覆盖回执](verification/2026-12-03-android-drawer-focus-cover/REPORT.md)。

- 2026-12-03 Android 本地工作树改为全屏磨砂会话侧栏。展开覆盖整个窗口，左上返回，底部为新对话与搜索／设置。会话列表上下淡出，横向拖动时实时跟手并模糊过渡。Android 12 及以上使用模糊底图，旧版使用同主题渐变。OPPO 已同签名保数据覆盖 1.0.45（109）并正常启动。[覆盖回执](verification/2026-12-03-android-drawer-cover/REPORT.md)。

- 2026-12-03 v1.0.44 已在 [GitHub 正式发布](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.44)，同版本 Android APK 和 macOS DMG 两个公开下载与冻结本地包逐字节一致。源码和四张隔离预览已推送 `main`，标签定位 `6a52898af5b7d5d4da3a285d5e52150b504d990d`。Android 复用原签名 code108 精确包，Mac DMG 以原 Apple Development 证书签署并验证。

- 2026-11-22 Android 侧栏和顶部会话重命名已修复。标题刷新保留弹窗及输入，保存以标题版本为条件，从最新事务快照写入，保存结果决定关闭或在原地显示错误。OPPO 已同签名覆盖 1.0.44（code108）并正常启动，真机改名交互待验。见[OPPO 覆盖回执](verification/2026-11-22-android-rename-cover/REPORT.md)。

- 2026-11-21 双端源码同位升级 RelayCore GPT-6.2 Astra、Gemini 4 Hydrogen／Carbon、直连 Qwen4 Max／Qwen3.8 Flash；原 Auto 槽位和服务凭据分组沿用。Mercury 3 当前无供应端点，停止新选模并保留历史身份。本地模型配置为 22 个聊天预设与 2 个专用模型。 同签名正式 1.0.43 已在 OPPO（code107）和 Mac 保数据覆盖并正常启动。见[双端覆盖回执](verification/2026-11-21-model-refresh-cover/REPORT.md)。

- 2026-11-20 本地工作树新增 Gemini 4 Neon（OpenRouter），接替 Android／Mac 深度档的 Argon 位置，定位为高阶通用推理与深度对话。旧 Argon 当前选择迁移到 Neon，独立音视频识读继续使用 Argon。正式版 1.0.42 已同签名覆盖 OPPO（code106）与 Mac 并正常启动。GitHub 发布证据对应 1.0.41。见[本轮安装验证](verification/2026-11-20-gemini-4-neon/REPORT.md)。

- 2026-11-18 的本地工作树将 Android／Mac 的 OpenRouter、RelayCore Sol 深度入口和 Auto 原位置升级至 GPT-6.2 Sol。旧当前选择使用原渠道的新预设，历史调用按原模型归因。RelayCore GPT 只读目录已确认精确 ID，模型费率与推理仍待实证。正式版 1.0.41 已同签名覆盖 OPPO（code105）与 Mac，双端正常启动。见[安装验证](verification/2026-11-18-gpt-6-2-sol/REPORT.md)。

- 2026-11-14 本地工作树的 Android／Mac OpenRouter 日常 Gemini 已同位替换为 Gemini 4 Hydrogen。当前 3.7／3.8 选择升级，旧消息、Attempt 和账目保留历史身份。RelayCore 目录仅列旧 Flash，沿用独立配置。正式版 1.0.40 已同签名覆盖 OPPO（code104）与 Mac 并正常启动。Hydrogen 真实聊天、附件和联网来源仍待验。见[接入记录](verification/2026-11-14-gemini-hydrogen/REPORT.md)。

- Code baseline：`1837908b57ff445af157b374d2905ddd17d15b8a` + 未提交WORKTREE（main）；未commit／push／publish。1.0.39/code103源码见[本轮清单](verification/2026-11-02-exa-companion/source-manifest.json)。
- 历史记录（2026-11-02）：Mac已原签名保数据覆盖1.0.39并正常启动，CHAT／WORK语义数据与原Attempt数量不变；[Mac回执](verification/2026-11-02-exa-companion/mac-cover.json)。手机已原签名保数据覆盖1.0.39/code103并正常启动，APK哈希读回匹配、首次安装时间／UID／数据目录及两区诊断摘要不变；[手机边界](verification/2026-11-02-exa-companion/phone-cover.json)。不要使用第一版候选或重复安装相同字节，[最终产物](verification/2026-11-02-exa-companion/artifacts.json)。
- Exa Fast协作检索已双端实现，Luna／原Key和原选回答模型保持；每请求至多2搜索、3结果／搜索、6累计结果、1500字符／结果。原普通问题完整scope、最多两物理检索、首笔费用未知或>10000微USD不补查继续有效。Android授权v4、Mac Luna／Exa v2拒绝旧native授权，缓存绑定版本。
- 真实短题已通过原生Mac scoped owner与Android实际wire／流解码／Room重开；Android真实回执暴露的缺口标题解析已修，不升级为已核实。3检索＋2回答、检索回报USD0.029555；¥1账本占用¥0.63644含未知回答费预留，非后台实扣。详见[本轮报告](verification/2026-11-02-exa-companion/REPORT.md)。
- RC六模型名义CNY、别名及旧账修补沿用；OpenRouter独立USD，未知不记零、不二次换汇。Exa限量不是人民币总费用硬上限。
- 历史资料→自动记忆沿用DeepSeek Flash→GLM-5.3 Flash→Qwen3.6 Flash及手动内容保护；旧格式解析和恢复优先级已修，不等于正式入库。

## In Progress / Verification Gaps

- 手机实体业务UI及Mac已装App内实际发送、原复杂问题／完整材料矩阵未验；代表短题不冒充全量验收。原截图精确Attempt仍未定位。
- 两端连续自然周期及Mac原FAILED／RESPONSE_FORMAT／retry1条目恢复入库仍缺证。正常窗口2026-11-03 01:18起，睡眠可延后；ai-2回读PAUSED，不恢复或创建替代定时跟进。原private baseline/events保留，当前私有观察副本只校正Mac版本，不force-run／改时间／写正式库。
- 原Opus EOF/499发起方、既有UNKNOWN与跨端partial费用、后台逐笔扣费、线上Google／Supabase／网关、Windows／公证等历史未验仍有效，原日期／适用版本见历史归档。

## Tests

- 2026-12-07 本地 checkpoint 回归。Android JVM 1,619 通过／12 跳过，Debug APK、Release Kotlin 编译和 Lint 通过。Mac Node 579 通过／12 跳过，Rust 489 通过／46 忽略，Lint、类型检查、入口清单、前端构建及原生开发编译通过。治理 29 项、三套协议 golden、Supabase 6 项静态合同和模型门均通过。[最终回归](verification/2026-12-07-contract-checkpoint/REPORT.md#最终回归)

- 2026-12-07 Android 接续增量以 `98b5927` 加工作树核验。JVM 1,619 通过／12 跳过，Debug APK、Release Kotlin 编译和 Release Lint 通过。Android 35 隔离环境独立验证系统选档返回、精确来源、旁支 PDF、指标与比例、图表、长会话、批选与回执。见[第 58 聊天回执](verification/2026-12-07-windows-parity-cover/REPORT.md#第-58-聊天的-android-修复与隔离验收)。
- 2026-12-07 Windows 差异对齐，本地 `98b5927` 加工作树。Desktop Node 571 通过／12 跳过，Rust 488 通过／46 忽略，前端检查与原生开发构建通过。Android JVM 1,612 通过／12 跳过，开发 APK 构建通过。用合成输入核验桌面侧栏等宽、窄栏换行和图表三色。正式设备和真实 ZIP 回放待验。
- 2026-12-07 遗漏复查后重跑 Desktop Node 573 通过／12 跳过，Lint、类型检查、原生开发构建通过。合成浏览器验证跨样式命中、同一句逐处定位以及同 ID 不同工作区的焦点。Android JVM 1,612 通过／12 跳过，开发 APK 重建通过。Android 原结果键盘焦点的设备交互待验。

- 2026-12-03 侧栏磨砂过渡修正。开发 APK 构建通过，JVM 1,610 通过、12 跳过。隔离 Android 35 模拟器以 1140×2616、宿主 GPU 验证横向跟手及左右滑往返。逐帧检查侧栏聚焦、底页左重右轻、移动边缘过渡与浅色中性基底。一次拖动采样 275 帧，95 分位 18ms，2 帧超过预算。软件渲染仍有明显掉帧，OPPO 本轮实际手感未验。

- 2026-12-03 全屏磨砂侧栏。Android 开发 APK 构建与 JVM 测试通过，1,608 通过、12 跳过。隔离 Android 35 模拟器导入 18 条合成会话，在 1140×2616 与 2248×2480 核验窗口覆盖、浅／深色、横向跟手、短滑吸附、右滑会话操作、左滑和系统返回、末项滚动到浮钮上方、搜索与设置入口。1.0.45 正式 APK 构建、Lint、OPPO 同签名保数据覆盖与启动通过。真机侧栏手感待验。[覆盖回执](verification/2026-12-03-android-drawer-cover/REPORT.md)。

- 2026-11-22 重命名回归。旧实现可复现弹窗在标题刷新时关闭、非标题操作推进会话版本后重命名被拒绝。修复后 Compose 点击／IME／取消／失败重试及 Room 并发保留回归通过，Android 全量 JVM 1,607 通过、12 跳过，开发 APK 编译通过。

- 2026-11-21 模型更新本地验证。Android JVM 1,604 通过、12 跳过，Debug APK 和公开验收变体编译通过。Mac Rust 487 通过、46 忽略，Node 569 通过、12 跳过，Lint、typecheck、静态及原生开发构建通过。模型与治理合同 45 项通过。真实推理与实扣待验。正式覆盖见[双端覆盖回执](verification/2026-11-21-model-refresh-cover/REPORT.md)。

- 2026-11-20 Gemini 4 Neon 本地验证。Android 单测 1,604 通过、12 跳过，Debug APK 和公开验收变体编译通过。依赖缓存不足的离线构建切换到常规依赖解析后通过。Mac Rust 486 通过、46 忽略，Node 568 通过、12 跳过，前端 lint、typecheck、静态构建和原生开发编译通过。模型与领域合同 45 项通过。运行层的跨端联网来源与真实推理待验。

- 2026-11-18 GPT-6.2 Sol 本地验证。Android JDK 21 单测 1,603 通过、12 跳过，开发 APK 编译和模型档案读回通过。Mac Rust 486 通过、46 忽略，Node 568 通过、12 跳过，前端 lint、typecheck、静态构建与 macOS 原生开发构建通过。协议与领域合同 45 项通过。只读目录查询未发起推理。

- 2026-11-14 12:04 +08:00 Hydrogen 工作树验证。Android JDK 21 单测 1,602 通过／12 跳过，Debug APK 通过。Mac Rust 486 通过／46 忽略，Node 568 通过／12 跳过，ARM64 开发构建通过。模型合同及治理 45 项通过。底层 HEAD 与本机缓存 upstream 一致，新增改动仅在本地。命令、产物哈希和适用边界见[接入记录](verification/2026-11-14-gemini-hydrogen/REPORT.md)。

- 最终1.0.39：Android1602 PASS／12skip、Release／Lint／原签名通过；Rust485 PASS／46ignored；Node567 PASS／12skip，Desktop lint／typecheck／inventory／build／原签名DMG通过。
- 模型维护16测试、23聊天／1专项／7凭据组一致，领域／治理29测试通过；旧真实回执定向离线两端各1通过。[分层回执](verification/2026-11-02-exa-companion/verification.json)。无connected类测试或主设备UI自动化。

## Next

1. 后续真实业务问题沿现有来源与费用回执定向核验。Windows 原生交互与真实 ZIP 容量缺口继续沿记录保留。
2. 自然到期时只读核验原失败恢复、真实Memory修订与手动保护、连续第二周期；不可用安装／NO_CANDIDATE冒充成功。
3. 对新的真实业务失败定向复用回执定位，保留UNKNOWN，不擅自扩大模型／材料／付费矩阵。

## History / Safety

完整R01–R20及全部边界已在[本轮报告](verification/2026-11-02-exa-companion/REPORT.md)逐项确认。上轮1.0.38报告仍是其准确版本证据。旧长入口无损保留：项目状态归档（本地）、交接归档（本地）。全部WIP／未跟踪／忽略／独立1.0.37工作树保留，不reset／clean／stash。
