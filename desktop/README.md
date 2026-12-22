# Pin Collector 桌面版 · Windows x64 0.2.0 Alpha

[下载 Windows 压缩包](releases/v0.2.0-alpha/PinCollector-Windows-x64.zip?raw=true) · [SHA-256](releases/v0.2.0-alpha/SHA256SUMS) · [返回安卓手机版](../README.md#android)

## 在电脑上运行

支持目标为 Windows 10／11 64 位（Intel 或 AMD），需要 .NET Framework 4.8 和 [Microsoft Edge WebView2 Evergreen 运行时](https://developer.microsoft.com/microsoft-edge/webview2/)。下载后将整个 ZIP 解压到新文件夹，保留 ui、read.js 和 DLL，双击 PinCollector.exe。请从本仓库下载，测试版未做 Windows 代码签名。若系统提示未知发布者，请先核对哈希和来源，勿关闭安全防护。可在 PowerShell 运行 `Get-FileHash .\PinCollector-Windows-x64.zip -Algorithm SHA256`。

在右侧 Pinterest 网页登录，进入自己的「已保存」。当前仅支持 www.pinterest.com，外部登录弹窗或地区跳转可能被拦截。遇到登录验证请按网站提示操作，若网站拒绝内嵌登录请停止使用。此版只提供网页读取，不要求填写 API 令牌。

没有画板时先进入「所有 Pin 图」，滚动到顶部，等图片加载后按「读取收藏」。整页模式包含已分类图片。只要未整理图片可改选「仅提取」或自行进入未整理专页后选择第三项。如果页面缺少栏目标题，工具无法自动判定哪些图片尚未归类。

有画板时在「已保存」点「读取画板」，勾选一个或多个画板后点「同步所选画板」。读取期间保持窗口打开，直至自动滚动结束；也可以停止并核对已读部分。单独进入具体画板时可选「收集本页」，以页面标题命名。网页可能混入推荐内容、遗漏分区或较早的图片。请先在预览取消全选，勾选几张试存。每页显示 120 张，全选作用于整批。

## 文件与隐私

默认保存到 Windows「图片」下的 Pinterest 文件夹。可在开始前更改保存根目录，下载后点「打开文件夹」。工具按画板和识别到的分区建文件夹，无画板模式保存到「个人收藏」或「未整理」。使用页面提供的清晰候选图片，不保证是原图。支持 JPEG、PNG、GIF、WebP，单张上限 64 MiB。按原始字节写入，文件名冲突时加序号。文件夹中的隐藏目录 .pincollector 记录已保存图片的摘要和文件名。同名画板、清理后重名的目录会合并。Windows 路径过长时请选择较短的根目录。

暂停会等当前图片完成。关闭后重新打开可在「任务」继续上次队列，从未完成的图片重新下载。链接过期需重新读取。更换下载批次前请先处理需要重试的失败项。清空历史只清理显示记录，保留当前队列和已保存的文件。

WebView2 在本机 %LOCALAPPDATA%\PinCollector 保存登录状态、目录设置、任务链接和最近记录。在共享电脑上请在 Pinterest 注销，关闭程序后删除这个本地数据目录。程序不向开发者发送账号或图片，只访问网页和图片资源。请仅下载有权保存的内容并遵守平台规则。

## 源码与验证

本目录为桌面项目，和 Android 共用仓库中的 app/src/main/assets/read.js。Linux 构建环境需 .NET SDK 8、Bash、curl、unzip、Python 3 和 sha256sum。在仓库根目录运行 `bash desktop/build.sh`，脚本从 NuGet 获取固定版本的 .NET Framework 4.8 引用程序集和 WebView2 SDK，生成 desktop/out/PinCollector-Windows-x64.zip。第三方库许可随包附带。

使用装有 Playwright 和 Chromium 的 Python 运行 `python desktop/test_ui.py`，可用 CHROME 指定浏览器路径。另可运行 `bash desktop/test_storage.sh`、`python tests/dom.py` 和 `python tests/saved_dom.py`。本版通过 Linux 交叉编译、Chromium 模拟桥接测试、收藏页面样例及离线 WebP 文件测试，覆盖多画板、分区、未整理、跨页选择、队列恢复、失败重试、取消、文件冲突、去重和截断拒绝。WebP 仅检查容器头及长度。尚未在 Windows 真机测试 WebView2、登录、真实分页、网络下载和图片解码，不保证读取完整。
