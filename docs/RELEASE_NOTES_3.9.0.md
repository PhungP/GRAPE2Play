# GRAPE2Play 3.9.0 – USB Audio Stage 2 (Community Pre-release)

**This is a community test Pre-release, not a Stable release.** It is not offered by in-app update to Stable users.

## What's New

* Added USB Audio capability planning.
* Added USB audio diagnostics and export (TXT/JSON).
* Added audio output capability reporting.
* Improved USB audio compatibility diagnostics.

## Verification Status

* Software Verification: PASS
* Hardware Verification: NOT YET VERIFIED
* Audio Architecture: Android-managed USB Audio (AudioTrack)
* Direct USB Exclusive Audio: Not implemented
* Native DSD: Not verified

## Community Testing Required

We invite the community to test USB DAC compatibility across different Android devices and DAC models.
Please report:

* Android device and Android version.
* USB DAC model.
* Audio formats tested.
* Playback results.
* Diagnostic TXT/JSON report.
* Any playback interruptions, distortion, or compatibility issues.

Important: Successful playback or Android-reported sample rate does not by itself prove bit-perfect output. Hardware verification is still ongoing.
Please report both successful and unsuccessful test results to help improve compatibility.

Test guide: `USB_COMMUNITY_TESTING.md` (attached). Requires Android 14+ and a USB DAC for the Android USB Bit-perfect option; the diagnostic export works on any device.
