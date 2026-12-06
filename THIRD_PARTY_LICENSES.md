# Third-party licenses

This project is © 2026 Phan Kim Phụng, all rights reserved (see [LICENSE](LICENSE)). That license covers only the
project's own code. The third-party components below keep their own copyright and license; they are **not** covered
by the project's LICENSE. This list is a good-faith summary and may not name every transitive dependency; run
`./gradlew app:dependencies` (Android) or `npm ls` (web) for the exact tree.

| Component | License | Copyright holder |
|---|---|---|
| AndroidX (activity-compose, core-ktx, lifecycle-runtime-ktx, tvprovider), Jetpack Compose (BOM 2024.06.00: ui, foundation, material3, material-icons-extended), Media3 ExoPlayer 1.3.1 | Apache-2.0 | The Android Open Source Project / Google |
| OkHttp 4.12.0 (and Okio) | Apache-2.0 | Square, Inc. |
| ZXing core 3.5.3 | Apache-2.0 | ZXing authors |
| smbj 0.13.0 (SMB client) and its transitive dependencies (e.g. Bouncy Castle, SLF4J, mbassador) | Apache-2.0 and others (Bouncy Castle: MIT-style; SLF4J: MIT) | Hierynomus and respective authors |
| Kotlin standard library | Apache-2.0 | JetBrains s.r.o. |

Apache-2.0: full text in [LICENSES/Apache-2.0.txt](LICENSES/Apache-2.0.txt). Licensed under the Apache License, Version 2.0; you may not use these files except in compliance with the License. Software is distributed on an "AS IS" BASIS, without warranties or conditions of any kind.

## External services (not bundled)

The app calls the services below over the network. No code or data from them is bundled; use is subject to each
provider's own terms, and API keys are supplied by the user where required.

- Deezer, iTunes Search, MusicBrainz (cover art lookup)
- Google Drive / Google OAuth, Microsoft OneDrive / Microsoft identity (cloud sources)
- OpenRouter, NVIDIA API (optional AI features, user-supplied key)
- ipwho.is, ipapi.co (approximate location)

## Logo dịch vụ đám mây (nhận diện nguồn trong Thư viện)
- Google Drive icon (2020) và Microsoft OneDrive icon (2025–nay), lấy từ Wikimedia Commons. Đây là nhãn hiệu của Google LLC và Microsoft Corporation; app chỉ dùng để chỉ ra nguồn Google Drive/OneDrive mà người dùng đã kết nối, không hàm ý được các hãng bảo trợ.
