# Pin Collector 0.2.0-alpha 验收记录

本版重点为网页个人收藏和未整理栏目。Gradle 构建、3 项 Robolectric 测试和本地逻辑测试均已通过。已检查 Android 原包资源中的 unorganized_ideas、profile_saved_tab、unorganized_ideas_module 及中文「未整理的点子」「所有 Pin 图」。网页识别规则由本项目独立实现，页面结构可能随网站调整。

| 场景 | 测试方式 |
|---|---|
| 没有画板的个人主页、已保存与所有 Pin 视图 | 本地构造的 Chromium 页面，验证直接识别 Pin、无画板链接也能读取 |
| 混合页面与未整理栏目 | 简体、繁体及英文标题、标题空格、同级栏目边界、画板封面过滤、推荐区截断、独立滚动区及登录拦截 |
| 本地收藏入队 | Robolectric API 35 空画板起步，按 Pin ID 去重，自动切换预览，仅勾选本轮读取的项目，分别验证「个人收藏」与「未整理」目录、重复下载跳过和账号分组 |
| 原有逻辑回归 | 画板选择、SQLite、分页、断点与传输错误、替身存储提供方测试 |

第一次网页测试暴露标题空格问题，修正后复测。最初两次 Robolectric 测试因不同用例共享静态数据库产生顺序依赖，现每个用例结束后关闭测试数据库。详细结果见 tests/results。版本码 2，签名与 0.1 一致，使用 SDK 脚本生成发布 APK，校验值见 [SHA256SUMS](releases/v0.2.0-alpha/SHA256SUMS)。本轮模拟器进程已终止，未完成实机覆盖安装、真实 Pinterest 登录、完整历史及系统相册端到端验证。下列 0.1 结果仅作历史记录。

# Pin Collector 0.1 验收记录

测试日期为 2026 年 12 月 22 日。交付件为独立签名测试包，大小 49696 字节，使用 Android SDK 直接构建。应用标识 local.pin.collector，minSdk 29，targetSdk 35。启动入口 local.pin.Main。未请求存储全盘权限、无障碍或 Root。

APK SHA-256 为 `8be324376bea6b9f90b13dd712a0055a3fe4117e8aa5ab6beeac475ead009a61`。

证书 SHA-256 为 `8af4398b33cb1db04be08bf7967fae5b516b685fa2e9bf876eff77df5ea545ea`。

## 执行结果

| 检查 | 环境与证据 | 结果 |
|---|---|---|
| 输入 APK 读取 | 4 个压缩目录、Manifest、签名、DEX、资源及 ELF 头，详见 Analysis.md | 已完成静态检查 |
| SDK 直接构建 | AAPT2、OpenJDK 21、D8、zipalign -c 4、apksigner verify，v3 签名，1 个签名主体 | 通过 |
| 网络与授权边界 | tests/Logic.java 测试域名、路径清洗、最大像素面积、两页游标与编码、循环游标、301/401/403/429 停止 | 本地构造响应通过 |
| 网页识别 | tests/dom.py 在 Chrome Headless Shell 上读取构造页面，核对中文画板、分区、两种 Pin 链接、srcset、推荐截断、密码框和外域 | 通过，未访问真实账号 |
| 暂停与恢复 | tests/Resume.java 对 131072 字节测试数据模拟暂停、206、ETag 变化、200 回退、短响应和 429，续传结果逐字节比对 | 通过，未使用线上 CDN |
| 增量与勾选 | tests/sql.py 使用生产类里的 SQL 和内存 SQLite，三个画板各 64 项重复插入，选两个画板各排除一项共 126 项，已成功再入队为 0，失败与取消重入为 2，切换目标为 126 | 通过 |
| Gradle 工程 | Gradle 8.9，AGP 8.7.3，testDebugUnitTest assembleDebug，最终构建 38 个任务 | 成功，另产出调试 APK |
| 页面及队列 | Robolectric API 35 的 AppTest，启动主界面、切换六页、填入测试画板和两项图片、取消与全选、分区路径、增量和改存 Download | 通过，未对线上登录或视觉适配作判断 |
| 存储写入 | Robolectric API 35 的 OutputTest，用 300×240 PNG 和本地替身 ContentProvider 检查相册与文件两种相对路径、待发布状态、哈希错误删除、SAF 两级目录和文件创建、三种输出逐字节比对 | 通过，未验证真实提供方与相册索引 |

## 修复与测试边界

编译过程中已处理 Lambda 引导类路径、Java 代理信任库和 Gradle 依赖仓库问题，详情见 Build.md。网页测试首次遇到系统 Chromium 可执行文件缺失，改用 Chrome Headless Shell。构造页面的中文字符出现乱码后，在测试响应中指定 UTF-8 并复测通过。存储测试曾在 Robolectric 对文件调用原生 ImageDecoder 时遇到仅限 Android 的实现，测试改用 BitmapFactory 检查输入图尺寸，再调用生产代码的 save。生产代码仍会实际执行 ImageDecoder 验证，这段验证须由系统级测试覆盖。Robolectric 缺少 PNG 的 MIME 扩展名映射，现已给常见图片类型增加显式后缀并重测。

## 需要手机验证的项目

请使用一个已知张数、含两个分区和重复图片的小画板。核对授权后看到的名称与封面、历史分页末尾的 Pin、分区、长按预览和实际保存尺寸。重新同步后确认没有重复，新增一张后应仅新增该项。测试暂停、断网、重新进入、失败重试，并验证原版客户端仍可独立使用。

在相册模式检查公共 Pictures 目录、系统相册、各分区的文件名和图片清晰度。在文件模式检查 Download 目录并试着复制图片。在 SAF 模式选择内部存储中的子文件夹，关闭后重开验证授权。检查深色模式、历史页打开文件和目录。若以后卸载，请在卸载后核对公共文件保留情况。以上验收未在 Android 实机执行，当前未连接真实 Pinterest 账号，无法确认完整历史同步、原图比例、账号兼容和实际网络下载表现。更多细节见 Limitations.md。

## Android 15 系统级验证

在无 KVM 的 Linux 环境使用 Android 15 x86_64 软件模拟器，ADB 返回 API 35。系统启动期间出现服务重启、包管理和存储服务尚未就绪，随后通过非增量安装成功安装交付 APK 与独立测试包。首次启动等待超时，复测 am start -W 为 Status ok、LaunchState COLD，系统报告 local.pin.Main 为前台活动，截图确认简体中文任务界面正常显示。此次冷启动用时 25922 毫秒，纯软件模拟器的耗时不能用于预测 手机性能。

首次系统级存储测试期间，模拟器的 com.android.providers.media.module 无响应并退出，系统终止依赖它的测试进程。dumpsys activity exit-info 记录为 DEPENDENCY DIED，测试中断。重新启动后数据库中仍可见暂停的测试任务。独立测试包只在模拟器安装，交付 APK 不含测试任务。

另外将源码包解压至空目录，复用已缓存的 SDK 和 Maven 依赖执行离线 Gradle 构建与单元测试，38 项任务全部执行成功。源码 tests/results 目录含两份 Robolectric 测试 XML 和本地逻辑测试结果。

系统级存储复测仍返回 INSTRUMENTATION_RESULT: shortMsg=Process crashed，第二次的具体退出原因尚未定位。模拟器安装和主界面启动已确认，真实 MediaStore 写入与回读验收未通过。当前版本请先用少量图片试存，确认系统相册或文件管理器能够独立打开后再批量使用。SAF 的真实系统授权也尚未验收。
