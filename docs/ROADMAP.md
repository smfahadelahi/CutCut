# CutCut editor roadmap and verification gates

CutCut aims for a capable, original, free and offline multi-track editor, not a copy of CapCut's proprietary code, assets or branding. This document distinguishes implemented pieces from planned work; no stage is complete merely because an APK builds.

## Current state

- App: document-based video/image import; one contiguous main track; split, trim, ripple delete, reorder, session undo/redo; ratio, volume/mute, ExoPlayer preview, Transformer MP4 export and local JSON.
- This branch adds lazy clip thumbnails and pure visual-track placement/move/active-window operations. The app still saves and renders **one main track**. The new model operations are not yet multi-track UI or compositing.
- Thumbnail extraction is approximate (video sync frames), bounded by a 12 MiB cache and one background decoder. API 26 shows video clip labels instead of allocating a full-resolution frame. Unsupported or inaccessible media also falls back to labels. Real-device performance and image orientation require testing.
- Existing timing uses milliseconds and assumes 1× source playback. Gain updates may differ at preview clip boundaries; export is foreground-only. Neither performance nor preview/export parity is established.

## Delivery sequence

1. **Editing state and persistence:** rational video frame rates, explicit timebases and source ranges; schema migrations; safe missing-media handling; multiple video/overlay/audio/text tracks; atomic commands across tracks; autosave and history tests. Do not load multi-track projects into the current single-track renderer.
2. **Timeline and UI:** visible multi-lane editor, temporal zoom and scrub, thumbnail/waveform caches, selection, trim, drag, reorder, snapping and haptics. Verify frame boundaries, gesture cancellation, large timelines and rotation on real devices.
3. **Compositing and audio:** bounded active-window decoder pool; GPU preview/export graph; deterministic image/video overlays, text and audio mixing. Verify overlapping clips, layer order, A/V synchronization, output fidelity, memory and codec exhaustion.
4. **Editing tools:** crop/transform, speed, transitions, color, text/subtitles, keyframes, stickers and voiceover. Each feature requires shared preview/export semantics and tests before exposing its control.
5. **Export:** tested device-capability negotiation for 720p–4K and 30/60fps, foreground service and cancellation/cleanup, progress, Gallery insertion, and reliable signed updates. Unsupported formats must be reported rather than silently downgraded.

Each stage needs automated unit/instrumentation tests, a successful Android build, and a recorded physical-device smoke test covering import, editing, saving/reopening, preview and export. A CI build alone cannot verify Android hardware codecs or rendering. Preserve offline operation, no AI/ML, no ads, no login, no subscriptions and no watermarks.
