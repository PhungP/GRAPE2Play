#!/bin/sh
# WiiM Mode pure-logic tests (no Android SDK). Needs a JDK. Prints "passed=N failed=M"; exit 0 when failed=0.
set -e
D=$(cd "$(dirname "$0")/.." && pwd)
OUT=$(mktemp -d)
javac -encoding UTF-8 -d "$OUT" $(find "$D/app/src/main/java/com/grape/play/wiim" -name '*.java') "$D/app/src/test/java/com/grape/play/wiim/WiiMTests.java" "$D/app/src/test/java/com/grape/play/wiim/WiiMNetTests.java" "$D/app/src/test/java/com/grape/play/wiim/WiiMControlTests.java" "$D/app/src/test/java/com/grape/play/wiim/WiiMEventTests.java" "$D/app/src/test/java/com/grape/play/wiim/WiiMQueueTests.java" "$D/app/src/test/java/com/grape/play/wiim/WiiMUpnpTests.java" "$D/app/src/test/java/com/grape/play/wiim/WiiMLibraryTests.java"
java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$OUT" com.grape.play.wiim.WiiMTests
