# CutCut: audit and architecture blueprint

## Phase 0 — repository audit

Audited the tracked tree at initial commit `7f2e7eb`: it contains only `README.md`. There are no Android, Flutter, web, C++, rendering, timeline, native binding, dependency, or test modules to evaluate. There is no existing app to rebrand or media engine to port.

| Area | Decision | Rationale |
|---|---|---|
| README / project identity | Refactor | Preserve the project name and replace the placeholder with build and status documentation. |
| Android app, timeline, renderer, audio, export | Build new | No implementation exists to keep or replace. |
| Dependencies / AI / cloud | None found | There are no dependency manifests or SDKs in the tracked tree. New code must stay offline and exclude ML, telemetry and cloud SDKs. |
| Tests and CI | Build new | None exist. |

The execution environment has neither a JDK nor an Android SDK, so an Android build or device validation cannot be performed here. No performance or codec compatibility claims are made.

## Phase 1 — blueprint

Intended Gradle modules: `:app` (entry point and dependency wiring), `:core-model` (versioned immutable project schema), `:core-timeline` (editing commands, frame math and history), `:core-engine-gl` (EGL and render graph), `:core-audio-dsp` (deterministic mixing/DSP), `:core-export` (encoder and foreground service), `:feature-editor`, and `:feature-projects`. Modules should only be introduced when they contain a working implementation, not empty placeholders; the current implementation status is in the README.

### Project model

Persist a versioned `CutCutProject` with an ID, name, frame-rate rational, canvas size and ordered tracks. `Track` has a stable ID, type, visibility/lock/mute state and clips. `Clip` has an ID, source URI or nested `CompoundClip`, timeline start and duration in integer project frames, source in-point and rational speed. `Keyframe` stores a frame, value and interpolation (linear, easing or cubic Bezier). `Mask` stores geometry, feather and inversion. `ColorGrade` and `AudioDspChain` contain ordered, versioned deterministic parameters. `CompoundClip` references a nested timeline with cycle detection. Use half-open intervals `[start, end)` and checked arithmetic; source timestamps need explicit rational conversions. Never persist runtime codec, surface, or URI-permission objects.

Save atomically (temporary file, fsync, rename), version the JSON and migrate explicitly; maintain persistable URI grants and report missing sources. A Room index is a rebuildable cache, not the source of truth. Command history is per-project; slider gestures form a single transaction. Limit persisted history only by an explicit product policy, not silent truncation.

### Render and decoder design

A single graph description and shader implementation must be used for preview and export: decode OES texture → source transform → clip effects/mask/color → ordered compositing → output transform. EGL resources are owned by a dedicated render thread and released on lifecycle changes; output surfaces have separate EGL surfaces but share graph semantics. Define a fixed color-space, timestamp, scaling and rounding policy before claiming pixel parity; encoder color conversion and device GPU differences can otherwise prevent exact parity.

A bounded, device-aware decoder pool leases codecs only to clips intersecting the playhead or a short pre-roll window. Prioritize visible layers, release idle leases on seek/background, and handle codec allocation failures gracefully (software fallback or explicit degraded preview). Decoders and SurfaceTextures are paired and released on their owner thread. Use byte-budgeted LRU thumbnail caching, cancellation and bounded queues; no hard-coded assumption about available codec count.

### Audio design

Decode PCM into timestamped bounded buffers, resample to a canonical sample rate, apply per-clip gain/pan and deterministic DSP, then mix tracks with headroom and a defined limiter/output conversion. Preview and export share the same graph and parameter evaluation. A sidechain envelope reads the designated dialogue bus; it must not depend on ML. Real-time callbacks must avoid allocation, blocking IO and locks. Offline render and real-time paths require sample-alignment and numerical regression tests.

### Delivery gates

Phase 2 needs persistence, actual media import, preview and editing tests before further UI. Phases 3–4 need independently tested render/DSP features, not nonfunctional controls. Phase 5 requires device codec testing, real foreground export, cancellation/cleanup, SDK 35 notification and foreground-service permissions, and verified debug/release builds. No component in this blueprint should be represented as already implemented.

### Initial implementation constraints

The initial model is deliberately smaller than the target schema: clips are 1×, source and timeline frame units are assumed identical, tracks disallow overlapping clips, and ripple delete only affects the chosen track. Source-duration validation is not possible without media metadata. Kotlin read-only lists are not deep immutable: callers must not mutate their backing collections; production state should use persistent collections or defensive ownership. The in-memory history is not persisted and is not a substitute for the planned command transactions.

## Permanent free and private product policy

CutCut must remain 100% free: no subscriptions, in-app purchases, paid tiers, locked effects or tools, export limits (including 4K/60fps when supported), watermarks, ads or login/account walls. Do not integrate billing (including Google Play Billing or RevenueCat), ad, analytics or telemetry SDKs. Do not add the `INTERNET` permission unless explicitly requested. Keep the app offline and private. Do not display PRO/VIP/crown badges, upgrade prompts, watermark-removal prompts or ad-to-unlock controls. A CI policy check catches a limited set of prohibited dependencies, permissions and visible strings; it is not a substitute for reviewing every dependency and UI change.
