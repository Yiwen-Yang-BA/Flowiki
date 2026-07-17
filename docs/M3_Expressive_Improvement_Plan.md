# 随心记 — Material 3 Expressive 改进方案

> 参考：https://m3.material.io/
> Motion 参考：https://m3.material.io/styles/motion/overview/how-it-works

---

## 一、底部胶囊遮挡修复（已完成）

**问题**：竖屏下所有页面底部出现灰黑色透明胶囊状遮挡。

**根因**：`MainActivity.kt` 调用 `enableEdgeToEdge()` + `themes.xml` 设置 `navigationBarColor = transparent`，导致系统手势导航条对比度遮罩在所有页面底部显示。

**修复**：在 `MainActivity.onCreate()` 中添加 `window.isNavigationBarContrastEnforced = false`。

---

## 二、笔记详情页（编辑器）M3 Expressive 改进方案

### 当前问题诊断

| # | 区域 | 当前状态 | 问题 |
|---|------|---------|------|
| 1 | TopAppBar | Surface + Row 手搓 | 可用 M3 `TopAppBar` 组件，但当前手搓实现已基本可用 |
| 2 | ToolOptionsPanel | Surface + Column，FilterChip 散乱 | 面板弹出无动画；FilterChip 不统一；颜色选择器过于简陋 |
| 3 | SelectionActionBar | Surface + Row + horizontalScroll | 与底部 FloatingToolbar 风格不一致；无入场动画 |
| 4 | NavigationPanel | Surface + Column，静态 | 无入场/退场动画；搜索框用普通 TextField |
| 5 | AiPanel | Surface 固定面板 | 无入场动画；宽屏侧栏无滑入效果；答案区无打字动画 |
| 6 | 画布页面切换 | LazyColumn 纯滚动 | 无页面过渡动画；当前页高亮仅靠边框颜色 |
| 7 | ColorChooser | 6 个硬编码色块 | 无 M3 颜色规范；选中态无动画反馈 |
| 8 | Slider | 普通 Slider | 笔迹粗细/透明度滑块无刻度提示，无 Expressive 样式 |
| 9 | 整体面板显隐 | 瞬时切换 | 工具面板/导航面板/AI面板的显隐全部无动画 |

### 改进方案（按优先级排序）

#### P0：面板显隐动画（影响最大，改动最小）

**目标**：所有叠加面板的显示/隐藏加入 M3 Expressive motion。

| 面板 | 当前 | 改进 |
|------|------|------|
| ToolOptionsPanel | 瞬时出现/消失 | `AnimatedVisibility` + `expandVertically` + `fadeIn`，使用 `motionScheme.defaultSpatialSpec()` |
| NavigationPanel | 瞬时出现/消失 | 同上 |
| SelectionActionBar | 瞬时出现/消失 | `AnimatedVisibility` + `slideInVertically(from top)` + `fadeIn` |
| AiPanel | 瞬时出现/消失 | 宽屏：`slideInHorizontally(from right)`；窄屏：`slideInVertically(from bottom)` |
| 插入菜单 | DropdownMenu | 保持，但加入 `motionScheme` 的菜单展开 spec |

**Motion 规范**：
- 进入：`EmphasizedDecelerate` + `Medium2 (300ms)`
- 退出：`EmphasizedAccelerate` + `Short4 (200ms)`
- 读取方式：`MaterialTheme.motionScheme.defaultSpatialSpec()`

#### P1：SelectionActionBar 改为 FloatingToolbar 风格

**当前**：独立 Surface + Row，视觉风格与底部工具栏割裂。

**改进**：改为 `HorizontalFloatingToolbar`，与底部工具栏统一容器风格。选中元素时从顶部滑入，取消选中时滑出。

#### P2：ToolOptionsPanel 升级

**当前**：Surface + Column，内部用 FilterChip + ButtonGroup + 自定义 ColorChooser。

**改进**：
1. **容器**：改为 `VerticalFloatingToolbar`（M3 Expressive 新组件），与底部工具栏风格统一
2. **笔型切换**：已用 `ButtonGroup` + `ToggleButton`（Connected button group），保留
3. **颜色选择器**：加入选中态缩放动画（`animateFloatAsState`），颜色块从 36dp → 42dp 用 spring 弹性过渡
4. **Slider**：加入 `Slider` 的刻度标记（tick marks），粗细滑块旁实时预览笔迹粗细
5. **FilterChip 统一**：所有 FilterChip 换为 `AssistChip` 或 `FilterChip` 的 Expressive 变体，确保选中态有 shape morph

#### P3：NavigationPanel 升级

**当前**：Surface + Column，搜索用 TextField。

**改进**：
1. **容器**：改为 `ModalBottomSheet`（宽屏时改为侧边 Sheet）
2. **页面列表**：每页用 Card 预览缩略图 + 页码，点击时有 container transform 动画
3. **搜索框**：用 `SearchBar` 的 docked 变体
4. **页面设置**：背景选择改为 `ButtonGroup` + `ToggleButton`

#### P4：AiPanel 升级

**当前**：固定 Surface 面板。

**改进**：
1. **窄屏**：改为 `ModalBottomSheet`，从底部滑入
2. **宽屏**：侧边面板，从右侧滑入
3. **答案区**：加入打字机效果（逐字显示），使用 `AnimatedContent` 逐段过渡
4. **状态切换**：思考 → 回答 用 `Crossfade` 过渡
5. **插入按钮**：加入成功反馈动画（`AnimatedVisibility` 确认勾）

#### P5：画布页面过渡

**当前**：LazyColumn 纯滚动，当前页靠 2dp 边框高亮。

**改进**：
1. **当前页指示器**：边框颜色用 `animateColorAsState` 过渡
2. **页面缩放**：非当前页轻微缩小（0.98 scale），当前页 1.0 scale，用 `animateFloatAsState`
3. **翻页**：滚动到目标页时加入 `animateScrollToItem` 平滑滚动

---

## 三、动画缺失审计

### 审计方法

对照 M3 Motion 规范的 4 个维度（Easing / Duration / Path / Material behaviors），逐页逐组件检查。

### M3 Motion 标准参考

| 维度 | 标准值 |
|------|--------|
| Easing - Standard | `cubic-bezier(0.2, 0, 0, 1)` |
| Easing - Emphasized Decelerate | `cubic-bezier(0.05, 0.7, 0.1, 1)` |
| Easing - Emphasized Accelerate | `cubic-bezier(0.3, 0, 0.8, 0.15)` |
| Duration - Short | 50-200ms |
| Duration - Medium | 250-400ms |
| Duration - Long | 450-600ms |
| Spring - Fast Spatial | damping=0.9, stiffness=1400 |
| Spring - Default Spatial | damping=0.9, stiffness=700 |

### 逐页审计结果

#### 1. 主页（JournalReplicaApp.kt — JournalHomeScreen）

| 组件 | 当前动画 | M3 要求 | 缺失 |
|------|---------|---------|------|
| 路由覆盖层 | ✅ fadeIn+scaleIn (tween) | EmphasizedDecelerate | 无（但应用 spring 替代 tween） |
| 背景缩放视差 | ✅ animateFloatAsState + motionScheme | — | 无 |
| FAB 显隐 | ✅ fadeIn+scaleIn (默认 spring) | Fast Spatial Spring | 无 |
| Tab 切换 | ✅ fadeIn+slideInVertically (tween) | Fade Through | 无（但应用 Fade Through 替代 slide） |
| 卡片点击 | ❌ 无 | Container Transform | **缺失** |
| 文件夹点击进入笔记 | ❌ 无 | Shared Element / Container Transform | **缺失** |
| 分类切换 | ❌ 无 | Fade Through | **缺失** |

#### 2. 搜索页（JournalReplicaApp.kt — JournalSearchScreen）

| 组件 | 当前动画 | M3 要求 | 缺失 |
|------|---------|---------|------|
| SearchBar 展开 | ❌ 无（刚改为 SearchBar 组件，内置动画） | Container Transform | 组件内置，无缺失 |
| 搜索结果列表 | ❌ 无 | Fade In + staggered | **缺失** |
| FilterChip 切换 | ❌ 无 | Shape morph | **缺失** |
| 返回手势 | ✅ 路由覆盖层动画 | — | 无 |

#### 3. 编辑器（UnifiedEditorScreen.kt）

| 组件 | 当前动画 | M3 要求 | 缺失 |
|------|---------|---------|------|
| TopAppBar | ❌ 无 | — | 无（静态栏不需要） |
| 底部 FloatingToolbar | ❌ 无入场 | Spring slide-in | **缺失** |
| ToolOptionsPanel 显隐 | ❌ 瞬时切换 | EmphasizedDecelerate + Medium | **缺失** |
| NavigationPanel 显隐 | ❌ 瞬时切换 | EmphasizedDecelerate + Medium | **缺失** |
| SelectionActionBar 显隐 | ❌ 瞬时切换 | Spring slide-in from top | **缺失** |
| AiPanel 显隐 | ❌ 瞬时切换 | Slide-in (方向依屏宽) | **缺失** |
| 工具图标选中态 | ❌ 瞬时切换 | Shape morph + color transition | **缺失** |
| 颜色选择器选中 | ❌ 瞬时切换 | Spring scale | **缺失** |
| 画布页面切换 | ❌ 无 | Shared axis (vertical) | **缺失** |
| 录音指示器 | ✅ LoadingIndicator 内置 | — | 无 |
| AI 思考/回答切换 | ❌ 瞬时切换 | Crossfade | **缺失** |
| 插入菜单展开 | ❌ DropdownMenu 内置 | — | 无（组件内置） |
| 文本编辑聚焦 | ❌ 无 | Subtle scale/fade | **可选** |

#### 4. 新建页（JournalReplicaApp.kt — NewPageScreen）

| 组件 | 当前动画 | M3 要求 | 缺失 |
|------|---------|---------|------|
| FAB 显隐 | ✅ fadeIn+scaleIn | — | 无 |
| 模板选择 | ❌ 无 | Container Transform | **缺失** |
| 返回手势 | ✅ 路由覆盖层动画 | — | 无 |

#### 5. 画布（UnifiedCanvas.kt）

| 组件 | 当前动画 | M3 要求 | 缺失 |
|------|---------|---------|------|
| 笔迹绘制 | ✅ 实时跟随输入 | — | 无（PRD 硬约束：不参与 spring） |
| 元素旋转 | ❌ 静态 graphicsLayer | — | 无（数据驱动，非交互触发） |
| 选择框 | ❌ 瞬时出现 | Spring scale-in | **缺失** |
| 套索路径 | ❌ 瞬时出现 | Spring path | **缺失** |
| 元素删除 | ❌ 瞬时消失 | Fade out + scale | **缺失** |
| 元素新增 | ❌ 瞬时出现 | Fade in + scale | **缺失** |

### 缺失汇总

| 优先级 | 缺失项 | 涉及文件 | 影响 |
|--------|--------|---------|------|
| **P0** | 编辑器所有面板显隐无动画 | UnifiedEditorScreen.kt | 体验割裂感最强 |
| **P0** | 工具图标选中态无过渡 | UnifiedEditorScreen.kt | 视觉跳跃感 |
| **P1** | 卡片/文件夹点击无 Container Transform | JournalReplicaApp.kt | 页面转场生硬 |
| **P1** | 选择框/套索路径无入场动画 | UnifiedCanvas.kt | 交互反馈弱 |
| **P1** | AI 思考/回答切换无 Crossfade | UnifiedEditorScreen.kt | 状态切换突兀 |
| **P2** | 元素新增/删除无动画 | UnifiedCanvas.kt | 操作反馈弱 |
| **P2** | 搜索结果列表无 staggered 入场 | JournalReplicaApp.kt | 列表显得静态 |
| **P2** | 颜色选择器选中无 spring 缩放 | UnifiedEditorScreen.kt | 选中反馈弱 |
| **P3** | 分类切换无 Fade Through | JournalReplicaApp.kt | 切换不够流畅 |
| **P3** | 模板选择无动画 | JournalReplicaApp.kt | 转场生硬 |

### 当前动画技术栈问题

1. **全部使用 `tween`，零 `spring`**：M3 Expressive 推荐 spring 物理动画用于交互反馈，当前项目完全未使用
2. **编辑器完全不读取 `motionScheme`**：主页已读取 `MaterialTheme.motionScheme`，但编辑器零读取
3. **6 处死导入**：`BottomSheetScaffold`、`ModalBottomSheet`、`LoadingIndicator` 等导入未使用
4. **Tab 切换用 slide 而非 Fade Through**：M3 规范推荐顶层导航用 Fade Through，当前用 slide

---

## 四、建议实施路线

### 第一批（P0 — 立即执行）
1. 编辑器所有面板加入 `AnimatedVisibility` + `motionScheme` spec
2. 工具图标选中态加入 `animateColorAsState` + `animateFloatAsState`（scale）
3. 底部 FloatingToolbar 加入入场动画

### 第二批（P1 — 短期执行）
4. SelectionActionBar 改为 FloatingToolbar 风格 + 滑入动画
5. AI 思考/回答状态切换加入 `Crossfade`
6. 卡片/文件夹点击加入 container transform 过渡
7. 选择框/套索路径加入 spring 入场

### 第三批（P2 — 中期执行）
8. ToolOptionsPanel 升级为 VerticalFloatingToolbar
9. 颜色选择器加入 spring 缩放
10. 搜索结果列表加入 staggered 入场
11. 元素新增/删除加入 fade+scale 动画

### 第四批（P3 — 远期执行）
12. NavigationPanel 改为 ModalBottomSheet
13. AiPanel 窄屏改为 ModalBottomSheet
14. Tab 切换改为 Fade Through
15. 清理死导入
