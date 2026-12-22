# Pinterest 14.47.0 安卓安装包分析

分析日期为 2026 年 12 月 22 日。分析对象为本次提供的四个安装包。只做本地静态检查，未运行官方客户端、读取账户、拦截通信或调用客户端内部接口。文件 SHA-256、各 DEX 字符串和类定义数、原生库明细保存在源码包 evidence.txt，脚本 evidence.py 接受一个含 APK 的目录。脚本输出的 candidate 为字节匹配候选，需要通过 dexdump 交叉核对。

## 安装包与签名

用 Build Tools 35.0.0 的 aapt dump badging、aapt dump xmltree、apksigner verify --print-certs 和 ZIP 目录核对，四包均为 com.pinterest，版本码 14478020，最低 API 32。主包版本名 14.47.0，target 36，compile 37。四包签名校验通过，同一证书 SHA-256 为 341d6881b1ecf38361fbf8c8fbae0aa516b45375c39ef5e78b161869acc1bcfa。该结果确认包间一致性，未另行对照商店证书。

| 文件 | ZIP 条目 | 内容及结论 |
|---|---:|---|
| base.apk |5820|根目录 classes.dex 到 classes9.dex，另有 assets/audience_network/classes.dex。5512 个 res/ 条目，resources.arsc 为 4423032 字节。|
| split_config.arm64_v8a.apk |19|17 个 lib/arm64-v8a/*.so，ELF e_machine 都为 183。包括 libcronet.143.0.7445.0.so、libdav1dJNI.so、libimage_processing_util_jni.so、libxrenderer.so。只能确认组件存在，未追踪具体下载调用链。|
| split_config.xxhdpi.apk |115|112 个 res/ 条目，包括夜间下载图标 res/drawable-night-xxhdpi-v8/download_icon.png。|
| split_config.zh.apk |3|resources.arsc 为 980796 字节。aapt2 dump resources 可见 zh-rCN 的“下载图片”“下载图片已移至分享”“使用 Google 登录”。|

## 程序结构与证据边界

Manifest 声明 INTERNET，READ_EXTERNAL_STORAGE 最大 API 32，WRITE_EXTERNAL_STORAGE 最大 API 29。可见 com.pinterest.feature.board.collab.service.BoardActionService。com.pinterest.account.CredentialsContentProvider 受 com.pinterest.account.Credentials 保护，该权限 protectionLevel 为 0x2，即 signature。独立应用没有原签名，不能按普通权限读取原版凭证。主 DEX 有 access_token、refresh_token，classes3.dex 有 oauth 和 login 字符串。这些信息无法证明当前登录协议、令牌寿命或存储实现。

在 classes.dex 的 class_defs 中解析到 com.pinterest.legacy.feeds.BoardFeed、BoardSectionFeed、PinFeed 以及 com.pinterest.api.model.deserializer.BoardSectionDeserializer 和 PinDeserializer。字符串池可见 pin_count、section_count、board_section_id、images、image_signature、originals、page_size、bookmark 和 boards/{boardId}/pins/。后者只是一段相对路径字符串，不能推出完整地址、可用权限或具体参数。

通过 dexdump -d 再查指令，以下地址均为解压后相应 DEX 内的十六进制文件偏移。

| 位置 | 指令证据 | 能得出的结论 |
|---|---|---|
| classes5.dex 0x7bc6ea | com.pinterest.framework.multisection.datasource.pagedlist.RetrofitPagedRemoteRequest.deserializePinterestJsonArrayWithBookmark 加载 bookmark | 存在面向游标的数组反序列化逻辑。尚未证明所有画板都经过这个方法。 |
| classes4.dex 0x71ac68、0x71ae72 | aea0$b.read 和 write 引用 originals | 有对应字段的读写痕迹，无法保证每张图具备原图权限。 |
| classes3.dex 0x21a236 | m60.l 加载 download_image | 与中文资源相互印证。该常量也可能用于动作标识或统计，未将该方法认定为文件写入实现。 |

## 技术路线

独立应用在私有数据库记录画板、图片、选中状态和任务。原版保持原签名和沙箱。重签扩展会破坏原签名信任关系，无障碍逐项点击依赖前台页面和控件变化，还会打断用户操作，均未采用。下载应用未打包官方客户端代码、资源或原生库。

网页路线在用户明确启动读取后，通过 WebView.evaluateJavascript 查看当前 www.pinterest.com 已渲染的链接、图片与 srcset，逐屏滚动。浏览器组件负责网站会话，应用代码不导出 Cookie、不读密码、不注入原生 JS 接口。网页布局、登录策略、地区重定向、延迟分页及分区链接结构均可能影响结果。没有验证页面可访问所有历史收藏，推荐项过滤仅属启发式。

API 路线独立对照 Pinterest 公布的 OpenAPI 5.32.0，使用 https://api.pinterest.com/v5 下的 GET /boards、/boards/{board_id}/sections、/boards/{board_id}/pins，读取 items 与 bookmark，按 board_section_id 关联分区。取 media.images 或 media.items 中可用图片的最大像素面积版本。由用户提供自己的合规只读 OAuth 访问令牌，未实现开发者应用注册、授权码交换和自动刷新。API 权限与网页可见性可能不同。未使用主包中提取的私有接口。

参考 [Pinterest OpenAPI](https://github.com/pinterest/api-description/blob/main/v5/openapi.yaml)、[官方示例](https://github.com/pinterest/api-quickstart)、[Android 共享媒体](https://developer.android.com/training/data-storage/shared/media)、[目录授权](https://developer.android.com/training/data-storage/shared/documents-files)。
