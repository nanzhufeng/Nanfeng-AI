# 2026-12-07 南枫 AI 合同审计与代码 checkpoint

## 最终基准

本轮先以上一聊天冻结的 `main@98b5927766ca81241fa27a2a08e7902768352aaf` 加原有工作树复核合同。随后按追加授权，将既有 Android、Mac 实现及其回归和本次正式文档纳入本地 checkpoint。提交包含 85 路径，其中 62 项为 Android／Desktop 实现、构建输入与回归，20 项为合同、导航、档案与报告，3 项为合同治理。新增跟踪 12 路径，395 项原有 WIP 保留在提交外。当前代码产品版本为 1.0.52，OPPO 版本码 116。

交接 continuity manifest 的 SHA-256 为 `c480f23f20f9779e3543026a8d5f6291abfa217d147d08b0ccf5ee71f7e29843`。交接卡、初始文件清单、结构清单、交接正文和 P3-D 合同五个来源哈希均匹配。C00 初始门禁继承，C01–C05 的覆盖、裁决、归并、保全和回归见以下各节。

[双端 1.0.52 覆盖回执](../2026-12-07-windows-parity-cover/REPORT.md#1052-双端同签名覆盖)独立保存安装身份、包哈希和冷启动读回。本次重新比对该次冻结的 629 个输入，626 项字节一致，3 项差异全部为本轮合同治理元数据、脚本及维护测试。

## 全量覆盖与权威入口

- 114 份合同全部扫描登记、适用范围、标题和本地链接。其中 24 CURRENT、77 SCOPED、5 HISTORICAL、8 EXPERIMENTAL。40 领域按独立 owner 和当前入口核对，定位 87 个源码检查点，并针对现行和限定合同的交叉条款做语义裁决。
- 按原交接大小写敏感口径，初始 248 个同名候选中的 134 个登记外路径包括 132 个历史快照、2 个治理入口。再按忽略大小写的文件名和首级标题补查，登记外路径归入治理／定位、历史证据、测试或代码工具。历史验收、比较矩阵和夹具保留原角色。
- 当前搜索／附件预览和平台布局分工见 [P6-F2](../../P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md)、[Android 会话界面](../../ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md)及 [Mac 会话界面](../../DESKTOP_CHAT_FIRST_UI_CONTRACT.md)。ZIP 表面、解析和计数分别由 [C14](../../C14_LOCAL_DATA_PARITY_CONTRACT.md)、[P6-K](../../P6K_CHATGPT_CLAUDE_ZIP_IMPORT_ADOPTION_CONTRACT.md)及 [occurrence 合同](../../P6K_ZIP_ATTACHMENT_OCCURRENCE_CONTRACT.md)持有。实现定位从 [owner 指南](../../contracts/DOMAIN_OWNER_MAP.md)进入。
- 结构和引用扫描覆盖全部登记合同。语义裁决覆盖定向条款和源码检查点。外站链接、所有条款的逐句行为证明、真实环境全矩阵均无本轮验证。

## 增量正式沉淀

| 旧断言或实际问题 | 当前实现和裁决 | 证据与适用边界 |
| --- | --- | --- |
| Android 全局结果进入正文后所有可见命中都着色 | `ConversationWorkspace.kt` 传入入口专用模式。由全局结果进入时主题色仅标当前命中的字符。会话内主动查找保留其匹配显示。 | Android UI 合同；JVM 和既有隔离合成长会话导航。实体输入法和触摸待验。 |
| 草稿停顿刷新结果，选择历史即查询；搜索框聚焦打开历史 | `ConversationFoundationViewModel.submitSearch` 和 Desktop `submitLocalSearch` 持有实际提交。回填仅改草稿，非空提交独立写历史。结果返回按稳定锚点恢复。Desktop 设置搜索随输入更新设置项。 | P6-F2；Android JVM、Mac Node 和既有 Mac WKWebView 历史回执。 |
| Mac 新对话按内容取宽，右侧胶囊 96 px，或按比例拉伸 | `chat-shell.mjs` 和 `chat-shell.css` 在展开栏提供两颗 120 × 44 px 底部胶囊，右侧两个 60 px 点击区，窄栏可换行。 | Mac UI 合同；Node 和 1.0.51 隔离宽度回执。1.0.49 尺寸保留为该版本史实。 |
| ZIP 尚未登记格式、Desktop 只能人工关联、6 GiB 套到所有端和格式 | K0 明确为历史。现有解析器按单包和原始节点重组分片。Desktop 支持经验证的官方挂接，Android 旁支只接受明确来源。文件上限随平台和 Provider。 | P6-K；Android JVM、Mac Rust、双端合成 ZIP 原生回执。真实用户导出和上限压力矩阵待验。 |
| ZIP 媒体计数混用、零挂接报失败，原包引用只能看导入时保留的 URL | Android 恢复 owner 核对实际应挂接数，未关联独立计数。Desktop 官方恢复错误写部分完成。两端按本机原包和当前回复身份回读来源。 | C14／P6-K／occurrence；Room、Rust 和已有隔离重开证据。 |
| 旧展示要求固定解析版本、泛化链接／表格或限制全部通用文件只能纯文本 | Android 解析版本由 `MessagePresentation.kt` 管理。展示允许受限表格和用户显式链接动作。受控 Office 和平台全屏预览服从各端真实能力。 | P3-D、P6-F2、P6-F2-E；现有受限富文本测试与隔离合成回复。 |
| Android 数量账本未接入组合根、已迁移的知识任务仍写“计划” | Compare 兼容组合持有独立 Room ledger，普通会话使用物理调用账本投影。PDF 与 HTTPS 快照均有 Android 用例和对应历史迁移。 | P0、P4-N、P4-O；核对组合根和仓库，隔离或真实请求沿原范围。 |
| 旧加密验收和模型清单数字作为现时整体承诺 | 已选会话以 direct wire 和账号边界为准，早期部署读回保留历史。开发档案使用当前维护矩阵。后台岛、历史资料库与精确复用均从自己的 owner 进入。 | P7-F／P7-C、离线模型门、Supabase 静态边界和独立 owner 核对。 |

项目间可复用的方法已补入[可迁移开发经验](../../可迁移开发经验.md)。具体平台尺寸、文件阈值、模型身份及外发规则留在各领域合同。旧 96 px、阶段验证、早期 Schema 和能力缺口保留原日期及适用边界。

## 最终回归

| 验证层 | 运行结果 |
| --- | --- |
| Android JVM | 339 个报告套件、1,631 项，其中 1,619 通过、12 跳过、零失败。保留首次全量搜索性能断言的红灯，当次捕获 8 条 SELECT，门槛 7。原断言定向和最终全量复跑通过。原因尚未复现，原测试和生产代码保持原字节。 |
| Android 构建 | Debug APK、Release Kotlin 与 Release Lint 通过，使用 Android Studio JBR 和离线 Gradle。 |
| Mac Node／Rust | Node 579 通过、12 跳过，Rust 489 通过、46 忽略。Lint、类型检查、入口清单、前端构建及离线 Rust 原生开发编译通过。 |
| 协议与治理 | v1、v2、同步 3 套 golden，Supabase 6 项静态合同，治理 29 项及 5 条新增旧断言反例均通过。新增反例先观察到门禁漏报，再由精确规则挡住。模型门核对 22 聊天、2 专项、7 凭据分组。 |
| 已安装设备／原生运行 | 按冻结输入身份复用 1.0.52 正式覆盖证据，以及 1.0.51 宽度、1.0.50 搜索和此前隔离原生回执。本轮的验证止于上述自动测试、构建和源码复核。 |

## 保全与排除

收尾重新读取 Git 跟踪和非忽略文件集合。初始 2,423 路径中，全部业务源码、应用测试、构建配置、应用 schema／共享输入及历史取证原件按 SHA-256 保全。新增跟踪的核心文件均来自原工作树及冻结输入。保留 7 份初始历史 XML 解析失败的原件。独立的工作流改动、旧报告增量、原始验收证据、临时材料、历史观察脚本、正式包和用户私有数据未纳入。

暂存区空白检查仅报 `desktop/src/assistant-rich-text.mjs` 已有的一处文件尾空行。该核心文件按覆盖冻结字节纳入。本次新改的合同、治理及正式文档通过空白检查。

本地审计目录 `~/Downloads/Nanfeng-AI-contract-audit-20261207.NH75pd/` 包含前后文件清单、覆盖表、候选分类、源码检查点、链接结果、逐路径暂存清单及各轮日志。初始清单用于逐字节核对。Git checkpoint 的父提交提供已跟踪旧版入口。滚动状态由[项目状态](../../PROJECT_STATUS.md)维护。本轮未推送或发布。
