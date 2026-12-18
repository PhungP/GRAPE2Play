# WiiM fixtures
Real responses captured read-only from a WiiM Ultra (firmware Linkplay.5.2.836052, project WiiM_Ultra) on 2026-12-18, idle (nothing playing, no source selected).
Identifiers (MAC, UUID, IPs, SSID, device name, time zone, date/time) were replaced with placeholders before commit. Everything else is verbatim.
Observed: HTTPS 443 works with a self-signed cert; HTTP 80 is closed; getMetaInfo returns the plain text "Failed" when idle; idle getPlayerStatus has status "none", mode "-1" and hex Title/Artist/Album that decode to "Unknown".

Second capture (same device, playing a local FLAC-like track from the device's own USB drive; getPlayerStatus vendor "UDiskLocal", mode 10), files `*.ultra_udisk_play.json`. Only the device IP in albumArtURI was replaced; track text is verbatim.
Observed while playing from USB drive: curpos/totlen are milliseconds; Title/Artist/Album are hex UTF-8 (Vietnamese diacritics decode correctly); plicount/plicurr stay 0 (queue count not reported for this source); loop "0"; getMetaInfo returns plain JSON with album/title/artist, subtitle "unknow", albumArtURI as an https URL ON THE DEVICE (self-signed cert, same host as the API), sampleRate "44100", bitDepth "16", bitRate "717" (kbps, compressed-file rate, not 1411) and trackId.
- `browseQueue.ultra_upnpserver.xml`: real PlayQueue `BrowseQueue` SOAP reply (WiiM Ultra, source UPnPServer, 12 total / first 8 kept; host replaced by 10.0.0.10). Note the triple escaping and `&amp;` inside a title.
