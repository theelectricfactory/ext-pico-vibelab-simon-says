# Simon Says

## Overview

Simon Says is a spatial memory game for PICO headsets. The app lights up and plays a growing sequence of 3D pieces, and the player repeats it by tapping them. Players choose a theme (Cubes, Presents, Mushrooms or Candy, each with its own models, sounds and music) and a difficulty (4, 5 or 6 pieces). The app tracks the best streak for each difficulty, celebrates milestones, and is available in English and Chinese.

## Tech Stack

### Platform

- **PICO OS 6**, Spatial SDK app.
- **Volumetric WindowContainer** (shared space), configured in `AndroidManifest.xml`: 1300 × 1000 × 500 dp volume, uniform resizing, base panel hidden.
- 2D UI as panels attached to the 3D scene: setup (theme, difficulty, language, music volume), stats, game over, round banner, milestone tag and celebration effects.

### Language and SDK

- **Kotlin** 2.0.0
- **Jetpack Compose**, through PICO SpatialUI's own Compose runtime
- **PICO Spatial SDK** 6.2.8 (BOM `com.pico.spatial:bom`):
  - `com.pico.spatial.core:core`: entity-component system, 3D materials, textures, lights and loading of the packed scene bundle.
  - `com.pico.spatial.ui:platform`: app entry point (`SpatialLaunchActivity`) and conversion between dp and physical units.
  - `com.pico.spatial.ui:foundation`: the WindowContainer and `SpatialView` that host the 3D content and panels, tap gestures on 3D entities, hover effects and controller haptics.
  - `com.pico.spatial.ui:design`: `PicoTheme`, typography and text components.
- **PICO Spatial Editor**: the 3D scene lives in the `editor-asset` module and is packed into the APK by the `com.pico.spatial.tools` Gradle plugin, version 6.2.2.

### Build

| Tool | Version |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.11.2 |
| Java (source and target) | 11 |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

- ElevenLabs
- Tripo AI
- Figma Make
- Weavy
- Blender
- OpenAI

## AI Model

Claude Opus 5.5 (Anthropic)

## Requirements and Setup

- PICO Spatial SDK 6.2 installed, including the Spatial Editor 6.2
- JDK 17 or newer. The Android Gradle Plugin 8.x needs it to run; the code itself targets Java 11.
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator

Create a `local.properties` file in the project root with the paths to the Android SDK and to the PICO SDK root. The `editor-asset` module needs the PICO SDK root to pack the 3D scene. For example, on macOS:

```properties
sdk.dir=/path/to/Android/sdk
spatial.tools.dir=/path/to/PICO/sdk
```

`local.properties` is machine-specific and is not checked in.

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Each build repacks the Spatial Editor scene automatically.

A release build (`./gradlew :app:assembleRelease`) needs its own signing configuration, which is not included in this project.

## Project Structure

```
app/                     The application module
  src/main/java/…/vibelab/
    platform/            Application and launch activity
    content/             Game logic, 3D scene setup, panels, sound and music
    theme/               Theme and fonts
  src/main/res/          Strings (English, Chinese), fonts, sounds, music, textures, icon
editor-asset/            Spatial Editor project with the 3D scene, packed into the APK
```
