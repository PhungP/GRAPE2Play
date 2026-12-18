# WiiM Mode — Protected Audio Engine Files

Date: 2026-12-18 · Repo `spike-usb-s4b` @ `efc795d` (3.8.6 / versionCode 149) · Method: keyword search of `app/src/main` (AudioTrack, media3/ExoPlayer, AudioProcessor, Usb*, AudioManager/AudioDevice, Dsd/Dop/Flac, MediaCodec/Extractor, BitPerfect) plus reading the headers/doc-comments of each hit. Responsibilities are taken from file headers and class structure (**[S]**); where a file was not read in full, the dependency column is **[I]**.

All paths are relative to `app/src/main/java/com/grape/play/` unless prefixed. Every file below: **WiiM Mode modification = FORBIDDEN** (no edits, no new imports of WiiM types into it, no signature changes, no reformatting).

Protection levels: **Critical** = sits in the PCM/DSD sample path or owns the output device; a bug can change sound or break bit-perfect. **High** = feeds/controls the engine or the external-renderer playback path, or reports bit-perfect status. **Normal (listed for completeness)** = adjacent, safe to *read*.

## A. Critical (sample path / output ownership) — 24 entries
| File | Responsibility | Dependencies | Level | WiiM mod |
|---|---|---|---|---|
| `Playback.kt` (705 lines; `object Playback`, `DataSourceFactoryHolder`) | Single owner of the ExoPlayer instance, queue, shuffle/repeat, error/retry, local output routing (`setPreferredAudioDevice`), sink format capture, and the **remote-renderer switch** `setTarget()` | media3 ExoPlayer, `DspProcessor`, `LevelProcessor`, `PlayLogic`, `Decoders`, `UpnpController`, `CastController`, `AudioSettings`, `BitPerfect*` | Critical | Forbidden |
| `Decoders.kt` | FLAC/DSD/PCM decoders glue: `ReaderSource`, `Decoders`, `DecodeDataSource` (ExoPlayer DataSource wrapper) | `FlacPcm`, `DsdPcm`, `PcmStream`, `ByteSource`, `RemoteReader` | Critical | Forbidden |
| `FlacPcm.java` (542) | Pure-Java FLAC decoder to PCM | `PcmStream`, `ByteSource` | Critical | Forbidden |
| `DsdPcm.java` (276) | DSD→PCM conversion (DSF/DFF) | `PcmStream`, `ByteSource` | Critical | Forbidden |
| `DopPcm.java` (120) | DSD-over-PCM (DoP) packing | `PcmStream` | Critical | Forbidden |
| `PcmStream.java` | PCM stream interface incl. damaged-frame accounting | — | Critical | Forbidden |
| `ByteSource.java` | Random-access byte source for decoders | — | Critical | Forbidden |
| `Dsp.kt` (`DspParams`, `DspProcessor : BaseAudioProcessor`) | 10-band EQ, preamp, L/R balance in the ExoPlayer audio chain | `DspMath.java` | Critical | Forbidden |
| `DspMath.java` | Biquad/headroom math (unit-tested) | — | Critical | Forbidden |
| `LevelProcessor.kt` | Pass-through PCM meter + reports real PCM format to output | `Playback` | Critical | Forbidden |
| `AudioSettings.kt` | Persisted audio options (DSD mode, device key, remote DSD mode, etc.) | `SafePrefStore`, `DeviceMatch` | Critical | Forbidden |
| `DeviceMatch.java` | Saved output-device ↔ `AudioDeviceInfo` matching | — | Critical | Forbidden |
| `MixerPlan.java` | Pure logic for Android 14+ mixer attributes (USB bit-perfect) | `BitPerfect` | Critical | Forbidden |
| `UsbBitPerfect.kt` | "Android USB Bit-perfect" via `AudioManager` mixer attributes; owns `AudioTrack` probing | `MixerPlan`, `BitPerfect`, `AudioAttributes` | Critical | Forbidden |
| `UsbIsoNative.kt` | JNI bridge to `libgrapeusb` (isochronous USB OUT) — spike branch | `cpp/usb_iso.cpp` | Critical | Forbidden |
| `UsbClaimProbe.kt` | Spike S1: claims/releases a DAC interface via `UsbManager` | `UsbIsoNative`, `UsbDescParser` | Critical | Forbidden |
| `UsbClockProbe.java` | Spike clock/rate probing logic | `UsbDescParser` | Critical | Forbidden |
| `UsbDescParser.java` | USB Audio Class descriptor parser | — | Critical | Forbidden |
| `PlayLogic.java` | Queue/shuffle/error decision table used by `Playback` | — | Critical | Forbidden |
| `DecodeHealth.kt` | Per-file integrity state of decoded data | `PcmStream` | Critical | Forbidden |
| `app/src/main/cpp/usb_iso.cpp` | Native isochronous USB writer | libusb-free usbfs | Critical | Forbidden |
| `app/src/main/cpp/tone_core.h` | Native tone/clock core | — | Critical | Forbidden |
| `app/src/main/cpp/CMakeLists.txt` | Builds `libgrapeusb` | — | Critical | Forbidden |
| `app/build.gradle.kts` (dependencies, `ndk`, `externalNativeBuild`, `abiFilters`) | Pins media3 1.3.1, arm64-only native build | — | Critical | Forbidden (also forbidden by Phase 0: no Gradle change) |

## B. High (feeds / controls / verifies the engine; external-renderer path)
| File | Responsibility | Dependencies | Level | WiiM mod |
|---|---|---|---|---|
| `BitPerfect.java` | Bit-perfect evaluation (VERIFIED/NOT_VERIFIED/NOT_BIT_PERFECT/UNKNOWN) | `MixerPlan` | High | Forbidden |
| `BitPerfectProbe.kt` | Read-only collection of route/sink/mixer evidence | `AudioManager`, `AudioTrack` info | High | Forbidden |
| `BitPerfectUi.kt`, `UsbBitPerfectUi.kt` | Bit-perfect dialogs | `BitPerfect*` | High | Forbidden |
| `UsbDescriptorDump.kt`, `UsbDiagnostic.java`, `UsbDiagnosticCollect.kt` | USB diagnostics | `UsbManager` | High | Forbidden |
| `OutputPage.kt` | "Audio output" page: local sinks + stream devices (the Renderer picker UI) | `Playback.setTarget`, `Renderers`, `AudioSettings` | High | Forbidden (WiiM gets its own screen) |
| `HiRes.kt`, `HiResBadge.kt` | HI-RES classification/badge (pure) | — | High | Forbidden |
| `Probe.kt` | Real file format probing (FLAC/WAV header, `MediaExtractor`) | `MediaExtractor` | High | Forbidden |
| `Signal.kt` | Signal-path text (DoP-to-UPnP etc.) | `BitPerfect`, `AudioSettings` | High | Forbidden |
| `Spectrogram.kt`, `SpectrumInsight.kt`, `SpectrumDialog.kt` | Offline spectral analysis (decoder-driven) | `FlacPcm`, `DsdPcm` | High | Forbidden |
| `BackgroundAccess.kt` (`PlaybackService`, `Keepalive`) | Foreground media-playback service, wake/wifi locks | `Playback` | High | Forbidden |
| `MediaSessionBridge.kt`, `HidMediaKeys.kt`, `MediaKeyPolicy.java`, `HidKeyGate.java`, `HidAttachQuarantine.java` | MediaSession + hardware media keys → `Playback` | `Playback`, `UsbManager` (HID) | High | Forbidden |
| `StreamServer.kt` | Local HTTP server that serves the app's own files (raw or DoP/PCM-converted) to external renderers | `Remote.reader`, `DsdPcm`, `DopPcm`, `AudioSettings` | High | Forbidden |
| `UpnpAv.kt` (`UpnpController`) | AVTransport/RenderingControl controller used when the output target is a UPnP renderer (incl. WiiM) — **GRAPE2Play-as-source** path | `Http.client`, `StreamServer`, `Renderers` | High | Forbidden (WiiM Mode is *not* an extension of this class) |
| `CastClient.kt` (`CastController`) | Google Cast controller | `Renderers` | High | Forbidden |
| `RemoteControl.kt` (`RemoteController`, `RemoteHealth`, `RemoteStats`) | Base class for external renderer control + health state | — | High | Forbidden |
| `Renderers.kt` (`Renderer`, `Renderers.discover`) | Cast/UPnP renderer discovery, **persists known devices in prefs `renderers`** | `Mdns`, `Http`, `AppLog` | High | Forbidden (read via adapter only; see audit §Reuse) |
| `QueueOps.java`, `QueueSession.java`, `QueueStore.java`, `QueuePersist.kt`, `QueueWindow.java` | Queue model/persistence consumed by `Playback` | media3 `MediaItem` types in `QueueOps` | High | Forbidden |
| `DeviceRegistry.java`, `DeviceCatalog.java`, `DeviceVerification.java`, `DeviceProfiles.kt`, `DeviceCatalogUi.kt`, `DeviceRegistryUi.kt`, `assets/device_catalog.tsv` | Device catalog / bit-perfect verification evidence (already lists WiiM models) | `BitPerfect` | High | Forbidden to edit; WiiM Mode may *read* the catalog for display only |

## C. Normal (adjacent; read-only for WiiM Mode unless noted)
`Models.kt` (`Screen` enum, `Track`, `Tab`) — **the one non-protected file that Phase 2+ must touch** (add a `Screen` value) together with `MainActivity.kt`'s `when(screen)` and `Chrome/QuickHub` entries; see audit doc §UI integration. `Remote.kt` (`Http`, `RemoteReader` file readers), `Mdns.kt`, `AppLog.kt`, `CoverCache.kt`, `CoverResolver.kt`, `Components.kt`, `Themes.kt`, `Lang*.kt`, `TvRemote.kt`/`PhoneInput.kt` (TV-to-phone control; **not** WiiM), `Updater.kt`.

## D. Explicit no-modification rules
1. No file in sections A and B may appear in `git diff` of any WiiM phase. A diff guard (see baseline doc §5) enforces this.
2. WiiM code must not import `Playback`, `Decoders`, `Dsp*`, `LevelProcessor`, `MixerPlan`, `Usb*`, `BitPerfect*`, `StreamServer`, `UpnpController`, `CastController`, `RemoteController`, or any `androidx.media3.*` class.
3. WiiM Mode must not call `Playback.setTarget(...)` and must not create a `Renderer` object for WiiM playback. WiiM plays by itself; GRAPE2Play only controls and monitors it.
4. WiiM Mode must not write the SharedPreferences `renderers`, `audio`/`dsp` stores or any `AudioSettings` key. It owns its own prefs file (e.g. `wiim_mode`).
5. WiiM Mode must not bind to, start, or alter `PlaybackService`/`Keepalive`, `MediaSession`, or audio focus. Entering WiiM Mode must not stop local playback implicitly **unless** a documented, user-visible, outside-engine action (UI-level `Overlay`/navigation only) decides so; any pause of local playback must go through an already-public entry point chosen in Phase 1 design review, never by editing `Playback`.
6. No changes to `AndroidManifest.xml` permissions, `build.gradle.kts` deps/ABI, package names, versionCode/versionName in Phase 0 and (unless separately approved) later phases.
7. Native code and USB spike code stay untouched; WiiM Mode must not claim any USB interface.

## E. Count
Section A: 24 entries (20 Kotlin/Java sources, 3 native/CMake files, `app/build.gradle.kts`). Section B: 38 files (some rows group several files; includes `device_catalog.tsv`). Total protected = **62 files** (Critical 24, High 38), counted by hand from the tables.

## F. Caveat
`Renderers.kt`, `UpnpAv.kt`, `OutputPage.kt` are classed High, not Critical, because they do not touch samples locally — but they are the path by which GRAPE2Play already plays *to* a WiiM (as a UPnP renderer). Touching them risks regressing that feature, hence Forbidden.
