# CutCut

CutCut is an offline, zero-ML Android video editor in early development. This repository started empty; the [audit and architecture blueprint](docs/ARCHITECTURE.md) records the intended long-term design.


## Download and about the app

CutCut is a free, offline Android video editor for combining videos and photos into a shareable MP4. You can import media, arrange and trim clips, change aspect ratio and clip volume, preview, and export. It is an early pre-release; see the limitations below before relying on it.

Signed APKs will appear on the repository’s [Releases page](https://github.com/smfahadelahi/CutCut/releases) after the repository owner configures release signing. **No signed release has been published yet.** For the existing test build, use the GitHub Actions artifact instructions below.

For maintainers, [release and update instructions](docs/RELEASING.md) explain the one-time signing setup and how to publish a new APK when code changes. An installed APK does not update automatically when code is pushed.

## Current slice

The app imports videos and still images through the multi-select document picker with persisted read permission. Images default to 3 seconds and can be resized from 0.5 to 30 seconds. Provider return order determines clip order. The main track is backed by the Kotlin timeline engine, serialized in local `.cutcut` JSON. Version 1 single-video projects are migrated when loaded; edits autosave as version 2. The editor supports appending media, selecting clips, splitting at the playhead, ripple trimming/deleting, moving clips left/right, and session undo/redo. ExoPlayer previews a sequential playlist; export uses a Media3 Transformer sequence, with progress, cancellation and Gallery save/share. A project aspect-ratio selector applies a fit-to-frame presentation effect to the export and a matching preview container.

The editor uses millisecond timeline units (a 1000 Hz timebase), not video-frame-accurate source timing. Preview/export use clip ranges in milliseconds, and trim/split are subject to codec and container limitations. Export runs only while the editor is open, not in a foreground service. Android 8–9 requires storage permission for Gallery export; Android 10+ uses scoped storage. Persisted source URIs must remain readable. Some combinations of source formats may not export on every device.

This is **not complete Milestone 2A-2**. Per-video volume and mute are stored with the clip and have an editor control, PCM-16 preview processing, and per-item export processing. Speed and transform controls are not implemented. Preview gain changes apply to subsequently queued audio buffers; buffered audio and clip-transition timing can cause preview/export differences. Physical-device verification is still required, particularly across clip boundaries and varied audio formats. Text, thumbnails, pinch-to-zoom, center-locked timeline, draggable handles and frame-accurate stepping are also not implemented. The timeline uses tappable clip cards and a seek slider, not a Canvas NLE. Editing is limited to one contiguous main video track. There are no placeholder controls for unimplemented effects. No preview/export pixel or audio parity is claimed. Device testing is required.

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
4. Choose local videos or images, append clips, make edits, preview and export. Check the Movies/CutCut Gallery album on Android 10+. Share the finished video from the editor.

Check the latest Actions run for build and test results. Passing CI does not prove device playback or export correctness.

## Verification matrix

| Capability | Status |
|---|---|
| Timeline split, ripple trim/delete, reorder, history, JSON round-trip | Implemented; unit tests included |
| Mixed image/video preview, aspect ratio and Transformer export | Implemented; requires physical device testing |
| Per-video PCM-16 volume/mute | Wired to model, editor, preview and export; device and transition testing required |
| Speed, transforms, text overlays, thumbnails and precision NLE UI | Not implemented |
| Background export and stress testing | Not implemented |
| Signed-release workflow | Configured; requires signing secrets and a verified first release |

## Permanent product policy

CutCut is free for everyone: no subscriptions, in-app purchases, paid tiers, locked tools, export limits, watermarks, ads or account walls. Do not add billing, advertising, analytics or telemetry SDKs, or the `INTERNET` permission unless explicitly requested. The app must remain offline and private. Do not add upgrade, VIP, crown, watermark-removal or ad-unlock UI. These are requirements for future work, not claims that every planned editing feature is already implemented.
