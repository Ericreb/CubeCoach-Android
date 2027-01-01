# 第三方组件与署名

CubeCoach 自有代码采用 [GPL-3.0-only](LICENSE)。下列组件保留各自的版权和许可。这里按源码树中的用途列出，具体 APK 和固件还需按实际构建产物核对。

## 随源码提供的构建工具

[Gradle Wrapper 8.9](https://github.com/gradle/gradle/tree/v8.9.0) 包括 [gradlew](gradlew)、[gradlew.bat](gradlew.bat) 和 [gradle-wrapper.jar](gradle/wrapper/gradle-wrapper.jar)。启动脚本保留了原作者的版权声明。随仓库提供的 [Gradle 许可和第三方声明](gradle/GRADLE-LICENSE.txt) 与 [上游 8.9.0 的 LICENSE](https://github.com/gradle/gradle/blob/v8.9.0/LICENSE) 一致，包含 Apache License 2.0 和各组件的许可信息。

Wrapper 根据[配置文件](gradle/wrapper/gradle-wrapper.properties)下载 Gradle 发行包。更换版本时，可在 [Gradle 官方校验值](https://gradle.org/release-checksums/)分别核对 Wrapper JAR 和发行包。Wrapper 只在构建机运行。

## Android 应用

| 组件 | 用途与分发范围 |
| --- | --- |
| LLVM Project 的 libc++ | [Android 模块](app/build.gradle)指定 NDK 27.3.13750724 和 `c++_static`。[CMake](app/src/main/cpp/CMakeLists.txt) 构建 `libcoach.so` 时会静态链接所需的 C++ 运行库代码。[Linux 打包脚本](tools/build-apk.sh)也请求静态链接。参见 [Android NDK 说明](https://developer.android.com/ndk/guides/cpp-support)及 [Apache 2.0 与 LLVM 例外条款](https://github.com/llvm/llvm-project/blob/main/libcxx/LICENSE.TXT)。 |
| Android 平台 | Java 层调用 Android 系统 API，原生库链接系统数学库 `libm`。设备系统提供这些接口。 |
| 构建工具 | [Android Gradle Plugin 8.7.3](build.gradle)、JDK 17、Android SDK、NDK 和 CMake 由构建环境提供。各工具按其发行方的许可使用。 |

原始 0.15.0 测试包使用 [Windows 打包脚本](tools/build-auto.ps1)，从指定的 0.14.0 APK 提取四种架构的原生库。[比对记录](docs/core-match-0.15.0.json)可用于核对文件内容。若要分发 APK，请核对构建所用 NDK 的许可声明、各架构实际链接的组件和对应源码。旧包的文件摘要只能证明文件是否一致。

## 可选的桌面测试和数据

这些工具和数据需要单独准备。Android 应用的构建和运行均不依赖它们。

| 项目 | 用途与来源 |
| --- | --- |
| [kociemba 1.2.1](https://pypi.org/project/kociemba/1.2.1/) | 作者 muodov，上游标注 [GPLv2](https://github.com/muodov/kociemba/blob/master/LICENSE)。[独立测试](tests/independent.py)在 Python 中导入其块模型，生成局面、调用独立进程 `out/puzzle` 并回放答案。应用的求解入口见 [core/puzzle.cpp](core/puzzle.cpp)。本仓库不附带该 Python 包。 |
| [Pillow](https://github.com/python-pillow/Pillow/blob/main/LICENSE) | PIL 和 Pillow 的原作者及贡献者，MIT-CMU 许可。[照片测试](tests/stills.py)用它读取 JPEG、校正方向及缩放。 |
| [rubiks-cube-images](https://github.com/jansonsaj/rubiks-cube-images/tree/32e648145f14639610cf4881f81236facfd46fc4) | Copyright © 2021 jansonsaj，[MIT 许可](https://github.com/jansonsaj/rubiks-cube-images/blob/32e648145f14639610cf4881f81236facfd46fc4/LICENSE)。[早期评测](docs/validation.md)使用 103 对照片与标注。源码树不包含原始照片或标注包。 |
| [FFmpeg](https://ffmpeg.org/legal.html) | [视频回放实验](docs/validation-0.7.0.md)用命令行工具提取测试帧。适用许可随 FFmpeg 的具体编译选项而变化。 |

## 可选的 ESP32-S3 实验

[测速实验](docs/device.md)使用 Espressif Systems 的 ESP-IDF 5.4.2。[固件配置](firmware/main/CMakeLists.txt)引用 `esp_timer`、`app_update`、`heap` 和 `esp_psram`。ESP-IDF 的原始代码采用 [Apache License 2.0](https://github.com/espressif/esp-idf/blob/v5.4.2/LICENSE)，其中第三方组件另有许可。发布固件时，请对照实际链接清单和 [ESP-IDF 5.4.2 版权与许可说明](https://docs.espressif.com/projects/esp-idf/en/v5.4.2/esp32s3/COPYRIGHT.html)核对各组件声明。
