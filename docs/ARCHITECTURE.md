# CubeCoach 0.15.0 的代码结构

[项目首页](../README.md) · [开发与测试](DEVELOPMENT.md) · [验证记录](validation-0.15.0.md)

从 [LandingActivity](../app/src/main/java/dev/cubecoach/vision/LandingActivity.java) 打开「AR 还原」或「虚拟魔方」。两条路径共用同一个 C++ 求解器。实景跟练还需要判断镜头看到了哪一面、当前动作是否完成，以及下一条提示应该画在哪里。

下图中的箭头表示数据或操作的流向。Android 侧代码在 [Java 目录](../app/src/main/java/dev/cubecoach/vision)，原生核心在 [core](../core)。

```mermaid
flowchart TD
    A["LandingActivity · 首页"] -->|AR 还原| B["InputActivity · 扫描与填色"]
    A -->|虚拟魔方| C["HomeActivity · 虚拟操作与 3D 播放"]
    C -->|手动填色| B
    D["Feed · 相机帧"] --> E["Engine 与 bridge.cpp · 原生识别"]
    E -->|网格与色格| B
    B -->|通过校验的局面| F["Practice · 实景跟练"]
    B -->|手动录入或前置相机| C
    C --> G["Puzzle 与 puzzle_jni.cpp"]
    F --> G
    G --> H["core/puzzle.cpp · 校验、转动与求解"]
    E -->|实时观察| I["Follow 与 Guidance · 核对动作和换面"]
    I --> F
    F -->|剩余步骤预览| C
```

## 从一次扫描追到一次计步

1. **取帧。** [Feed](../app/src/main/java/dev/cubecoach/vision/Feed.java) 读取最近的相机帧，传入亮度、色度平面及步长。[Engine](../app/src/main/java/dev/cubecoach/vision/Engine.java) 通过 [bridge.cpp](../app/src/main/cpp/bridge.cpp) 调用 C++ 处理图像。排查方向或镜像时，先检查相机朝向与画面旋转。
2. **拼出六面。** [InputActivity](../app/src/main/java/dev/cubecoach/vision/InputActivity.java) 管理相机录入、重拍和手动填色。`Scan` 处理当前面，`CaptureFusion` 累积部分可见的三阶色格，`FaceAlignment` 检查各面的旋转方向。若把同一组色格改成手动录入也无法通过校验，优先检查六面排列和朝向。
3. **计算解法。** [Puzzle](../app/src/main/java/dev/cubecoach/vision/Puzzle.java) 经 [puzzle_jni.cpp](../app/src/main/cpp/puzzle_jni.cpp) 调用 [core/puzzle.cpp](../core/puzzle.cpp)。[Practice](../app/src/main/java/dev/cubecoach/vision/Practice.java) 还会针对部分三阶局面比较起手和握法，尽量少换面。一般三阶解法不保证步数最少。
4. **选提示和验步。** `Sight` 生成观察候选，`Follow` 结合连续帧核对实际动作，`Guidance` 决定何时等待或换面。确认动作后，`Practice.advance()` 更新局面和步骤索引。`GuideArrow` 和 `PivotArrow` 分别绘制转层与换面提示。只看到高光循环或整颗转向时，不能据此判定完成了一步。
5. **预览。** [HomeActivity](../app/src/main/java/dev/cubecoach/vision/HomeActivity.java) 接收局面及剩余步骤，交给 `CubeView` 做 3D 演示。预览期间没有实物验步，返回跟练后应从进入预览时的实物状态继续。

## 构造一个能复现的局面

求解器按 `URFDLB` 排列上、右、前、下、左、后六面。逐面正对该面，从上到下、每行从左到右记录颜色。二阶需要 24 格，三阶需要 54 格。每次只换观察面，不拧层。记录问题时请同时给出朝上的面和朝向镜头的面。

动作编码是 `3 × 面序号 + 转法序号`，两个序号均从 0 开始。转法按顺时针 90°、180°、逆时针 90° 排列，顺逆均以正对该面为准。

| 动作 | 面序号 | 转法序号 | 动作编码 |
| --- | --- | --- | --- |
| `R` 右面顺时针 | 1 | 0 | 3 |
| `F2` 正面半圈 | 2 | 1 | 7 |
| `F′` 正面逆时针 | 2 | 2 | 8 |

例如，报告「正面半圈提前计步」时，可以附上起始局面、指令 `F2`、转到 90° 时的步数和完成 180° 后的步数。这样可以分别检查半程误判与完成后漏判。

## 哪些代码进了应用

- [Android CMake 配置](../app/src/main/cpp/CMakeLists.txt)把 JNI 桥和 C++ 核心编成 `libcoach.so`。排查原生改动时用 Gradle 全源码构建。
- [JVM 测试替身](../tests/reference/Puzzle.java)仅用于桌面回归。要验证真实的 JNI 和 C++ 路径，运行 [Linux 主机测试](../tests/jni.sh)。
- [ESP32-S3 测速程序](../firmware/main/main.cpp)单独构建，使用 `core/scene.cpp` 生成输入，测量 `core/vision.cpp` 的检测器。Android 运行时无需连接开发板。实验边界见[设备说明](device.md)。
