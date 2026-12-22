# Pin Collector

将 Pinterest 收藏批量保存到本地。没有创建画板也可以读取「个人收藏」或「未整理的点子」。两个平台分别下载，独立运行。

| 平台 | 0.2.0 Alpha 下载 | 使用说明 | 源码 |
| --- | --- | --- | --- |
| Windows 10 / 11 电脑 · x64 | [下载 ZIP](desktop/releases/v0.2.0-alpha/PinCollector-Windows-x64.zip?raw=true) | [完整解压后运行 PinCollector.exe](desktop/README.md) | [桌面项目](desktop/) |
| Android 手机 / 平板 · 10 及以上 | [下载 APK](releases/v0.2.0-alpha/PinCollector.apk?raw=true) | [手机安装与使用](Guide.md) | [安卓模块](app/) |

## Windows

桌面预览版使用系统 WebView2，在右侧登录 Pinterest，左侧读取收藏，预览后按画板或分区保存。默认目录为「图片」下的 Pinterest 文件夹，可自行更改。已通过交叉编译及离线测试，尚待 Windows 真机验证。查看 [校验值](desktop/releases/v0.2.0-alpha/SHA256SUMS) 和 [测试范围](desktop/README.md#源码与验证)。

## Android

Android 上的 Pinterest 收藏图片批量下载工具。直接读取个人收藏，或选择一个或多个收藏画板，预览并勾选图片，将图片按画板和分区保存到系统相册、下载目录或自选文件夹。简体中文界面，无需 Root 或电脑。

**0.2.0-alpha 测试版** · Android 10 及以上 · 目标 Android 15

[下载签名 APK](releases/v0.2.0-alpha/PinCollector.apk?raw=true) · [校验值](releases/v0.2.0-alpha/SHA256SUMS) · [安装与使用](Guide.md) · [已知限制](Limitations.md)

> 0.1 版曾在 Android 15 软件模拟器安装并启动，系统级存储测试两次中断。新版无画板功能已通过本地用例，真实账号的收藏读取、分页完整性和批量保存尚待实测。请先用小画板试存几张，确认文件能打开。

## 没有创建画板？

进入「连接」→「打开 Pinterest 网页」，登录自己的账号，打开个人主页的「已保存」→「所有 Pin 图」。当图片出现在网页上，点工具栏的 **无画板**，选「读取当前收藏页的全部 Pin」。读取完成直接进入预览，核对后下载。默认保存到 `Pictures/Pinterest/个人收藏/`。

只想下载未分类图片时，可选「仅提取『未整理的点子』栏目」，或先手动打开未整理专页，再选第三项。后两种方式默认保存到 `Pictures/Pinterest/未整理/`。全部收藏可能包含已分类图片，工具不会在 Pinterest 上创建或修改画板。

## 按画板下载

在「连接」中打开 Pinterest 网页并自行登录，进入「已保存」后读取画板。在「画板」中勾选收藏集并同步，随后在「预览」里选择图片并下载。也可手动进入画板或分区，使用「收集本页」。网页模式依赖页面结构，可能漏掉部分图片或混入推荐内容。已有合规开发者访问令牌的用户可选择官方 API 模式。

| 保存方式 | 路径 |
|---|---|
| 相册（默认） | Pictures/Pinterest/画板名/分区名/ |
| 文件管理器 | Download/Pinterest/画板名/分区名/ |
| 自定义 | 系统授权的目录/画板名/分区名/ |

任务页提供暂停、继续、取消和失败重试。相同目录按历史记录与文件摘要去重，切换目录可独立保存。图片尺寸受平台提供的候选版本限制。

## 开发与验证

使用 JDK 17 或 21、SDK Platform 35 和 Build Tools 35.0.0，在项目根目录执行以下命令。

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

[构建说明](Build.md) · [功能测试报告](Tests.md) · [安装包静态分析](Analysis.md) · [分析摘要](evidence.txt)

提交问题时请移除密码、Cookie、访问令牌、私密链接和个人信息。仅下载自己有权保存的内容，并遵守平台规则。本项目由社区独立开发，与 Pinterest 官方无隶属关系。

项目原创代码采用 [MIT 许可证](LICENSE)。Gradle Wrapper 及启动脚本保留原有版权及 [Apache 2.0 许可证](licenses/Apache-2.0.txt)。许可证不涵盖第三方应用、商标或用户收藏图片。
