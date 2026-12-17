# Simon Says

## Overview

Simon Says is a spatial memory game for PICO headsets. The app lights up and plays a growing sequence of 3D pieces, and the player repeats it by tapping them. Players choose a theme (Cubes, Presents, Mushrooms or Candy, each with its own models, sounds and music) and a difficulty (4, 5 or 6 pieces). Each theme's music loops in time with the game, and switching themes cross-fades to the new track on the beat. The app keeps the best streak for each difficulty, celebrates milestones, and is available in English and Chinese. The best streaks, the language and the music volume are saved on the device. The app needs no permissions.

Simon Says is made to be published on **PICO VibeLab**.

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
- **PICO Spatial Editor**: the 3D scene was authored in Spatial Editor and is already packed into `app/src/main/assets/` (`editor-asset.bundle`). Building the app does not need Spatial Editor.

### Build

| Tool | Version |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.13.2 |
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

- JDK 17 or newer. The Android Gradle Plugin 8.13 needs it to run; the code itself targets Java 11.
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install the app on a headset or emulator

The PICO Spatial SDK libraries are downloaded by Gradle from public Maven repositories; nothing else needs to be installed. If the `ANDROID_HOME` environment variable is not set, create a `local.properties` file in the project root with the path to the Android SDK:

```properties
sdk.dir=/path/to/Android/sdk
```

`local.properties` is machine-specific and is not checked in.

## Build

For testing, build the debug APK:

```bash
./gradlew :app:assembleDebug
```

It is written to `app/build/outputs/apk/debug/app-debug.apk`, signed with the local debug key, and can be installed on a headset or the emulator.

For publishing, build the release APK:

```bash
./gradlew assembleRelease
```

It is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. It is unsigned on purpose: PICO signs it when the app is published. The project has no release signing configuration.

## Project Structure

```
app/                     The application module
  src/main/java/…/vibelab/
    platform/            Application and launch activity
    content/             Game logic, 3D scene setup, panels, sound and music
    theme/               Theme and fonts
  src/main/assets/       The 3D scene, packed from Spatial Editor
  src/main/res/          Strings (English, Chinese), fonts, sounds, music, textures, icon
editor-asset/            Spatial Editor project with the source of the 3D scene (not part of the build)
licenses/                Licenses of the bundled fonts
```
