# WiiM Mode — WiiM / LinkPlay Local API Research

Date: 2026-12-18. **No real WiiM device was available in Phase 0: every "Tested on hardware" cell is "No (by us)".** "Third-party tested" means a source states it verified the command on a device; we have not reproduced it.

Evidence legend: **OFF** = in the official WiiM PDF *as far as we could confirm* · **COM** = community / reverse-engineered · **UNV** = unverified claim (e.g. AI-generated list) · **HW-3P** = a third-party project reports hardware verification.

## 0. Source reliability and what we could not read
| Source | URL | Notes |
|---|---|---|
| Official PDF "HTTP API for WiiM Products" v1.2 (21 pages) | https://www.wiimhome.com/pdf/HTTP%20API%20for%20WiiM%20Products.pdf | Downloaded, but the text is Flate-compressed and **could not be extracted** here (no poppler). Only the link annotations (command names) were readable: `wlanGetConnectState`, `getPlayerStatus`, `setPlayerCmd:play:<uri>`, `pause`, `resume`, `onepause`, `prev`, `next`, `seek:<position>`, `mute:<n>`, `loopmode:<n>`, `EQOn`, `EQOff`, `EQGetStat`, `EQGetList`, `EQLoad:<name>`, `timeSync:`; an automated summary also named `getAlarmClock`, `alarmStop`, `switchmode`, `getPresetInfo`, `getMetaInfo` (unverified). **Parameter tables, response fields and firmware notes of the PDF remain unread** → Phase 1 must read it manually. |
| Official PDF for WiiM Mini | https://www.wiimhome.com/pdf/HTTP%20API%20for%20WiiM%20Mini.pdf | Same: unreadable here. |
| WiiM forum "WiiM HTTP API List" | https://forum.wiimhome.com/threads/wiim-http-api-list.9985/ | Author states the list was **AI-generated and not verified**; some entries marked unofficial. Treat everything as UNV/COM. |
| WiiM forum "HTTP API Command List…Browser as Remote" | https://forum.wiimhome.com/threads/wiim-http-api-command-list-for-using-your-browser-as-a-remote.9704/ | Seen in search only, not read. |
| pywiim (Python SDK used by HA) | https://github.com/mjcumming/pywiim — docs `API_REFERENCE.md`, `DEVICE_PROFILES.md`, `testing/CURL_HTTPAPI.md` | Most detailed; HW-3P on Pro Plus (4.8.833841), Pro (4.8.833748), Sound Lite (5.2.829446), Audio Pro C20. Partially read (first ~40k chars of API_REFERENCE). `TESTED_DEVICES.md` not read. |
| wiim2mqtt design notes | https://github.com/hobbyquaker/wiim2mqtt/blob/master/ROADMAP.md | Device captures on Pro Plus fw 4.8.814734; says its base is the official v1.2 PDF; best source on UPnP eventing. Partially read. |
| Home Assistant WiiM integration | https://www.home-assistant.io/integrations/wiim/ | `local_push` (UPnP events) + 60 s availability polling; lists supported models. |
| wiim-control | https://github.com/tristanreid/wiim-control | Confirms self-signed TLS, hex-decoded fields. |
| Arylic HTTP API | https://developer.arylic.com/httpapi (cited by others; **not fetched**) | LinkPlay common core; Arylic ≠ WiiM firmware. |

Do not rely on any single community source; Phase 1 must capture real responses from a physical WiiM before coding parsers.

## 1. Transport
| Item | Finding | Evidence |
|---|---|---|
| Base URL | `https://<ip>/httpapi.asp?command=<cmd>` | OFF (path); HW-3P |
| Port / TLS | Modern firmware: HTTPS 443, **self-signed certificate** (same cert on all units per wiim2mqtt) → client must disable verification for that host only. HTTP 80 "may still answer on older/mixed setups" (pywiim) vs "port 80 closed on current firmware" (wiim2mqtt) — conflicting. Fallback ports 4443/8443 only for Audio Pro MkII (mTLS). | COM / HW-3P |
| Auth | None for WiiM (Audio Pro MkII needs client cert) | COM |
| Response | Most setters: bare `OK`; EQ/reboot: `{"status":"OK"}` or `Failed`; getters: JSON; unknown command: plain text `unknown command` | HW-3P |
| Numbers | Often returned as strings | wiim2mqtt |

## 2. Discovery
| Method | Detail | Evidence |
|---|---|---|
| SSDP | M-SEARCH `urn:schemas-upnp-org:device:MediaRenderer:1` (also `LinkplayRenderer:1`); description at `http://<ip>:49152/description.xml` (services AVTransport:1, RenderingControl:1, proprietary `urn:schemas-wiimu-com:service:PlayQueue:1`) | COM/HW-3P |
| mDNS | `_linkplay._tcp.local.` | wiim2mqtt, HA |
| Repo already does | SSDP multicast + unicast sweep and finds WiiM as UPnP renderer; `device_catalog.tsv` has WiiM models | [S] |
| Identification | `getStatusEx` → `uuid`, `upnp_uuid`, `DeviceName`, `firmware`, `Release`, `project`, `hardware`, `MAC`, `group`, `RSSI`, `EQ_support`, `preset_key`, `VersionUpdate`, `NewVer` | COM (field list from wiim2mqtt) |

## 3. Capability matrix (HTTP)
Tested-on-hardware-by-us: **No** for all rows. Models/firmware are those named by the cited source only.

| Capability | Endpoint / command (GET) | Params | Response (shape) | Evidence | Reliability / limits | Source |
|---|---|---|---|---|---|---|
| Device info | `getStatusEx` | — | JSON (fields in §2) | COM/HW-3P | Stable on WiiM; Audio Pro uses it in place of `getPlayerStatusEx` | wiim2mqtt, pywiim |
| Play status | `getPlayerStatus` | — | JSON: `status` (play/pause/stop/loading), `mode`, `loop`, `eq`, `curpos`, `totlen` (ms; µs on some streaming sources), `plicount`, `plicurr`, `vol`, `mute`, `type`, **`Title`/`Artist`/`Album` hex-encoded UTF-8** | OFF (command), COM (fields) | `mode=0` when idle over HTTP; Title may read "Unknown" while `getMetaInfo` is right; Spotify metadata not exposed | wiim2mqtt, pywiim |
| Extended status | `getPlayerStatusEx` | — | JSON | COM | WiiM yes; Audio Pro MkII no | pywiim |
| Track metadata | `getMetaInfo` | — | `{"metaData":{title, artist, album, albumArtURI, sampleRate, bitDepth, bitRate}}` plain text (not hex) | OFF (command, per summary), COM (fields) | Source-dependent; sentinels `unknow`/`un_known`; may be empty | wiim2mqtt, pywiim |
| Artwork | `albumArtURI` from `getMetaInfo` / UPnP DIDL `upnp:albumArtURI` | — | URL (device or service CDN) | COM | Retrieval is a normal GET; cert/host varies by source → treat as untrusted URL | wiim2mqtt |
| Audio info | `getMetaInfo.sampleRate` (Hz), `bitDepth`, `bitRate` (kbps); UPnP DIDL `song:rate_hz`, `song:format_s`, `song:bitrate`, `song:actualQuality`, `song:coding_f` | — | numbers/strings | COM | Absent on some sources (HDMI/optical show only codec e.g. `ac3`) | wiim2mqtt, pywiim |
| Play / resume / pause / toggle / stop | `setPlayerCmd:resume`, `:pause`, `:onepause`, `:stop` | — | `OK` | OFF (resume/pause/onepause), COM (stop) | Reliable | PDF links; forum |
| Prev / next | `setPlayerCmd:prev`, `:next` | — | `OK` | OFF | Streaming sources report `queue_count=0` yet support next/prev; HA: availability depends on source | PDF links; pywiim, HA |
| Seek | `setPlayerCmd:seek:<seconds>` | seconds | `OK` | OFF | whole seconds | PDF; wiim2mqtt |
| Volume | `setPlayerCmd:vol:<0-100>` ; `vol++`/`vol--` step unclear (1 vs 6) | 0–100 | `OK` | COM | UPnP RenderingControl preferred by some devices | forum, wiim2mqtt |
| Mute | `setPlayerCmd:mute:<0\|1>` | | `OK` | OFF | | PDF |
| Repeat/shuffle | `setPlayerCmd:loopmode:<n>`; numbering **conflicts between sources**: forum 0 normal,1 loop-one,2 shuffle,3 loop-all(UNV); wiim2mqtt reads `loop` 0 all,1 one,2 all+shuffle,3 off+shuffle,4 off,5 one+shuffle and writes −1/1/2/3/0/5; pywiim has per-profile schemes (`wiim`,`arylic`,`legacy`) | n | `OK` | OFF (command), COM (values) | **Must be calibrated on device/firmware** (Ultra fw 5.2+ uses "arylic" scheme per pywiim); UPnP `CurrentPlayMode` NORMAL/REPEAT_ONE/REPEAT_ALL/SHUFFLE is an alternative | PDF; pywiim DEVICE_PROFILES; wiim2mqtt |
| Play URL | `setPlayerCmd:play:<url>`, `setPlayerCmd:m3u:play:<url>` | url | `OK` | OFF (`play:uri`) | Not needed for monitor/control MVP | PDF; forum |
| Source switch | `setPlayerCmd:switchmode:wifi\|line-in\|bluetooth\|optical\|coaxial\|hdmi\|usb\|phono\|udisk` | | `OK` | OFF (command), UNV (value set) | Model-dependent | PDF; forum |
| Presets | `getPresetInfo`, `MCUKeyShortClick:<n>`, `setPlayerCmd:playLocalList:<n>` | n | JSON / OK | OFF (getPresetInfo per summary), COM | 6–20 slots by model; `getPresetInfo` 404 on Audio Pro MkII | forum; pywiim |
| Queue read | `plicount`/`plicurr` in `getPlayerStatus`; UPnP PlayQueue service `BrowseQueue`, `GetQueueIndex`, `GetKeyMapping`; `getPlayerCmd:playlist`/`getLocalPlayList` (UNV) | | counts / XML | COM | **Only count & index are simple**; full queue listing is via proprietary SOAP on WiiM firmware; streaming sources report 0 | wiim2mqtt, pywiim, forum |
| Queue edit | UPnP AVTransport `AddURIToQueue`, PlayQueue `PlayQueueWithIndex`, `Get/SetQueueLoopMode`; pywiim wraps add/insert/remove/clear | | SOAP | COM | wiim2mqtt marks queue index/browse as *not yet implemented*; pywiim state "queue" depends on source. **Not safe to promise** | pywiim, wiim2mqtt |
| EQ | `EQOn`, `EQOff`, `EQGetStat`, `EQGetList`, `EQLoad:<preset>` | preset name | `{"status":"OK"}` | OFF (link targets) | Preset load only; per-band write unreliable (pywiim: old `EQSetBand` ack but no effect; LV2 commands on WiiM only); `RoomCorrGet` may say off while RoomFit on; Arylic EQ read-only | PDF; pywiim |
| Multiroom | `multiroom:getSlaveList`, `multiroom:Ungroup`, `multiroom:SlaveKickout:<ip>`, slave-side `ConnectMasterAp:JoinGroupMaster:eth<ip>:wifi0.0.0.0`, `setPlayerCmd:slave_vol`, `groupVol` | | JSON/OK | **COM, not in official PDF** | Join reported broken on Ultra (forum thread title); legacy fw < 4.2.8020 uses WiFi-Direct 10.10.10.x | wiim2mqtt, pywiim, forum |
| Output mode | `getNewAudioOutputHardwareMode`, `setAudioOutputHardwareMode:<n>` | 1 SPDIF, 2 line, 3 coax, 4 BT/headphone, 7 speaker (Amp Ultra/Sound…), 8 USB | JSON | COM | Numbers vary by model | pywiim, wiim2mqtt |
| Time sync / net state | `timeSync:YYYYMMDDHHMMSS`, `wlanGetConnectState` | | text | OFF | Not needed | PDF |

## 4. UPnP / eventing
| Item | Finding | Evidence |
|---|---|---|
| AVTransport / RenderingControl SOAP | Standard actions (`GetTransportInfo`, `GetPositionInfo`, `Play`, `Pause`, `Next`, `Previous`, `Seek REL_TIME`, `SetVolume`, `SetMute`) | COM; standard UPnP |
| GENA events | SUBSCRIBE/NOTIFY with `LastChange` as the only evented variable; carries `TransportState`, `CurrentTrackMetaData`, `Volume`, `Mute`, `LoopMode`, `RelativeTimePosition`, `CurrentTrackDuration`, `TrackSource`, … | COM |
| Gaps | **No heartbeat** (subscriptions can die silently); renewal can return **412** → resubscribe; position only at track change/seek/start (not streamed); needs LAN callback URL reachable by the device; firmware 4.8.611135–4.8.612733 emits `song:` elements without namespace declaration (fixed 5.0.613551); bare `&` in titles breaks parsers | wiim2mqtt, pywiim |
| Non-standard | `AVTransport.GetInfoEx`: state+position+duration+metadata+loop in one call; reported "more reliable and more complete" than `getPlayerStatus` for some devices | forum comment via wiim2mqtt |
| Home Assistant model | UPnP push + 60 s availability polling | HA doc |
| Recommendation | Primary: HTTP polling of `getPlayerStatus`+`getMetaInfo` (1 s foreground, back-off when idle) as the always-works baseline; Secondary: UPnP events/`GetInfoEx` as an optimisation behind a feature flag; always keep polling as fallback and as watchdog for dead subscriptions | design |

## 5. Model / firmware notes (as cited)
Supported per HA: WiiM Mini, Pro, Pro Plus, Amp, Amp Pro, Ultra, Amp Ultra, Sound, Sound Lite, Bar, CI MOD S, CI MOD A80. Third-party hardware tests: Pro Plus 4.8.814734 / 4.8.833841, Pro 4.8.833748, Sound Lite 5.2.829446. **Not tested by anyone cited: Mini, Amp, Ultra (beyond profile mentions).** Firmware 5.2+ on Ultra changes loop scheme. `play_notification` needs ≥ 4.6.415145. Output-mode numbering and presets (6–20) vary by model.
The repo's `device_catalog.tsv` and docs already discuss **WiiM Ultra** (UPnP/DSD behaviour), but none of the cited third-party hardware tests cover Ultra HTTP details → real-device capture on an Ultra (if the maintainer owns one) is the top Phase 1 research task.

## 6. Unverified / do-not-assume list
1. Exact response bodies for most commands (only shapes from wiim2mqtt/pywiim).
2. Official PDF parameter tables (unread).
3. `loopmode` numbering for the target firmware.
4. Whether queue *contents* (titles) are readable on WiiM Ultra; whether queue editing works for any streaming source.
5. UPnP subscription behaviour on Ultra; callback reachability from an Android TV.
6. HTTPS cert behaviour/ports on current Ultra firmware; whether port 80 is open.
7. `getPlayerStatus` hex encoding on all sources (verified only on Pro Plus 4.8.814734).
8. EQ per-band writes; multiroom join on Ultra.
9. Artwork URL hosts/TLS (some are CDN https, some device-local http).

## 7. Fallback mechanisms
| Failure | Fallback |
|---|---|
| HTTPS 443 refused | Try HTTP 80, then 4443/8443 (probe once, cache the working scheme per UUID) |
| `getMetaInfo` empty/`unknow` | Use decoded hex `Title/Artist/Album` from `getPlayerStatus`, then UPnP `LastChange` metadata |
| Hex field not valid hex | Use as plain text (wiim2mqtt's behaviour) |
| `getPlayerStatus` stale vs events | Use `GetInfoEx`/`GetPositionInfo`; position extrapolated locally between polls |
| UPnP subscription silent > 30 s | Resubscribe; keep polling |
| Unknown command (`unknown command`) | Mark capability unsupported for that device profile; hide control |
| `loopmode` unknown | Show read-only state; disable shuffle/repeat buttons until calibrated by user test |
| Queue unsupported | Hide Queue screen; show count/index only |
| IP changed | Re-resolve by UUID via SSDP/mDNS; keep last-known IP |
| Device unreachable | Offline state with retry back-off (2 s→30 s), never block UI |

## 8. Recommended next research (before Phase 2)
Read the official PDF page by page; capture real traffic from the user's WiiM Ultra (and Mini if available): `getStatusEx`, `getPlayerStatus`, `getMetaInfo` on each source (Wi-Fi/AirPlay/Spotify/UPnP/optical/USB), `getNewAudioOutputHardwareMode`, SCPD of AVTransport/PlayQueue, one GENA subscription trace, and `GetInfoEx`.

## 9. Real-hardware findings (added in Phase 1/2, 2026-12-18)
Device: one **WiiM Ultra**, firmware `Linkplay.5.2.836052`, project `WiiM_Ultra`, Wi-Fi, read-only GETs only. Fixtures (sanitised): `app/src/test/resources/wiim/`. Only ONE model/firmware and ONE playing source (the device's own USB drive, `vendor` "UDiskLocal", `mode` 10) were tested; nothing else is verified.

| Item | Result on the Ultra |
|---|---|
| Transport | HTTPS 443, self-signed cert, works. HTTP 80 closed. |
| `getStatusEx` | JSON, ~129 fields; includes `uuid`, `upnp_uuid`, `firmware`, `project`, `hardware`, `group`, `EQ_support`, nested `security_capabilities`. |
| `getPlayerStatus` idle | `status:"none"`, `mode:"-1"`, hex Title/Artist/Album decode to "Unknown". |
| `getPlayerStatus` playing (USB drive) | `status:"play"`, `mode:"10"`, `curpos`/`totlen` in **ms**, hex UTF-8 text (Vietnamese diacritics OK), `plicount`/`plicurr` stay `0`, `loop:"0"`, `vendor:"UDiskLocal"`. |
| `getPlayerStatusEx` | Same body as `getPlayerStatus` on this device. |
| `getMetaInfo` idle | Plain text `Failed` (not JSON). |
| `getMetaInfo` playing | JSON `metaData`: album/title/artist, `subtitle:"unknow"`, `albumArtURI` (https URL **on the device**, same self-signed cert), `sampleRate:"44100"`, `bitDepth:"16"`, `bitRate:"717"` (kbps of the compressed file), `trackId`. |
| Artwork | Fetched over HTTPS from the device with the same pinned transport: 260 KB JPEG. |
| `getNewAudioOutputHardwareMode` | `{"hardware":"2","source":"0","audiocast":"0"}` (both idle and playing). |
| UPnP description | `http://<ip>:49152/description.xml`: MediaRenderer:1, manufacturer "Linkplay Technology Inc.", modelName "WiiM Ultra Receiver", services AVTransport, RenderingControl, ConnectionManager, `schemas-wiimu-com:PlayQueue:1`, QPlay. |
| SSDP | Multicast M-SEARCH (MediaRenderer:1) answered. **Unicast M-SEARCH to the device's IP got no reply in 4 s**, so unicast probing is not a reliable fallback for this model; use `getStatusEx` over HTTPS by cached/typed IP instead. |
| Cert pinning | Leaf SHA-256 fingerprint was stable across connections; a wrong pin was refused, the correct pin accepted. |

Still unverified on hardware: AirPlay/Spotify/UPnP/optical sources, repeat/shuffle values, any control command (none were sent), GENA eventing, queue content, EQ, multiroom, other models/firmware, and whether `plicount` is non-zero for any source.
