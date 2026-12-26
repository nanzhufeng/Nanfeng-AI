# 模型新增、升级与维护流程

先读[总架构](MODEL_SERVICE_ARCHITECTURE.md)和[当前矩阵](MODEL_SERVICE_MATRIX.md)。这里唯一维护变更配方，具体行为仍归相应领域合同。本流程不保证未经实际验证的新上游自动可用。

## 1. 先判断变更类型

| 类型 | 应改内容 | 必须保持 |
|---|---|---|
| 只改展示名／品牌／密度 | 命名／UI组件与读取投影 | API ID、历史名称快照、费用与接收方 |
| 新型号／新版本部署 | 新稳定preset＋精确Provider/API ID，明确新默认与选择位置 | 旧Attempt、旧归因、旧账本；不把新版本冒称旧模型 |
| 已验同组API别名 | 精确、有限、可追溯的规范化与身份兼容 | 同组Key／渠道／模型；不能建立动态失败fallback |
| 新请求参数／协议 | Adapter及对应解码／终态／预算 | 领域成功语义、system、原材料及取消 |
| 新Provider／凭据分组 | 独立配置身份、固定端点、私有凭据、错误映射、授权 | 其他Provider配置、账号数据和旧接收方披露 |
| 授权／材料范围版本 | 新发送校验＋历史读取兼容＋重开回归 | 旧版本原值；读取兼容不等于新授权 |
| 退役／下线 | 从新选择／Auto移除；保留历史识别与明确失败 | 历史消息、原始模型与冻结用量；不静默切Auto |

## 2. 接入记录

实际编码前在本次变更记录写：preset/logical ID、Provider＋API ID、平台／Key分组、默认与选择位置、CHAT或独立任务用途、离线与联网端点／协议、实际输入类型、推理／温度／输出参数、完成事件、来源形态、用量字段／币种、价格版本、接口依据、失败及取消规则。

能力／价格／型号来自外部时记核验日期和主来源；仓库声明、官方文档、服务实际返回与真实场景成功分开记录。尚未明确的能力不写成true；新接口不能靠一个“兼容OpenAI”标签免除请求与终态测试。

## 3. 修改入口与层级

1. 在 `protocol/model-service/model-service-v1.json` 更新providers/models/specialModels；已有共用规则不复制，新例外写exceptions并指向唯一领域合同。它只描述已同步实现的配置，不是开关新功能的运行时配置。
2. 按authorities定位生产owner：Android目录、profile或OpenRouter版本化registry；Mac Rust目录；必要的ESM呈现。新增枚举、退役值、默认、品牌、logical选择、Auto排序要同时核对。Auto独立于显示顺序，Qwen Flash一类Auto专用项不能漏掉。
3. 接口未变时复用现有Adapter；接口有差异时更新或新增适配器，保持Provider字段专属。连接测试用同一已实施接口及固定合成材料，不把hi成功当附件或联网成功。
4. 更新输入能力与预算：真实文件完整读取、图片／PDF／音视频接口支持、单／多／混合附件、本机转换、上下文与响应字节、搜索次数、推理输出和超时。不要从模型介绍自动打开所有媒体。
   - 同时运行按维护manifest枚举的Android准备／实际Executor、Mac Rust实际coordinator和ESM授权矩阵。种子目录故障不能退化为缺少现用模型的伪文字能力；验证图片＋本机PDF相邻、原生＋辅助混合、图片＋音视频双读取方、读取凭据／终态／原选身份。真实验收检查全部附件的不同标记，而非只看COMPLETED。
5. 核对发送授权、重试冻结、返回身份、来源证明、Call计量和后台收尾。涉及数据或授权版本，补旧库升级／重开与UNKNOWN不重发；单改请求参数不为了整理增加schema。
6. 更新共享fixture、两端行为测试和唯一领域合同；根据实际副作用选功能审阅项，不新增未经确认的常驻按钮。更新生成矩阵，再跑静态门与对应回归。
7. 真实服务矩阵从同一合法chat_selectable集合选择、发送和计数，排除退役／OCR；筛选包含未知／空／非聊天项时在Key读取和网络前拒绝，禁止零请求或缺项绿色。联网验收仍需逐项来源、原模型非空回答与真实计量。
   - 收费验收的预算预检后、网络前先持久化本次未知预留；只有完整终态和可确定费用才结算这一笔。进程中断保留预留，后续成功不得清零较早未知金额；dry／回放不记实付。预算估算不是服务端硬上限，实收超预留也必须如实记账，无法可靠估价的调用不发送。测试实现见 `PublicAcceptanceBudgetPolicy`／`PublicAcceptanceBudgetLedger`，不改变正式用户账本。

### 最小新增模型记录

填写真实、已核验的值后加入models；下面仅是字段示例，不是可调用模型：

```json
{
  "presetId": "新稳定枚举身份",
  "providerId": "已实现或本次新建的配置身份",
  "modelId": "服务实际接受的精确API ID",
  "displayName": "明确型号与渠道的配置显示名",
  "selection": "与当前手动分组或Auto专用位置一致",
  "exceptionIds": []
}
```

已有协议的新模型无需增加模型名条件来复制共用逻辑；必要差异用对应Adapter参数策略及exceptions登记。维护目录、生产目录、动态registry/profile、选择入口、Auto、接口与价格／用量owner必须一致，静态门通过后仍须行为／构建及所需真实验收。维护目录中的数量不是上限；测试包含超出现用数量的新模型样例。

## 4. 固定命令

在仓库根目录执行：

```sh
python3 protocol/scripts/verify-model-service-contract.py --write-matrix
python3 protocol/scripts/verify-model-service-contract.py
python3 -m unittest discover -s protocol/tests -p 'test_model_service_contract.py'
```

生成之前先验证生产目录／规则引用一致；错误不写矩阵。CI运行只读检查与反例测试，不自动改目录、装包或探测付费服务。变更若只改文档／维护工具，不重打应用；业务语义变更选相应owner行为测试和平台编译，真实验收另记。

## 5. 必测行为

| 范围 | 通过条件 |
|---|---|
| 身份与选模 | 新旧目录、Auto／手选、不可用／退役、返回ID缺失／不一致、重开与历史归因正确 |
| 请求 | API ID／端点／字段／角色精确；system、语言、用户材料和续写上下文不丢；拒绝不支持的参数 |
| 文本与附件 | 短句、有长正文的单附件、多附件、混合格式；正文长尾、损坏PDF、Office／ZIP失败不空成功 |
| 联网 | 实际搜索、真实结构化来源、材料逐项相关；缺来源、空工具结果、粘连首项、嵌套MarkdownURL、错query、漏／重复ID均正确处理 |
| 终态 | 流式和非流式成功，输出上限、半包、EOF、超时、取消、断网和本地写入失败；终态后旧delta不复活任务 |
| 计量 | 缓存／推理／重复usage、未知币种／金额、主回答＋检索、失败后恢复、重复记账与金额精度 |
| 生命周期 | 前台无岛、后台默认简洁、终态消失、切页不中断；强杀后保留准确未知／断点，不自动重发 |
| 历史 | 旧模型ID／别名／授权版本／价格版本在升级、导入／同步、重试和重开中保真 |

新型号先用公开合成控制和真实选中接口，不用用户私人原件或同品牌另一渠道的成功来代替。没有跑过的场景写NOT RUN；只验证文本就只开放有证据的文本能力。

### 附件生成快速排查

更新聊天模型或切换渠道时，先在同一部署、同一联网设置下对照普通文字与文本附件，找到第一个出现差异的阶段。普通文字可能由原模型直接联网，也可能调用辅助检索。附件还要验证原件读取、事项规划、回执归属、断点与原模型综合。下列步骤用来定位故障，终态与授权以 [C12](../C12_MODEL_NETWORK_PARITY_CONTRACT.md) 为准，展示以 [P6F](../P6F_CONVERSATION_TRANSCRIPT_PRESENTATION_AND_MESSAGE_ACTIONS_CONTRACT.md) 为准。

**先用两份合成材料复现**。样本在 [attachment-timeline-v1.json](../../protocol/fixtures/attachment-timeline-v1.json)，双端执行器测试直接读取。

1. `same` 用同一段时间轴文字分别直接发送和作为 Markdown 附件分析，两边均开联网。Sonnet 5.6 基准为文字使用原生搜索，附件只查一次月相问题，综合请求携带时间轴原文和来源且不重复开启工具。新型号检查自己的接收方、端点和工具，不照搬 Sonnet 的调用次数。增加新部署时把它加入对照用例，同时确认实际目录枚举到了该型号。
2. `seven` 含不同主体和相反主张。以每批四项的路线模拟 4＋3，第二批只让 A6 缺少匹配来源。应保留 A1–A5 和 A7，显示 6/7，原模型仍有正文，明确续查仅提交 A6。另测整批无来源、局部编号重置、错号和重复号。其他批量策略按实际路由核对。
3. 再测无预算、预算不足、实报不明、跨日重开和网络终态未知。看物理调用 ID 和已覆盖事项，不能仅凭正文判断是否重复收费。对图片、PDF 和长文分别检查辅助识读授权、原件与末尾标记。

| 首个异常 | 优先检查 | 修复后应看到 |
|---|---|---|
| 两种输入都失败 | 目录中的精确模型 ID、渠道、协议、工具参数、返回身份和流结束信号 | 同一授权链路能正常完成，无静默换模 |
| 文字正常，附件查询出现文件名、表头或重复时间码 | Android `AttachmentWebSearchPlan.kt` 与 Mac `attachment_web_search_v1.rs`，先确认读取结果，再看实际查询 | 原文保留，重复问题合并，独立主张和长尾仍在 |
| 批次有费用但缺证 | 核对 `WEB_SEARCH_NO_SOURCES`、`WEB_SEARCH_SCOPE_MISMATCH`、`RESPONSE_FORMAT`，分别看原生来源、逐行编号与引用、响应格式 | 费用照实记录，只保留能独立归属的有效行。不能用网址或行序猜配，不能把汇总来源归到末项 |
| 仍有余额却没有答案 | 在 `AttachmentWebSearchCoordinator.kt`、`NormalChatOpenRouterExecutor.kt` 和 `attachment_web_search_execution_v1.rs` 区分未发综合请求、请求失败和正文未落库 | 已确认的缺证或预算暂停能基于原件及已有证据作答。另查 `ANSWER_CONTEXT_LIMIT`、空正文和流中断，禁止把未知状态当作可继续 |
| 重开后重复查询或账单异常 | 对照原任务、材料指纹、模型、查询、原调用账本及本地检查点 | 已覆盖且仍有效的事项不重发，复用保留原费用。身份不符、持久化失败或 UNKNOWN 停止外发 |
| 已存正文却被检索日志盖住 | 核对消息投影、Android `AssistantProcessRow` 和 Desktop `assistantProcessRow`、`renderAssistantDetail` | 对照 [P6F](../P6F_CONVERSATION_TRANSCRIPT_PRESENTATION_AND_MESSAGE_ACTIONS_CONTRACT.md#对话内逐批检索结果)，验证运行中、失败、完成及重开后的独立详情与原文 |

**从仓库根目录运行离线回归**。使用 Android Studio JBR 和已缓存依赖，先退出真实验收及私有材料回放环境。Gradle 的 `--offline` 只控制依赖，不能替代测试自身的外发控制。下列命令在子 Shell 中运行，检测到专项环境变量会停止，不启用忽略用例；同一工作树只运行一份 Gradle 测试任务。

```sh
(
set -e
python3 -c 'import os, sys; sys.exit("请在未启用专项验收变量的环境运行" if any(k.startswith("NFAI_") for k in os.environ) else 0)'
python3 protocol/scripts/verify-model-service-contract.py
./gradlew --offline :app:testDebugUnitTest \
  --tests '*NormalChatGenerationStabilityTest' --tests '*AttachmentWebSearch*Test' \
  --tests '*AttachmentSearchCheckpointTest' --tests '*RetrievalDisclosureTest'
cargo test --offline --manifest-path desktop/src-tauri/Cargo.toml --lib -- \
  attachment_web_search attachment_search_checkpoint retrieval_budget live_retrieval question_web_research
npm --prefix desktop run test:node -- --test tests/failed-retrieval-receipt.test.mjs
)
```

核对测试名及执行数，尤其是 Android 的 `Sonnet 56 online`、`seven claims`、`daily Room reopen`，Mac 的 `sonnet_online`、`seven_claims`、`live_retrieval_batches_resume`，以及两端的目录遍历用例。把新故障缩成不含用户材料的合成回执，先证明能复现，再让同一用例随修复通过。离线通过后，真实部署仍按下方验收门单独判定。历史复盘见[可选预算与逐项回执](../verification/2026-12-24-optional-retrieval/REPORT.md)。

### 模型升级的正式包验收门

使用目标平台的冻结正式包，先核对安装读回哈希、精确模型和渠道。按变更选择代表性文件类型。可本机读取的 Markdown 用一份短文件、两个只出现在文件中的首尾标记和一道可通过官方来源核验的公开题。原生媒体和辅助识读有变化时，用对应类型再走实际路径。先复用已有证据和价格预检，尽量一次用户提交、短答。读取、检索、回答按物理调用分别记币种、金额与计价依据。确实只读本机时记录零次调用。标题等附带费用单列。`UNKNOWN` 不重发，也不填零。重开后用同一会话核对文件、回答、来源及调用数。

每个平台录入一份本地 JSON 回执。可参考 [CLI 反例与完整结构](../../scripts/tests/verify_model_upgrade_acceptance_test.py)。回执记录 `INSTALLED_RELEASE_LIVE`、正式包和安装读回 SHA-256、设备与系统、冻结时间，每个目标 preset 的一次实际提交和预算预检，以及各阶段证据文件的相对路径与 SHA-256。检索要记录完整范围和结构化来源。原选模型最终答复须正常结束、含每个文件的独有标记，重开须读回同一条记录且调用数相同。任一阶段 `NOT_RUN`、`UNKNOWN`、范围不符或缺少费用证据，门禁退出非零。操作者须据实核对截图、脱敏回执与账本，校验器只验证绑定和记录一致性。

```sh
python3 scripts/verify_model_upgrade_acceptance.py \
  --platform android --candidate "$CANDIDATE_APK" \
  --baseline-catalog "$PREVIOUS_ACCEPTED_CATALOG" --preset CLAUDE_SONNET_5_6 \
  --receipt "$ANDROID_MODEL_UPGRADE_RECEIPT"
```

`--baseline-catalog` 使用上一验收包冻结的模型维护目录，自动核对其后的新增型号与受影响路由。仅改运行时协议、能力或规划代码时，用 `--preset` 补齐同一平台受影响型号。可重复传入。正常的移除、展示名和排序调整按对应离线及历史兼容验收处理。双端正式素材准备脚本在复制安装包前执行各自门禁，读取 `NANFENG_RELEASE_BASELINE_CATALOG`、可选的 `NANFENG_MODEL_UPGRADE_PRESETS`（逗号分隔），以及对应的 `NANFENG_ANDROID_MODEL_UPGRADE_RECEIPT`、`NANFENG_MACOS_MODEL_UPGRADE_RECEIPT`。源码 CI 仅跑校验器反例，无真实调用或装机。由其他路径交付或覆盖候选包时，同样运行正式包验收命令。

## 6. 交付与回滚

把本次模型／协议／能力差异写领域合同，长期取舍写decision-log，代码范围、测试命令、skip、构建、原生及服务结果写PROJECT_STATUS/CURRENT_HANDOFF；不要将测试数写成永久规则。

保留改动前源码／维护目录／协议快照。只按本次路径回退，不能清理整个脏工作区。正式安装和发布是后续明确授权动作；重开与保数据验证不能被签名或构建替代。

若维护门失败，先识别哪个声明或owner产生分叉，再修正对应输入。不要通过修改历史记录、隐藏失败、删门禁、宽松通配模型ID或自动换协议来让检查变绿。
