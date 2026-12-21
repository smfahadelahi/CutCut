# CutCut

CutCut is an offline, zero-ML Android video editor in early development. This repository started empty; the [audit and architecture blueprint](docs/ARCHITECTURE.md) records the intended long-term design.

## Current slice

The Android app provides a single-video document picker with persisted read permission, local `.cutcut` JSON project files, a projects list (open, rename, duplicate, delete), ExoPlayer preview, seek, a start/end trim, and a Media3 Transformer MP4 export copied to MediaStore with a share action. Export runs only while the editor is open, **not** in a foreground service. Android 8–9 requires a storage permission for Gallery export; Android 10+ uses scoped storage. The source document must remain available and its provider must honor persistent access. The project store keeps URI references, not copies of media.

The trim is applied with **Apply trim**, which also saves it. Export uses the applied range, not uncommitted slider changes. Android's decoder/encoder support varies by device and source. Export is not guaranteed to be hardware accelerated, and source or output formats may be unsupported on some devices.

The standalone `core-model` and `core-timeline` JVM modules contain the earlier frame-based timeline implementation and tests. **The Android single-video editor does not yet use this model.** Multi-track editing/compositing, multi-select, image/audio/text overlays, speed, transforms, frame-accurate stepping, undo/redo, thumbnail timeline, project ratio/resolution controls, background export, Room and serialization libraries are not implemented. There are no controls pretending otherwise. This is not the complete requested Milestone 1 and is not production-ready.

## Build locally

Install JDK 17 and Android SDK Platform 35 (and set `ANDROID_HOME` or `sdk.dir` in `local.properties`). From the repository root:

```sh
./gradlew testDebugUnitTest :core-timeline:test assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The wrapper downloads Gradle 8.10.2 and Gradle resolves Android dependencies from Google and Maven Central; the app itself requires no account, network access, AI, or telemetry. On Windows use `gradlew.bat`.

## Build and download with GitHub Actions

1. Push the current branch to GitHub or open a pull request. The **Android build** workflow runs on pushes and pull requests. Alternatively open **Actions → Android build → Run workflow**, select the branch, and run it.
2. Open the completed workflow run. Check the **Test and build** step for errors.
3. In **Artifacts**, download **CutCut-debug-apk**, unzip it, and install `app-debug.apk` on an Android 8.0+ device (allow installs from the chosen file manager if prompted).
4. Choose a local video, apply a trim, preview and export. Check the Movies/CutCut Gallery album on Android 10+. Share the finished video from the editor.

No build or device test has been run in the current environment: it lacks a JDK and Android SDK. The workflow has been added but has not been run or verified here. Treat the first CI run and actual-device testing as required verification, not as a guarantee that this slice compiles or works on every device.

## Verification matrix

| Capability | Status |
|---|---|
| Android project and Actions workflow | Implemented; CI not yet run |
| Single video import, saved projects, preview, trim, MP4 export | Implemented; not built or device-tested |
| Timeline JVM model and unit tests | Implemented; tests not run here, not wired to editor |
| Multi-track editing and composition; effect tools | Not implemented |
| Background export, stress testing, release APK | Not implemented |
