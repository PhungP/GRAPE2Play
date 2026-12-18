# WiiM Mode — Phase 0 Baseline Tests

Date: 2026-12-18 · Repo: `spike-usb-s4b` @ `efc795d1722cbb833960b706f2f6248e778f7768` (source `versionName 3.8.6`, `versionCode 149`) · Working tree clean before and after (`git status --short` empty; build outputs are git-ignored).

Evidence level legend: **[T]** verified by automated test run in this session · **[S]** verified from source · **[H]** verified on hardware · **[I]** inferred, not verified.

## 1. Environment
| Item | Value |
|---|---|
| OS | macOS (Darwin 24.6.0) |
| JDK | OpenJDK 21.0.11 |
| Android SDK | `/Users/pete/Library/Android/sdk` (platforms 33, 34; build-tools 33.0.1/34.0.0/36.0.0); NDK 26.3.11579264 present |
| Gradle | No `gradlew` in repo (only `gradle/wrapper/gradle-wrapper.properties` → 8.7). Cached distribution `~/.gradle/wrapper/dists/gradle-8.7-bin` was invoked directly with `--offline` |
| Devices | None attached. No APK installed anywhere |

## 2. Commands executed
| # | Command | Result |
|---|---|---|
| 1 | `sh run_core_tests.sh` (pure-Java core suite, no Android SDK) | `passed=10418 failed=0`, exit 0, ~7 s **[T]** |
| 2 | `<gradle-8.7>/bin/gradle --offline :app:testDebugUnitTest` | `BUILD SUCCESSFUL in 14s`, 26 tasks (13 executed, 13 up-to-date) **[T]** |

Gradle JUnit totals (aggregated from `app/build/test-results/testDebugUnitTest/*.xml`): **227 tests, 0 failures, 0 errors, 2 skipped** across 26 test classes. Skipped: `FtpScanBench.bench`, `FtpScanBench.benchLazy` (benchmarks, skipped by design).

Because `testDebugUnitTest` depends on `compileDebugKotlin`/`compileDebugJavaWithJavac`, main Kotlin/Java compile and Compose compile succeeded **[T]**. `assembleDebug` (which also builds the CMake/NDK `libgrapeusb`) and `lint` were **not** run: the task is audit-only and an APK build was not needed for a baseline. Lint status: not measured. The 3.3.1 checkpoint records "149 lint warnings, R8 off" (older version, **[I]** for today).

## 3. Discrepancies and pre-existing conditions
- `docs/CHECKPOINT_3.3.1_2026-12-12.md` records "core 10423 pass"; today's branch gives 10418. Different source line (this branch is spike-S4b merged on 3.8.6) — not investigated, no failures.
- No `gradlew` committed: documented release flow relies on the local wrapper/cached Gradle. Any CI for WiiM work must supply Gradle 8.7.
- `app/src/androidTest` does not exist: **no instrumented tests**; nothing runs on a device/emulator.
- No existing test touches SSDP/UPnP networking, `Renderers`, `UpnpController` or `Http` (**[S]** by file list of `app/src/test`; pure logic only). Network layers have zero automated coverage today.
- Known failures: **none** found.

## 4. Test infrastructure map **[S]**
- `run_core_tests.sh`: javac list of pure-Java classes + `AudioCoreTests` main; **a new test file is only run if added to this script's file list** (explicit list).
- Gradle JUnit 4.13.2 (`testImplementation` only; no MockK/Robolectric/MockWebServer). Kotlin tests exist (e.g. `LangFixTest`, `CoverResolverTests`, `HiResTests`).
- Native: `cpp/test/tone_core_test.cpp` (not part of Gradle).
- Dependencies available to a WiiM test layer without any Gradle change: JUnit 4, OkHttp 4.12 (production dep; `MockWebServer` is a separate artifact and is **not** present → would need a Gradle change, forbidden in Phase 0; fake transport via interface instead).

## 5. Regression test recommendations for WiiM Mode
1. **Audio Engine guard**: before/after every WiiM phase run both `run_core_tests.sh` (must stay `failed=0`, count must not drop) and `:app:testDebugUnitTest` (227/0).
2. **Protected-file diff guard** (script, not code): `git diff --name-only <base>..HEAD` must not contain any path from `docs/WIIM_MODE_PROTECTED_FILES.md` tables (Critical/High). Fail CI if it does.
3. **Pure-logic unit tests** (add to `run_core_tests.sh`, in pure Java/Kotlin without Android): hex decoder for `getPlayerStatus` Title/Artist/Album; JSON/field parsers fed with captured fixtures; loop/shuffle mapping tables per profile; position unit normalisation (ms vs µs); SSDP reply parsing; device-description parsing; DIDL-Lite `LastChange` parsing incl. missing-namespace `song:` elements (firmware 4.8.611135–4.8.612733 quirk); GENA state machine (subscribe/renew/412 resubscribe/watchdog) driven by a fake clock.
4. **Transport fakes**: `WiiMHttpTransport` as an interface; tests use a scripted fake. No network in unit tests.
5. **Behavioural invariant tests**: WiiM Mode on ⇒ `Playback.exo` untouched (can't be unit-tested without Android; assert by dependency rule: grep test that the `wiim` package has no import of `Playback`, `Decoders`, `Dsp*`, `Usb*`, `androidx.media3`).
6. **Hardware matrix (manual)**: WiiM Mini/Pro/Ultra × firmware, Android 12 TV box and phone; see API research doc §Unverified. None done in Phase 0.
7. **Lifecycle soak**: 2–4 h Now Playing with Wi-Fi power-save, device reboot, IP change; watch sockets, threads, memory.

## 6. Update after Phase 1 and Phase 2 (2026-12-18)
| Command | Result |
|---|---|
| `sh run_core_tests.sh` | `passed=10418 failed=0` (unchanged) |
| `gradle --offline :app:testDebugUnitTest` | BUILD SUCCESSFUL; 228 tests (the new `WiiMJUnitTest` is one JUnit test that runs the whole WiiM suite), 0 failed, 2 skipped (unchanged benchmarks) |
| `sh scripts/run_wiim_tests.sh` | `passed=256 failed=0` (pure-JDK WiiM suite; real fixtures from a WiiM Ultra + synthetic edge cases + fuzz) |
| `sh scripts/check_wiim_boundaries.sh` | OK: no protected file changed; `wiim/` imports clean; `api/model/device/discovery/monitor` use only the JDK |
| `WiiMLiveProbe <ip>` (dev tool, read-only) | identify, SSDP multicast, pin enforcement, 3 poll cycles, artwork fetch all OK against one WiiM Ultra (playing from its USB drive) |
Not covered: Android runtime (MulticastLock, lifecycle, TV focus), other WiiM models/firmware, other sources, control commands, UPnP eventing, lint, assembleDebug.
