# CutCut

**CutCut is a free, offline Android video editor** for putting videos and photos together into an MP4. It is built with Kotlin, Jetpack Compose and AndroidX Media3. Editing happens locally: there are no watermarks, ads, subscriptions, accounts or AI features.

> **Early pre-release:** the app is still under development. Playback and export depend on your device and media formats, and the current build has not been fully tested on physical devices.

## What you can do

- Import multiple videos and still images from your device.
- Arrange clips on a single timeline with thumbnail previews; split, trim, ripple-delete and reorder them.
- Undo and redo edits, adjust image duration and choose the project aspect ratio.
- Set per-video volume or mute, preview your edit, and export an MP4 to Gallery for sharing.
- Save `.cutcut` projects locally; source files must remain accessible at their original locations.

**Why CutCut?** Keep your work on your device, edit without an internet connection, and export without a watermark or a paid plan. The app uses Android media APIs for local playback and export; editing speed varies by device and footage.

## Download and install

1. Open the [GitHub Releases page](https://github.com/smfahadelahi/CutCut/releases). Once a signed pre-release is published, download its `CutCut-release.apk` asset.
2. On Android 8.0 or newer, open the APK and allow installs from your browser or file manager if Android asks.
3. Open CutCut, choose local media, edit, and export. On Android 10+ the exported MP4 is saved in `Movies/CutCut`.

**A signed release is not available until the repository owner configures signing and publishes one.** Test builds can also be downloaded as `CutCut-debug-apk` from a successful [Android build workflow](https://github.com/smfahadelahi/CutCut/actions/workflows/android-build.yml) run; debug builds are not guaranteed to update cleanly to signed releases.

### Updating the app

Download and install a newer signed release over the old one. Android requires the same application ID and signing certificate and a non-decreasing version code. The release workflow assigns increasing codes; maintainers must retain the original signing key. Repository code changes do **not** update an APK already installed on a phone—you need to publish and install a new APK. There is no automatic in-app updater.

A previously installed debug build may have a different certificate. Uninstalling it may be necessary and **deletes app-local drafts**. CutCut currently has no project-backup feature; export finished videos and retain source files first. Gallery exports are separate from app-local drafts. See [release and update instructions](docs/RELEASING.md).

## Current limitations

The timeline uses milliseconds, not frame-accurate source timing, and supports one contiguous main track. Speed controls, transforms, text, overlays, simultaneous tracks, precision gestures and background export are not implemented. The thumbnail strip uses approximate keyframes; video thumbnails are unavailable on Android 8.0 (API 26) to avoid full-resolution frame allocations. Preview and export parity is not guaranteed: buffered audio can affect volume changes at clip transitions. Export requires the editor to remain open, and some source formats or device codecs may fail. On Android 8–9, Gallery export requests storage permission. Projects store URI references, not copies of media.

## Development status

The editor still previews and exports only one main track. The core timeline now has independently tested operations to add visual tracks, place/move clips across them, and query active clips; these operations are **not yet integrated into project storage, editor UI, preview or export**. This foundation is not multi-track editing or compositing. Audio tracks, text tracks, overlays, transitions, effects and professional export controls remain future work.

## Tech stack

- Kotlin and Jetpack Compose / Material 3
- AndroidX Media3 ExoPlayer, effects and Transformer
- Kotlinx Serialization for local JSON projects; Gradle Kotlin DSL
- Android 8.0+ (API 26); target and compile SDK 35

## Build and test

Install JDK 17 and Android SDK Platform 35, configure `ANDROID_HOME` or `sdk.dir` in `local.properties`, then run:

```sh
./gradlew testDebugUnitTest :core-timeline:test assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The Gradle wrapper downloads build dependencies from Google and Maven Central; the app itself does not require network access. See [the architecture](docs/ARCHITECTURE.md) for the audit and longer-term design. Repository owners can set up signed release automation using [docs/RELEASING.md](docs/RELEASING.md).

## Permanent product policy

CutCut is free: no subscriptions, in-app purchases, paid tiers, locked tools, export limits, watermarks, ads or account walls. Do not add billing, advertising, analytics or telemetry SDKs, or the `INTERNET` permission unless explicitly requested. The app must remain offline and private. Do not add upgrade, VIP, crown, watermark-removal or ad-unlock UI. These are requirements for future work, not claims that every planned editing feature is already implemented.
