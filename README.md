# Flowiki

Flowiki 是一款面向 Android 平板的混合画布笔记应用。它将触控笔墨迹、富文本、表格、图片、贴纸、套索编辑和 AI Studio 放在同一套笔记工作流中。

> 当前项目仍处于早期开发阶段，界面、数据结构和功能协议可能继续调整。

## 主要能力

- 触控笔书写、压感笔刷、荧光笔和橡皮擦
- 文本、墨迹、表格、图片、贴纸和图形的混合画布
- 套索选择、移动、缩放、旋转、图层调整和撤销重做
- Material 3 Expressive 平板界面与横竖屏适配
- AI Studio 流式 Markdown、公式、流程图和白板工具调用
- 用户自备 Chat、Image 与 Embedding 模型接口
- 本地 WebView 搜索与网页内容抓取

## 技术栈

- Kotlin
- Jetpack Compose
- Compose Material 3 Expressive
- AndroidX Ink
- ML Kit
- OkHttp

## 开发环境

- JDK 17
- Android SDK 37
- Android Studio（支持 AGP 9.1）
- minSdk 28，targetSdk 36

## 构建

Windows：

```powershell
.\gradlew.bat assembleDebug
```

macOS / Linux：

```bash
./gradlew assembleDebug
```

调试 APK 输出到 `app/build/outputs/apk/debug/`。

## 测试

```powershell
.\gradlew.bat testDebugUnitTest lintDebug
```

## AI 配置与隐私

项目不内置开发者 API Key。用户需要在应用设置中自行配置兼容的模型服务；保存后的凭据由 Android Keystore 保护，不写入源码、日志或系统备份。

启用联网搜索后，查询词会发送给用户选择的搜索引擎，应用也会直接读取搜索结果网页。录音相关功能需要麦克风权限。

## 协作

建议通过功能分支和 Pull Request 协作。提交前请至少运行单元测试与 `lintDebug`，并确保没有提交 API Key、签名文件、设备截图、调试日志或本地环境配置。

## 许可

当前仓库未授予再分发许可。对外开源前需要单独确定代码许可证，并完成字体、厂商 Logo 与贴纸素材的权利审计。
