# 当前交接

> 当前合同读取门 · [合同索引](contracts/CONTRACT_INDEX.md) · [治理](CONTRACT_GOVERNANCE_CURRENT.md) · [项目状态](PROJECT_STATUS.md)。

## 当前目标与已完成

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

1. 现装 Android 1.0.44、Mac 1.0.43。手机实际聊天业务UI仍未验；原授权范围内直接推进，不再重复询问。主设备禁connected类、Debug／仪器／uiautomator／UI自动化／卸载清数据。
2. 自动记忆使用 DeepSeek Flash→GLM-5.3 Flash→Qwen3.8 Flash，自动内容更新、手动编辑／停用／删除保留。原失败正式来源仍待正常自然恢复，不用解析修复／安装证明入库；Mac窗口2026-11-03 01:18起，睡眠可延后，完整两周期未验。
3. ai-2回读PAUSED，禁止恢复或替代项目定时跟进。原history-cycle私有baseline/events/config完整保留；本轮私有诊断根下`history-cycle-continuation`副本沿原observation_started_ms，仅更新Mac期望1.0.39／hash，手机期望已同步为1.0.39及最终APK哈希。正常到期人工只读观察；不force-run／改时间／写正式库。
4. 原复杂问题、全部材料／联网组合、后台实扣、原截图精确Attempt、Opus EOF/499发起方、历史partial／UNKNOWN、线上同步／网关、Windows／公证等缺口保持原归档适用范围，不因代表短题关闭。

## 禁止重复与证据路由

不运行已消耗的`authorized_public_question_research_once`／`diagnose_authorized_history_format_once`；不设`NFAI_QUESTION_REPLAY_ANSWER=1`，不重跑覆盖旧replay-result的五请求回放器。新Exa本轮一次性标记与¥1账已完成，不自动开另一轮；UNKNOWN不重发、不换模型／Key／渠道。Mac复用原证书，不导出私钥或改ACL。原WIP、忽略资产与1.0.37独立工作树保留。

早期完整原文见状态归档（本地）／交接归档（本地），旧“当前版本／待重连”不得覆盖本页。私有原始回执不进入Git或治理正文。
