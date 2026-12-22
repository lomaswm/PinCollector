# Pin Collector 0.2.0-alpha 构建与复核

使用者直接安装交付的 APK 即可。以下内容仅供二次开发。源码不含任何密钥、原版 APK、下载过的图片、开发者凭证或已登录账户。正式使用前建议以自己的长期签名密钥构建。自行重签的版本不能原地覆盖本次测试签名，卸载前请考虑本地下载记录的保留需求。

## Android Studio 工程

解压后打开包含 settings.gradle 的 PinCollector 目录，使用 JDK 17 或 21，安装 SDK Platform 35、Android SDK Build Tools，配置 ANDROID_HOME 或由 Studio 生成 local.properties。工程包含 Gradle Wrapper 8.9 与 Android Gradle Plugin 8.7.3。可执行 ./gradlew :app:assembleDebug ，输出目录为 app/build/outputs/apk/debug/。Windows 使用 gradlew.bat。需要能访问 Google Maven、Maven Central 和 Gradle 分发站点。

当前环境起初缺少 Android SDK 和 Gradle。直接执行 Wrapper 时 Java 网络不可达，下载 Gradle 8.9 后，Java 连接 Google Maven 报 PKIX 证书链验证失败。将环境代理和当前环境自带的可信 CA 配置到临时 Java 信任库后恢复访问。首次资源链接缺少 AAPT2 依赖仓库，工程已补齐 Google 和 Maven Central。一般安装环境保留系统受信证书即可，请勿关闭证书校验。Gradle Wrapper JAR 和 Gradle 8.9 分发包均已对照官方 SHA-256。

在工程目录运行 ./gradlew :app:testDebugUnitTest :app:assembleDebug 可执行 Robolectric 测试并生成调试包。初次需要下载测试专用 Android 框架资源，使用 JDK 17 或 21。

## 已实际使用的 SDK 直接构建

本项目没有外部运行时依赖，Linux 上可直接调用 AAPT2、javac、D8、zipalign、apksigner。环境为 OpenJDK 21、SDK Platform 35、Build Tools 35.0.0、Bash 与 zip。第一次编译缺少 LambdaMetafactory，现脚本已将 core-lambda-stubs.jar 放进编译引导类路径。以下指令从源码根目录执行，按实际环境修改路径。使用新建的密钥路径并保存好密钥。若已持有同密码的单别名密钥库，跳过生成命令。

```bash
export A="$ANDROID_HOME/platforms/android-35/android.jar"
export B="$ANDROID_HOME/build-tools/35.0.0"
export KEY="$HOME/collector.jks"
read -r -s -p '密钥库密码 ' PASS
export PASS
keytool -genkeypair -keystore "$KEY" -storepass:env PASS -alias pin -keyalg RSA -keysize 3072 -validity 9000 -dname CN=PinCollector
bash compile.sh
"$B/zipalign" -c 4 out/PinCollector.apk
"$B/apksigner" verify --print-certs out/PinCollector.apk
unset PASS
```

输出为 out/PinCollector.apk。编译器对 Java 8 目标及弃用 Android API 有警告。脚本使用 JDK 的 java com.sun.tools.javac.Main。只有 JRE 且没有 jdk.compiler 模块时请改用完整 JDK。

## 代码与测试

Main.java 管理六个页面、授权、预览、翻页和任务控制。assets/read.js 读取当前网页的可见链接与图片候选。Net.java 封装官方 API、地址白名单和图片分辨率选择。Store.java 管理 SQLite 索引。Transfer.java 负责网络传输和断点。Fetch.java 是前台服务，负责图片解码验证、哈希、MediaStore 与 SAF。

JVM 测试需设置 JSON_JAR 指向 org.json:json:20240303 的本地 jar，CHROME 指向本地 Chrome 或 headless shell，并在 Python 环境安装 Playwright。完成 SDK 直接构建后执行 bash tests/run.sh。网页和网络用例都在本地构造，不访问账号。执行 python evidence.py <安装包目录> 可复查输入文件摘要。用 Build Tools 的 dexdump -d 对照 Analysis.md 的指令地址。

仪器测试只用于干净的临时模拟器，避免影响已有任务。保留构建时相同的 KEY、PASS、A、B，执行以下命令。测试创建一张蓝色 PNG 并检查保存和回读，随后删除生成的测试图片。其测试代码不会打进正式 APK。

```bash
bash tests/storage.sh
adb install -r out/PinCollector.apk
adb install -r out/check/check.apk
adb shell am instrument -w local.pin.check/local.pin.StorageCheck
```
