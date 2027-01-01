# CubeCoach · 离线 AR 魔方教练

简体中文 · [English](README.en.md)

> **[⬇ 下载 APK · 0.15.0 界面测试版](https://github.com/Ericreb/CubeCoach-Android/releases/download/v0.15.0/CubeCoach-0.15.0.apk)** · Android 8.0 及以上 · [安装说明与校验值](https://github.com/Ericreb/CubeCoach-Android/releases/tag/v0.15.0)

用 Android 手机扫一遍魔方的六个面，跟着**实景 AR 箭头**拧手里的魔方。CubeCoach 会看你拧了哪一层，确认动作后才进入下一步。二阶和三阶都能用，**识别、求解和动作核对全在手机上完成**，无需联网或登录。

| 相机识别色格 | 实景跟练与核对 | 六面还原 |
| :---: | :---: | :---: |
| <img src="docs/media/scan.jpg" width="230" alt="后置相机识别三阶魔方，九个色格各有颜色标注"> | <img src="docs/media/turn.webp" width="230" alt="实拍动图，按箭头将下排向右拧，核对后剩余步数由 19 减至 18"> | <img src="docs/media/solved.jpg" width="230" alt="三阶魔方还原完成，本次用了 19 步"> |

[三阶真机演示节选 · 20 秒静音 MP4](docs/media/demo.mp4) · [全部 8 张截图与操作说明](docs/gallery.md)

本版更新了首页、扫描、填色、跟练和虚拟魔方界面，沿用 0.14.0 的识别与求解核心。一次 Android 16 真机实测中，应用引导用户用 19 步还原三阶魔方。手边没有实物时，也可以打乱虚拟魔方，逐步回放解法。[查看实测与构建记录](docs/validation-0.15.0.md)

[从源码构建](docs/DEVELOPMENT.md) · [代码结构](docs/ARCHITECTURE.md) · [历史版本](docs/README-0.14.0.md#范围与验证) · [参与贡献](CONTRIBUTING.md) · [安全反馈](SECURITY.md)

## 第一次使用

### 手边有魔方

1. 点「AR 还原」，允许使用相机。让一个完整的面入镜，停稳后再换面。录入期间握住整颗魔方一起转，保持各层的相对位置。
2. **三阶**可任选起始面，按中心色区分各面。**二阶**先选正面，再按右、后、左、上、下的顺序录入。可点缩略图核对、重拍或修正。
3. 后置相机录入并通过校验后，跟着提示操作。每次只做一个动作。遇到不清楚的提示，点「AR 还原」标题查看说明。

| 画面提示 | 你要做的动作 |
| --- | --- |
| 蓝色宽箭头 | 整颗换面，让相邻面朝向镜头。换面本身不计步。 |
| 薄荷绿箭头 | 只拧标出的一层，沿高光前进方向转。标有 180° 时转半圈。 |
| 正在核对 | 保持当前姿势，让四角入镜并移开遮挡。高光会循环播放，已拧过的动作不要重复。 |

反光、遮挡和运动模糊都可能影响识别。可调整光线或握法，再尝试手动收录或填色。前置相机录入后使用 3D 还原。后置跟练时也能从右上角预览剩余步骤，预览期间保持实物不动，返回后再继续。

### 先玩虚拟魔方

点「虚拟魔方」，选「二阶」或「三阶」。沿最外排划动来转层，拖动空白处来换视角。试着打乱、撤销或重做，再点「自动还原」。播放时可以暂停、调速和跳到指定步骤。右上角菜单提供手动填色、视角复位和恢复六面整色。

## 相机与隐私

[应用清单](app/src/main/AndroidManifest.xml)仅声明相机权限。画面在手机上处理，无需联网或登录。界面重建时，应用会用暂存的色格、当前面和录入进度恢复操作。拒绝相机权限后仍能手动填色或玩虚拟魔方。

报告识别问题时，请优先提供色格排列和操作顺序。若需要图片，请只保留魔方区域，并去除人脸、通知、位置等个人信息。

## 从源码构建

准备 JDK 17、Android SDK Platform 35、Build Tools 34.0.0、NDK 27.3.13750724 和 CMake 3.22.1。把 `JAVA_HOME` 和 `ANDROID_HOME` 分别指向 JDK 和 SDK，在仓库根目录运行对应命令。首次构建需要下载依赖。

| 系统 | 调试构建 |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleDebug` |
| Linux 或 macOS | `./gradlew :app:assembleDebug` |

Gradle 从源码编译 C++ 核心，无需旧版 APK 或发布密钥。输出为 `app/build/outputs/apk/debug/app-debug.apk`。这条路径已在 Ubuntu 24.04 上验证。原始 0.15.0 测试包采用另一套打包流程。环境配置、安装和测试步骤见[开发指南](docs/DEVELOPMENT.md)。

应用 ID 为 `dev.cubecoach.vision.ui`，可与 0.14.0 并装。签名不同的同包名构建无法直接互相覆盖。

## 可选的 ESP32-S3 实验

手机应用可独立运行。[ESP32-S3 测速实验](docs/device.md)面向 ESP32-S3-N16R8，用合成图测量检测器的耗时和正确次数。实验未接入实物相机，也没有实板性能或联网升级验证结果。

## 许可证

Copyright © Ericreb。CubeCoach 自有代码、文档、图标和界面素材采用 [GNU GPL 第 3 版（仅此版本，GPL-3.0-only）](LICENSE)。第三方组件和测试依赖见[第三方声明](THIRD_PARTY_NOTICES.md)。
