# WiiM Mode — Phase 0 Architecture Audit

Date: 2026-12-18 · Repo `spike-usb-s4b` @ `efc795d1722cbb833960b706f2f6248e778f7768` · source `3.8.6` / versionCode 149 · Phase 0 = documentation only; no code, Gradle, manifest, version, commit or push changes.

Evidence tags: **[S]** source read · **[T]** automated test run · **[H]** real hardware · **[I]** inferred, not verified. Related: `WIIM_MODE_PROTECTED_FILES.md`, `WIIM_MODE_API_RESEARCH.md`, `WIIM_MODE_BASELINE_TESTS.md`.

## 1. Executive summary
- GRAPE2Play is a single-module Android app (`:app`, package `com.grape.play`), ~26k lines of Kotlin/Java in one flat package, Compose UI, media3 ExoPlayer 1.3.1, OkHttp 4.12, arm64-only native USB library **[S]**.
- WiiM Mode can be built as an **independent LAN module** that never touches the Audio Engine. No new permissions or Gradle dependencies are required **[S]**: `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE` are already declared; `usesCleartextTraffic=true`; OkHttp and `org.json`/XmlPull are available.
- The repo **already** plays *to* a WiiM as a generic UPnP renderer (`Renderers`, `UpnpController`, `StreamServer`) and has WiiM entries in the device catalog. That is a different feature (GRAPE2Play as the source). WiiM Mode is the opposite direction (WiiM as source; GRAPE2Play as remote + monitor). The two must not share mutable state.
- Biggest risks: (1) WiiM API details are largely community-documented and unverified on real hardware (see API doc); (2) self-signed HTTPS on WiiM needs a scoped trust override; (3) flat package + a single-activity `Screen` enum means a small, unavoidable edit to non-protected UI-integration files (`Models.kt`, `MainActivity.kt`, `MobileApp.kt`); (4) no test coverage of any networking today.
- Baseline: core suite **10418 pass / 0 fail**; Gradle `:app:testDebugUnitTest` **227 pass / 0 fail / 2 skipped**, build successful **[T]**.

## 2. Current architecture findings
### 2.1 Structure and build **[S]**
- `settings.gradle.kts`: root `GRAPEPlay`, one module `:app`. `compileSdk 34`, `targetSdk 34`, `minSdk 26`, Kotlin JVM 17, Compose compiler 1.5.14, `abiFilters arm64-v8a`, NDK 26.3 / CMake 3.22.1. No `gradlew` committed.
- Dependencies: Compose BOM 2024.06, activity-compose 1.9.0, media3-exoplayer 1.3.1, smbj, commons-net, okhttp 4.12, tvprovider, zxing; JUnit 4.13.2 for tests. **No** coroutines artifact is declared explicitly yet coroutines are imported everywhere (transitive via Compose/activity-ktx) — WiiM code can use them, but must not assume `kotlinx-coroutines-test`.
- Manifest: single `MainActivity` (LEANBACK_LAUNCHER + LAUNCHER, `singleTask`, handles configChanges), `PlaybackService` (foreground, mediaPlayback), two exported ContentProviders for the TV launcher, a FileProvider.

### 2.2 UI / navigation **[S]**
- Single activity. `Models.kt`: `enum class Screen { NOW, LIB, PLAYLISTS, SOUND, SOURCES, OUTPUT }`. `MainActivity.setContent` keeps `var screen by remember { mutableStateOf(Screen.LIB) }` and a `when (screen)`; phones use `MobileApp(...)` with a bottom nav (`NavItem`), TV uses pages + `Chrome.kt`/`QuickHub`. Dialogs are driven by a global `Overlay` object of `MutableState` flags (spectrum, info, media, quick, exit).
- TV detection: `UiModeManager` or `FEATURE_LEANBACK`; `Device.tv`.
- Key handling: `MainActivity.dispatchKeyEvent/onKeyDown/onKeyUp` (burn-in touch, key log hook, media keys), Compose `onPreviewKeyEvent/onKeyEvent` in `Components.kt`, `NowPlayingScreen`, `SoundScreen`, `NowSym`, `SciFi`; `OutsideTap.kt` contains a KeyDown/KeyUp gate to ignore stray KeyUp events (a known Android TV issue the project already hit: "TrackMenu" reports). WiiM UI must reuse these focus/key conventions and the same ignore-stray-KeyUp discipline.
- Localisation: `Lang*.kt`, `LogLang*` translate Vietnamese strings at display time; new UI strings need Vietnamese + English entries.
- Themes: several Now Playing styles (`Themes.style`, Glass/Sym/Sci-Fi). A WiiM Now Playing screen should have one theme-neutral layout in Phase 3 rather than clone all styles.

### 2.3 Playback state **[S]**
`object Playback` (ExoPlayer owner) exposes `MutableStateFlow`-like `playing`, `position`, `duration`, `queue`, `index`, `remote` (current `Renderer?`), `outName`. `RemoteStats.health` carries remote link health. WiiM Mode must have its **own** state holder and must never write these.

### 2.4 Persistence, logging, errors **[S]**
SharedPreferences everywhere (`renderers`, `SafePrefStore`, `SafeJsonStore`, atomic JSON stores); `AppLog.i/w` (rotating 2×384 KB file + RAM ring, URL-sanitising, LAN log share, crash capture); errors surface as `Playback.error` strings and localised log lines. `Updater.kt` downloads APKs from GitHub (unrelated).

### 2.5 Existing network pieces **[S]**
| Piece | File | Notes |
|---|---|---|
| Shared HTTP client | `Remote.kt` `object Http.client` (OkHttp, 10 s connect, 30 s read) | Callers derive with `newBuilder()` (pattern already used) |
| SSDP multicast + /24 unicast sweep | `Renderers.kt` (private `searchOn`, `sweepOn`, `probeHost`, `localAddrs`) | Heavy: ~4.5–7 s, 8 threads, ~250 UDP packets/NIC; **private**, tied to `Renderer` + prefs side effects |
| SSDP for MediaServer | `Upnp.kt` | Simple version; also private helpers |
| Device description parser | `Renderers.describe`, `Upnp.describe` (XmlPull) | Private; extracts name/UDN/AVTransport+RenderingControl URLs, maker/model via regex |
| mDNS | `Mdns.kt` (`Mdns.browse(service, ms)`, public) | Custom, queries all NICs; already proven because NsdManager unreliable on old TVs |
| UPnP SOAP | `UpnpAv.kt` (`UpnpController.soap`, private), `Upnp.once` | Not reusable as-is (embedded in the playback controller) |
| Known-device memory | `Renderers.loadKnown(ctx)` (public) → prefs `renderers` | WiiM devices found by existing scans appear here with `maker`/`model` |
| Multicast lock | each scan acquires `createMulticastLock(...)` non-ref-counted and releases in `finally` | Good pattern to copy |
| Cast TLS | `CastClient.kt` uses a trust-all `X509TrustManager` for Cast sockets | Precedent for scoped TLS override; copy the idea, not the code |
| Artwork | `CoverCache.kt`, `CoverResolver.kt` (LRU by bytes; keyed by track/folder/user), `CoverSearch.kt` | Keys are `Track`-based; WiiM needs URL-keyed cache |
| Coroutines/threads | Scans: `coroutineScope { async(Dispatchers.IO) }`; controllers: single-thread executor `grape-remote`; StreamServer: cached thread pool | |
| Tests | `run_core_tests.sh` pure-Java + Gradle JUnit; **no** networking tests | See baseline doc |

## 3. Reuse classification
| Component | Class | Decision |
|---|---|---|
| `Http.client` (OkHttp base) | Reusable without modification | `Http.client.newBuilder()...` for WiiM; **do not** reuse its `connectionPool`/dispatcher limits blindly — create a dedicated `OkHttpClient` derived from it with own timeouts and a host-scoped trust manager |
| `Mdns.browse("_linkplay._tcp.local.")` | Reusable without modification | Optional discovery source; note it acquires no MulticastLock itself — caller must (as `Renderers.castMdns` does) |
| `AppLog` | Reusable without modification | Tag `"WiiM"`; never log URLs with secrets (already sanitised) |
| Multicast-lock pattern | Reusable as pattern | Re-implement in WiiM scanner |
| `Renderers.loadKnown(ctx)` | Reusable through an adapter (read-only) | Seed WiiM candidate list (filter `maker`/`model` contains "WiiM"/"Linkplay"); never call `Renderers.discover` (it mutates `renderers` prefs and runs a heavy scan, and its `miss` accounting would be corrupted) |
| `DeviceCatalog` / `device_catalog.tsv` WiiM entries | Reusable through an adapter (read-only) | Display capability hints only; must not feed back into bit-perfect evidence |
| SSDP M-SEARCH send/receive | Must be implemented independently | Existing code is private and intertwined with `Renderer`; write a small `SsdpScanner` (multicast only, optional unicast probe to a known IP; **no /24 sweep**) |
| UPnP description parsing | Must be implemented independently | Different needs (UDN, `upnp_uuid`, PlayQueue service, URLBase) |
| SOAP client | Must be implemented independently | WiiM adds GENA + proprietary actions |
| Artwork loading | Must be implemented independently | URL-keyed byte-bounded LRU + disk-less memory only (or a small file cache under `cacheDir/wiim`); can reuse the `CoverResolver` *concept*; **do not** pass WiiM art through `CoverResolver`/`CoverCache` (keys/semantics tied to library tracks, and `CoverCache` persists search results) |
| `UpnpController`, `RemoteController`, `Renderers.discover`, `StreamServer`, `Playback.setTarget`, `CastController` | Must not be reused | They implement "GRAPE2Play streams to renderer". Reusing them would couple WiiM Mode to the Audio Engine/queue |
| `TvRemote.kt` (`TvLink`, `PairServer`, `PhoneInput`) | Must not be reused for WiiM | Phone↔TV pairing for GRAPE2Play itself; unrelated protocol |

## 4. Proposed WiiM Mode architecture
### 4.1 Placement
The repo has one flat package. Recommended: keep the flat-package convention at the **file** level but give the module its own sub-package `com.grape.play.wiim` (and sub-packages below) so the dependency rule is enforceable by a grep/diff guard. No new Gradle module in early phases (a new module would require Gradle edits — forbidden in Phase 0, and risky later). Revisit if the module grows.

```
com.grape.play.wiim
├── discovery/  WiiMDiscovery, SsdpScanner, DeviceDescriptionParser, MdnsSource(optional)
├── device/     WiiMDevice, WiiMDeviceRegistry, WiiMDeviceProfile
├── api/        WiiMApiClient, WiiMHttpTransport(interface)+OkHttpTransport, WiiMEndpointResolver, WiiMResponseParser, HexText
├── model/      WiiMPlaybackState, WiiMTrackMetadata, WiiMAudioInfo, WiiMCapabilities
├── control/    WiiMPlaybackController, WiiMVolumeController, WiiMQueueController(read-only first)
├── monitor/    WiiMStatusMonitor (poll + optional GENA), WiiMSignalMonitor, UpnpEventSubscriber
└── ui/         WiiMDeviceSelector, WiiMNowPlaying, WiiMRemote, WiiMQueueScreen, WiiMSettings
```
Pure-logic classes (`model`, `api` parsers, `HexText`, GENA state machine, profile tables) should be **plain Java/Kotlin without Android imports** so they can join `run_core_tests.sh`.

### 4.2 Dependency direction
`ui → control/monitor → api/discovery → device/model`. `model` and `api` parsers depend on nothing in the app. The only allowed imports from the rest of the app: `Http` (via adapter), `AppLog`, `Mdns`, localisation helpers, theme/components for UI. **Forbidden imports**: everything in `WIIM_MODE_PROTECTED_FILES.md` §D.2. Enforce by a simple CI grep.

### 4.3 Data flow
```
SSDP/mDNS/known IP ─► WiiMDiscovery ─► WiiMDeviceRegistry (UUID-keyed, last IP, profile)
                                             │ select
WiiMStatusMonitor ◄── WiiMApiClient (HTTPS httpapi.asp) ◄── WiiMHttpTransport
   ▲ poll 1 s (foreground)      ▲ also UpnpEventSubscriber (optional, GENA)
   └─► StateFlow<WiiMPlaybackState>  ─►  WiiMNowPlaying / WiiMRemote (UI)
UI intent ─► WiiMPlaybackController/Volume ─► WiiMApiClient ─► (optimistic update, reconcile on next poll)
```
State: one `StateFlow<WiiMUiState>` per selected device (connection, playback, metadata, audioInfo, capabilities, error). Immutable data classes; single writer = monitor/controller.

### 4.4 UI integration points (minimal, non-protected)
1. `Models.kt`: add `Screen.WIIM` (and possibly `WIIM_DEVICES`). Adding an enum value forces every exhaustive `when(screen)` to be updated: known sites `MainActivity.kt` (TV pages), `MobileApp.kt` (phone). **Verify exhaustiveness in Phase 2 with a compile.**
2. Entry: one tile/button in `QuickHub`/`LibraryScreen` header or `Chrome.kt` menu → `screen = Screen.WIIM`. Never in `OutputPage.kt` (protected).
3. Back handling: reuse `BackHandler` pattern (phone) and the TV back key path in `MainActivity.onKeyDown`.
4. Lifecycle: monitor starts when the WiiM screen is composed *and* app is resumed (`LifecycleEventObserver` / `LocalLifecycleOwner`), stops on pause. No foreground service for WiiM in v1 (would need manifest `foregroundServiceType` choices → out of scope).
5. TV: D-pad focus order: device selector → transport row → volume → secondary; every focusable via `focusable()`+`onPreviewKeyEvent` with the stray-KeyUp gate from `OutsideTap`. Large (≥ 4 m) typography for Now Playing; artwork square ≥ 40 % of height. Layouts keyed on `LocalConfiguration`/`Device.tv`, validated at 1080p and 4K (density-independent units).

### 4.5 Device lifecycle
`Unknown → Discovered → Resolving(description) → Online(profile detected) → Selected/Monitoring → Degraded (n failures) → Offline(retry back-off) → Forgotten`. Identity = `uuid` (HTTP `getStatusEx`) cross-checked with UPnP UDN; IP is a cached attribute re-resolved on failure (DHCP). Persist selected device UUID + last IP + scheme/port in a **new** prefs file `wiim_mode`.

### 4.6 Error handling
Typed results (`Ok / Unsupported / Timeout / Unreachable / BadResponse / TlsError`) from `WiiMApiClient`; never throw into UI. Unknown-command → mark capability absent in `WiiMCapabilities` for that device. Exponential back-off 2 s→30 s with jitter; UI shows last-known data greyed with "offline since…". All parsing defensive (hex fallback, number strings, `unknow` sentinels, µs vs ms positions).

### 4.7 Network security
- Only talk to private-range addresses (RFC1918/link-local) learned via LAN discovery or typed by the user; reject public IPs and redirects to other hosts.
- TLS: self-signed device certs → **per-host trust override** implemented as a `HostnameVerifier` + `X509TrustManager` bound to the selected device's IP only, in a dedicated `OkHttpClient`; never change `Http.client` or any global default; never reuse the Cast trust-all manager.
- No credentials involved on WiiM; do not log full artwork URLs with query strings.
- Callback server for GENA (if used): bind to the Wi-Fi interface address only, random port, accept only from the device IP, size-limit and time-limit bodies, stop when leaving the screen. Cleartext traffic is already globally allowed (`usesCleartextTraffic=true`), so no config change is needed.
- Treat all device-supplied strings (titles, URLs) as untrusted: length caps, no HTML interpretation, validate art URL scheme (`http/https`) and host == device IP or allow-listed CDN with size cap (e.g. ≤ 4 MB, decode with `inSampleSize`).

### 4.8 Testing strategy
See baseline doc §5: pure-logic tests in `run_core_tests.sh` (parsers with captured fixtures, mapping tables, GENA state machine with fake clock), transport fake, protected-file diff guard, manual hardware matrix, soak test.

## 5. Android TV / Google TV compatibility findings
| Topic | Finding |
|---|---|
| SDK | `minSdk 26`, `targetSdk 34`. Primary target Android 12 (API 31) is inside range. No Android 14-only API required for WiiM Mode **[S]**; avoid `ConnectivityManager.registerBestMatchingNetworkCallback`(API 31+ fine but not needed), avoid `NEARBY_WIFI_DEVICES`/`FOREGROUND_SERVICE_*` additions |
| Permissions | Already present: INTERNET, ACCESS_NETWORK_STATE, ACCESS_WIFI_STATE, CHANGE_WIFI_MULTICAST_STATE. Local-network permission prompts do not exist on Android 12 TV; Android 16+ "local network access" is not in this project's target scope **[I]** — revisit when `targetSdk` is raised |
| MulticastLock | Must be held while listening for SSDP/mDNS replies on Wi-Fi; existing code acquires non-ref-counted and releases in `finally` — copy. Unicast (HTTP, SOAP, GENA callbacks) needs no lock. On Ethernet-only TV boxes multicast works without the lock; scanning over all NICs (`localAddrs`) as existing code does is required for dual-NIC boxes |
| Wi-Fi lifecycle | Many TV boxes keep Wi-Fi in power-save; SSDP UDP gets dropped (project notes: devices "not answering SSDP"). Hence: cache IP+UUID, re-probe by unicast HTTP to the cached IP (`getStatusEx`) before multicast; discovery must be user-triggerable and run ≤ ~5 s |
| Background | WiiM monitor runs only while the screen is visible. `PlaybackService` / `Keepalive` (protected) are not to be reused. Doze/App Standby irrelevant while foreground. A "keep screen on" flag for the Now Playing screen is a Compose window flag (UI-level) — beware burn-in: the app already has `BurnIn.kt` (OLED/LED protection); a static Now Playing screen for hours must reuse its idea (slow pixel shift / dim) **[I]** |
| D-pad/focus | Existing convention: Compose `onPreviewKeyEvent`, stray KeyUp gate, `Overlay` dialogs. Every WiiM control must be D-pad reachable; OK/Enter = activate; Left/Right on a slider = ±step with key-repeat acceleration; Back = leave. Avoid long-press-only actions |
| Density / resolution | Compose dp-based; `MainActivity` already handles `configChanges density|screenSize` and text scale (phones 0.8). Provide two layouts: TV (10-ft) and phone; test 1080p and 4K at `uiMode` television |
| Artwork caching | Memory LRU by bytes (e.g. 8–16 MB) keyed by URL; downsample to display size; avoid disk persistence initially. Art hosts may be HTTP/HTTPS; handle TLS errors by showing placeholder |
| Reconnection | Network callback (`ConnectivityManager.NetworkCallback`, API 21+) to pause polling when no network and trigger re-resolution on regain |
| Long-running screen | Poll cost: 2 small GETs/s ≈ negligible, but cap parallel in-flight to 1 per device, cancel on pause, reuse keep-alive connection. Watch for memory growth from art bitmaps and leaked callback sockets; soak test 4 h |
| Both modes at once | Local playback via Audio Engine can run while WiiM Mode is open. Policy decision needed (Phase 1 design review): does opening WiiM Mode pause local playback? Default recommendation: **no implicit change**; show a banner "Local playback is running" |

## 6. Technical risks
| # | Risk | Severity | Mitigation |
|---|---|---|---|
| R1 | API behaviour differs across models/firmware; many commands only community-documented | High | Capability probing per device, profile table, fallbacks (API doc §7), real-device capture first |
| R2 | Official PDF unread in Phase 0 | Medium | Read manually in Phase 1 before coding |
| R3 | Self-signed TLS handling done wrong → global trust-all | High | Dedicated client, IP-scoped verifier, code-review checklist, unit test for verifier |
| R4 | `Screen` enum change breaks exhaustive `when` or touches large TV/phone UI files | Medium | Small, isolated PR; compile; screenshot-compare existing screens |
| R5 | Accidental coupling to Audio Engine / `renderers` prefs | High | Package boundary + diff/grep guard; own prefs file |
| R6 | GENA subscriptions silently die / callback unreachable (TV on different VLAN, Wi-Fi isolation) | Medium | Polling baseline; events optional |
| R7 | SSDP unreliable on TV Wi-Fi power-save | Medium | Cached IP/UUID, unicast probe, manual IP entry |
| R8 | Hex/encoding/units quirks (hex titles, µs positions, `&` in XML) | Medium | Fixture-driven parser tests |
| R9 | Burn-in / memory during multi-hour Now Playing | Medium | Reuse BurnIn concept, soak test |
| R10 | Zero existing network tests; no instrumented tests | Medium | Add pure-logic tests; manual matrix |
| R11 | Wording/UX confusion: "Output → WiiM" (existing) vs "WiiM Mode" (new) | Low | Distinct names and entry points; one-line explainer in UI |
| R12 | Flat package: nothing prevents imports of protected classes | Medium | CI guard script |

## 7. Recommended implementation sequence
| Phase | Scope | Touches existing files? |
|---|---|---|
| 0 | This audit (done) | Only 4 new docs |
| 1 | Real-device API capture + read official PDF; fixtures; decide polling/GENA & loopmode tables. **Still no UI.** Pure parsers + tests (`wiim/api`, `wiim/model`) with transport interface | `run_core_tests.sh` list only |
| 2 | Discovery + registry + HTTP client (scoped TLS) + `WiiMStatusMonitor`; debug-only log screen | none protected |
| 3 | Now Playing UI (read-only), TV+phone, artwork, offline states; `Screen.WIIM` entry | `Models.kt`, `MainActivity.kt`, `MobileApp.kt`/`QuickHub` (small) |
| 4 | Controls: play/pause/next/prev/seek/volume/mute; optimistic UI | none |
| 5 | Repeat/shuffle (after calibration), source info, signal monitor, settings, manual IP | none |
| 6 | Queue (read-only if viable), EQ presets, multiroom view (read) — each capability-gated | none |
| 7 | UPnP eventing (optional), soak/hardware matrix, release prep | none |

Gate after every phase: core suite + Gradle unit tests unchanged-or-higher; protected-file diff empty; manual playback regression (local FLAC/DSD via TV output and UPnP-to-WiiM) when any phase touches UI files.

## 8. Unresolved questions (for the maintainer)
1. Which WiiM models/firmware does the maintainer own for hardware validation (Ultra? Mini?)?
2. Should WiiM Mode coexist with local playback, and should entering it pause local audio?
3. Is a phone-only first release acceptable, or must TV D-pad ship in the first UI phase?
4. Vietnamese + English strings both required from the first UI phase?
5. Is adding the `wiim` sub-package inside `app` acceptable (vs a Gradle module)?
6. Branch policy: this work sits on spike branch `spike-usb-s4b`; WiiM work should likely branch from `main`/3.8.6 release line instead — confirm.

## 9. Implementation status (updated 2026-12-18)
- **Phase 1 done**: `wiim/api` (HexText, MiniJson, WiiMResponseParser, WiiMEndpointResolver, WiiMLoopMode, WiiMHttpTransport) and `wiim/model`; tests and boundary guard.
- **Phase 2 done (no UI, no Android classes)**: `api/JdkWiiMTransport` (HTTPS to one private-LAN IP, own SSLContext, TOFU/pinned SHA-256, no redirects, size caps, artwork restricted to the same host), `api/JdkPlainHttp`, `device/WiiMDevice` + `WiiMDeviceRegistry` (uuid-keyed, JSON string persistence to be stored in the module's own prefs), `discovery/` (SsdpParser, SsdpScanner with a `MulticastGuard` hook for the Android MulticastLock, DeviceDescriptionParser, WiiMDiscovery), `monitor/` (WiiMPollEngine: 1 s playing / 3 s idle / 2→30 s back-off, `getMetaInfo` only when active; WiiMStatusMonitor; WiiMSnapshot).
- Deviations from the proposal: the module is pure JDK (`HttpsURLConnection`, `java.net`) rather than OkHttp so it is testable on the JVM and live-testable; no `WiiMSignalMonitor`, `WiiMPlaybackController` or UI yet. Real-device findings changed two assumptions: unicast SSDP did not answer on the Ultra, and `plicount` is 0 for the USB-drive source.
- **Android glue still to write (Phase 3)**: a MulticastLock-backed `MulticastGuard`, a `ConnectivityManager` callback, persistence into a new prefs file `wiim_mode`, lifecycle start/stop of the monitor, and the `Screen.WIIM` UI.

### Phase 3 (done 2026-12-18): Android glue + read-only screen
- `wiim/net/WiiMHub.kt` (Android): own prefs `wiim_mode`, MulticastLock via `MulticastGuard`, start/stop tied to screen resume/pause, default-network callback that triggers a rate-limited (60 s) re-resolve by uuid, certificate pin stored after first contact, URL-keyed 24 MB art LRU (artwork fetched only from the selected device through the pinned transport).
- `wiim/ui/WiiMScreen.kt`: device list, find/forget, connect by IP, now playing (cover, title/artist/album, format line, state, volume, progress ticking locally). Vietnamese + English strings. No control commands are sent.
- Edits to existing non-protected files (4, small): `Models.kt` (`Screen.WIIM`), `MainActivity.kt` and `MobileApp.kt` (one `when` branch each), `Chrome.kt` (rail + glass top-nav item), `MobileApp.kt` (phone nav item). No protected file, manifest or Gradle change.
- Verified on an Android 17 (API 37) emulator, landscape tablet profile, phone layout: the WiiM entry appears, the screen found/connected a real WiiM Ultra on the LAN, showed cover art, title/artist/album, `44.1 kHz · 16-bit · 646 kbps`, progress and "Online", and the selection persisted across app restart.
- NOT verified: TV layout/D-pad focus on a TV or TV emulator, Android 12, 4K, the AluTopNav/SciFi phone themes (they have their own nav bars and do NOT show the WiiM entry yet), English strings on screen, long-run soak, behaviour when the device goes offline/changes IP, and any control command.

### Phase 4 (built 2026-12-18): control commands
- `control/WiiMPlaybackController` (pure JDK): resume, pause, toggle, next, previous, seek (ms→whole seconds, clamped), volume (0-100), mute. Classifies replies as OK / UNSUPPORTED ("unknown command", remembered per command key and not re-sent) / FAILED / UNREACHABLE; never throws. Repeat/shuffle are intentionally NOT included (numbering conflicts between sources; needs on-device calibration).
- `WiiMStatusMonitor.pollNow()` re-polls immediately after a command. `WiiMHub` runs commands on one worker thread, coalesces volume presses within 150 ms, and only sends when the device is ONLINE. UI: previous, -10 s, play/pause, +10 s, next, volume -5/+5, mute, with a localized notice on failure. Deviation: one controller class instead of separate playback/volume controllers.
- Tested against a scripted transport (WiiM suite now 280 checks). **No control command has been sent to a real device yet**; the command argument syntax (e.g. `setPlayerCmd:seek:<s>`, `vol:<n>`, `mute:<0|1>`) is from the official PDF's link list and third-party sources, not yet confirmed on the Ultra. Emulator check this phase only confirmed that the controls render while the device is online.

Live check (2026-12-18, WiiM Ultra, Linkplay.5.2.836052, source = device USB drive): `setPlayerCmd:pause` and `setPlayerCmd:resume` returned OK and the status changed PLAY -> PAUSE -> PLAY (position kept). Still unverified on hardware: next, prev, seek, vol, mute, other sources.

Live check 2 (2026-12-18, same Ultra/firmware/USB source): `vol:90` and `vol:100` OK (volume field followed); `mute:1`/`mute:0` OK (mute field 1/0); `seek:<s>` OK (position jumped +30 s); `next` OK (new title, position restarted, duration changed). `prev` returned OK but, ~3 s after `next`, title and duration were unchanged (position ~0.9 s): it behaves like "restart current track" near the start, not "go to previous track" - the UI should not promise a previous-track jump. Volume/mute were restored; the playing track ended up one ahead of where it started.

### Phase 7 loop/shuffle calibration (2026-12-18, WiiM Ultra Linkplay.5.2.836052, USB source, 3-track queue)
- `setPlayerCmd:loopmode:N` for N in -1..5 returns OK and `getPlayerStatus.loop` echoes N exactly (round trip verified). Original value 0 was restored.
- Behaviour at end of track (seek to end-4 s, wait 9 s): loop=1 and loop=5 restarted the SAME track (repeat-one); loop=0, 2, 3, 4 advanced to another track (sequence Diemxua->Hatrang->RuTa->Diemxua->Hatrang, i.e. in queue order, including a wrap-around under loop=3).
- Conclusion: only "1 (and 5) = repeat one" is confirmed. This matches the WIIM2MQTT table (5 = one+shuffle) and contradicts the FORUM table (5 undefined). Shuffle (2/3/5), repeat-all vs off could NOT be told apart: 4 samples all came out in order. Repeat/shuffle buttons are therefore NOT added; a "repeat one" toggle (1 <-> previous value) is the only safe candidate.

### Phase 8 durability check (2026-12-18)
- Emulator (Android 17, landscape tablet profile): the WiiM screen reconnected to the saved device on app start, showed controls incl. repeat-one, and kept updating across a Wi-Fi off/on toggle. NOTE: the emulator keeps its NAT route to the LAN over its cellular link, so this did NOT exercise a real offline period; offline back-off remains covered only by the engine unit tests.
- Not done: no Android TV image/device was available (no TV AVD installed; the TV box is off-limits for installs), so TV 10-ft layout and D-pad focus remain unverified; IP-change recovery and multi-hour soak not run.
- UI: the previous button's accessibility label now says it may restart the track (matches the observed device behaviour).

### Phase 9 UPnP/GENA eventing probe (2026-12-18, WiiM Ultra Linkplay.5.2.836052, USB source)
- Description lists eventSubURL for AVTransport, RenderingControl, ConnectionManager, PlayQueue and QPlay on the plain-HTTP UPnP port (49152).
- `SUBSCRIBE` (CALLBACK to a listener on the probing host, `Timeout: Second-60`) on AVTransport and RenderingControl returned `200 OK` with a SID; `UNSUBSCRIBE` returned `200 OK`.
- Each subscription delivered an immediate initial NOTIFY (SEQ 0): AVTransport = TransportState, track number/duration/URI, metadata (local URI in the device's own media server); RenderingControl = Volume 100, Mute 0, EQ/preset fields. Then change events: pause -> `TransportState=PAUSED_PLAYBACK` ~0.2 s after the command, resume -> `PLAYING` with duration/actions.
- Events carry no playback position, so the progress bar still needs getPlayerStatus (or local extrapolation as now). Events do NOT include the Linkplay-specific fields (audio format, art URL), so getMetaInfo is still needed.
- Assessment: eventing works and would cut state-change latency from <=1 s (playing) / 3 s (idle) to ~0.2 s and reduce idle traffic, but needs an inbound HTTP listener on the phone/TV, renewal before timeout, and cleanup on stop. Recommended design if built: events only trigger `pollNow()`; polling stays as the source of truth and fallback. Not implemented.

Phase 9 implementation: `events/WiiMEventClient` (pure JDK) subscribes to AVTransport + RenderingControl (timeout 120 s, renewed at half), listens on an ephemeral port, accepts NOTIFY only from the device's own address (bodies capped at 64 KB, payload never parsed) and calls `pollNow()` through `WiiMHub`; UNSUBSCRIBE runs on a background thread. Failure is silent: polling is unchanged and remains the source of truth. Tests: fake UPnP device on loopback (295 checks in the WiiM suite). Live check against the Ultra from a LAN host: 2 initial events on subscribe, then events 0.07-0.17 s after pause and resume. NOT verified: on the Android emulator (its NAT blocks the device's callback, so there it falls back to polling), on a real phone/TV, long-running renewal, behaviour when the phone's firewall blocks inbound.

### Phase 10 Android TV check (2026-12-18)
- Android TV emulator (API 31 android-tv arm64, tv_1080p, same major version family as the target TV box). The WiiM entry fits in the 1080p rail (between "Đầu ra" and "Phổ tần"), the screen uses the two-column TV layout, auto-found the WiiM Ultra on the LAN, and showed cover, title, format line, progress and the control row (prev, -10 s, play/pause, +10 s, next, repeat-one, vol -, mute, vol +).
- D-pad: from the rail, RIGHT moves focus into the content and the first control gets a clear gold focus ring. Control buttons were NOT activated with OK on this run.
- Not verified: 4K (tv_4k), a real TV box, rail focus quirk seen on every screen (first D-pad press only grabs focus on "Đang phát" - existing behaviour, not WiiM-specific), IP-change recovery, multi-hour soak.
- Tooling note: the TV system image (android-31 android-tv arm64) was installed into the local Android SDK for this check.

### Phase 14 format-line fix (2026-12-18)
- Symptom: on the Bravia the format line once showed only "44,1 kHz · 16-bit" (no kbps). Likely cause (not reproduced on demand): right after a track change getMetaInfo can report bitRate 0 for a moment, and the poll engine then kept that answer for META_REFRESH (15) cycles.
- Fix: `WiiMPollEngine` re-asks getMetaInfo on the next cycles while sample rate, bit depth or bitrate is still 0, at most `INCOMPLETE_RETRIES` (5) times per track, then falls back to the normal interval (sources that never report a bitrate cost 5 extra requests per track). Covered by 2 scripted tests (suite: 301 checks). Not confirmed on hardware.

## Phase 15 — Màn WiiM phóng to + danh sách bài (UPnP PlayQueue)

- Sau khi chọn thiết bị, màn WiiM hiển thị chế độ "đang phát" cỡ lớn (TV: ảnh bìa bên trái, thông tin + điều khiển + danh sách bài bên phải; điện thoại: ảnh bìa tràn ngang, danh sách bên dưới). Quản lý thiết bị nằm sau nút "Đổi thiết bị".
- Danh sách bài đọc bằng UPnP `PlayQueue1#BrowseQueue` (HTTP thường, cổng 49152, `QueueName=CurrentQueue`), chỉ đọc. Đã kiểm chứng trên WiiM Ultra (nguồn UPnPServer, 12 bài). Phản hồi bị escape 3 lớp.
- Chưa kiểm chứng: nguồn khác (Spotify, AirPlay, Tidal...) có trả hàng đợi hay không; hàng đợi rất lớn có phân trang hay không (app giới hạn 1000 bài); không có lệnh "phát bài này" (chỉ hiển thị).
- Không đổi file thuộc Audio Engine.

## Phase 16 — Chọn bài trong danh sách để phát

- Bấm OK (điều khiển TV) hoặc chạm vào một dòng trong danh sách → gửi UPnP `PlayQueue1#PlayQueueWithIndex` (`QueueName=CurrentQueue`, `Index` bắt đầu từ 1, theo `LastPlayIndex` của BrowseQueue).
- **CHƯA kiểm chứng trên thiết bị thật** (lúc làm không cùng mạng với WiiM): tên tham số và cơ sở chỉ số 0/1 lấy theo mô tả công khai của WiiM/LinkPlay. Test chỉ kiểm tra dạng request bằng thiết bị giả. Khi lỗi, giao diện báo qua `notice` như các lệnh khác (HTTP lỗi → FAILED, mất mạng → UNREACHABLE).
- Việc cần làm khi có mạng: thử đúng 1 lệnh phát bài số 2, xem WiiM nhảy đúng bài (nếu lệch 1 thì đổi cơ sở chỉ số).

## Giao diện TV "đang phát" (kiểu WiiM)

- Nền mờ lấy màu từ ảnh bìa (bitmap 10×10 phóng mịn, chạy trên mọi API) phủ lớp tối; ảnh bìa lớn bên trái có bóng; bên phải: thiết bị, tên bài/nghệ sĩ/album, thông số, thanh tiến độ, hàng điều khiển với nút phát/tạm dừng tròn lớn ở giữa (trước/sau, ±10 s, lặp một bài hai bên; âm lượng bên phải), danh sách bài trong thẻ kính mờ.
- Kiểm tra bằng thiết bị WiiM giả (dữ liệu chụp thật) trên emulator Android TV; chưa xem trên Bravia thật.
