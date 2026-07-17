# 随心记：AI 原生平板手写笔记 PRD

> 版本：v0.1（调研评审稿）
> 日期：2026-07-10
> 状态：等待产品确认，尚未进入构建
> 目标平台：Android 平板优先，覆盖普通 LCD/OLED 平板、Android 折叠/大屏设备；Android 墨水屏作为专项显示配置
> 技术约束：第一方客户端与后端代码完全使用 Kotlin；Android UI 使用 Jetpack Compose + Compose Material 3
> 工作名称：“随心记”，最终品牌名待定

---

## 1. 一页结论

### 1.1 产品判断

这款产品可做，但必须把风险拆开看：

- 平板手写、AI 续写、框选问答、语音转写、文档 RAG、引用、闪卡和题目都已有可组合的工程路径。
- “AI 生成任意中文，并且看起来与本人笔迹完全一致”不是现成 SDK 能保证的能力。它适合先做个人字形库与常用字补全，再逐步升级为在线笔画轨迹生成。
- 笔迹主数据必须是带时间、压力和倾角的矢量笔画；图片只能是缓存或视觉理解的补充输入。
- AI 默认通过“隐藏的识别文本层”理解笔记；只有公式、图形、布局歧义或低置信内容才把局部图像交给多模态模型。
- Google 官方明确说明 Jetpack Compose 已实现 Material You 与 Material 3 Expressive；本项目直接使用 `androidx.compose.material3` 的官方主题、组件、motion、shape 与 typography API，不另造一套基础 Material 组件。[Material Design 3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3)
- 截至 2026-07-10，完整 Expressive API 位于官方 Compose Material 3 `1.5.0-alpha23`。本项目明确直接以该 alpha 版本作为正式开发基线，不使用功能不完整的 `1.4.0`；`MaterialExpressiveTheme`、`MotionScheme.expressive()` 和新版 `LoadingIndicator` 等均直接采用官方 alpha API。[Compose Material 3 release notes](https://developer.android.com/jetpack/androidx/releases/compose-material3)
- Google 已于 2025 年将 Google Sans 与 Google Sans Flex 开源，第三方可使用；Google Sans Flex 提供重量、宽度、光学尺寸、倾斜、字级和圆润度六类可变轴。[Google Design 官方说明](https://design.google/library/google-sans-flex-font)
- 但 Google Sans Flex 官方元数据的 coverage 不包含 Han/简体中文，无法单独渲染完整中文界面。产品字体栈必须是 `Google Sans Flex + Noto Sans SC`；这属于对“所有语言只用 Google Sans Flex”原始要求的必要修正，而不是设计偏好。[Google Sans Flex 元数据](https://fonts.google.com/metadata/fonts/Google%20Sans%20Flex)；[Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC)
- 产品不是“墨水屏专用 App”。信息架构以整体平板为基线；墨水屏通过 `DisplayProfile.eInk` 使用灰阶色板、局部刷新和低动效策略。

### 1.2 推荐决策

1. 先批准 Phase 0 技术验证，不直接承诺完整 MVP 的“同字体”质量。
2. 首个商业版本只面向 Android 平板、折叠屏和认证 Android 墨水屏，不考虑其他平台或跨平台客户端。
3. 客户端完全使用 Kotlin：Jetpack Compose 构建 UI，Compose Material 3 提供官方 Expressive 组件，Jetpack Ink/ML Kit/AudioRecord 等 Android SDK 直接在 Kotlin 中调用。
4. 第一方后端也使用 Kotlin/JVM；建议 Ktor + gRPC Kotlin/HTTP 客户端。第三方 ASR、LLM、文档解析和托管模型通过 API 使用，不把其他编程语言引入第一方生产代码库。
5. RAG 采用“托管模型能力 + 自有证据层”，任何回答、闪卡和题目都必须由本产品自己的 source/chunk/locator 数据精确引用。
6. 个人笔迹模型只接受用户在 App 内实时书写的样本，禁止以签名或第三方图片训练；所有 AI 生成字形永久保留 provenance。
7. 中文 UI 使用 Noto Sans SC 作为明确、可测试的 fallback；不能为满足名义上的单字体要求而显示缺字或依赖系统随机字体。
8. Compose Material 3 `1.5.0-alpha23` 已锁定为正式开发版本；不使用 `1.4.0`，也不等待 stable。

### 1.3 Go / No-Go 门槛

完整 MVP 立项前，Phase 0 必须同时通过：

- 目标平板设备上的笔画链路达到可接受的端到端延迟，连续书写无明显断线或丢点。
- 中文在线笔迹识别在真实用户样本上达到约定的 CER/top-k 指标。
- 个人笔迹输出能通过“字符内容正确 + 用户主观像本人 + 版面自然”三重门槛。
- 60–90 分钟 ASR 连续录音不丢段、不重复，并可从断网恢复。
- RAG 黄金集上的引用准确率、不可回答拒答率达到本文目标。
- Google Sans Flex + Noto Sans SC 字体栈的中英覆盖、包体、基线和渲染效果完成实机审计。
- Compose 画布与 Jetpack Ink 链路在普通高刷 Android 平板和至少一台 Android 墨水屏设备上都完成性能验证。

---

## 2. 调研结论：笔迹应该怎样存、看和复刻

### 2.1 数据表示决策

| 方案 | 优点 | 致命问题 | 决策 |
|---|---|---|---|
| 只存整页图片 | 实现最简单，任何模型都能看 | 丢失时间、压力、笔顺、逐笔编辑、精确框选和高质量缩放 | 不采用 |
| 只存矢量 strokes | 编辑、识别、重放、缩放和压缩最佳 | 传统 VLM 不能直接理解原始点序列；缩略图/导出仍需渲染 | 不单独采用 |
| strokes + 隐藏文本 + 位图缓存 | 同时支持书写、搜索、AI、导出和设备优化 | 数据管线更复杂 | **采用** |

W3C InkML 将数字墨水建模为按时间排列的 trace，并可记录压力、倾角、设备与笔刷属性；Android `MotionEvent`/Jetpack Ink 可直接提供 tool type、位置、事件时间、压力、倾角与 orientation。[W3C InkML](https://www.w3.org/TR/InkML/)；[Android stylus input](https://developer.android.com/develop/ui/views/touch-and-input/stylus-input)

产品内部不直接保存冗长的 InkML XML，而是采用版本化二进制结构，并保持相同语义：

```text
StrokePoint
- x, y                     // 文档坐标，不是屏幕像素
- dt_ms                    // 相对 stroke 起点
- pressure
- tilt
- orientation

Stroke
- stroke_id
- points[]
- tool: pen | highlighter | eraser
- brush_id
- author: user | ai
- bbox
- transform
- created_at

InkGroup
- stroke_ids[]
- line_id / reading_order
- language
- recognition_candidates[]
- accepted_text
- text_stroke_map[]
- origin: user | ai_continue | asr | ai_answer | rag_quote
```

同时保留四层数据：

1. 不可覆盖的 raw points，用于未来识别、设备校准和个人模型。
2. 平滑/重采样后的 render path，用于实时绘制。
3. 按 tile 生成的 raster cache，用于缩略图、导出和墨水屏局部刷新。
4. 隐藏 Unicode 文本及 `text span ↔ stroke IDs` 映射，用于搜索、RAG、无障碍和精确插入。

### 2.2 AI 怎样“看懂”手写内容

默认路径：

```text
新笔画
→ 行/块切分
→ 端侧在线 HTR
→ Unicode 候选 + stroke 映射
→ 结合前文、个人词典和笔记主题重排
→ 用户必要时纠正
→ 隐藏文本层
```

Google ML Kit Digital Ink Recognition 直接消费带坐标和时间的 `Ink`，可在 Android/iOS 端侧、离线、近实时识别 300 多种语言；官方明确区分数字墨水与图片 OCR，并建议提供书写区域和前文来提高准确率。[ML Kit Digital Ink](https://developers.google.com/ml-kit/vision/digital-ink-recognition)

多模态回退路径：

1. 用户框选时先命中 stroke IDs 和现有隐藏文本。
2. 框选中存在未识别、公式、图表、草图、跨栏布局时，渲染局部 crop。
3. 将“识别文本 + 局部图像 + 页面结构 + 当前问题”交给视觉模型。
4. 不默认发送整页，也不把原始数千个坐标点直接塞给通用 LLM。

导入照片、扫描 PDF 或旧笔记没有在线轨迹，只能走局部 OCR/VLM 路径；新写内容始终优先走在线 HTR。

### 2.3 “同字体”应定义为三档能力

| 档位 | 产品表现 | 数据形态 | 目标阶段 |
|---|---|---|---|
| L1 真实字形重放 | 已写过的字从用户真实字形变体中选择，调整基线、间距和大小 | 用户真实 glyph/strokes | MVP 基础层 |
| L2 个人字形补全 | 对未写过的常用字生成同风格 glyph，可改文字但暂不保证逐笔擦除 | `TextInkObject` + glyph atlas/outline | MVP 实验 / Beta |
| L3 个人轨迹生成 | 直接生成带笔顺、速度和压力的矢量 strokes，可逐笔编辑和重放 | AI strokes | V1 研发目标 |

中文个性字库不是只写几个字就能稳定覆盖全量字符。EasyFont 研究用 266 字最小集取得可用结果，并建议 775 字优化集来补全 GB18030 字库；这证明路线可行，也说明强制首启采集数百字会造成明显门槛。[EasyFont 项目](https://www.icst.pku.edu.cn/zlian/easyfont/index.htm)；[论文](https://www.icst.pku.edu.cn/zlian/docs/TOG18-Lian.pdf)

本产品采用渐进式采样：

- 首次仅采一小段覆盖主要结构和笔画的短样本。
- 日常书写中自动积累已确认字形，并优先复用真实变体。
- 仅使用用户确认或纠正过的文字标签训练，避免 HTR 错误污染模型。
- “完善我的笔迹”是可选任务，按缺失部首和结构动态出题。
- 每个 Style Profile 按设备、笔刷、字号和时间版本化，避免把所有场景压成一个固定“字体”。

### 2.4 推荐的个人笔迹生成管线

```text
LLM / ASR 输出 Unicode 文本
→ Personal Ink Renderer
   → 已见字：真实 glyph/stroke variants
   → 未见常用字：个人字形补全
   → 罕见字：明确 fallback，不伪装为高质量结果
→ 生成多个候选
→ HTR 回读，检查 Unicode 一致
→ style encoder 检查与近期用户笔迹相似度
→ 检查重叠、越界、基线与行距
→ 预览
→ 用户接受后插入，并永久标记 origin=AI
```

中文在线轨迹生成已有研究基础，例如 DeepWriting、Write Like You 与 ICLR 2025 的 OLHWG，但现有研究代码的完整性、商业许可、中文覆盖和端侧性能都不足以直接成为产品依赖。[DeepWriting](https://ait.ethz.ch/deepwriting)；[OLHWG 论文](https://proceedings.iclr.cc/paper_files/paper/2025/file/0e0df370cd1ce52c09bb5c1aa584625d-Paper-Conference.pdf)

因此 PRD 不承诺“MVP 可覆盖全部 Unicode 且与本人无法区分”，而承诺：

> 常用中文的个人笔迹风格渲染，覆盖度随使用增长；任何低质量或内容校验失败的字符必须降级、重试或让用户选择，绝不静默插入错字。

---

## 3. 产品定义

### 3.1 愿景

让平板上的手写笔记保持“写”的自然感，同时把 AI、录音和资料库变成画布中的原生能力：用户不需要离开笔记去开一个聊天框，也不需要在手写、键盘、录音和文档之间反复复制粘贴。

### 3.2 核心价值

- **不打断书写**：AI 从光标、空白、框选和上下文进入，而不是接管画布。
- **看起来仍是我的笔记**：AI 与 ASR 结果可用个人笔迹风格插入，同时保留可编辑文字语义。
- **每个答案都能回到证据**：文档问答、闪卡和题目均可跳回页、幻灯片、表格区域或音视频时间码。
- **平板优先而非放大的手机 UI**：横竖屏、多窗口、键盘、鼠标、触控、手写笔都有完整路径。
- **本地优先**：无网时始终能写、画、撤销、浏览和录音；联网后补做 AI、ASR 与索引。

### 3.3 目标用户

1. 学生与备考者：听课时手写/录音同步，课后用资料生成闪卡和题目。
2. 研究者与知识工作者：阅读 PDF、报告、幻灯片，框选问题并把带引用答案插回研究笔记。
3. 会议与访谈记录者：手写重点、ASR 补全剩余内容，并保留时间码。
4. 创作者与规划者：混合手写、草图和 AI 续写，在空间画布中发展思路。

### 3.4 核心 Jobs-to-be-Done

- 当我只写了半句话时，我希望 AI 结合当前页和资料补全，并插在我指定的位置。
- 当我需要专心听讲时，我希望录音转写自动接着我的笔记写下去，结束后仍可校正。
- 当我写下一个问题时，我希望圈住它就能得到答案，不必切换 App。
- 当我阅读多个文档、图片或音视频时，我希望只基于选定来源回答，并能点引用核验。
- 当我学习资料时，我希望按难度和数量生成带证据的闪卡与题目，并记录掌握度。

### 3.5 产品原则

1. AI 先预览、后落笔；任何生成操作均可撤销。
2. 用户内容与 AI 内容视觉可一致，但数据 provenance 永远不可抹除。
3. “逐字转写”和“AI 整理成笔记”是两个明确模式，不能静默改写原话。
4. 来源不足时明确回答“不足以回答”，不偷偷切换到通用知识。
5. 任何窗口宽度和输入方式都不能让核心任务失效。
6. Material 3 Expressive 服务于层级、情绪和可用性，不为动效牺牲书写性能。

---

## 4. 目标与非目标

### 4.1 MVP 目标

- 在选定的平板参考设备上提供低延迟、可恢复的手写画布。
- 支持 AI 续写、指定位置插入、框选问答与结果预览。
- 支持录音期间实时 ASR，并将 final segment 插入固定锚点。
- 支持 PDF、DOCX、PPTX、图片、TXT/MD 和音频上传、解析与引用问答。
- 支持从选定来源生成带引用的闪卡、单选题和短答题。
- 提供个人笔迹 L1，并以受控实验开放 L2；L3 不作为 MVP 承诺。
- 所有客户端产品 UI 使用 Kotlin + Jetpack Compose，直接采用官方 Compose Material 3 Expressive 主题和组件。
- 普通彩色平板为完整体验，墨水屏使用同一信息架构的专项渲染配置。

### 4.2 非目标

- 不生成、模仿或训练签名，也不支持第三方笔迹克隆。
- 不在 MVP 提供多人实时协作、复杂版本分支或团队知识库权限体系。
- 不做完整 Word/PPT/Excel 编辑器，只做导入、查看、问答和引用。
- 不在 MVP 承诺完全离线的通用 LLM、完整语义 RAG 或长时间端侧 ASR。
- 不保证所有 Android 墨水屏厂商刷新 SDK 首发即兼容；首发认证设备必须有限定清单。
- 不把 AI 生成内容伪装成用户亲笔内容用于法律、金融、身份或签署场景。

---

## 5. 信息架构与平板布局

Android 官方建议依据当前 app window 的 `WindowSizeClass`，而不是物理设备类型进行自适应，以兼容分屏、桌面窗口和折叠状态。本产品使用 Compose Material 3 Adaptive，不写 `isTablet` 分支。[Android Window Size Classes](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes)；[Compose Material 3 Adaptive](https://developer.android.com/compose)

### 5.1 顶层信息架构

```text
工作台
├─ 最近笔记
├─ 笔记本
│  ├─ 页面/画布
│  ├─ 来源
│  ├─ AI 对话记录
│  └─ 学习工作室
├─ 全局搜索
├─ 个人笔迹
└─ 设置与隐私
```

### 5.2 窗口宽度策略

| 宽度类 | 建议范围 | 布局 |
|---|---:|---|
| Compact | `< 600dp` | 单栏；画布优先，其他面板以底部/全屏 sheet 打开 |
| Medium | `600–839dp` | 双栏；Navigation Rail + 主画布，来源/AI 为可切换侧面板 |
| Expanded | `840–1199dp` | 三栏；导航/笔记列表 + 主画布 + 可折叠 inspector |
| Large | `1200–1599dp` | 持久导航 + 列表 + 画布 + 持久 inspector，支持文档并排 |
| Extra Large | `≥ 1600dp` | 四区工作台；可同时显示来源、画布、AI 和引用详情 |

这些断点与 Android 当前 window size class 建议一致，由 Compose Material 3 Adaptive 的 `currentWindowAdaptiveInfo()` 在运行时统一计算。[Android Window Size Classes](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes)

高度也独立分类：`<480dp` 为 Compact、`480–899dp` 为 Medium、`≥900dp` 为 Expanded。即使宽度足够，当高度 Compact 时也不强行保留多栏。面板收缩顺序为：AI/来源 inspector → 笔记列表 → 导航标签，最后始终保留画布和当前任务。

### 5.3 画布工作区

- 中央始终是可书写画布，其他面板不能抢占 stylus 事件。
- 横屏默认文档/来源在左、笔记在中、AI/引用在右；面板可折叠与拖动宽度。
- 竖屏默认画布全宽，来源与 AI 从右侧或底部临时展开。
- 分屏或窗口缩小时保留当前页面、缩放、选区、录音与插入锚点，不重置状态。
- 折叠设备不能锁定方向；铰链区域不放关键控件或连续书写区。
- 使用 Compose Material 3 Adaptive/WindowManager 提供的 posture 与 display feature 信息避开折痕、铰链和遮挡区。
- 外接键盘提供命令面板与快捷键；鼠标/触控板提供 hover、右键菜单、滚轮缩放和精确选择。
- 手写笔侧键默认切换橡皮或套索，倒置笔映射为橡皮（设备支持时）。

### 5.4 页面模型

MVP 推荐“分页空间画布”，而不是无边界无限画布：

- 页面有稳定尺寸，方便引用、导出 PDF、打印、RAG 定位和多设备同步。
- 页面内允许自由放置手写、图片、文本、AI 和引用块。
- 可开启“连续页面”阅读；视觉上连续，数据上仍有页边界。
- Beta 再增加真正无限白板模式，避免首版同时承担两套复杂碰撞和导出逻辑。

### 5.5 输入与快捷键

- 所有自有控件都实现 `hover`、`focus`、`pressed`、`selected`、`disabled` 状态。
- 触控命中区不小于 48×48dp；图标视觉尺寸可以更小。官方 `FloatingToolbarDefaults` 同样以 24dp 图标配 48dp 最小触控目标。[Compose FloatingToolbarDefaults](https://developer.android.com/reference/kotlin/androidx/compose/material3/FloatingToolbarDefaults)
- 自定义 Composable 必须实现 focus、hover、keyboard、pointer 和 semantics，不只监听 `clickable`。
- 浮动笔工具栏可停靠左、右或底部，兼容左右手和横竖屏。
- 空格拖动画布；stylus 仍保持书写，不因键盘状态丢笔画。

建议默认快捷键：

| 快捷键 | 动作 |
|---|---|
| `Cmd/Ctrl + K` | 在当前选区/锚点询问 AI |
| `Cmd/Ctrl + Shift + R` | 开始/停止录音 |
| `Cmd/Ctrl + Enter` | 接受 AI 插入 |
| `Esc` | 取消选区、AI 建议或弹层 |
| `Cmd/Ctrl + Z` | 撤销笔迹或最近 AI 插入 |
| `Space + drag` | 临时平移画布 |

---

## 6. 核心用户流程

### 6.1 AI 续写

1. 用户写下一段内容，停笔或在空白处点“AI 续写”。
2. 系统取当前段隐藏文本、页面局部结构、用户选择的来源和最近上下文。
3. 若识别有歧义，先显示候选；确认后才请求 AI。
4. AI 以流式纯文本产生 1–3 个候选。
5. Personal Ink Renderer 生成个人风格预览，并在锚点显示 ghost block。
6. 用户可“插入”“换一个”“缩短”“展开”“改为标准文本”或取消。
7. 插入后下方可移动块按预览规则下移；锁定对象不自动覆盖。

### 6.2 录音转写成剩余笔记

1. 用户在当前行或空白处放置插入锚点，开启“记录”。
2. App 明确显示录音状态，并让用户选择“仅转写”或“保留录音”。
3. partial 文本只在固定的实时转写槽更新，不不断推动整页内容。
4. final segment 保存为可编辑语义文本，并在后台转成个人笔迹预览。
5. 普通彩色平板可逐段插入；墨水屏默认在停顿或段落结束时批量局部刷新。
6. 停止录音后执行一次批量校正，差异需要用户确认，不能覆盖用户已修改内容。
7. 点击任一转写段可跳到音频时间码；若用户选择不保留音频，只保留文字和有限时间信息。

### 6.3 在指定位置问 AI 并插入

1. 用户长按空白或使用工具栏选择“问 AI”。
2. 当前坐标变成 `insert_anchor`，显示光标/ghost 容器。
3. 用户手写、键入或口述问题。
4. 回答先在上下文面板显示；有 RAG 来源时必须显示引用。
5. 用户选择“插在这里”“作为边注”“替换选区”或“仅复制”。

### 6.4 框选任意问题快捷回答

1. 套索命中 stroke、图片或混合对象。
2. 快捷条提供：回答、解释、续写、总结、翻译、改写、生成卡片。
3. 系统优先读取选区隐藏文本；必要时添加局部 crop。
4. 回答默认使用选区 + 当前笔记本已选来源；用户可切换“仅当前选区/仅来源/允许通用知识”。
5. 结果可插到选区下方、右侧边注或新页面。

### 6.5 来源问答

1. 用户上传来源并看到 `上传 → 解析 → 索引 → 可用` 状态。
2. 用户勾选一个或多个来源后提问。
3. 回答中的每个可核验事实带 citation chip。
4. 点击 citation：Expanded 窗口在侧栏打开并定位；Compact 窗口以全屏 viewer 打开。
5. PDF/图片高亮 bbox，幻灯片跳页，表格定位 sheet/cell range，音视频跳时间码。
6. 来源没有证据时返回 `insufficient_evidence`，并建议放宽来源或改写问题。

### 6.6 闪卡与题目

1. 用户选择来源、章节、数量、难度、题型和可选提示。
2. 后台按章节覆盖生成，不阻塞书写。
3. 每张卡/题都含解释和至少一条有效证据。
4. 闪卡支持掌握/未掌握、重练错卡、洗牌和导出；题目支持提示、解析和重做。
5. 来源删除或失权后，对应学习材料不可继续检索，并显示失效状态。

---

## 7. 功能需求

优先级：P0 = MVP 必须；P1 = Beta；P2 = 后续。

### 7.1 书写与编辑

| ID | 优先级 | 需求 | 验收摘要 |
|---|---|---|---|
| INK-001 | P0 | 采集 x/y/t/pressure/tilt/orientation/tool | 保存后重放无可见断裂，原始点不被平滑结果覆盖 |
| INK-002 | P0 | 笔、荧光笔、橡皮、套索、撤销/重做 | 全部支持 stylus、touch 与键鼠等价路径 |
| INK-003 | P0 | 分页空间画布、缩放、平移、对象锁定 | 旋转、分屏、折叠或进后台后恢复原位置 |
| INK-004 | P0 | stroke 级与对象级选择 | 套索命中误差与设备分辨率无关，支持混合选区 |
| INK-005 | P0 | 崩溃恢复 | 已完成 stroke 在异常退出后最多丢失 1 秒 |
| INK-006 | P0 | 导出 PDF/PNG 与原始可编辑格式 | PDF 保持页面、引用和 AI provenance 元数据 |
| INK-007 | P1 | 无限白板模式 | 与分页笔记互不破坏，可选择区域导出 |

### 7.2 笔迹识别与个人笔迹

| ID | 优先级 | 需求 | 验收摘要 |
|---|---|---|---|
| HTR-001 | P0 | 端侧简中/英文在线识别 | 无网可用，候选可纠正，文本与 strokes 双向定位 |
| HTR-002 | P0 | 行/段切分、前文和个人词典重排 | 人名、课程名与专业词可加入本地词典 |
| HTR-003 | P0 | 已见字真实变体重放（L1） | 同一字避免机械重复，内容回读必须正确 |
| HTR-004 | P0 实验 | 常用字个人字形补全（L2） | 仅质量达标用户开启；失败明确 fallback |
| HTR-005 | P0 | Style Profile 版本化、导出/删除 | 默认私有，可完整删除，不用于全局训练 |
| HTR-006 | P1 | 部首/结构驱动的可选采样任务 | 优先采集覆盖收益最大的字符 |
| HTR-007 | P2 | 在线轨迹级生成（L3） | AI 结果可逐笔擦除、重放和编辑 |

### 7.3 AI 画布能力

| ID | 优先级 | 需求 | 验收摘要 |
|---|---|---|---|
| AI-001 | P0 | AI 续写 1–3 个候选 | 使用当前段上下文，先预览后插入，可撤销 |
| AI-002 | P0 | 指定位置插入 | 支持空白锚点、选区下方、边注和替换模式 |
| AI-003 | P0 | 框选快捷问答 | 混合手写/图片选区可理解，低置信时提示用户 |
| AI-004 | P0 | 流式文本与后台个人笔迹渲染 | 不阻塞画笔线程，生成期间仍可继续写 |
| AI-005 | P0 | 插入碰撞预览 | 不覆盖锁定或用户笔迹，移动范围需先预览 |
| AI-006 | P0 | AI provenance | 所有 AI/ASR/RAG 块可追踪、过滤、一键恢复原文 |
| AI-007 | P1 | 自定义快捷动作 | 用户可固定常用 prompt，但不能绕过安全与引用规则 |

### 7.4 ASR

| ID | 优先级 | 需求 | 验收摘要 |
|---|---|---|---|
| ASR-001 | P0 | 实时 partial/final 转写 | partial 只更新临时槽，final 幂等落库 |
| ASR-002 | P0 | 固定插入锚点 | 用户同时书写时，转写不持续推动画布 |
| ASR-003 | P0 | 断网录音与恢复补转 | 无网不中断本地录音，恢复后不重复、不漏段 |
| ASR-004 | P0 | 术语适配、标点与词级时间码 | 可从当前笔记本来源提取术语，但需用户可编辑 |
| ASR-005 | P0 | 录音保留选择与明显状态 | 录音前明确告知，随时暂停/停止 |
| ASR-006 | P0 | 批量校正差异确认 | 后台结果覆盖用户编辑次数为 0 |
| ASR-007 | P1 | 说话人分离与说话人编辑 | 多人场景可改标签并回放对应片段 |

### 7.5 来源、RAG 与引用

| ID | 优先级 | 需求 | 验收摘要 |
|---|---|---|---|
| RAG-001 | P0 | PDF/DOCX/PPTX/图片/TXT/MD/音频上传 | 显示进度、可取消、失败有可操作原因 |
| RAG-002 | P0 | 结构化解析与版本管理 | 页面、标题、表格、图像、时间码可稳定定位 |
| RAG-003 | P0 | 选择来源后 grounded QA | 回答仅使用选中来源，证据不足明确拒答 |
| RAG-004 | P0 | 细粒度引用 | 点击跳到正确源版本与 locator，并高亮证据 |
| RAG-005 | P0 | 混合关键词 + dense retrieval + rerank | 黄金集 Recall@10 达标 |
| RAG-006 | P1 | XLSX 精细引用、视频关键帧 | sheet/cell 与 time/frame 定位正确 |
| RAG-007 | P1 | 来源更新与引用失效提示 | 旧回答仍指旧版本，UI 提示有新版本 |
| RAG-008 | P1 | 分享与来源继承权限 | 失去来源权限后派生敏感内容不可见 |

### 7.6 闪卡与题目

| ID | 优先级 | 需求 | 验收摘要 |
|---|---|---|---|
| EDU-001 | P0 | 按来源、章节、数量和难度生成闪卡 | 每张卡含 explanation 和 evidence |
| EDU-002 | P0 | 单选与短答题 | 答案、解析、难度和证据结构化输出 |
| EDU-003 | P0 | 去重与证据验证 | Schema 通过率、重复率和事实错误率达标 |
| EDU-004 | P0 | 掌握度和错题重练 | 重新生成内容不清空历史进度 |
| EDU-005 | P1 | 多选/判断/填空及自适应难度 | 难度变化可解释，不能改变原始证据 |

---

## 8. RAG 与内容生成设计

NotebookLM 的官方产品基线包括：上传 PDF、网页、音频、图片、Office 等来源；仅基于来源聊天；给出可点击并跳回上下文的引用；按难度和数量生成闪卡/测验并记录学习状态。[NotebookLM 概览](https://support.google.com/notebooklm/answer/16164461)；[来源类型](https://support.google.com/notebooklm/answer/16215270?hl=en)；[引用](https://support.google.com/notebooklm/answer/16179559?hl=en)；[闪卡与测验](https://support.google.com/notebooklm/answer/16958963?hl=en)

本产品不复制 NotebookLM 的界面，而复用其三个产品原则：来源可控、证据可核验、资料可转化为学习对象。

### 8.1 上传与解析路由

| 来源 | 解析策略 | 主要引用定位 |
|---|---|---|
| PDF | 原生文本 + 版面树 + 每页渲染；扫描页补 OCR；图表补视觉描述 | page、bbox、heading path |
| DOCX | 标题、段落、列表、表格结构；必要时稳定渲染 | section、paragraph、table |
| PPTX | 幻灯片结构 + 每页渲染 | slide、bbox |
| XLSX/XLSM | sheet/table/cell 结构 | sheet、cell range |
| 图片 | OCR + 图像描述 + image embedding | image id、bbox |
| 音频 | ASR、说话人、词级时间戳、语义分段 | start_ms、end_ms |
| 视频 | 音轨 ASR + 真实 PTS 关键帧 + 场景描述 | start_ms、end_ms、frame id |
| TXT/MD/HTML/JSON/CSV | 结构化或文本 parser | section、line、record |

Google Document AI Layout Parser 可保留标题、列表、表格、图像和层级，并输出带祖先标题的 layout-aware chunks；这是普通 OCR 扁平化文本所缺失的结构。[Document AI Layout Parser](https://docs.cloud.google.com/document-ai/docs/layout-parse-chunk)

Gemini 文档理解能够同时理解 PDF 文本、图像、图表和表格；Gemini File Search 已支持文本与图片/多模态 embedding，并能返回 PDF 页码和 media citation，但当前不直接接收音视频。因此它适合 PoC 的托管路径，音视频仍需先标准化为自有 chunks。[Gemini PDF 理解](https://ai.google.dev/gemini-api/docs/document-processing)；[Gemini File Search](https://ai.google.dev/gemini-api/docs/file-search)

### 8.2 Canonical evidence schema

任何托管 RAG 都不能替代本产品的证据主数据：

```text
SourceVersion
- source_id
- version_id
- notebook_id / tenant_id
- sha256
- mime_type
- storage_uri
- parser_name / parser_version
- acl_version
- status
- created_at / deleted_at

Chunk
- chunk_id
- version_id
- ordinal
- modality: text | table | image | audio | video
- text
- heading_path
- locator {
    page, slide, sheet, cell_range,
    bbox,
    start_ms, end_ms,
    frame_id
  }
- asset_uri
- text_embedding_id
- visual_embedding_id
- content_hash
```

引用唯一身份：

```text
source_version_id + chunk_id + locator + evidence_quote_hash
```

页码、bbox 和时间码必须来自解析器/媒体元数据，不能让 LLM 猜。来源更新后，旧回答继续指向旧版本，并提示用户存在新版本。

### 8.3 Chunking

- 优先按标题、段落、列表、表格、幻灯片和语义停顿切分，不跨无关章节。
- 对比 `384/64`、`512/96`、`1024/256` 三组 token/overlap，以黄金集决定最终值。
- 祖先标题作为上下文注入，但不当作正文证据。
- 表格块重复列头/行头，并保留原始 cell range。
- 图表块保存 OCR、结构化描述、数值摘要和原图 crop。
- 音视频按约 20–60 秒语义段切分，同时保留词级时间码。
- “检索上下文块”可较大，“最终引用证据块”必须更小、更精确。

### 8.4 检索与生成管线

```mermaid
flowchart LR
    Q["用户问题或框选"] --> A["权限与来源过滤"]
    A --> U["文本改写 / OCR / 选区视觉理解"]
    U --> K["关键词检索"]
    U --> D["文本向量检索"]
    U --> V["视觉/媒体检索"]
    K --> R["融合与重排 Top 5–8"]
    D --> R
    V --> R
    R --> E["加载原文、原页 crop、关键帧或音频片段"]
    E --> G["仅基于证据生成结构化答案"]
    G --> C["服务端逐事实验证 citation"]
    C --> I["预览并插入笔记"]
```

生成服务必须返回结构化结果，而非自由文本拼页码：

```text
GroundedAnswer
- answer_markdown
- claims[] {
    text_span,
    evidence_ids[],
    confidence
  }
- status: answered | insufficient_evidence | needs_clarification
- suggested_insert_mode
```

### 8.5 闪卡与题目生成

```text
Flashcard
- front
- back
- explanation
- difficulty
- tags[]
- evidence[]

QuizQuestion
- stem
- type
- options[]
- correct_option_ids[]
- rationale
- difficulty
- evidence[]
```

生成流程：章节 manifest → 覆盖分配 → 分章节生成候选 → embedding 去重 → 证据蕴含验证 → Schema 校验 → 发布。不能只对一次 top-k 检索结果生成，否则内容会集中在文档局部。

---

## 9. ASR 设计

### 9.1 推荐架构

MVP 采用 provider adapter，基准实现可用 Cloud Speech-to-Text V2 的实时流式识别。官方 streaming 接口可返回 interim/final 结果，简中支持自动标点、词级置信度等能力；时间戳可用于回听定位。[Streaming Recognize](https://docs.cloud.google.com/speech-to-text/docs/streaming-recognize)；[简中语言能力](https://docs.cloud.google.com/speech-to-text/docs/speech-to-text-supported-languages)；[词级时间戳](https://docs.cloud.google.com/speech-to-text/docs/v1/async-time-offsets?hl=en)

```text
Kotlin AudioRecord / MediaRecorder Capture
→ WebSocket：audio frames + sequence + monotonic timestamp
→ ASR Gateway
→ Provider gRPC stream
→ partial / final / error / stream-roll events
→ TranscriptSegment store
→ Personal Ink Renderer
→ insert_anchor
```

客户端不持有云服务账号或厂商密钥。基准流每约 4 分 30 秒主动滚动重连，使用短音频桥接和全局 offset 去重，以适应服务端单流限制；具体限制在实现时重新核对厂商文档。

### 9.2 数据结构

```text
AsrSession
- session_id
- note_id
- insert_anchor
- started_monotonic_ms
- language
- retain_audio
- stream_generation
- mode: verbatim | structured_notes

TranscriptSegment
- segment_id
- session_id
- global_start_ms / global_end_ms
- text
- words[] {text, start_ms, end_ms, confidence, speaker}
- state: partial | final | user_edited
- upstream_revision
- handwriting_profile_version
```

关键规则：

- partial 只替换同一临时节点，永不追加成正式笔记。
- final 以 session + 全局时间范围幂等落库。
- 用户书写时，final 先进入固定转写槽，避免画布持续位移。
- 停止后批量校正只能提供 diff，不能覆盖 `user_edited`。
- 原始文本与个人笔迹渲染对象同时保留。
- “原话转写”不做摘要；“整理成笔记”必须是用户显式选择的 AI 操作。

### 9.3 离线策略

- 无网继续本地录音与正常手写，进入待转写队列。
- 设备支持的端侧 ASR 只作为实验性 partial preview，不作为 MVP 最终质量基线。
- 联网恢复后按音频序号续传，服务端去重。
- 用户可设置仅 Wi-Fi 上传、录音自动删除周期和是否保留原音频。

---

## 10. 技术架构

### 10.1 技术栈锁定

| 层 | 选型 | 约束 |
|---|---|---|
| 开发语言 | Kotlin | 客户端、后端、测试、构建逻辑均使用 Kotlin/Kotlin DSL |
| Android UI | Jetpack Compose | 不维护 XML/View 版产品 UI |
| 设计组件 | Compose Material 3 `1.5.0-alpha23` | 使用 Google 官方 M3 Expressive API；Version Catalog 固定版本 |
| 自适应布局 | Compose Material 3 Adaptive `1.2.0` + Adaptive Navigation Suite `1.5.0-alpha23` | 依据 window size/posture，不写设备型号布局分支 |
| 手写 | Jetpack Ink `1.0.0` | 低延迟 authoring、brush、geometry、storage；Compose 承载和合成 |
| 手写识别 | ML Kit Digital Ink Recognition `19.0.0` | 端侧、离线；Kotlin 直接调用 |
| 状态与并发 | ViewModel + Kotlin Coroutines/Flow | UI state 单向流动；耗时任务不阻塞 main thread |
| 本地数据 | Room + DataStore + app-private files | Room 保存元数据，笔画/音频/页缓存使用文件与版本索引 |
| 后台任务 | WorkManager | 上传、重试、索引、离线补转与清理 |
| 网络 | Ktor Client/OkHttp + WebSocket + gRPC Kotlin | provider adapter；客户端不持有云密钥 |
| 后端 | Kotlin/JVM + Ktor | API、ASR Gateway、AI orchestration、citation 与 ingestion control plane |
| 构建 | Gradle Kotlin DSL + Version Catalog | 不使用其他语言的构建脚本 |

版本是 2026-07-10 的调研基线；构建开始前只允许在官方稳定性或安全原因下更新，并记录到 ADR。

### 10.2 总体架构

```mermaid
flowchart TB
    subgraph Tablet["Kotlin Android 平板客户端"]
      UI["Jetpack Compose + Material 3 Expressive"]
      Canvas["Jetpack Ink / Compose Canvas / Scene Graph"]
      Local["Room + 文件缓存 + 操作日志"]
      HTR["ML Kit 端侧 HTR"]
      Android["AudioRecord / WorkManager / OEM eInk SDK"]
      UI --> Canvas
      Canvas --> Local
      Canvas --> HTR
      Canvas --> Android
    end

    subgraph Backend["AI 与同步后端"]
      API["Auth / API Gateway"]
      ASR["ASR Gateway"]
      Orchestrator["AI Orchestrator"]
      InkGen["Personal Ink Service"]
      Ingest["Document Ingestion Workers"]
      Evidence["Evidence / Citation Service"]
    end

    subgraph Data["数据层"]
      Meta["Metadata DB"]
      Object["Object Storage"]
      Index["Text + Multimodal Index"]
      Queue["Job Queue"]
    end

    Tablet --> API
    Android --> ASR
    API --> Orchestrator
    API --> Ingest
    Orchestrator --> Evidence
    Orchestrator --> InkGen
    Ingest --> Object
    Ingest --> Index
    Ingest --> Meta
    Ingest --> Queue
    Evidence --> Index
    Evidence --> Meta
```

### 10.3 Kotlin/Compose 客户端模块

```text
app/
core/designsystem/
core/model/
core/database/
core/network/
core/ai/
core/testing/
feature/workspace/
feature/ink/
feature/note/
feature/selection/
feature/ai-composer/
feature/asr/
feature/sources/
feature/rag/
feature/study/
feature/handwriting-profile/
feature/sync/
feature/privacy/
integration/eink/
```

模块边界要求：

- 画笔渲染线程不得等待 HTR、网络、数据库大事务或 AI。
- 每个完成 stroke 先写 append-only 操作日志，再异步压缩为页面快照。
- 画布使用 scene graph + spatial index，只重绘 dirty tiles。
- 文本、笔迹和 AI 对象都实现统一的 selection、transform、z-order 与 provenance 接口。
- 所有外部 AI 服务通过 Kotlin interface 注入，UI 不感知厂商。
- 构建脚本使用 Gradle Kotlin DSL；异步并发使用 Kotlin Coroutines/Flow。
- 本地结构化数据使用 Room，偏好使用 DataStore，可靠后台任务使用 WorkManager。

### 10.4 Android 原生能力边界

本项目本身就是 Android 原生 Kotlin 应用，不需要跨语言桥接。Jetpack Ink、ML Kit、AudioRecord、WorkManager、Storage Access Framework、Android Notes role 与厂商墨水屏 SDK 全部在 Kotlin 中直接调用。

核心 Android 能力：

- Jetpack Ink 的低延迟 authoring/rendering surface、MotionEvent 与笔画存储。
- ML Kit Digital Ink / 端侧模型。
- 音频 focus、后台录音、蓝牙麦克风与系统权限。
- 文件选择、分享、系统笔记角色、拖放。
- 墨水屏厂商刷新/波形 SDK。

架构约束：

- 产品页面、导航、设置、来源管理与 AI 交互使用 Compose，不维护 XML/View 版第二套 UI。
- Jetpack Ink 如需 `InProgressStrokesView`，通过 Compose `AndroidView` 仅承载实时 ink surface；工具栏、选择、AI 预览与文档状态仍由 Compose/Kotlin 单一状态源管理。
- OEM 墨水屏 API 只能出现在 `integration/eink`，不得渗透业务和文档模型。
- 不引入任何非 Kotlin 的第一方运行时代码。

Android Ink API 已提供低延迟自由绘制、笔画存储、Brush、几何选择与一致渲染能力，是 Phase 0 的默认 ink engine；Compose Canvas 只负责页面合成、已完成笔画和其他对象，不自行重造低延迟 authoring 管线。[Android Ink API](https://developer.android.com/develop/ui/views/touch-and-input/stylus-input/about-ink-api)

统一引擎边界：

```text
InkEngine
├─ JetpackInkAuthoring
├─ InkStrokeRepository
├─ InkSelectionGeometry
└─ InkRenderer
```

### 10.5 Kotlin 后端

- API、WebSocket、ASR Gateway、AI Orchestrator、Evidence Service 和 ingestion control plane 使用 Kotlin/JVM。
- 推荐 Ktor；流式厂商接口使用 gRPC Kotlin，REST 使用 Ktor Client/OkHttp。
- 文档解析、ASR、embedding、LLM 与托管推理作为外部服务调用，不在代码库引入其他语言 SDK。
- 若个人笔迹模型只能由非 JVM 运行时承载，MVP 必须通过托管模型 endpoint 调用；不得把非 Kotlin 服务并入第一方生产架构。长期优先导出 ONNX/TFLite，并由 Kotlin/JVM/Android runtime 推理。
- 所有 provider 定义 Kotlin interface，测试使用 Kotlin fake 实现。

### 10.6 同步模型

- 本地优先，所有编辑先提交本地 operation log。
- stroke、对象变换与文本编辑使用稳定 UUID 和单调版本。
- MVP 单用户多设备可采用 operation-based merge；同一对象并发冲突保留副本，不静默覆盖。
- 大文件与音频走对象存储分片上传；页面快照、元数据和操作日志分离。
- AI job 使用 idempotency key，重试不能重复插入。

---

## 11. 文档与核心数据模型

```text
Notebook
- notebook_id
- owner_id
- title
- source_ids[]
- handwriting_profile_id
- created_at / updated_at

NoteDocument
- note_id
- notebook_id
- page_ids[]
- operation_head
- display_preferences

Page
- page_id
- size
- background
- layers[]
- tile_cache_version

CanvasObject
- object_id
- type: ink | text | text_ink | image | citation | audio_marker
- bbox / transform / z_index
- locked
- origin
- created_by
- model_version
- source_citations[]

TextInkObject
- semantic_text
- glyph_runs[]
- style_profile_version
- render_mode: real_variant | synthesized_glyph | trajectory
- verification_state

Citation
- citation_id
- source_version_id
- chunk_id
- locator
- evidence_quote_hash
- answer_span
```

删除必须支持两种粒度：

- 删除页面/笔记：清理本地与云端对象、派生缓存、AI job。
- 删除个人笔迹资料：清理 raw enrollment、glyph atlas、style embedding、模型 adapter 和生成缓存，但不强制删除已接受的笔记内容；已生成对象降级为冻结 outline/strokes。

---

## 12. Material 3 Expressive 设计系统

### 12.1 实现边界

Jetpack Compose 是 Google 官方 Android UI 工具包，`androidx.compose.material3` 已明确提供 Material 3 Expressive 实现，包括 Expressive 主题、颜色、形状、排版、motion 和新/更新组件。[Material Design 3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3)；[Compose Material 3 API](https://developer.android.com/reference/kotlin/androidx/compose/material3/package-summary)

版本决策：

- Kotlin + Jetpack Compose，Gradle Kotlin DSL。
- `androidx.compose.material3:material3:1.5.0-alpha23`：使用完整官方 Expressive API。
- `androidx.compose.material3:material3-adaptive-navigation-suite:1.5.0-alpha23`：自适应 NavigationBar/Rail/Drawer 组合。
- `androidx.compose.material3.adaptive:adaptive-* :1.2.0`：窗口适配信息、列表-详情、supporting pane 与 pane navigation。
- 通过 Version Catalog 锁定版本；每次 alpha 升级执行 screenshot、accessibility、交互和 ink 性能回归。
- `SplitButton`、`FloatingToolbar` 等已逐步转为非实验 API；`LoadingIndicator` 等仍需 `ExperimentalMaterial3ExpressiveApi`。所有实验 API 只在 `core/designsystem` 中集中 opt-in，业务 feature 不直接依赖实验符号。[Compose Material 3 release notes](https://developer.android.com/jetpack/androidx/releases/compose-material3)
- 不等待 stable，也不以迁移 stable 作为发布条件。只有在主动评估更新版本并通过完整回归后才升级；若 alpha API 发生破坏性变化，只改 design-system adapter，不改业务页面。

建立 Kotlin design-system 模块：

```text
core/designsystem/
├─ foundations/
│  ├─ Color.kt
│  ├─ Type.kt
│  ├─ Shape.kt
│  ├─ Motion.kt
│  ├─ Spacing.kt
│  └─ DisplayProfile.kt
├─ components/
├─ patterns/
└─ catalog/
```

`MaterialExpressiveTheme` 是唯一主题入口，向下提供 `ColorScheme`、`Typography`、`Shapes` 与 `MotionScheme`。所有页面优先使用官方 Compose Material 3 组件与默认 token；产品自有 wrapper 只增加笔记语义、DisplayProfile 和业务状态，不复制 Button、Toolbar、LoadingIndicator 等官方实现。[MaterialExpressiveTheme](https://developer.android.com/reference/kotlin/androidx/compose/material3/MaterialExpressiveTheme.composable)

### 12.2 设计方向

主题名称：**Ink & Paper / 墨与纸**。

表达目标：专注、温和、聪明、具有触感；Expressive 不等于喧闹。Google 的 M3 Expressive 研究强调用颜色、形状、大小、动效和容器层级让关键动作更快被发现，同时提醒不能破坏熟悉的交互模式。[Google M3 Expressive 研究](https://design.google/library/expressive-material-design-google-research)

应用原则：

- 画布是最安静的区域，Expressive 主要用于工具、状态转换与 AI 反馈。
- 关键动作靠尺寸、位置和容器层级强调，不只靠鲜艳颜色。
- AI 使用柔和的 tertiary 语义色，但不把所有 AI 内容染色；来源引用有独立轮廓与图标。
- 录音、错误、隐私和删除保持标准语义，不做俏皮形状。
- 大平板使用有节奏的容器与留白，避免把所有内容拉满整屏。

### 12.3 色彩系统

主 seed 建议为深墨靛 `#4F4B83`，辅以纸青与暖莓。Android 12+ 默认允许 Material You 动态色；关闭动态色或不支持时使用经 Material Theme Builder 校准的品牌 Light/Dark `ColorScheme`。Expressive 默认可从 `expressiveLightColorScheme()` 起步，最终都通过 `MaterialExpressiveTheme(colorScheme = …)` 注入。

| 语义角色 | Light 建议值 | 用途 |
|---|---:|---|
| primary | `#4F4B83` | 主操作、选中工具、焦点 |
| onPrimary | `#FFFFFF` | 主操作前景 |
| primaryContainer | `#E2E0FF` | 选择、活动工具容器 |
| onPrimaryContainer | `#090643` | 容器文字/图标 |
| secondary | `#5E5D72` | 次级工具、非主操作 |
| secondaryContainer | `#E3E1F9` | 工具组、筛选器 |
| tertiary | `#7A5265` | AI 生成、学习工作室 |
| tertiaryContainer | `#FFD8E8` | AI 预览和建议容器 |
| surface | `#FCF8FF` | App 背景 |
| surfaceContainer | `#F1EDF5` | 导航/面板 |
| onSurface | `#1B1B21` | 主文字 |
| outline | `#787680` | 分隔、引用边框 |
| error | `#BA1A1A` | 错误、破坏性操作 |

规则：

- 画布纸张颜色与 App surface 分离，可选白、暖白、灰和深色纸。
- 不用阴影表达唯一层级；边框、tonal surface 与间距必须同样可表达层级。
- 所有信息必须在灰阶模式仍可辨识，不能只靠颜色区分用户/AI/引用状态。
- 深色模式面向 LCD/OLED 平板；墨水屏默认不提供“纯反色黑底”作为首选，避免刷新与残影成本。

### 12.4 排版与 Google Sans Flex

界面字体家族策略为：Google Sans Flex 渲染其覆盖的拉丁、数字和符号；简体中文明确由 Noto Sans SC 渲染。笔记中的用户手写与个人笔迹对象不属于 UI 字体约束。Compose 的 `FontVariation.Settings` 可为任何字体轴设置值，并通过 `Font`/`FontFamily` 加载本地 variable font。[Compose FontVariation](https://developer.android.com/reference/kotlin/androidx/compose/ui/text/font/FontVariation)；[Compose variable fonts](https://developer.android.com/develop/ui/compose/text/fonts)

官方元数据给出的 Google Sans Flex 轴范围：`wght 1–1000`、`wdth 25–151`、`opsz 6–144`、`slnt -10–0`、`GRAD 0–100`、`ROND 0–100`。[Google Sans Flex 元数据](https://fonts.google.com/metadata/fonts/Google%20Sans%20Flex)

排版角色：

| 角色 | 用途 | 表达策略 |
|---|---|---|
| Display | 空状态、学习结果、关键数字 | 较高 optical size，适度 roundness |
| Headline | 笔记本/来源标题 | 中高 weight，普通宽度 |
| Title | 面板、卡片和对话标题 | 用 grade/weight 强调，不改变布局宽度 |
| Body | 正文、转写和回答 | 以可读性为先，稳定 optical size |
| Label | 工具、chip、按钮和引用 | 中等 weight，较紧凑宽度 |

工程要求：

- 自托管 Google Sans Flex 与 Noto Sans SC 官方 TTF/OTF，不依赖运行时网络下载。
- 在 Phase 0 审计简中、繁中、拉丁、数字、数学符号和引用符号的真实 glyph 覆盖与基线衔接。
- Noto Sans SC 是产品定义内的中文 fallback，不是静默系统回退；其他未覆盖脚本才进入字符级兜底并记录遥测。
- 审计完整 CJK 字体包体；必要时按官方许可建立脚本字体包或首启下载，但离线核心 UI 必须完整。
- 避免在正文持续动画可变轴；只在短促状态变化使用，且 reduced motion/eInk 禁用。
- Compose variable font 仅支持 Android O/API 26+；产品建议 `minSdk 28`，最终随认证设备清单锁定。

Google Fonts 官方 FAQ 说明 Google Sans/Google Sans Flex 自 2025 年 11 月起以 SIL Open Font License 提供；Google Sans Flex 与 Noto Sans SC 的发布包都必须附带对应许可证文本并保留字体署名。[Google Fonts FAQ](https://fonts.google.com/faq?hl=en)

### 12.5 Shape tokens

| Token | 建议圆角 | 主要用途 |
|---|---:|---|
| none | 0 | 纸张边缘、表格网格 |
| extraSmall | 4 | 小标签、紧凑控件 |
| small | 8 | 输入、引用行 |
| medium | 12 | 来源卡片、菜单 |
| large | 20 | 面板、对话、小浮层 |
| extraLarge | 28 | bottom sheet、空状态容器 |
| full | 999 | 工具按钮、FAB、状态胶囊 |

Expressive 非对称/有机形状只用于空状态、学习完成和 AI 等待等低风险场景；正文、录音、权限、删除和引用仍用稳定几何形状。

### 12.6 Motion tokens

普通平板直接使用官方 `MotionScheme.expressive()`；常规工具和高频、功利型交互可在局部子树改用 `MotionScheme.standard()`。官方 MotionScheme 已区分 effects 与 spatial 动效，并提供 fast/default/slow 规格，不自行发明另一套 spring 参数。[Compose MotionScheme](https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme)

| Motion token | 基准 | 用途 |
|---|---:|---|
| instant | 0–50ms | eInk/reduced motion 状态切换、笔工具即时反馈 |
| fast | 100–150ms | hover、focus、chip、工具选择 |
| standard | 250–300ms | 小面板、菜单、局部容器 |
| emphasized | 350–450ms | inspector 展开、AI 插入容器、来源跳转 |
| celebratory | 500–700ms | 学习完成等少量非关键时刻，eInk 禁用 |

普通 LCD/OLED 平板：

- 页面/面板转换使用空间关系清晰的 container transform。
- 工具选择使用短促的 shape/size 状态变化。
- AI 生成以局部容器和文字渐入表达，不在画布上持续漂浮。
- 录音指示器可有低幅呼吸，但必须提供静态状态文案。
- 官方组件使用 `MaterialTheme.motionScheme`；产品自有动画也读取同一 scheme 的 effects/spatial spec。

所有设备：

- 尊重系统 reduced motion。
- handwriting ink 不参与 UI spring；画笔必须直接跟随输入。
- 同一时刻不超过一个主层级动画，避免分散注意力。
- 动效不可阻塞交互或作为唯一状态提示。

墨水屏或系统“移除动画”开启时，通过 `DisplayProfile` 将产品自有动画降为 snap/短过渡，并避免使用持续 morph 的 `LoadingIndicator`；普通屏保留官方 Expressive motion。

### 12.7 官方组件与产品组合

| 产品用途 | Google 官方 Compose 组件 | 本产品只增加 |
|---|---|---|
| 自适应工作台 | `NavigationSuiteScaffold`、`ListDetailPaneScaffold`、`SupportingPaneScaffold` | 笔记/来源/AI pane 内容和保存状态 |
| 笔工具栏 | `HorizontalFloatingToolbar`、`VerticalFloatingToolbar`、`IconButton` | 笔、橡皮、套索状态与左右手停靠 |
| 框选快捷动作 | `ButtonGroup`、`SplitButtonLayout` | 回答/解释/续写等 action model |
| 主 AI 入口 | 官方 FAB/FloatingToolbar attached FAB | 当前锚点和选区上下文 |
| AI 等待/解析进度 | `LoadingIndicator`、`ContainedLoadingIndicator`、ProgressIndicator | job 状态和 eInk 静态 fallback |
| 录音条 | `HorizontalFloatingToolbar`、IconButton、Text | 录音状态、时间与权限语义 |
| 来源/引用 | Card、ListItem、AssistChip、Tooltip、ModalBottomSheet | locator、高亮和证据状态 |
| 闪卡/题目 | Card、ButtonGroup、LinearProgressIndicator | 学习状态、证据和难度 |
| 搜索/命令 | SearchBar、DropdownMenu、SplitButton | HTR/RAG 命令与筛选 |

只有 Ink Canvas、AI 插入 ghost、证据 bbox 高亮、音频时间轴等领域组件需要自绘；其外围容器、按钮、工具栏、loading、导航和 motion 必须使用官方 Compose Material 3 Expressive API。

图标采用 Google Material Symbols 的 Android Vector Drawable，不依赖已停止更新的 `androidx.compose.material.icons` 全量库。[Compose Material 3 release notes](https://developer.android.com/jetpack/androidx/releases/compose-material3)

---

## 13. 墨水屏专项 DisplayProfile

墨水屏不是单独产品分支，而是同一组件系统的渲染配置：

```text
DisplayProfile
- colorMode: fullColor | reducedColor | grayscale
- refreshClass: highRefresh | standard | eInk
- motionLevel: full | reduced | none
- shadowPolicy
- blurPolicy
- dirtyRegionSupport
- vendorRefreshCapabilities
```

### 13.1 墨水屏视觉映射

| 标准角色 | eInk 映射 |
|---|---|
| primary / tertiary | 不同灰阶 + 图标/轮廓/纹理，不只换灰度 |
| surfaceContainer 层级 | 白、浅灰、中灰三层 + 1px 边框 |
| shadow/elevation | 禁用阴影，改用边框和间距 |
| ripple/state layer | 静态反相、边框加粗或局部灰块 |
| 渐变/透明叠加 | 避免，使用纯色/网点 |
| 长动画 | 禁用或一次状态跳变 |

### 13.2 刷新策略

- 书写路径优先设备低延迟写入通道；完成 stroke 后合并高质量层。
- 只刷新 dirty tiles；工具栏状态变化不能触发整页刷新。
- partial ASR 不在画布逐 token 刷新，只更新固定小区域或等 final。
- AI 个人笔迹整字/短块在内存生成完成后一次插入，不模拟逐笔动画。
- 页面切换后按设备能力定期全刷清残影。
- 所有 eInk 参数必须通过目标厂商 SDK 实测，不能以普通 60/120Hz Compose 帧预算替代。

### 13.3 非墨水屏平板完整体验

- 支持 60/90/120Hz，画笔链路按设备刷新率适配。
- 可使用完整动态色、深色模式、M3 Expressive motion 与 variable font 状态变化。
- 多窗口、外接显示器、键鼠/触控板和系统拖放作为 P0 质量要求。
- 普通平板与墨水屏共享文档格式、同步、AI、RAG 和组件语义，不产生内容兼容分叉。

---

## 14. 非功能需求与验收指标

以下是产品验收门槛，不是第三方服务 SLA；Phase 0 后按参考设备和评测集锁定。

### 14.1 Ink 与画布

- App 自身输入处理到提交绘制命令：普通平板 P95 ≤ 16 ms；端到端笔尖延迟按设备分别记录。
- 参考普通平板持续书写 30 分钟无可见丢点，stroke 数据丢失率为 0。
- 参考墨水屏持续书写 30 分钟无应用侧断线；刷新残影达到设备专项门槛。
- 页面包含 10,000 strokes 时，平移/缩放仍可交互，非可见 tile 不重绘。
- 完成 stroke 后 1 秒内崩溃，重启可恢复该 stroke。
- 旋转、分屏、折叠/展开不丢失页面、选区、录音和插入锚点。

### 14.2 HTR 与个人笔迹

- 简中真实用户 CER：清晰书写 ≤ 8%，自然课堂书写 ≤ 15%；同时报告 top-4 命中率。
- 用户纠正后的 accepted text 与 stroke 映射准确率 ≥ 99.5%。
- 个人笔迹生成经 HTR 回读后的 Unicode 一致率 ≥ 99.5%，错误字符自动提交率为 0。
- 受试用户对“像我”的平均评分 ≥ 4.0/5，且 ≥ 80% 候选无需更换即可接受。
- 基线、字符碰撞和越界规则通过率 ≥ 99.5%。
- 50 个常用字符个人字形预览的服务端 P95 ≤ 3 秒；真实字形缓存命中时 P95 ≤ 300 ms。

### 14.3 ASR

- 首个 partial P95 ≤ 1.5 秒；停顿后 final P95 ≤ 2.5 秒。
- 60 分钟录音流切换人工可见重复率为 0，缺口不得超过 0.5 秒。
- 简中 CER：安静环境 ≤ 12%，课堂噪声场景 ≤ 20%。
- 术语适配后目标领域词召回率 ≥ 90%。
- 音频引用定位 P95 误差 ≤ 2 秒。
- 网络中断时本地录音继续，恢复上传最多丢失 2 秒。
- 后台覆盖用户手改 transcript 的次数为 0。

### 14.4 RAG

- 黄金集至少 200 个可回答问题、50 个不可回答问题，覆盖所有 P0 格式。
- 支撑证据 Recall@10 ≥ 90%。
- groundedness/faithfulness ≥ 90%。
- 原子事实 citation precision ≥ 95%，citation recall ≥ 90%。
- 不可回答问题正确拒答率 ≥ 90%。
- 文档引用 100% 打开正确源版本；页/幻灯片/bbox 定位正确；音视频 P95 在 ±2 秒内。
- 热路径问答端到端 P95 ≤ 8 秒。
- 支持格式 ingest 成功率 ≥ 98%，失败必须给可操作原因。

### 14.5 闪卡与题目

- JSON Schema 通过率 ≥ 99.5%。
- 100% 卡片和题目含至少一条有效证据。
- 人工抽检事实错误率 ≤ 2%。
- 语义重复率 < 5%。
- 删除或失权来源后，相关内容不可继续被检索或练习。

### 14.6 稳定性与资源

- MVP crash-free sessions ≥ 99.8%。
- 普通书写离线可用率 100%，云 AI 不可用不能阻塞打开或保存笔记。
- 大文件解析、embedding 和个人字形生成不在 Android main thread 执行。
- 参考设备 60 分钟书写/录音的电量、温度和内存需在 Phase 0 建立基线。
- 所有界面满足最小触控目标、键盘焦点、语义标签、文本缩放与高对比要求。

---

## 15. 隐私、安全与滥用防护

### 15.1 数据分类

| 数据 | 分类 | 默认策略 |
|---|---|---|
| 原始 strokes 与 Style Profile | 高敏感个人数据 | 本地加密，默认不上云训练，可彻底删除 |
| 笔记正文与 AI 对话 | 用户私密内容 | 传输/存储加密，最小化日志 |
| 录音与转写 | 高敏感内容 | 录音是否保留需显式选择 |
| 上传来源与 embeddings | 用户私密知识库 | 权限继承、版本化删除 |
| 使用指标 | 低敏感聚合数据 | 不含原文、音频、图片或原始轨迹 |

### 15.2 笔迹克隆防护

- Style Profile 只接受 App 内的实时笔画，不接受第三方图片批量导入。
- Enrollment 排除签名、姓名签章和证件字段；检测到签名意图时拒绝训练与生成。
- AI 生成对象永久存储 `origin=AI`、模型和 profile 版本；用户不能删除 provenance 字段。
- 批量导出、模板生成和共享个人 Style Profile 默认禁止。
- 高风险导出保留 PDF/原始格式 provenance 元数据，并提供可选可见标记。
- 个人笔迹模型不能用于认证、鉴权或证明用户亲笔。

笔迹模仿研究已经显示生成结果可能部分欺骗人类和 writer-identification 系统，因此这不是普通“字体皮肤”，而是需要滥用控制的生成能力。[Spatio-Temporal Handwriting Imitation](https://arxiv.org/abs/2003.10593)

### 15.3 RAG/ASR 权限

- 客户端只持有用户 token 与设备证明；云服务账号和模型密钥仅在后端。
- 后端每次请求重新计算允许的 notebook/source 范围，不信任客户端传来的 allowlist。
- metadata filter 不是唯一授权边界；检索前和返回证据时都做 ACL 校验。
- 分享派生答案、摘要、卡片时，其权限继承所有支撑来源。
- 删除来源级联清理原文件、解析物、chunks、embeddings、缓存、引用和派生学习材料。
- 录音必须有持续可见状态、系统权限说明与当地法律审查。
- 不主动开启第三方服务的数据 logging 或模型训练 opt-in。

### 15.4 部署地区

若主要面向中国大陆，Google Cloud/Gemini 的网络可达性、延迟、数据跨境与合规不能在 PRD 中假定成立。Phase 0 必须在真实运营商网络验证，并让 ASR、Parser、Embedding、Reranker 和 LLM 都实现可替换 `Provider`。严格地域驻留客户应使用区域化对象存储、解析服务与自建向量库。

---

## 16. 评测、分析与质量闭环

### 16.1 黄金集

- 笔迹：至少 30 位简中用户，覆盖工整、自然、连写、左撇子、不同笔刷和大小。
- 个性生成：每位用户保留训练外字符与整段文本，做匿名 A/B 相似度和可读性评审。
- ASR：安静、课堂、会议、远场、专业术语和网络切换场景。
- RAG：P0 每种格式都有可回答/不可回答/跨页/图表/表格/时间码问题。
- UI：Compact/Medium/Expanded/Large、多窗口、横竖屏、键鼠、触控、stylus、reduced motion、墨水屏。

### 16.2 事件遥测

允许记录：

- `stroke_committed` 的数量、时延、设备能力桶，不含坐标。
- HTR 是否接受、候选序号和纠正次数，不含原文字。
- AI 请求类型、时延、接受/撤销、fallback 类型，不含 prompt/answer。
- ASR partial/final 时延、断流/恢复、编辑率，不含音频和转写。
- RAG ingest 状态、citation 打开率、拒答率，不含来源正文。
- 布局宽度类、输入设备和 DisplayProfile。

禁止进入普通 analytics：原始 strokes、笔记文本、音频、页面截图、文档内容、个人 style embedding、完整 prompt/answer。

### 16.3 人工反馈

- 每次个人笔迹候选允许“像我/不像我/字不对/布局不对”。
- 引用允许“支持/不支持这句话/定位错误”。
- ASR 修改自动计入离线评测候选，但默认不得用于跨用户训练。
- 所有改进训练必须单独征得同意，且提供撤回和删除。

---

## 17. 分期与建议资源

### Phase 0：技术验证与产品原型（建议 3–5 周）

并行完成：

1. 普通高刷 Android 平板 + 一台 Android 折叠/大屏设备 + 一台目标 Android 墨水屏的 Compose/Jetpack Ink spike。
2. ML Kit 在线 HTR 与隐藏文本/stroke 映射原型。
3. 个人字形 L1/L2 PoC，对比不同样本量与真实用户评分。
4. 60–90 分钟 ASR、滚动重连、断网和转写槽原型。
5. 30–50 份多格式资料解析，建立 250 条 RAG 黄金问题。
6. 接入官方 `MaterialExpressiveTheme`、Expressive 组件与 Material 3 Adaptive 多栏工作台，并完成 Google Sans Flex + Noto Sans SC 字体栈审计。

交付物：性能报告、可点击/可书写原型、评测集、Go/No-Go 报告、更新后的 PRD v0.2。

### MVP（Phase 0 通过后，建议 12–16 周量级）

- 完整分页笔记、同步与恢复。
- AI 续写、指定插入、框选问答。
- 在线 ASR、时间码与个人笔迹插入。
- P0 来源类型、RAG 与引用 viewer。
- 闪卡、单选/短答和学习进度。
- 个人笔迹 L1；L2 只对达标 profile 开启。
- Compose Material 3 Expressive 自适应工作台；普通平板完整体验 + 认证墨水屏配置。

### Beta

- 个人字形补全与自适应采样。
- XLSX 精细引用、视频关键帧和混合视觉检索。
- 说话人编辑、批量 ASR 差异审核。
- 来源更新、分享权限与更完整的学习题型。
- 更多 Android 平板、折叠屏和墨水屏认证。

### V1+

- 在线个人轨迹生成。
- 小型离线知识库/端侧 embedding。
- 企业级地域驻留、审计、CMEK 与多 Provider 路由。
- 无限白板和更强的跨设备协作。

建议最小核心团队：2 名 Android/Kotlin、1–2 名 Kotlin 后端/AI、1 名 ML/笔迹、1 名产品设计、共享 QA/产品。具体周期取决于硬件、云部署地区与个人笔迹质量门槛，不能仅按普通 CRUD App 估算。

---

## 18. 主要风险与缓解

| 风险 | 级别 | 影响 | 缓解 |
|---|---|---|---|
| 个性中文生成不像本人或写错字 | 极高 | 核心卖点失败 | Phase 0 gate；L1→L2→L3 分层；HTR 回读与人工确认 |
| Compose + Jetpack Ink 画笔延迟不达标 | 高 | 基础体验失败 | Jetpack Ink authoring surface 实机 spike；dirty-region 与前缓冲优化 |
| Compose Material 3 Expressive 1.5 为 alpha | 中高 | API 变更、回归风险 | 已接受该风险；Version Catalog 锁定 alpha23；实验 API 隔离；升级必须过完整回归 |
| 墨水屏 SDK 碎片化 | 高 | 不同设备体验不一致 | DisplayProfile + vendor adapter；限定认证清单 |
| ASR 长流重复/丢段 | 高 | 笔记不可信 | 序号、单调时间、音频桥接、幂等 final 与完整录音复核 |
| RAG 引用看似存在但不支持结论 | 高 | 信任受损 | 自有 evidence schema、逐 claim validator、拒答黄金集 |
| 中国大陆云服务可达与合规 | 高 | 无法上线 | Provider 抽象；Phase 0 实网测试；区域/国内替代方案 |
| CJK 字体包体或 glyph 不完整 | 中高 | UI 不一致、包体过大 | Phase 0 字形/文件审计；脚本字体包与字符级 fallback |
| 笔迹克隆被用于伪造 | 高 | 法律与安全风险 | 只收实时本人样本、禁签名、provenance、限导出和删除能力 |
| 用户数据被用于训练的误解 | 高 | 隐私信任受损 | 默认不训练、单独 opt-in、可撤回、可验证删除 |

---

## 19. 待产品确认的决策

这些不是开始写代码后再补的细节，而是 Phase 0 前必须确认的边界：

1. **首发地区**：中国大陆、海外，还是双区？这决定 AI/ASR/RAG provider 与合规架构。
2. **参考硬件**：至少一台普通高刷 Android 平板、一台 Android 折叠/大屏设备和一台 Android 墨水屏；具体型号是什么？
3. **同字体标准**：是否接受 MVP 为 L1 + 达标用户的 L2，而将真正逐笔 L3 放到 V1？
4. **录音默认**：仅转写后删除，还是默认保留原音频？
5. **页面模型**：是否同意 MVP 采用分页空间画布、Beta 再加无限白板？
6. **AI 知识边界**：默认“只基于来源”，还是允许一键切换通用知识？本文建议默认严格来源模式。
7. **AI 标记**：视觉上保持同笔迹，但是否接受对象详情与导出元数据永久标记 AI provenance？本文建议必须接受。

---

## 20. MVP 发布验收清单

只有下列项目全部通过，才可从 Beta 转正式发布：

- [ ] 认证普通平板和墨水屏上连续书写、恢复、局刷和电量测试通过。
- [ ] 画布在所有窗口宽度类、旋转、分屏和折叠状态保持内容连续性。
- [ ] HTR、个人笔迹、ASR、RAG、citation 和学习内容达到第 14 章指标。
- [ ] 所有 AI/ASR 结果先预览、可撤销、可回原文，并保留 provenance。
- [ ] 错字生成不会静默提交；罕见字 fallback 明确。
- [ ] 来源不足时不会调用通用知识伪装成来源答案。
- [ ] 点击引用 100% 定位正确源版本与证据区域。
- [ ] 无网时写、画、撤销、浏览和录音不受云服务影响。
- [ ] 跨租户/跨笔记本越权自动化测试泄露为 0。
- [ ] 删除个人笔迹、来源、录音和账户的级联清理验证通过。
- [ ] Google Sans Flex + Noto Sans SC 的许可证、包体、目标文字覆盖、基线和 fallback 审计通过。
- [ ] Material 3 Expressive 组件通过键鼠、触控、stylus、屏幕阅读器、文本缩放、reduced motion 和灰阶测试。
- [ ] App Store/Play、录音、AI 生成、数据驻留和目标地区法律审查完成。

---

## 21. 参考资料

### 笔迹与 Ink

- [W3C InkML](https://www.w3.org/TR/InkML/)
- [Android stylus input](https://developer.android.com/develop/ui/views/touch-and-input/stylus-input)
- [ML Kit Digital Ink Recognition](https://developers.google.com/ml-kit/vision/digital-ink-recognition)
- [ML Kit Android 实现与准确率建议](https://developers.google.com/ml-kit/vision/digital-ink-recognition/android)
- [Android Ink API](https://developer.android.com/develop/ui/views/touch-and-input/stylus-input/about-ink-api)
- [Android Ink 数据模块与存储](https://developer.android.com/develop/ui/views/touch-and-input/stylus-input/ink-api-modules)
- [Android 大屏 stylus 质量要求](https://developer.android.com/docs/quality-guidelines/archive/adaptive/large-screen-app-quality?hl=en)
- [EasyFont](https://www.icst.pku.edu.cn/zlian/easyfont/index.htm)
- [DeepWriting](https://ait.ethz.ch/deepwriting)
- [OLHWG / ICLR 2025](https://proceedings.iclr.cc/paper_files/paper/2025/file/0e0df370cd1ce52c09bb5c1aa584625d-Paper-Conference.pdf)
- [Spatio-Temporal Handwriting Imitation](https://arxiv.org/abs/2003.10593)

### ASR、RAG 与 NotebookLM

- [Cloud Speech streaming](https://docs.cloud.google.com/speech-to-text/docs/streaming-recognize)
- [Cloud Speech quotas](https://docs.cloud.google.com/speech-to-text/docs/quotas)
- [Cloud Speech word timestamps](https://docs.cloud.google.com/speech-to-text/docs/v1/async-time-offsets?hl=en)
- [Document AI Layout Parser](https://docs.cloud.google.com/document-ai/docs/layout-parse-chunk)
- [Gemini PDF understanding](https://ai.google.dev/gemini-api/docs/document-processing)
- [Gemini File Search](https://ai.google.dev/gemini-api/docs/file-search)
- [Gemini Structured Outputs](https://ai.google.dev/gemini-api/docs/structured-output)
- [NotebookLM 来源](https://support.google.com/notebooklm/answer/16215270?hl=en)
- [NotebookLM 引用](https://support.google.com/notebooklm/answer/16179559?hl=en)
- [NotebookLM 闪卡与测验](https://support.google.com/notebooklm/answer/16958963?hl=en)
- [RAGAS 论文](https://arxiv.org/abs/2309.15217)
- [ALCE 引用评测论文](https://aclanthology.org/2023.emnlp-main.398/)

### Kotlin、Jetpack Compose、平板与 Material 3 Expressive

- [Jetpack Compose](https://developer.android.com/compose)
- [Material Design 3 in Compose](https://developer.android.com/develop/ui/compose/designsystems/material3)
- [Compose Material 3 API](https://developer.android.com/reference/kotlin/androidx/compose/material3/package-summary)
- [Compose Material 3 release notes](https://developer.android.com/jetpack/androidx/releases/compose-material3)
- [MaterialExpressiveTheme](https://developer.android.com/reference/kotlin/androidx/compose/material3/MaterialExpressiveTheme.composable)
- [Compose MotionScheme](https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme)
- [Compose FontVariation](https://developer.android.com/reference/kotlin/androidx/compose/ui/text/font/FontVariation)
- [Compose variable fonts](https://developer.android.com/develop/ui/compose/text/fonts)
- [Android Window Size Classes](https://developer.android.com/develop/adaptive-apps/guides/use-window-size-classes)
- [Android Large Screen App Quality](https://developer.android.com/docs/quality-guidelines/archive/adaptive/large-screen-app-quality?hl=en)
- [Material 3 Expressive 研究](https://design.google/library/expressive-material-design-google-research)
- [Google Sans Flex 设计与开源说明](https://design.google/library/google-sans-flex-font)
- [Google Sans Flex 官方元数据](https://fonts.google.com/metadata/fonts/Google%20Sans%20Flex)
- [Noto Sans SC](https://fonts.google.com/noto/specimen/Noto+Sans+SC)
- [Google Fonts FAQ](https://fonts.google.com/faq?hl=en)

---

## 22. 审批建议

建议审批语句：

> 同意 PRD v0.1 的产品方向与技术边界，先进入 Phase 0 技术验证；Phase 0 通过 Go/No-Go 门槛并提交 PRD v0.2 后，再批准完整 MVP 构建。

在收到明确批准前，不创建 Android/Kotlin 项目、不选择生产云资源、不训练或下载个人笔迹模型，也不开始应用实现。
