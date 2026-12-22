# Pin Collector

Android 上的 Pinterest 收藏图片批量下载工具。选择一个或多个收藏画板，预览并勾选图片，将图片按画板和分区保存到系统相册、下载目录或自选文件夹。简体中文界面，无需 Root 或电脑。

**0.1 测试版** · Android 10 及以上 · 目标 Android 15

[下载签名 APK](releases/v0.1.0-alpha/PinCollector.apk?raw=true) · [校验值](releases/v0.1.0-alpha/SHA256SUMS) · [安装与使用](Guide.md) · [已知限制](Limitations.md)

> 已在 Android 15 软件模拟器安装并启动。系统级存储测试两次中断，真实账号的收藏读取、分页完整性和批量保存尚待实测。请先用小画板试存几张，确认文件能打开。

## 使用方法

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
