# 开发指南

本文对应 [CubeCoach](../README.md) 0.15.0。命令均从仓库根目录运行。开发 Android 功能无需 ESP32。只想检查识别或求解逻辑时，可以直接运行桌面测试。

[代码结构与数据流](ARCHITECTURE.md) · [设备复测清单](validation-0.15.0.md) · [参与贡献](../CONTRIBUTING.md)

## 构建 Android 调试包

### 环境

| 工具 | 版本及说明 |
| --- | --- |
| JDK | 17，设置 `JAVA_HOME` 并检查 `java -version` |
| Android SDK | Platform 35。调试构建按 [CI 配置](../.github/workflows/ci.yml)准备 Build Tools 34.0.0，使用 `adb` 时另装 Platform Tools |
| 原生工具链 | NDK 27.3.13750724、CMake 3.22.1，可在 Android Studio 的 SDK Manager 里选择具体版本 |
| 构建系统 | 仓库自带 [Gradle Wrapper 8.9](../gradle/wrapper/gradle-wrapper.properties)，[Android Gradle Plugin 8.7.3](../build.gradle) |
| 运行环境 | Android 8.0（API 26）及以上。后置摄像头用于实景跟练 |

用 Android Studio 打开包含 [settings.gradle](../settings.gradle) 的目录，或将 `ANDROID_HOME` 指向本机 SDK。首次构建需要网络下载依赖，应用运行时可离线使用。无需安装全局 Gradle，也无需准备旧版 APK 和发布密钥。

Windows PowerShell

```powershell
.\gradlew.bat --version
.\gradlew.bat :app:assembleDebug
```

Linux 或 macOS

```sh
./gradlew --version
./gradlew :app:assembleDebug
```

**验证状态**　在 Ubuntu 24.04 全新检出后，按 [Android 模块](../app/build.gradle) 和 [CMake 配置](../app/src/main/cpp/CMakeLists.txt) 编译四种 ABI，调试构建已通过。Windows 和 macOS 上的 Gradle 构建仍待复测，详见[本版验证记录](validation-0.15.0.md)。

成功时预计生成 `app/build/outputs/apk/debug/app-debug.apk`，其中的 `libcoach.so` 由当前 C++ 源码编译。若使用 Android Studio，可选中 `app` 模块和测试设备启动。使用命令行时，先确认 `adb devices` 只列出一台已授权测试设备，再运行以下命令。

```sh
adb install app/build/outputs/apk/debug/app-debug.apk
```

安装后应看到「AR 还原」和「虚拟魔方」。建议先在虚拟魔方里打乱并播放解法，再试后置相机。可对照[真机演示和截图](gallery.md)检查界面。请在目标手机上复测识别和计步，尤其注意二阶魔方、手指遮挡和光照变化。

### 常见问题

| 现象 | 先检查什么 |
| --- | --- |
| Gradle 用错 Java 版本 | 比对 `java -version` 和 Wrapper 的 `--version` 输出，检查终端的 `JAVA_HOME` 与 Android Studio 的 Gradle JDK 设置 |
| 找不到 SDK、NDK 或 CMake | 核对 `ANDROID_HOME` 或项目根目录 `local.properties` 的 `sdk.dir`。用 SDK Manager 的详细版本列表安装指定版本 |
| 在 Unix 上运行 Wrapper 提示无执行权限 | 用 `sh ./gradlew :app:assembleDebug` 运行检出的脚本 |
| 同包名安装提示签名不兼容 | 对比两个构建的签名来源。可改用空白模拟器或其他测试设备，保留原应用与数据 |
| 改过原生代码但行为未变 | 确认安装的 APK 来自当前 Gradle 输出路径。历史 Windows 打包脚本会复制旧版原生库 |

### 如何选择构建路径

| 用途 | 入口 | 是否重新编译 C++ |
| --- | --- | --- |
| 修改应用、求解器或相机算法 | 上述 Gradle 调试构建 | 是 |
| Linux x86_64 上手动打包 | [tools/build-apk.sh](../tools/build-apk.sh)，需 Bash、zip、JDK、SDK 和 NDK，脚本默认使用 Build Tools 35.0.1 | 是 |
| 核对 0.15.0 历史交付方式 | [tools/build-auto.ps1](../tools/build-auto.ps1)，需精确匹配的 0.14.0 APK 和自备签名 | 否，沿用四个 ABI 的旧库 |

两个手动打包脚本都把结果写到 `out/CubeCoach-0.15.0.apk`。在同一工作区先后运行会覆盖前一个手动构建的产物。Linux 脚本还会重新创建 `out/package`，默认使用 `out/coach-debug.keystore` 调试签名。请把该目录留给脚本使用。

调试签名仅供开发。通用步骤见 [Android 命令行构建说明](https://developer.android.com/build/building-cmdline)。不要提交密钥、口令、本地 SDK 配置或构建产物。原测试包的构建记录见[版本核对](validation-0.15.0.md)。

## 找到要改的代码

Java 代码在 [dev.cubecoach.vision](../app/src/main/java/dev/cubecoach/vision)，应用 ID 为 `dev.cubecoach.vision.ui`。启动入口由 [AndroidManifest.xml](../app/src/main/AndroidManifest.xml) 指定。跨模块追踪一次扫描或验步时，可对照[数据流图](ARCHITECTURE.md)。

| 场景 | 入口与职责 |
| --- | --- |
| 首页和虚拟魔方 | `LandingActivity` 分流，`HomeActivity` 管理虚拟操作和 3D 播放，`CubeView` 负责显示和触摸 |
| 相机录入 | `InputActivity` 协调录入和填色，`Feed` 取帧，`Engine` 经 [bridge.cpp](../app/src/main/cpp/bridge.cpp) 调用原生视觉代码，`Scan` 与 `FaceAlignment` 处理色格和朝向 |
| 离线求解 | [Puzzle.java](../app/src/main/java/dev/cubecoach/vision/Puzzle.java) 经 [puzzle_jni.cpp](../app/src/main/cpp/puzzle_jni.cpp) 调用 [core/puzzle.cpp](../core/puzzle.cpp) |
| 实景跟练 | `Practice` 组织跟练，`Guidance` 和 `Follow` 处理换面、验步，`PracticeHints` 组织等待提示，`GuideArrow`、`PivotArrow` 与 `ArrowLight` 显示方向 |
| 可选硬件实验 | [firmware](../firmware) 使用合成画面评估检测器。目标为 ESP32-S3-N16R8，未实板验证。详见[测速范围与构建方法](device.md) |

## 按改动选测试

| 改动 | 环境和命令 | 覆盖范围 |
| --- | --- | --- |
| C++ 检测或求解 | Linux，C++17 编译器，`sh tests/run.sh` | 检测、求解、短路径和跟踪 |
| Java 与原生库交互 | Linux，C++17 和 JDK，设好 `JAVA_HOME` 后运行 `sh tests/jni.sh` | 编译并加载主机版原生库，运行桥接与跟练测试 |
| 计步和遮挡逻辑 | Windows PowerShell，JDK 17，`.\tests\auto-jvm.ps1` | 使用参考 Puzzle 和模拟输入，不验证生产 JNI |
| 箭头高光和方向 | Windows PowerShell，JDK 17，`.\tests\arrow-ui.ps1` | Java2D 几何回归，真实布局和手势需另测 |
| 相机、权限和交互 | [手机检查表](validation-0.15.0.md) | 标注机型、系统版本、镜头、光照和实测现象 |
| ESP32 分区 | Python 3，`python3 tests/partitions.py` | 校验分区边界与 OTA 槽大小，不能证明实机升级可靠 |

[CI 工作流](../.github/workflows/ci.yml)包含 Linux 主机回归、ESP32 分区检查、Windows JVM 与箭头测试和 Android 调试构建。是否通过应以对应提交的运行结果为准。Windows 的两组测试需要 `JAVA_HOME` 指向 JDK 17，在项目根目录运行即可，无需连接设备。

[Android 仪器测试](../tests/android/FrameTest.java)是独立的测试工程，使用合成像素替换相机输入。只运行 Gradle 调试构建不会执行这组测试。历史测试结果及适用范围见 [0.14.0](validation-0.14.0.md) 和 [0.15.0](validation-0.15.0.md)。

遇到识别问题时先记下阶数、六面色序、当前可见面、指引方向、实际动作和剩余步数。若只改求解器，优先用固定局面和动作序列构造回归用例，不需要先录制视频。
