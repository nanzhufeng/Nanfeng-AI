# 当前交接

> 当前合同读取门 · [合同索引](contracts/CONTRACT_INDEX.md) · [治理](CONTRACT_GOVERNANCE_CURRENT.md) · [项目状态](PROJECT_STATUS.md)。

## 2026-12-20 Android 与 macOS 1.0.55

Android 与 macOS 下架 Claude Haiku 5.5。手动选模、Auto、计划任务和旧请求重试停止该模型调用。旧模型身份仍可在历史回复与账单中查看。需要辅助识读的图片与 PDF 由 OpenRouter GPT-6 Luna 读取。规则见 [模型合同](P6G_MODEL_SELECTION_AUTO_ROUTER_CONTRACT.md) 和 [发送授权](P3J_NORMAL_CHAT_EXPLICIT_EGRESS_CONFIRMATION_CONTRACT.md)。

Android 1.0.55（119）正式签名 APK 通过 Release 构建与 Lint。OPPO 原签名覆盖后回读 APK 字节、首装时间、应用 UID 与数据目录身份。macOS 以原 Apple Development 签名覆盖，应用启动后 CHAT、WORK、用量库的目录和关键数据指纹一致。

[GitHub 1.0.55](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.55) 对应已覆盖验证的冻结包。发版源码与 998 项冻结输入逐文件匹配。Android APK 的嵌入构建标记沿用封包时的底层基线 `de703a871c16`。附件识读与实际 Provider 回答留待真实使用验证。

## 2026-12-20 Android 与 macOS 1.0.54

双端 OpenRouter 日常档和 Auto 中的原 Gemini 候选使用 `google/gemini-helium`。旧 OpenRouter Hydrogen 当前选项升级到 Helium，已保存的历史身份和冻结调用按原值读取。RelayCore 普通 Gemini 分组继续使用 Hydrogen。现行规则见 [P6-G](P6G_MODEL_SELECTION_AUTO_ROUTER_CONTRACT.md) 与 [RelayCore](RELAYCORE_MODEL_CURRENT_CONTRACT.md)。

Android 隔离模拟器已核对侧栏慢拖、快甩和返回。1.0.54（118）原签名 APK 通过 Release 与 Lint，OPPO 保数据覆盖后启动及 APK 哈希一致。macOS 原 Apple Development 签名应用覆装后启动，CHAT、WORK、用量库的关键表指纹一致。Helium 的真实模型回答和联网仍待验收。

发布使用上述已安装的冻结包。源码发版分支与 581 项构建输入逐文件对应。Android APK 的内嵌构建标记沿用封包时的底层基线 `de703a871c16`。 [GitHub 1.0.54](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.54)

<a id="2026-12-07-全合同一致性复核"></a>

## 2026-12-07 合同复核与本地 checkpoint

全合同审计按 114 份登记、40 个领域完成结构扫描和定向核对。当前变更和验证见[合同审计与 checkpoint 回执](verification/2026-12-07-contract-checkpoint/REPORT.md)。底层基线为 `98b5927` 加原有工作树，checkpoint 纳入两端已验证增量与合同治理。逐路径清单和完整哈希存于本机审计目录 `~/Downloads/Nanfeng-AI-contract-audit-20261207.NH75pd/`。

## 2026-12-07 Windows 差异对齐

- 当前 Mac 和 OPPO 均已同签名保数据覆盖至 1.0.52（OPPO 116）。当前 checkout 的正式构建输入与冻结覆盖输入的比对、安装及签名证据分别见[checkpoint 回执](verification/2026-12-07-contract-checkpoint/REPORT.md)和[双端覆盖回执](verification/2026-12-07-windows-parity-cover/REPORT.md#1052-双端同签名覆盖)。
- 双端全局搜索、Mac 侧栏固定宽度、Android 旁支附件与原包回读的当前规则见 [P6-F2](P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md)、[Mac 会话界面](DESKTOP_CHAT_FIRST_UI_CONTRACT.md)及 [P6-K](P6K_CHATGPT_CLAUDE_ZIP_IMPORT_ADOPTION_CONTRACT.md)。1.0.48–1.0.51 过程及 Windows 来源标签均保存在原[差异对齐报告](verification/2026-12-07-windows-parity-cover/REPORT.md)。
- Windows WebView2 原生、OPPO 实体交互、用户真实导出和接近 6 GiB 的容量矩阵仍缺适用证据。Mac 和 Android 的合成输入与隔离环境实证见同一报告第 57、58 聊天回执。

## 2026-12-07 发布回执接续

- **基线** `main` 和 `v1.0.47` 对应 `98b5927766ca81241fa27a2a08e7902768352aaf`。Android 签名包已公开发布，远端重新下载与 OPPO 同签名覆盖过的 APK 字节一致。macOS GitHub 下载为 1.0.44。隔离模拟器已验证侧栏动态与两个 64×48 dp 点击区。真机手势观感与 WORK 私有库仍待实际验证。
- **本次接续** 补录 [GitHub Actions 47114791004](https://github.com/nanzhufeng/Nanfeng-AI/actions/runs/47114791004) 的最终结果。12 月 7 日只读回查显示 Android、协议／网关及 Desktop 源码检查全部成功。新聊天先核对对应 SHA 和现有报告，再补录该条本地验收回执。安全入口是 `gh run view 47114791004 --repo nanzhufeng/Nanfeng-AI --json headSha,status,conclusion,jobs`。
- **边界** 保留脏工作区、历史验收缺口和已冻结产物。本轮收尾限本地记录。新增安装、真实请求、服务操作、源码提交或 GitHub 写入需要相应授权。

## 当前目标与已完成

- 2026-12-03 [GitHub Android 1.0.47](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.47) 对应同签名 OPPO 覆盖验收的冻结正式 APK 和本次 Android 源码。README Android 预览取自该 APK 在隔离模拟器的运行画面。macOS 下载仍为 1.0.44。

- 2026-12-03 Android 普通侧栏右下搜索／设置胶囊已在工作树加宽。两项各自 64dp × 48dp，隔离模拟器在 413dp 与 320dp 窗口核验各自外缘有效。OPPO 已同签名保数据覆盖至正式 1.0.47（111）并正常启动。[覆盖回执](verification/2026-12-03-android-drawer-controls-cover/REPORT.md)。

- 2026-12-03 磨砂透底修正已进入工作树。中性盖层由 88% 降至 64%，隔离模拟器以同一合成会话对比 1.0.46 正式包，确认底页模糊轮廓更明显。开发包与 JVM 通过，这项透底改动已随 1.0.47 覆盖到 OPPO。

- 2026-12-03 侧栏二次修正已在工作树验证。前景随滑出快速聚焦，底页按位置连续增模糊，使用覆盖整窗的中性磨砂消掉滑动接缝。通过 Android 开发包、JVM 与硬件加速隔离模拟器逐帧验收。OPPO 已同签名保数据覆盖正式 1.0.46（110），正常启动。真机侧栏手感待验。[覆盖回执](verification/2026-12-03-android-drawer-focus-cover/REPORT.md)。

- 2026-12-03 Android 工作树已完成全屏磨砂侧栏。普通侧栏保留原入口和行操作，搜索移至右下与设置合并。手机外屏及展开屏尺寸已在 Android 35 隔离模拟器验收横向位移与展开后画面。Android JVM、Release 和 Lint 通过。OPPO 正式版已同签名保数据覆盖至 1.0.45（109）并正常启动，GitHub Release 仍为 v1.0.44。真机手感待验。[覆盖回执](verification/2026-12-03-android-drawer-cover/REPORT.md)。

- 2026-12-03 v1.0.44 已在 [GitHub 正式发布](https://github.com/nanzhufeng/Nanfeng-AI/releases/tag/v1.0.44)，同版本 Android APK 和 macOS DMG 两个公开下载与冻结本地包逐字节一致。源码和四张隔离预览已推送 `main`，标签定位 `6a52898af5b7d5d4da3a285d5e52150b504d990d`。Android 复用原签名 code108 精确包，Mac DMG 以原 Apple Development 证书签署并验证。

- 2026-11-22 Android 侧栏和顶部会话重命名已修复。标题刷新保留弹窗及输入，保存以标题版本为条件，从最新事务快照写入，保存结果决定关闭或在原地显示错误。OPPO 已同签名覆盖 1.0.44（code108）并正常启动，真机改名交互待验。见[OPPO 覆盖回执](verification/2026-11-22-android-rename-cover/REPORT.md)。 测试见[项目状态](PROJECT_STATUS.md#tests)。

- 2026-11-21 双端源码同位升级 RelayCore GPT-6.2 Astra、Gemini 4 Hydrogen／Carbon、直连 Qwen4 Max／Qwen3.8 Flash；原 Auto 槽位和服务凭据分组沿用。Mercury 3 当前无供应端点，停止新选模并保留历史身份。OPPO（code107）和 Mac 同签名正式 1.0.43 已覆盖并正常启动，见[双端覆盖回执](verification/2026-11-21-model-refresh-cover/REPORT.md)。新模型的真实响应、来源和 RelayCore 实扣待验。

- 2026-11-20 工作树已接入 `google/gemini-4-neon`，同位替换双端深度档 Argon。旧当前选模迁移，历史调用与音视频识读保留 Argon。Auto 保持既有顺序。新部署真实聊天与联网待验；双端现装同签名正式版 1.0.42（Android code106）。见[本轮安装验证](verification/2026-11-20-gemini-4-neon/REPORT.md)。

- 2026-11-18 优先完成 GPT-6.2 Sol 双端源码升级。OpenRouter `openai/gpt-6.2-sol` 使用标准模型与公开估价，RelayCore `gpt-6.2-sol` 使用现有 Pro3 GPT 凭据组，缺少可信金额时费用未知。新选择、旧当前选择迁移与历史身份见 [P6-G 合同](P6G_MODEL_SELECTION_AUTO_ROUTER_CONTRACT.md)。本轮实证为公开及凭据分组只读目录和本地测试，正式版 1.0.41 已同签名覆盖双端，Android code105。实际模型服务待验。见[安装验证](verification/2026-11-18-gpt-6-2-sol/REPORT.md)。

- 2026-11-14 的R21为OpenRouter Gemini 4 Hydrogen双端替换，沿用原日常入口、Auto位置和Key。旧3.7／3.8当前选择迁移，冻结Attempt与账目保留原身份。RelayCore目录只列旧Flash，继续使用其现有渠道。最新工作树与验证范围见[接入记录](verification/2026-11-14-gemini-hydrogen/REPORT.md)，双端现装同签名正式 1.0.40，Android code104。已核对启动和保数据证据，真实 Hydrogen 服务未验。

- main HEAD `1837908b57ff445af157b374d2905ddd17d15b8a` + 全部WIP；不另建worktree，不commit／push／publish。53的R01–R20、9文件哈希、所有unknowns／constraints／do_not_repeat已完整核对，本聊天已实际开工；[确认与证据](verification/2026-11-02-exa-companion/REPORT.md)。
- Exa明确授权已继承；本聊天后续另获一次¥1真实验收授权，用户强调以后在既定范围直接继续，不重复问。Luna／OpenRouter Key及原选回答模型不变，双端Exa限量／授权版本／缓存与缺口标题解析已实现，正文归C12／P3J。正常发送／显式重试共用原入口，无新增常驻按键，功能审阅同步。
- 原生Mac短题Exa→原Opus回答3/3覆盖；Android实际请求经本机native凭据桥发送，真实流解码→原Opus→Room关闭重开通过。Android首次失败仅消耗两笔已知完成搜索；修复后本地回放旧wire，只新增尚未发送的回答，没有重复搜索。实体手机UI与Mac已装App内发送未验，不称全部矩阵通过。
- 本轮真实3搜索＋2回答：检索回报USD0.029555；¥1账本占用¥0.63644含回答费¥0.40保守预留。8是测试预算转换，RC仍名义CNY，未知实扣不记零；不再次收费探测旧账。原始wire、凭据与正文仅在私有诊断目录，测试桥已关闭。
- 历史记录（2026-11-02）：最终1.0.39/code103已冻结。Mac原签名保数据覆盖、正常启动，CHAT／WORK数据摘要及Attempt数量一致。手机现已在本次“覆盖安装”指令后原签名保数据覆盖1.0.39/code103，APK哈希读回匹配、原首次安装时间／UID／数据目录及两区诊断摘要不变，正常启动通过。只使用[最终artifact](verification/2026-11-02-exa-companion/artifacts.json)，第一版未含缺口修复的候选仅留历史，不可安装。源码／验证／安装分层见[本轮回执](verification/2026-11-02-exa-companion/verification.json)。

## 下一动作与待验

1. 现装 Android 1.0.47、Mac 1.0.43。手机实际聊天业务UI仍未验；原授权范围内直接推进，不再重复询问。主设备禁connected类、Debug／仪器／uiautomator／UI自动化／卸载清数据。
2. 自动记忆使用 DeepSeek Flash→GLM-5.3 Flash→Qwen3.8 Flash，自动内容更新、手动编辑／停用／删除保留。原失败正式来源仍待正常自然恢复，不用解析修复／安装证明入库；Mac窗口2026-11-03 01:18起，睡眠可延后，完整两周期未验。
3. ai-2回读PAUSED，禁止恢复或替代项目定时跟进。原history-cycle私有baseline/events/config完整保留；本轮私有诊断根下`history-cycle-continuation`副本沿原observation_started_ms，仅更新Mac期望1.0.39／hash，手机期望已同步为1.0.39及最终APK哈希。正常到期人工只读观察；不force-run／改时间／写正式库。
4. 原复杂问题、全部材料／联网组合、后台实扣、原截图精确Attempt、Opus EOF/499发起方、历史partial／UNKNOWN、线上同步／网关、Windows／公证等缺口保持原归档适用范围，不因代表短题关闭。

## 禁止重复与证据路由

不运行已消耗的`authorized_public_question_research_once`／`diagnose_authorized_history_format_once`；不设`NFAI_QUESTION_REPLAY_ANSWER=1`，不重跑覆盖旧replay-result的五请求回放器。新Exa本轮一次性标记与¥1账已完成，不自动开另一轮；UNKNOWN不重发、不换模型／Key／渠道。Mac复用原证书，不导出私钥或改ACL。原WIP、忽略资产与1.0.37独立工作树保留。

早期完整原文见状态归档（本地）／交接归档（本地），旧“当前版本／待重连”不得覆盖本页。私有原始回执不进入Git或治理正文。
