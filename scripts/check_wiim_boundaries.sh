#!/bin/sh
# WiiM Mode boundary guard. Usage: scripts/check_wiim_boundaries.sh [BASE_REF]   (default BASE_REF=HEAD; compares working tree + commits since BASE_REF)
# Fails (exit 1) if (1) any protected Audio Engine path changed, or (2) code under .../wiim/ imports a forbidden class. See docs/WIIM_MODE_PROTECTED_FILES.md.
cd "$(dirname "$0")/.." || exit 2
BASE=${1:-HEAD}
P=app/src/main/java/com/grape/play
PROTECTED="$P/Playback.kt $P/Decoders.kt $P/FlacPcm.java $P/DsdPcm.java $P/DopPcm.java $P/PcmStream.java $P/ByteSource.java $P/Dsp.kt $P/DspMath.java $P/LevelProcessor.kt $P/AudioSettings.kt $P/DeviceMatch.java $P/MixerPlan.java $P/UsbBitPerfect.kt $P/UsbIsoNative.kt $P/UsbClaimProbe.kt $P/UsbClockProbe.java $P/UsbDescParser.java $P/PlayLogic.java $P/DecodeHealth.kt app/src/main/cpp app/build.gradle.kts build.gradle.kts settings.gradle.kts app/src/main/AndroidManifest.xml
$P/BitPerfect.java $P/BitPerfectProbe.kt $P/BitPerfectUi.kt $P/UsbBitPerfectUi.kt $P/UsbDescriptorDump.kt $P/UsbDiagnostic.java $P/UsbDiagnosticCollect.kt $P/OutputPage.kt $P/HiRes.kt $P/HiResBadge.kt $P/Probe.kt $P/Signal.kt $P/Spectrogram.kt $P/SpectrumInsight.kt $P/SpectrumDialog.kt $P/BackgroundAccess.kt $P/MediaSessionBridge.kt $P/HidMediaKeys.kt $P/MediaKeyPolicy.java $P/HidKeyGate.java $P/HidAttachQuarantine.java $P/StreamServer.kt $P/UpnpAv.kt $P/CastClient.kt $P/RemoteControl.kt $P/Renderers.kt $P/QueueOps.java $P/QueueSession.java $P/QueueStore.java $P/QueuePersist.kt $P/QueueWindow.java $P/DeviceRegistry.java $P/DeviceCatalog.java $P/DeviceVerification.java $P/DeviceProfiles.kt $P/DeviceCatalogUi.kt $P/DeviceRegistryUi.kt app/src/main/assets/device_catalog.tsv"
rc=0
CHANGED=$( { git diff --name-only "$BASE" -- $PROTECTED; git ls-files --others --exclude-standard -- $PROTECTED; } | sort -u)
if [ -n "$CHANGED" ]; then echo "FAIL protected files changed:"; echo "$CHANGED"; rc=1; fi
FORBID='import com\.grape\.play\.(Playback|Decoders|Dsp|DspParams|DspProcessor|LevelProcessor|MixerPlan|Usb[A-Za-z]*|BitPerfect[A-Za-z]*|StreamServer|UpnpController|CastController|RemoteController|Renderers|Renderer|AudioSettings|PlaybackService|Keepalive)\b|import androidx\.media3'
if [ -d $P/wiim ]; then
  BAD=$(grep -rnE "$FORBID" $P/wiim 2>/dev/null)
  if [ -n "$BAD" ]; then echo "FAIL forbidden imports in wiim/:"; echo "$BAD"; rc=1; fi
  # pure packages must not use Android/app classes at all
  PURE=$(grep -rnE '^import (android\.|com\.grape\.play\.[A-Za-z]+;|androidx\.)' $P/wiim/api $P/wiim/model $P/wiim/device $P/wiim/discovery $P/wiim/monitor $P/wiim/control $P/wiim/events 2>/dev/null)
  if [ -n "$PURE" ]; then echo "FAIL wiim/{api,model,device,discovery,monitor,control,events} must be pure (JDK only) (no android/app imports):"; echo "$PURE"; rc=1; fi
fi
[ $rc -eq 0 ] && echo "OK: no protected file changed; wiim/ imports clean"
exit $rc
