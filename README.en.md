# CubeCoach · Offline AR Cube Coach

[简体中文](README.md) · English

> **[⬇ Download the APK · 0.15.0 UI preview](https://github.com/Ericreb/CubeCoach-Android/releases/download/v0.15.0/CubeCoach-0.15.0.apk)** · Android 8.0+ · [Install notes and SHA-256](https://github.com/Ericreb/CubeCoach-Android/releases/tag/v0.15.0)

Scan all six faces of a 2×2 or 3×3 cube with your Android phone. **AR arrows point to the layer to turn** on the live camera view. CubeCoach checks the turn before advancing to the next move. **Recognition, solving and move verification run offline** on your phone. No account required.

| Scan the colors | Follow the arrow | Finish the solve |
| :---: | :---: | :---: |
| <img src="docs/media/scan.jpg" width="230" alt="The rear camera labels the nine colors on one face of a 3×3 cube"> | <img src="docs/media/turn.webp" width="230" alt="A rightward turn of the bottom layer is verified and the remaining move count drops from 19 to 18"> | <img src="docs/media/solved.jpg" width="230" alt="The app reports a completed 3×3 solve in 19 moves"> |

[Watch highlights from a 3×3 solve · 20 s, silent MP4](docs/media/demo.mp4) · [All 8 screenshots and controls](docs/gallery.md)

This preview updates the home screen, scanning, color editor, guided practice and virtual cube. It uses the recognition and solving logic from 0.14.0. In one recorded test on Android 16, CubeCoach guided a 3×3 solve in 19 moves. You can also scramble a virtual cube and replay a solution without a camera. [Device observations and build checks](docs/validation-0.15.0.md)

[Development guide](docs/DEVELOPMENT.md) · [Architecture](docs/ARCHITECTURE.md) · [Version history](docs/README-0.14.0.md#范围与验证) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md)

The app and detailed guides are in Chinese. The instructions below include the labels you’ll see on screen.

## Try a physical cube

1. Tap **AR 还原** (AR solve) and allow camera access. Keep one complete face in view until the scan settles. Rotate the whole cube between scans, keeping its layers together.
2. On a **3×3**, start with any face. The center color identifies each face. On a **2×2**, pick a front face, then scan right, back, left, top and bottom in that order. Tap a thumbnail to review, rescan or correct a face.
3. After the rear camera scan passes validation, follow one instruction at a time. Tap the **AR 还原** title for help.

| On screen | What to do |
| --- | --- |
| Wide blue arrow | Rotate the whole cube to show an adjacent face. This rotation consumes no move. |
| Mint green arrow | Turn only the highlighted layer in the direction of the moving highlight. A 180° label means a half turn. |
| 正在核对 (checking) | Hold still and keep all four corners in view. The animation loops, so wait for verification before making another turn. |

Glare, fingers and motion blur can interfere with recognition. Try softer lighting, change your grip or enter colors manually. Front camera scans lead to 3D playback. During rear camera practice, you can preview the remaining moves in 3D from the upper right. Keep the physical cube still until you return to practice.

## Try the virtual cube

Tap **虚拟魔方** (virtual cube), then select **二阶** (2×2) or **三阶** (3×3). Swipe an outer row to turn a layer. Drag the empty space to rotate the view. Try **打乱** (scramble), undo or redo a move, then tap **自动还原** (solve). Pause playback, change the speed or jump to any move. The top-right menu lets you enter colors, reset the view or restore a solved cube.

## Camera and privacy

The [app manifest](app/src/main/AndroidManifest.xml) requests only camera permission. CubeCoach processes frames on the phone and works without an account or internet access. It keeps temporary state such as cell colors, the current face and scanning progress so Android can restore the screen. If you decline camera access, manual color entry and the virtual cube remain available.

When reporting a problem, share the color layout and steps first. If an image is essential, crop it to the cube and remove faces, notifications and location data.

## Build a debug APK

Install JDK 17, Android SDK Platform 35, Build Tools 34.0.0, NDK 27.3.13750724 and CMake 3.22.1. Set `JAVA_HOME` to the JDK and `ANDROID_HOME` to the SDK. Run the command for your system from the repository root. The first build needs internet access to download dependencies.

| System | Command |
| --- | --- |
| Windows PowerShell | `.\gradlew.bat :app:assembleDebug` |
| Linux or macOS | `./gradlew :app:assembleDebug` |

Gradle compiles the native C++ library from source. No previous APK or release signing key is required. The expected output is `app/build/outputs/apk/debug/app-debug.apk`. With one authorized test device connected and Platform Tools on your path, run `adb install app/build/outputs/apk/debug/app-debug.apk`.

A clean Gradle build passed on Ubuntu 24.04 for arm64-v8a, armeabi-v7a, x86 and x86_64. Linux C++ and JNI tests and Windows JVM and drawing tests also passed. Android instrumentation tests are still pending. The original 0.15.0 test APK used a separate packaging process. This preview uses the application ID `dev.cubecoach.vision.ui` and can coexist with 0.14.0. Android blocks an in-place update if the same application ID is signed with a different key.

## Optional ESP32-S3 experiment

The Android app works on its own. The [ESP32-S3 timing probe](docs/device.md) uses synthetic frames to measure detector timing and count correct results on the ESP32-S3-N16R8 target. The experiment does not use a physical camera. Hardware performance and network updates have not been validated on a board.

## License

Copyright © Ericreb. CubeCoach's original code, documentation, icons and interface assets are licensed under the [GNU General Public License version 3 only (GPL-3.0-only)](LICENSE). See [third-party notices](THIRD_PARTY_NOTICES.md) for third-party components and test dependencies.
