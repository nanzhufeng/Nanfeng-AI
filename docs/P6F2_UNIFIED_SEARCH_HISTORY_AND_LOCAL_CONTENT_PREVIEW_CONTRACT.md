# P6-F2 统一搜索、搜索历史与本地内容预览合同

<!-- contract-governance:start -->
> **合同口径：领域／模块限定合同。** 领域入口：[ 本地搜索与安全预览 ](P6F2_UNIFIED_SEARCH_HISTORY_AND_LOCAL_CONTENT_PREVIEW_CONTRACT.md)；[全项目口径与维护索引](contracts/CONTRACT_INDEX.md)。本文的独立owner／格式边界不因归类改变；阶段状态、Schema与验收记录只适用于注明的范围，不能覆盖其他领域或推断整机当前能力。
> **适用范围：** 本地搜索索引／历史及受控预览；当前平台UI和日期投影分开，不复用旧实施状态
<!-- contract-governance:end -->

状态：本地搜索与预览的领域合同；Audio／Generic File 子路径见[P6-F2-E](P6F2E_AUDIO_AND_GENERIC_FILE_ADAPTER_CONTRACT.md)，模型选择另归[P6-G](P6G_MODEL_SELECTION_AUTO_ROUTER_CONTRACT.md)。不从早期Adapter实施顺序推断当前功能尚未接入或双端已完成相同验收。

> **当前 Android UI 路由（2026-08-26）：** 本文保留搜索索引、资料类型、安全预览与本地数据边界。Android 搜索首屏目录、月份分组、卡片视觉、状态栏避让、音频播放器、正文来源入口、主题／暗色皮肤和会话内 UI 均以 [Android 当前会话界面合同](ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md) 为唯一正文；本文历史浮层或媒体展示数值不得成为第二套 Android UI。

## 当前 Desktop 预览与层级（2026-09-10）

- 图片、PDF、视频、音频、文本和不支持格式提示共用应用视口全屏层；加载／失败同样占满窗口。标题和关闭固定，正文获得剩余空间，图片默认完整适配，长文本内部滚动；不再被侧栏或分割线覆盖。这是应用内容区全屏，不强制切换 macOS 系统全屏空间。
- PDF 经原有 workspace／附件 ID、字节数与 SHA 校验后，由 macOS CoreGraphics 本机绘制当前页 PNG，最长边 2048px。保留总页数、上一页／下一页和持久页码；不执行 PDF 动作，不放宽 `frame-src 'none'`／`object-src 'none'`。其他桌面平台未接入绘制时明确报错。原件不改写；当前页面是栅格，未提供 PDF 文本选择。
- 全局弹窗隔离背景点击、键盘焦点和应用快捷键；Escape 只关闭顶层，关闭后恢复背景。滚动容器内的生命周期／记忆菜单使用原生 popover，并按触发按钮与窗口边缘定位。
- UTF-8 文本读取既有 128 KiB 上限、音视频显式播放及私有附件 owner 边界保持；不能预览的格式显示真实原因，不宣称所有格式都可阅读。
- 代码与验证依据：[本轮记录](review/20260910/PREVIEW_LAYER_FIXES.md)。Desktop 当前预览按本节维护，Android 交互归 Android UI 合同。

## 目标与参考边界

本合同把南枫知识库中已经证明有价值的“分类搜索、搜索历史、列表日期、对话附件原位呈现与统一预览”迁移为南枫 AI 的 chat-first 能力。源码参考为私有仓库 `nanzhufeng/NanfengKnowledgeBase-Windows` 的 `main@cc56a3d13375eeb9a7d4e772de1a59388a66e050`（2026-08-13），重点事实包括：

- `UnifiedHistoricalSearchScope` 的六类范围；
- `sourceSearchHistory` 的本地规范化、去重、最近优先和独立正文搜索历史；
- `UnifiedNoteListCard` 的右上日期、标题/真实元数据/hover action 空间分工；
- `attachmentPreviewKind`、`AttachmentPreview`、`AttachmentTimelineMediaCard` 的格式路由、图片缩略图、视频代表帧和受控本地预览；
- 搜索、附件、列表和真实桌面验证分层记录，而不是用截图或构建替代真实链路。

只继承这些体验关系和安全做法。明确不继承知识库的三栏工作台、主题/证据/判断业务、五皮肤、资料时间线大弹窗、Windows BAT、正式数据目录或固定 1702×1066 尺寸。南枫 AI 仍保持 ChatGPT/Claude/Codex 式浅层 chat-first 外壳和同一主对话面板。

## 信息架构：搜索不新增复杂工作台

- 对话与工作模式各自继续只有一个紧凑“搜索”入口；不得新增重复“搜索会话”标题、独立媒体中心或另一套左栏。
- 搜索使用全屏页，范围位于搜索页，最近词由显式“历史”按钮展开。点击空白、`Escape` 或 Android Back 遵循平台关闭与焦点规则。
- 提交查询更新原搜索页。正文结果打开所属对话并定位真实消息，附件结果默认打开本机预览，显式“快速定位”才打开所属消息。返回恢复搜索词、范围和结果位置。
- 全文搜索按平台实际数据区和列表范围读取合法可见正文与附件。“本机数据”统计入口按平台显式选定范围复用搜索页。Desktop 的设置搜索随输入过滤设置项，独立于会话索引及最近搜索。
- `TEMPORARY_SESSION`、已清理对象、高敏正文、Key、路径、URI、隐藏 metadata、系统/工具内部过程绝不进入搜索索引或历史。

## 分类搜索与本地索引

可见范围固定为六类，使用紧凑小圆角按钮而非大卡：

1. `全部`：文字消息与安全附件 metadata；
2. `文字`：会话标题、用户/南枫 AI 可见正文；
3. `图片`：受控图片附件名、类型和所属消息；
4. `视频`：完成独立 Video Adapter 后才启用；未完成时不显示假入口；
5. `音频`：完成独立 Audio Adapter 后才启用；
6. `文件`：PDF、Markdown/TXT 和其他受控文件；结果以真实 subtype 标记 `PDF/文本/文件`。

实现所有者是跨端同语义 `LocalSearchIndexAdapter`，Desktop 使用 SQLite 本地索引，Android 使用 Room 本地索引；UI 不直接拼 SQL，也不把全库正文一次性载入内存。各端默认相关性由各自索引和列表投影负责。Android 先合并安全索引与当前路径命中再按身份去重。显式时间和大小排序由平台结果列表执行，排序使用结果记录的真实时间和字节数。搜索结果必须保存 `conversationId/messageId/attachmentId/contentKind/timestamp/source/provenance` 和可安全显示的 snippet，不保存路径、URI、Key 或隐藏 Provider payload。

索引更新必须跟随唯一 Conversation/Message/Attachment owner 的提交、修订、归档、恢复和删除事务；崩溃后可重建且结果幂等。部分匹配只是搜索命中或 Context candidate，绝不叫 Prompt Cache 命中。

## 搜索历史

- Mac 和 Android 的全局搜索分别持有草稿和已提交查询。中文候选及普通输入只编辑草稿，保留上次提交结果。结束组词后，通过回车、键盘搜索键或放大镜提交。提交非空词即登记历史，结果查询独立进行。结果回写保留输入焦点和选区。
- Mac 与 Android 可在最近搜索中逐条删除当前本地范围内的关键词。Mac 绑定当前工作区，Android 绑定当前列表范围。删除仅影响搜索历史，使用原搜索及正文入口。
- 从正文搜索结果打开会话时，以命中消息为当前查找起点。顶部可查看进度、切换同一消息内的不同匹配及重新定位。返回搜索保留列表位置并恢复原结果的键盘焦点。Desktop 以工作区和结果 ID 共同定位，并从实际可见正文计数，支持跨 Markdown 内联样式的匹配。
- 由全局结果进入正文时，Mac 和 Android 的返回、词条和命中进度位于各自平台标题栏。主题高亮仅作用于当前命中的字符范围。会话内主动查找与全局结果定位是不同入口，具体展示归平台会话 UI 合同。

- 最近搜索只记录全局搜索的明确提交。会话内查找、设置过滤和从结果返回均不写入这份历史。
- 只在用户真正提交非空查询后记录；trim、连续空白折叠、大小写等价去重，最近优先，最多 10 条。
- 点击历史项只回填，不自动执行搜索；提供逐项删除与“清空”，不把清空当危险数据删除。
- 搜索历史只保存规范化查询词和最近使用顺序，不保存结果、正文、命中片段、账号、工作区内容、附件名或模型信息。
- 临时聊天不记历史；退出账号、切换本地 profile、备份/同步时按各自数据分类合同处理，不默认跨账号合并。

## 会话列表日期与紧凑操作

- 普通会话列表显示本地绝对日期，不再使用“今天／昨天”的旧相对日期层级。Desktop 由 `chat-shell.mjs::conversationLocalDate` 读取 `createdAt`（缺失时 `updatedAt`）格式化年／月／日；Android 日期与布局只见[当前会话合同](ANDROID_CONVERSATION_UI_CURRENT_CONTRACT.md)，详情保留实际时间。
- 列表日期使用各平台现有读取 owner 的实际字段，不以当前时间或导入时间重写原始事实；日期格式化不修改会话或消息时间。排序与日期展示的字段用途分别核对，不为文档统一而改写实现。
- Desktop 未悬停时显示日期；hover/focus 时日期可让位给置顶/归档图标，但行宽高、标题截断与列表位置不变。Android 日期保持可读，操作统一经长按/更多面板，不把多个小图标塞进窄行。
- 置顶区、最近区、保留的项目区共享对应平台的日期格式；排序仍由既有置顶／未读／更新时间策略持有，不能将列表日期误作排序或导入事实的第二所有者。

## 对话中的本地附件呈现

附件预览和 Provider 输入是两个完全独立的边界。能在本机显示，不代表可以上传、分享或加入 Prompt。

- `IMAGE`：消息内显示有界缩略图、尺寸和安全文件名；点击进入唯一图片预览器。原图按真实像素读取，默认完整适配，缩放/平移只改变视口，不改写原件。
- `PDF`：消息内显示首屏缩略图或稳定文档卡、页数/大小/安全文件名；点击进入软件内 PDF 阅读器并支持页码定位。PDF JavaScript、表单动作、外部资源和自动链接执行默认禁用；文本提取继续由 P4-N Adapter 单独负责，预览不等于导入知识。
- `VIDEO`：独立 Video Attachment Adapter 完成后，消息内显示本地代表帧、时长和明确播放标记；用户点击后才播放，禁止自动播放、自动上传和后台全库抽帧。最高层播放器复用唯一视口；关闭后回到原消息与滚动位置。
- `AUDIO`：保留可播放媒体标识和本机位置。Desktop 用应用内全屏预览，Android 用当前平台的播放器卡。支持类型和安全边界见 [P6-F2-E](P6F2E_AUDIO_AND_GENERIC_FILE_ADAPTER_CONTRACT.md)。
- `TEXT`：Markdown/TXT/JSON/CSV 等由受控解码器读取，使用统一安全 Markdown/纯文本渲染；不得让 WebView 直接执行本地 HTML、脚本、工具指令或远端资源。
- `GENERIC FILE`：只显示 inert 文件卡、类型、大小和真实可用动作。内置预览不支持时显示安全失败原因，仍可按平台已有的下载／分享流程处理原文件。

预览只从 app-private 受控附件 ID 解析真实文件；前端不得接收任意绝对路径。图片懒加载、音视频只预取 metadata、PDF 仅在接近视口时创建阅读实例；单项失败隔离且显示诚实占位，不阻塞整个 transcript。

## 历史实施顺序

### 阶段拆分：一个 Adapter 一个验收

固定顺序为：

1. `P6-F Core`：transcript、逐条模型/来源/时间 metadata、消息动作与日期分隔；
2. `P6-F2-A Search Index Adapter`：文字搜索、六类范围壳、搜索历史、结果定位、会话列表日期；
3. `P6-F2-B Image Preview Adapter`：已复用 P6-D2 private-copy，完成原位缩略图、唯一原图预览、失败隔离与双端真实 UI/restart readback；
4. `P6-F2-C PDF Preview Adapter`：已完成安全文档卡、软件内阅读、页码与重启定位；
5. `P6-F2-D Video Preview Adapter`：已完成 picker/private-copy/magic/size/duration/poster/显式播放/owner 位置恢复；
6. `P6-F2-E Audio & Generic File Adapter`：原位音频和其余安全文件回退；
7. `P6-G Model Selection / Auto Router`。

每项必须 Desktop/Android 同阶段交付并分别验收。前一 Adapter 未完成时，后一项不得用 fixture UI 冒充正式能力；但已有安全类型继续保持真实可读。

## 双端入口与验收门

| 能力 | Desktop | Android | 同义结果 |
| --- | --- | --- | --- |
| 搜索历史/范围 | 全屏页的历史按钮，按工作区保存 | 全屏页的历史按钮，按列表范围保存 | 显式提交、单条删除、清空和回填 |
| 搜索结果 | 独立搜索页 | 独立搜索页 | 正文打开消息锚点，附件优先本机预览 |
| 会话日期 | 行右侧，hover 时给图标让位 | 行右侧小字，长按打开操作面 | 时间 owner 与格式语义一致 |
| 图片/PDF/视频 | 唯一可调预览器/播放器 | 全屏或系统惯例预览页 | 保持来路、滚动、焦点/Back |
| 文件后备 | 本机预览或安全失败边界 | 本机预览或安全失败边界 | 下载／分享走各平台显式入口，未知格式不执行 |

退出必须覆盖：中文/英文/Markdown/代码、空白与超长查询、10 条历史去重、索引重建、归档/恢复/删除、TEMP 零泄漏、导入原始时间、跨日期格式、长列表性能、外点关闭、Activity/窗口重建、图片/PDF/视频/音频/未知文件、损坏文件、超限文件和受控路径边界。

按 [项目测试交付](../.agents/skills/nanfeng-ai-testing-delivery/SKILL.md) 分层验收。Desktop 核对 Node、Rust、SQLite、适用隔离 GUI 和重开。Android 核对 Kotlin／Room、Lint 及当次授权的隔离原生路径。

## 禁止提前

- 不读 Key、不发 Provider HTTP、不把预览附件外发；
- 不新增媒体中心、知识库式三栏或大资料时间线作为默认入口；
- 不扫描任意本机目录、不执行附件内容、不把本地路径/URI写入索引或 UI；
- 不把搜索命中、相似文本、导入记录或媒体预览冒充 exact cache、模型生成或 Provider usage；
- 不以 Desktop 证据代替 Android，也不以模拟器代替 OPPO 真机结论。
