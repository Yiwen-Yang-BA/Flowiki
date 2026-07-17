# 计划：LabPlot 全功能复刻到笔记编辑页 + 素材广场

> 目标读者：执行本计划的 AI。本文档假设你没有读过任何历史对话，所有约定、接入点、算法路径都写在这里。
> 范围声明：**复刻 LabPlot（github.com/KDE/labplot，KDE 的 C++/Qt 科学绘图与分析软件）的全部功能**到
> Android 笔记应用「随心记」的编辑页，外加一个「素材广场」模板库。不做 AI 能力接入。
> LabPlot 是 C++ 桌面软件，**禁止移植任何 C++ 代码**——全部用纯 Kotlin/Compose 原生重写。

---

## 0. 背景与硬约束（先读这节再动手）

### 0.1 项目是什么
- Android 平板笔记应用「随心记」，包名 `com.feng.suixinji`，Kotlin + Jetpack Compose，Material 3 Expressive（1.5 alpha 系）。
- 笔记页是自由画布：元素（墨迹/文本/表格/公式/形状/贴纸…）放在页面坐标系（默认 1000×1400 单位），渲染按 `scale = canvasPx / pageUnits` 缩放。
- **全程离线原则**：大陆网络环境，禁止 WebView + CDN、禁止运行时联网拉库、禁止脚本引擎。绘图与数值计算全部 Compose `Canvas` + 纯 Kotlin 手写。先例：`FormulaEngine.kt` 是为替代 KaTeX WebView 写的原生 LaTeX 排版引擎。
- 依赖政策：新增第三方库需极其克制。数值算法自己写（本文附实现路径）；确需库的地方（如 xlsx 解析）在对应条目单独说明。

### 0.2 构建与验证环境（照抄）
```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug "-Dorg.gradle.jvmargs=-Dfile.encoding=GBK -Xmx4g" --console=plain
.\gradlew.bat testDebugUnitTest "-Dorg.gradle.jvmargs=-Dfile.encoding=GBK -Xmx4g"
```
- 路径含中文，`-Dfile.encoding=GBK` **必须带**，否则 JVM 测试 worker 全崩。
- adb：`$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe`，设备 Pixel Tablet 序列号 `51101HFH80E6RC`。
- 设备装了 Google 拼音，`adb shell input text` 的 ASCII 会被劫持——UI 验证走模板点选，不靠打字。
- PowerShell 里 `adb exec-out screencap -p > file` 会被 UTF-16 损坏，截图用 Bash 重定向。

### 0.3 改动画布元素模型时的「穷举 when 清单」
`CanvasElement` 是 sealed interface，新增元素类型后以下每处穷举 when 都要补分支（编译器会报错，按报错补）：

| 文件 | 位置 |
|---|---|
| `ui/editor/UnifiedDocument.kt` | `ElementKind` 枚举、元素 data class、`withFrame`/`withLocked`/`withRotation`、`encodeElement`/`decodeElement` |
| `ui/editor/UnifiedEditorScreen.kt` | `cloneElement` |
| `ui/editor/ElementLayerOrder.kt` | `withZIndex` |
| `ui/editor/UnifiedCanvas.kt` | 渲染分发 `when (renderedElement)`；可变换元素集合；`StickerTransformOverlay(contentInteractive=...)` |

### 0.4 现成可抄的范式（先通读这些文件）
1. **`FormulaElement` 全链路**（新元素类型的标准模板）：模型在 `UnifiedDocument.kt`；画布渲染 `UnifiedCanvas.kt` 的 `FormulaElementContent`（点按回调 `onEditFormula` 开编辑弹窗）；编辑弹窗 `FormulaEditorSheet.kt`（M3 Expressive ModalBottomSheet：标题行+取消/确认、实时预览 Surface、SegmentedButton 分类、LazyRow 模板 chips）；接线在 `UnifiedEditorScreen.kt`（`showFormulaEditor`/`formulaEditorTarget` 状态、`confirmFormula()`、插入菜单项、`UnifiedPageCanvas(onEditFormula=...)`）。
2. **素材目录范式**：`ui/editor/StickerCatalog.kt`（data class 资产 + 分类 + object 目录）。
3. **表格元素**：`TableElement`（行列 cells），图表的数据可从它导入。
4. **单测范式**：`app/src/test/java/com/feng/suixinji/`，纯 JVM，`ElementLayerOrderTest`、`SmartTableWidthPlannerTest` 可参考。

---

## 1. LabPlot 全功能矩阵与移动端判定

逐项对照 LabPlot 官方功能页。判定分三档：**✅ 原生复刻**（本计划实现）、**🔁 移动端等价**（形态改造后实现）、**❌ 不适用**（依赖桌面/外部生态，写明原因，需用户确认放弃）。

### 1.1 可视化（Worksheet 侧）
| LabPlot 功能 | 判定 | 落点 |
|---|---|---|
| xy 曲线（折线/散点/线+点/阶梯线/平滑样条连线） | ✅ | M2 |
| 误差棒（x/y 对称/非对称，来自误差列） | ✅ | M2 |
| 柱状图（分组/堆叠/水平） | ✅ | M2 |
| 直方图（等宽分箱、密度/计数/概率归一化、累积） | ✅ | M2 |
| 箱线图（五数+离群点，多组并排，缺口可选） | ✅ | M2 |
| 小提琴/KDE 图（核密度估计曲线，高斯核+Silverman 带宽） | ✅ | M4 |
| Q-Q 图（对正态分布的分位数对比+参考线） | ✅ | M4 |
| Rug plot（轴边地毯刻度） | ✅ | M4 |
| Lollipop（棒棒糖图） | ✅ | M4 |
| 控制图 XmR / XbarR / p / np / c / u（中心线+σ控制限） | ✅ | M6 |
| 函数图（表达式采样绘制，含参数方程 x(t),y(t)、极坐标 r(θ)） | ✅ | M2/M4 |
| 双 y 轴 / 多坐标系于同一图 | ✅ | M5 |
| 一张 Worksheet 多个 plot 的布局 | 🔁 | 画布本身就是自由布局：一页放多个 PlotElement 即等价；不做 LabPlot 的网格布局管理器 |
| 图内自由文本/图注（TeX 语法标签） | 🔁 | 图标题/轴标签支持嵌入 `$...$`（复用 `FormulaEngine.layoutFormula`）；自由注记用画布的文本/公式元素叠放实现 |
| 缩放/平移/取数游标（tracer） | ✅ | M5：编辑弹窗预览区支持双指缩放、拖动平移（写回轴 min/max）、长按显示取数十字线 |
| 图形数字化（从图片提取数据点，LabPlot 的 Datapicker） | ✅ | M7：选一张画布图片元素→标定两轴基准点→点选取样→生成数据列。这是 LabPlot 招牌功能，必须做 |
| 实时数据（串口/MQTT/管道） | ❌ | 平板笔记无此场景与权限模型；放弃（需用户确认） |

### 1.2 数据容器（Spreadsheet / Matrix）
| LabPlot 功能 | 判定 | 落点 |
|---|---|---|
| Spreadsheet：列式数据容器，列类型（数值/文本/日期时间） | ✅ | M1：`PlotDataSheet`（独立于笔记 `TableElement` 的列式模型，内嵌在 PlotElement；也可另存为独立「数据表」元素供多图共享，见 M5） |
| 公式列（由表达式从其他列计算生成，如 `2*col("x")+1`） | ✅ | M3 表达式引擎扩展列引用 |
| 列统计（min/max/均值/方差/分位/偏度/峰度）+ sparkline 预览 | ✅ | M1 数据页签内嵌 |
| 行列操作：插入/删除/排序/按条件筛选(mask)/归一化 | ✅ | M1/M5 |
| 随机数生成列（均匀/正态/泊松等分布） | ✅ | M5：Box-Muller 等手写 |
| 等差/等比序列生成列 | ✅ | M1 |
| Matrix 容器（二维数值阵，供热力图/等高线） | ✅ | M6：`PlotMatrix` + 热力图渲染 |
| 数据透视（pivot） | 🔁 | 简化为按分类列分组聚合（sum/mean/count）生成新列 |

### 1.3 分析（Analysis）
| LabPlot 功能 | 判定 | 实现路径（都是纯 Kotlin，见 §3 算法附录） |
|---|---|---|
| 线性/多项式回归（含 R²、参数标准误） | ✅ | 正规方程+高斯消元；标准误由残差方差×(XᵀX)⁻¹ 对角元 |
| 非线性拟合：指数/幂/对数/S 形(logistic)/高斯峰/洛伦兹(柯西)峰/自定义模型 | ✅ | Levenberg-Marquardt（§3.2，~150 行）；线性化法给初值 |
| 多峰拟合（多个高斯/洛伦兹叠加） | ✅ | LM 的模型函数为峰函数之和；初值由用户在预览上点峰位 |
| 统计分布拟合（正态/对数正态/泊松/二项…） | ✅ | 矩估计/MLE 闭式解为主，配合直方图叠加显示 |
| 平滑：滑动平均/加权/中位数(percentile)/Savitzky-Golay | ✅ | S-G 系数用局部多项式最小二乘直接解（复用高斯消元） |
| 插值：线性/三次样条(natural)/PCHIP/Akima | ✅ | 三对角求解 Thomas 算法；PCHIP 单调保形公式 |
| 数值微分（1~6 阶） | ✅ | 中心差分递推 |
| 数值积分（梯形/辛普森，累积或定积分） | ✅ | 直接实现 |
| FFT（幅度谱/功率谱/相位谱，窗函数 Hann/Hamming/Blackman） | ✅ | 迭代 radix-2 Cooley-Tukey + 任意长度 Bluestein（§3.3） |
| FFT 滤波（低通/高通/带通/带阻） | ✅ | 频域置零+逆变换 |
| Hilbert 变换（包络） | ✅ | FFT 法（正频×2、负频置零） |
| 卷积/去卷积 | ✅ | FFT 频域乘除（去卷积加正则化 ε） |
| 自相关/互相关 | ✅ | FFT 法 |
| 基线校正 arPLS | ✅ | 带状矩阵形式的 (W+λDᵀD)z=Wy 迭代，五对角带状 Cholesky（§3.4） |
| 数据约简 Douglas-Peucker / Visvalingam-Whyatt | ✅ | 教科书实现 |
| 假设检验（t 检验/单因素方差分析 等 LabPlot 2.12 的统计模块） | ✅ | M6：t/F 分布 CDF 用不完全贝塔函数（连分数展开）实现 p 值 |

### 1.4 导入 / 导出
| LabPlot 功能 | 判定 | 说明 |
|---|---|---|
| CSV/TSV/自定义分隔符文本导入（含表头识别、跳行、选列） | ✅ | M1 基础版、M5 完整选项。来源：粘贴、系统文件选择器（SAF）读取 |
| JSON 导入 | ✅ | M5：org.json 已在依赖里；路径选择器简化为「数组字段名」输入 |
| Excel xlsx / ODS 导入 | 🔁 | M7：xlsx 本质是 zip+xml，用 Android 内置 ZipInputStream + XmlPullParser 手写只读解析（仅取共享字符串表+sheet 单元格值，~300 行，不引 POI）；ODS 同理 content.xml |
| SQL / MATLAB / SAS / Stata / SPSS / HDF5 / FITS / netCDF / ROOT / LTspice / BLF / MCAP / Origin 工程 | ❌ | 依赖桌面生态或重型 C 库，Android 笔记场景不成立；放弃（需用户确认）。Origin/科研数据建议用户导出 CSV 再导入 |
| Kaggle 数据集直连 | ❌ | 需联网+账号，违反离线原则 |
| 导出图为 PNG/JPG | ✅ | M5：把 PlotEngine 画进 `android.graphics.Bitmap` 的 Canvas（Compose `drawIntoCanvas` 同一套绘制代码），存相册/分享 |
| 导出 PDF | ✅ | M5：`android.graphics.pdf.PdfDocument`，同一套绘制代码 |
| 导出 SVG / EPS | 🔁 | SVG 手写生成器（把绘制指令序列化为 path/text 标签，M7）；EPS 放弃 |
| 数据导出 CSV / LaTeX 表格 | ✅ | M5：字符串拼接即可 |

### 1.5 外观 / 主题
| LabPlot 功能 | 判定 | 说明 |
|---|---|---|
| 主题（含 Tufte「最大数据最小墨水」、深色） | ✅ | M5：`PlotTheme` 预设（默认/Tufte/深色/印刷黑白），Tufte=去网格、极细轴、去图例框 |
| 科学配色（ColorBrewer、ColorCET） | ✅ | M5：内置 ColorBrewer 定性 Set1/Set2、连续 Viridis/Plasma 色表（硬编码色标数组，插值取色） |
| 图元样式全量可调（线型/线宽/标记形状 10+/透明度/填充图案） | ✅ | M2 基础 + M5 完整 |

---

## 2. 架构总览

```
ui/plot/                          ← 新包，所有绘图代码集中在这里
  PlotModel.kt        数据模型（列、系列、轴、分析、主题）— M1
  PlotDataSheet.kt    列式数据容器 + 列操作/统计/生成器 — M1
  PlotExpression.kt   表达式引擎（函数图 + 公式列 + 自定义拟合模型共用）— M2/M3
  PlotMath.kt         回归/拟合（含 LM）/统计 — M3
  PlotSignal.kt       FFT/滤波/卷积/相关/Hilbert — M4
  PlotTransforms.kt   平滑/插值/微积分/约简/基线 — M3/M4
  PlotEngine.kt       渲染引擎（布局/轴/刻度/系列绘制/图例/主题）— M2 起持续扩展
  PlotThemes.kt       主题与色表 — M5
  PlotExport.kt       PNG/PDF/SVG/CSV 导出 — M5/M7
  PlotImport.kt       CSV/JSON/xlsx 解析 — M1/M5/M7
  PlotEditorSheet.kt  编辑器（多页签全功能）— M2 起持续扩展
  PlotGallery.kt      素材广场 — M2
  PlotTemplateCatalog.kt 模板目录 — M2 起持续扩展
  DataPickerScreen.kt 图形数字化 — M7
ui/editor/UnifiedDocument.kt      PlotElement + （M5）DataSheetElement
ui/editor/UnifiedCanvas.kt        PlotElementContent 渲染 + onEditPlot
```

关键设计决定：
1. **PlotElement 自带数据**（列内嵌 JSON），行数上限 5000（SharedPreferences 存储，超限导入时提示抽稀）。M5 增加独立 `DataSheetElement`（画布上的数据表元素），多个图可按 id 引用同一数据表——对应 LabPlot 的 Spreadsheet-as-source 模型。
2. **渲染三处复用一套代码**：画布元素、编辑弹窗预览、素材广场卡片，全走 `PlotRenderSpec`（组合期用 TextMeasurer 排版文字 → DrawScope 纯绘制）。导出 PNG/PDF 也走同一绘制函数（Compose 的 DrawScope 与 android.graphics.Canvas 桥接用 `CanvasDrawScope`）。
3. **分析结果不落库**：analyses 只存参数（类型/目标系列/阶数…），渲染时现算并缓存（`remember(element)`）；数据变了结果自动跟新。拟合参数文本（y=2.13x+0.5, R²=0.998）显示在图例。
4. 所有数值算法**纯函数 + JVM 单测**，这是本项目质量的生命线。

---

## 3. 算法附录（执行时按此实现，不要另行发明）

### 3.1 多项式最小二乘
正规方程 `(XᵀX)c = Xᵀy`，X 为范德蒙矩阵。高斯消元带列主元。阶数上限 9；x 先做中心化缩放 `(x-mean)/sd` 再解，系数变换回原空间（数值稳定的关键）。R² = 1 - SSres/SStot。参数标准误 = sqrt(σ² · (XᵀX)⁻¹ᵢᵢ)，σ² = SSres/(n-p)。

### 3.2 Levenberg-Marquardt（非线性拟合核心）
- 输入：模型 f(x; θ)（表达式引擎编译的函数或内置模型）、初值 θ₀、数据。
- 雅可比用前向差分数值近似（步长 max(1e-7, 1e-7·|θᵢ|)）。
- 迭代：解 `(JᵀJ + λ·diag(JᵀJ))δ = Jᵀr`（复用高斯消元），成功则 λ/=3，失败 λ*=5；收敛判据 |Δχ²|/χ² < 1e-9 或 60 次迭代。
- 内置模型与初值策略：
  - 高斯 `a·exp(-(x-μ)²/2σ²)+b`：μ=峰位、a=峰高、σ=半高宽/2.355、b=基线中位数；
  - 洛伦兹 `a·γ²/((x-μ)²+γ²)+b` 同理；
  - logistic `L/(1+exp(-k(x-x₀)))`：L=max(y)、x₀=y 中值处 x；
  - 指数/幂：线性化解作初值再 LM 精修。
- 失败兜底：返回 null，UI 显示「拟合未收敛，请调整初值/模型」。

### 3.3 FFT
迭代位反转 radix-2 Cooley-Tukey（n 为 2 的幂）；任意 n 用 Bluestein chirp-z（内部凑 2 的幂做卷积）。实数序列用 RFFT 打包优化可不做（数据量 ≤5000，直接复数变换足够快）。窗函数在变换前逐点乘。逆变换 = 共轭→正变换→共轭÷n。单测：与手算 DFT 对拍（n=8 精确值；n=1000 随机序列 |FFT-DFT|<1e-9）。

### 3.4 arPLS 基线
迭代解 `(W + λDᵀD)z = Wy`，D 为二阶差分（DᵀD 是五对角对称正定带状阵）→ 带宽 2 的带状 Cholesky 分解（~60 行）。权重更新 wᵢ = 1/(1+exp(2(dᵢ-(2σd̄-m))/σ))（原论文公式），迭代至权重变化 <1e-6 或 20 次。λ 默认 1e5，UI 可调 1e2~1e8 对数滑条。

### 3.5 KDE / QQ / 分布
- KDE：高斯核，Silverman 带宽 `0.9·min(sd, IQR/1.34)·n^(-1/5)`，200 个求值点。
- QQ：样本分位 vs 正态理论分位；Φ⁻¹ 用 Acklam 有理逼近（~30 行，精度 1e-9）。
- t/F 分布 p 值：正则化不完全贝塔函数 I_x(a,b) 连分数展开（Numerical Recipes 6.4 节的算法思路，自己实现，~50 行）。

### 3.6 插值
- 自然三次样条：三对角 Thomas 算法。
- PCHIP：Fritsch-Carlson 单调斜率公式。
- Akima：五点局部斜率公式。

---

## 4. 里程碑（每个都独立可交付、可验收；顺序执行，完成一个构建+单测+装机验证一个）

### M1 数据基座（模型 + 数据表 + CSV）
- `PlotModel.kt`/`PlotDataSheet.kt`：列（数值/文本/日期时间三类型）、行列操作、列统计+sparkline、等差/等比生成、排序。
- `PlotElement` 进 `UnifiedDocument.kt`（穷举清单过一遍）+ JSON 编解码 + 编解码单测。
- CSV/TSV 解析（粘贴 + SAF 文件选择器），表头识别、分隔符自动探测。
- 从笔记 `TableElement` 导入列。
- 验收：单测绿；能在（临时的）编辑弹窗数据页签建数据、导 CSV、持久化重进不丢。

### M2 渲染引擎 + 编辑器骨架 + 素材广场上线
- `PlotEngine.kt`：布局（边距由刻度文字实测）、nice-ticks（1/2/5×10ⁿ）、线性/对数轴、网格、图例、标题（支持 `$...$` 公式片段，复用 `FormulaEngine`）。
- 系列：折线（含阶梯/样条连线）、散点（10 种标记）、柱状（分组/堆叠/水平）、直方图、箱线图、误差棒、函数曲线（`PlotExpression` 表达式引擎：递归下降，+-*/^、括号、x/t/θ、pi/e、sin cos tan asin acos atan sqrt abs ln log exp sinh cosh tanh floor ceil；参数方程与极坐标）。
- 大数据抽稀：>800 点的折线按像素列 min/max 保形抽稀。
- `PlotElementContent` 上画布（白底 Surface、点按开编辑器）；`clipRect` 绘图区。
- `PlotEditorSheet.kt` 页签：数据/系列/坐标轴（min/max/log/标签）/分析（占位）。
- `PlotGallery.kt` + `PlotTemplateCatalog.kt`：插入菜单「公式」下加「图表」→ 全高弹窗，分类 Tab + `LazyVerticalGrid` 卡片（实时迷你预览）+「空白图表」。首批模板 ~20 个：基础图 6、函数图 4、物理实验 5（自由落体 s-t、单摆 T²-L、欧姆定律、放射衰减、弹簧振子）、化学 3（速率-浓度、滴定 S 曲线、朗伯-比尔）、统计 2。
- 验收：素材广场插入→拖拽缩放→点开编辑→改数据→画布同步；深浅色可读；重进笔记恢复。

### M3 回归与基础分析
- `PlotMath.kt`：线性/多项式（含标准误）、LM 引擎、内置非线性模型（指数/幂/对数/logistic/高斯峰/洛伦兹峰/自定义表达式模型）、多峰（预览上点选峰位做初值）。
- `PlotTransforms.kt` 第一批：滑动平均/加权/中位数平滑、Savitzky-Golay、数值微分(1-6阶)、积分（梯形/辛普森）、插值三种。
- 编辑器「分析」页签成型：叠加列表，每条=类型+目标系列+参数+实时结果文字；拟合曲线虚线叠加，图例带公式与 R²。
- 素材广场加「拟合示例」分类模板 4 个。
- 验收：`PlotMathTest`（完美数据还原系数、R²=1、含噪合理、病态输入返回 null 不崩）+ 装机手动过一遍每种拟合。

### M4 信号处理与统计图
- `PlotSignal.kt`：FFT（radix-2 + Bluestein）+ 窗函数、FFT 滤波、Hilbert 包络、卷积/去卷积、自/互相关。
- KDE 图、Q-Q 图、rug、lollipop；直方图叠加分布拟合曲线。
- 分析页签追加以上项；FFT 结果可「生成新图表」（谱图作为新 PlotElement 插到当前图下方）。
- 验收：FFT 对拍单测；正弦+噪声数据 FFT 出主峰频率正确；装机验证。

### M5 数据工作流 + 主题 + 导出 + 交互
- `DataSheetElement`（独立数据表画布元素，图表可引用其 id 作数据源；删除数据表时引用它的图提示转为内嵌副本）。
- 公式列（表达式含 `col("名字")` 引用）、随机分布生成列、条件筛选(mask)、分组聚合。
- `PlotThemes.kt`：默认/Tufte/深色/黑白印刷 + ColorBrewer/Viridis 色表；系列样式完整化（线型 5 种、透明度、填充）。
- 双 y 轴。
- 交互：编辑器预览双指缩放/平移写回轴范围、长按取数游标。
- `PlotExport.kt`：PNG/JPG（Bitmap）、PDF（PdfDocument）、数据 CSV/LaTeX；导出入口在编辑器顶部菜单。
- 验收：导出的 PNG/PDF 与屏显一致；主题切换全部模板不破版。

### M6 统计模块 + 控制图 + Matrix/热力图
- 假设检验：单样本/双样本 t、配对 t、单因素 ANOVA（p 值走 §3.5），结果卡片展示。
- 控制图 6 种（XmR/XbarR/p/np/c/u）：中心线+控制限+违例点标红。
- `PlotMatrix` + 热力图（色表映射）+ 等高线（marching squares，~120 行）。
- 素材广场加「质量控制」「矩阵」分类。
- 验收：与教科书例题对拍 t/ANOVA 的 p 值（单测内置已知答案）。

### M7 图形数字化 + 扩展导入导出
- `DataPickerScreen.kt`：选画布上的图片元素→全屏标定（点 x 轴两基准 + y 轴两基准，支持对数轴）→逐点点选/放大镜微调→生成数据列并建图。这是 LabPlot 的 Datapicker，完整复刻交互。
- xlsx/ODS 只读导入（ZipInputStream + XmlPullParser 手写，不引 POI）。
- JSON 导入（数组字段路径）。
- SVG 导出（绘制指令→svg 文本）。
- 验收：拿一张真实的论文图截图数字化出数据并拟合成功。

### 每个里程碑的统一收尾动作
1. `testDebugUnitTest` 全绿；2. `assembleDebug` + 装机；3. 按该里程碑验收项截图核对；4. 更新 `PlotTemplateCatalog` 让新能力在素材广场有至少一个模板可见。

---

## 5. 素材广场最终形态（M2 上线，随里程碑扩容）

- 入口：编辑页插入菜单「公式」下方「图表」。
- 全高 ModalBottomSheet：顶部「素材广场」标题 + 「空白图表」「导入数据」两个快捷按钮；`PrimaryScrollableTabRow` 分类：基础图 / 函数图 / 拟合 / 物理实验 / 化学 / 统计 / 信号 / 质量控制 / 矩阵；`LazyVerticalGrid(Adaptive(220.dp))` 卡片 = 实时渲染迷你预览（~200×130dp）+ 名称 + 一句话描述；点卡片即插入（带示例数据，用户点元素再改）。
- 模板都由 `build(): PlotElement` 生成，示例数据 hardcode 且要**有教学意义**（物理模板给真实规律的数据+对应拟合）。

## 6. 明确放弃项（需用户点头，写进最终交付说明）
- 实时数据源（串口/MQTT/管道）、R/Python/Julia 笔记本、Kaggle 直连——桌面/联网生态，与离线笔记场景冲突。
- 重型科学格式导入（HDF5/FITS/netCDF/ROOT/SQL/SAS/SPSS/MATLAB/Origin 工程）——建议路径：桌面端导出 CSV。
- EPS 导出、LabPlot 的多 worksheet 工程管理（画布页面天然承担）。

## 7. 已知坑（前人踩过）
- remember key 漏主题色 → 主题切换渲染不刷新（抄 FormulaEngine 的 key 写法）。
- ModalBottomSheet 内输入框记得 `imePadding()`；`rememberModalBottomSheetState(skipPartiallyExpanded=true)` 的 deprecation 警告忽略。
- Compose Canvas 不裁剪越界绘制，绘图区必须 `clipRect`。
- 元素框太小时（<120×90 页面单位）降级渲染：只画曲线不画轴刻度。
- SharedPreferences 存储：数据行数上限 5000，导入超限提示等距抽稀。
- LM 数值微分对表达式模型每次迭代求值 n×p 次，5000 点×4 参×60 迭代 ≈ 1.2M 次求值——表达式要预编译成节点树复用（PlotExpression 返回可重复求值的编译产物），拟合放 `Dispatchers.Default` 协程，UI 显示进度。
- 高斯消元/Cholesky 全部用 DoubleArray 扁平存储，避免装箱。
