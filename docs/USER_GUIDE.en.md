# GRAPE2Play — User Guide

English · [Tiếng Việt](USER_GUIDE.vi.md)

GRAPE2Play is a lossless / Hi-Res music player for **Android TV** (remote control) and **Android phones / tablets** (touch). It requires Android 8.0 or later.

> This guide describes what the app actually has. Anything not yet tested on real hardware is marked as such.

## Contents
1. [Install and update](#1-install-and-update)
2. [First launch](#2-first-launch)
3. [Adding music sources](#3-adding-music-sources)
4. [Library](#4-library)
5. [Now Playing](#5-now-playing)
6. [Audio output (USB DAC, HDMI, Bluetooth, streaming)](#6-audio-output)
7. [Settings: EQ, DSD, theme, language](#7-settings)
8. [Playlists, Favorites, History](#8-playlists-favorites-history)
9. [AI Assistant (optional)](#9-ai-assistant-optional)
10. [TV remote controls](#10-tv-remote-controls)
11. [Troubleshooting](#11-troubleshooting)
12. [Known limitations](#12-known-limitations)

---

## 1. Install and update

**First install**
1. Download `GRAPE2Play-X.Y.Z.apk` from the releases page: https://github.com/PhungP/GRAPE2Play/releases/latest
2. Open the APK on your device (or copy it to the TV with a USB drive or a file manager). Android will ask for permission to install apps from this source — allow it for the app you used to open the file.
3. Tap Install.

The app is not on Google Play; it is distributed through GitHub only.

**Update inside the app (OTA)**
1. Open **Settings** and scroll to **APP UPDATE** (right above About).
2. The app checks GitHub for a new version when it starts; you can also tap **Check for updates**.
3. When a new version is found a dialog appears (tap **Update now**, or **Later**), or tap **Download and install** in this section. The app downloads the APK; when it finishes, tap **Install now**.
4. The first time, Android asks you to enable **"Allow from this source"** for GRAPE2Play: enable it, go back to the app, and tap Install now again.
5. Confirm in the Android installer. The new version installs over the old one and keeps your sources and settings.

Note: updates are never silent — you always confirm in Android's installer. The new APK must be signed with the same key as the installed app, so only use APKs from the official releases page above.

**Rolling back:** the app has no roll-back button. To install a lower version, download the older APK from the releases page; Android requires uninstalling the app first, so sources and settings are lost (your music files are not affected).

## 2. First launch

- The app asks for permission to read storage / audio so it can scan your library. If you refuse, NAS, DLNA and cloud sources still work.
- The navigation bar (left side on TV, bottom on phones) has: **Now Playing · Library · Playlists · Sources · Output · Settings**.
- The first scan can take a while for a large library. Later scans only re-read files that changed.

## 3. Adding music sources

Go to **Sources** ▸ **+ Add source**, choose the source type on the left and fill in the details on the right. Added sources are listed under **ADDED**.

### Device storage and USB
Music folders on internal storage and USB drives are scanned automatically. When a USB drive is removed, its tracks are hidden from the library (not deleted from app data) and reappear when it is plugged in again.

### NAS: SMB / WebDAV
Enter the server address, folder, user name and password. The app browses folders directly and scans the library. Passwords are stored encrypted on the device.

### DLNA / UPnP (MinimServer, Synology, WiiM…)
- The app finds servers on your local network; tap a device name to **browse its folder tree directly**, play at once, or scan it into the library.
- A **Stop scan** button keeps the tracks found so far.
- If a folder cannot be opened, the exact error is shown with a Retry button. See also [section 11](#11-troubleshooting).

### Google Drive
1. Choose the **Google Drive** tab and follow the 3 steps: **1 Sign in · 2 Choose folder · 3 Scan library**.
2. Sign-in is done with your phone: the TV app opens a small page on your local network (or shows a QR code); sign in to Google on the phone, then paste the address where the browser stops (`127.0.0.1?code=…` — this is normal) into the TV's page.
3. Google shows an **"unverified app"** warning: tap **Advanced ▸ Continue**. The app only asks for **read-only** access (`drive.readonly`).
4. You can add several accounts; each account is a separate source.
5. Since 3.1.6 the folder picker also offers **Shared with me** (folders other people shared — no need to add a shortcut to My Drive) and **Shared drives** (Google Workspace). Shortcuts are resolved to their real target. *Not yet tested with real accounts.*

**Limit:** the app's shared OAuth client is not verified by Google, so it can serve only about the **first 100 Google accounts** (a lifetime Google limit). If you cannot sign in because the quota is used up, or you want to be independent of it, you can create your own free Google Client ID and enter it under **Advanced** on the Google Drive sign-in screen (since 3.1.5). Sources that were already signed in are not affected. Other sources (OneDrive, NAS, DLNA…) have no such limit. Signing in with your own Client ID has not been tested on real devices.

### OneDrive (personal and business)
Choose the **OneDrive** tab, enter the code shown on your phone (device code), choose a folder, and scan. Work or school accounts may need an administrator to allow third-party apps.

Since 3.1.7: to use folders other people shared, turn on **“Allow reading shared folders”** before signing in (Microsoft asks for an extra permission), then pick **Shared with me** in the folder picker. Mostly suited to personal OneDrive. *Not yet tested with real accounts.*

### Public Google Drive link (no sign-in)
Add source ▸ “Public Google Drive link”: paste the link(s) of folders shared as “Anyone with the link”. The app reads the file list through Google's public view page and downloads files through the public download link; Google may limit downloads and owners can revoke sharing at any time. Not yet tested against real Google.

### Changing the folder of a signed-in source (Drive / OneDrive)
Since 3.1.9: each NAS/cloud source shows a status (Ready, Offline, Wrong username/password…) and always uses the saved copy when the NAS is off; NAS libraries no longer vanish after reopening. The **AI assistant** menu now describes each feature, says whether an API key is needed and what data is sent; AI DJ and lyrics translation ask for confirmation the first time. *Not yet tested on a real NAS.*

Since 3.1.8, the folder picker has **Scan all music (default)** (My Drive/OneDrive + shared) and lets you pick several folders with **Select this folder**. *Not yet tested with real accounts.*

Since 3.1.7, under **Sources**, each source in **ADDED** has a **Change folder** button: pick another folder (including “Shared with me”) without signing in again or deleting the source.

## 4. Library

Tabs on TV: **Album · Artist · Songs · Folders · Genre · Favorites · History · Habits · Search**. Phones also have Album artist, Year, Recently added and Playlist; the search box is inside the Songs tab.

- **Source filter** at the top: view All or a single source. **⚙ Visible sources** lets you tick which sources to show and reorder priority with ▲ ▼.
- **Grid / List:** switch the layout of group tabs.
- **Mix & play:** shuffle-play everything in the current scope.
- **Folders tab:** browse the folder tree. At the top level each source tile has its own icon: a server for NAS/DLNA, the Google Drive logo, the OneDrive logo; device storage, USB, memory card and external drive have their own icons with free space (since 3.1.6). Android does not expose USB vs SD, so when unsure the app shows a neutral external-drive icon.
- **Habits:** most played, rarely played, never played, listening time.
- The badge on album covers shows the format, for example `FLAC 24/96`, `DSD64`.

## 5. Now Playing

- Cover, title, artist, album and info tiles: format, bit depth, frequency, channels, source.
- The **Signal** / **Signal path** line shows the audio chain and a **Bit-perfect** badge:
  - **Green** — the app does not touch the signal (lossless, no EQ, no bit-depth reduction).
  - **Yellow** — nearly (EQ on, bit depth reduced, DSD converted to PCM…).
  - **Red** — lossy format (MP3/AAC/OGG/Opus).
  - Tap **ⓘ** for an explanation. The badge only judges what the app controls; Android/the TV may still change the sample rate underneath. The app has **no end-to-end measurement method**, so it never claims "VERIFIED" for any playback path.
- Controls: play/pause, previous/next, seek, shuffle, repeat, favourite, queue, spectrum.
- Several **Now Playing layouts** and **themes** are available in Settings.

## 6. Audio output

Open **Output**. The left side lists choices; the right side shows details of the selected device.

**On this TV / device:** System default, USB DAC / USB audio, HDMI (including ARC), optical S/PDIF, analogue, wired headphones, Bluetooth. The list updates when you plug or unplug devices.

- **USB DAC:** plug in the DAC, select its card and confirm. Several DACs of the same type are listed separately. If you unplug the DAC while playing, the app **pauses** instead of switching to the speaker; the card stays as "Not connected" and the app switches back when you plug it in again. Whether Android/your TV exposes the DAC depends on the device firmware.
- **Optical S/PDIF** usually accepts up to 48 kHz. If you get no sound, set DSD to 44.1 kHz and PCM mode to **Compatible**.
- **Bluetooth** is always listed; select first, pair later.
- **WHEN THE APP OPENS:** choose the default output used when the app opens.

**Wireless streaming:** **WIRELESS STREAMING** ▸ **Scan devices again** ▸ choose a device or UPnP / OpenHome speaker (for example WiiM) or **Google Cast**. The current track moves to that device and keeps its position. Select the TV/device output again to come back.
- The app serves the original file (no transcoding) over a small HTTP server on your LAN for the device to pull.
- Volume is controlled on the receiving device. Gapless is not supported when streaming. Cast may not play DSD/ALAC depending on the device.

**Bit-perfect and device profiles:** the app has a device catalogue and confirmation dialogs for USB/HDMI/S/PDIF/Bluetooth. "VERIFIED – CONFIGURATION" is a configuration-level verification, **not an end-to-end measurement**. Details: [BITPERFECT.md](../BITPERFECT.md).

## 7. Settings

Open **Settings** (gear icon). Main sections:

- **EQUALIZER (EQ):** 10 bands, left/right balance, preamp. With a flat EQ and centred balance, audio passes straight through untouched. When you boost bands, the app lowers the gain automatically to avoid clipping (slightly quieter, but not distorted). On TV: ◂ ▸ select a band, press OK, then ▴ ▾ to adjust.
- **DSD PLAYBACK:** DSD (DSF/DFF) is decoded in software to 24-bit PCM; choose 44.1 / 88.2 / 176.4 kHz. No native DSD/DoP on Android 8; DST-compressed DFF is not supported.
- **THEME / LAYOUT:** choose a theme for the whole app, colour options, and the Now Playing layout.
- **DISPLAY:** Auto / FHD / 4K. If text looks small on a Full HD TV, choose FHD.
- **LANGUAGE:** Tiếng Việt / English.
- **BACKGROUND, TV HOME:** TV options.
- **OLED BURN-IN PROTECTION:** option for OLED screens.
- **APP UPDATE, ERROR LOG, ABOUT:** at the bottom.

## 8. Playlists, Favorites, History

- **Playlists** (its own item in the TV navigation bar): create and manage your playlists.
- **Favorites:** mark ♥ while listening; on TV press **Menu** to add/remove a favourite.
- **History** and **Habits** record what you have played.
- If you rename or move files, Favorites/History follow the new path when exactly one file matches; if it is ambiguous the app does nothing and deletes nothing.
- Smart lists: Recently added, Most played, Never played, Hi-Res, DSD, Random.

## 8b. Covers and lyrics (no AI)
Settings ▸ “Covers & lyrics”.
- **Cover of the current track** and **Albums/folders without a cover**: the app searches Deezer, iTunes and MusicBrainz/Cover Art Archive by title, artist, album and file name (with and without diacritics); each image shows its source, size (px, KB) and match so you can choose. On phones you can edit the search text.
- **Find lyrics by title** (LRCLIB): preview, compare length, then confirm.
- Everything is stored inside the app only, never in your music files, and only after you confirm. Track/artist/album names are sent to those services when you search.

## 9. AI Assistant (optional)

Open it from the **AI Assistant** menu. Every AI feature only runs when you press the button. To use it you enter your own AI-service API key (for example Google Gemini, from https://aistudio.google.com/apikey); the key is stored encrypted on the device. Without a key the app plays music normally.

Features include listening suggestions by weather, holidays and mood; and quick search. (Cover art and lyrics search do NOT use AI: see “Covers & lyrics” in Settings.) When you use AI, track/artist/album names and measured values may be sent to the AI service you chose.

## 10. TV remote controls

| Key | Action |
|---|---|
| ◂ ▸ ▴ ▾ | Move between items |
| OK | Select / Play–Pause |
| Menu | Add/remove Favorite |
| Back | Go back (to Library) |

Some Now Playing layouts seek ±10 seconds with ◂ ▸. Keys may differ by layout and by TV.

## 11. Troubleshooting

- **No music shown:** check the storage permission; go to **Sources** and rescan; check the source is ticked in **⚙ Visible sources**.
- **A DLNA/WiiM folder will not open:** open **Settings ▸ Error log**, find the `W/Folder` line (it names the folder that failed to open) and send it to the developer. Browsing directly from the device name in the source bar is a workaround.
- **No sound on optical S/PDIF:** see [section 6](#6-audio-output).
- **UPnP speaker was switched off and on:** the app rescans to get its new control address; if it still fails, select the device again in **Output**.
- **Cannot sign in to Google Drive:** see the ~100-account limit in [section 3](#google-drive), or use your own Client ID.
- **Slow scans / performance reports:** since 3.1.6 every storage scan writes one `ScanMetrics` line to the Error log (numbers only, no file names). Send it with your USB type and file system to help tuning.
- **Reporting a bug:** Settings ▸ **Error log** lets you view and export the log (shown in the interface language).

## 12. Known limitations

- Truly gapless playback is not guaranteed: when the format changes between two tracks the audio output must be reconfigured and a short silence is possible.
- No DoP / native DSD; no ReplayGain.
- There is no end-to-end bit-perfect verification; USB DACs have not been measured.
- Some new features have not been tested on every device: testing was mostly on a TV (Sony Bravia 2015), a WiiM Ultra and a MinimServer NAS; phones have had less testing.

---

Copyright © 2026 Phan Kim Phụng. See [LICENSE](../LICENSE) and [THIRD_PARTY_LICENSES.md](../THIRD_PARTY_LICENSES.md). GitHub: https://github.com/PhungP
