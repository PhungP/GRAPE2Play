package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

/** Test so sánh phiên bản . */
final class VersionTests {
    private VersionTests() {}
    static void run() {
        check(Versions.isNewer("0.8.10", "0.8.9") && !Versions.isNewer("0.8.9", "0.8.10"), "VER1. 0.8.10 > 0.8.9 (so từng số)");
        check(Versions.compare("v2.9.4", "2.9.4") == 0 && Versions.compare("V.2.9.5", "2.9.4") > 0, "VER2. tiền tố v/V/v. được bỏ qua");
        check(Versions.compare("2.9", "2.9.0") == 0 && Versions.compare("2.9.1", "2.9") > 0, "VER3. thiếu số coi như 0");
        check(Versions.compare("", "0") == 0 && Versions.compare(null, "1") < 0, "VER4. rỗng/null không ném lỗi");
        check(Versions.isNewer("3.9.2", "3.9.2-rc1") && !Versions.isNewer("3.9.2-rc1", "3.9.2") && !Versions.isNewer("3.9.1", "3.9.2-rc1") && Versions.isNewer("3.9.2-rc1", "3.9.1-usb4")
              && Versions.isNewer("3.9.2", "3.9.1-usb4"), "VER6. bản chính thức mới hơn bản rc cùng số");
        check(Versions.isNewer("v3.5.2", "3.5.1") && !Versions.isNewer("v3.5.1", "3.5.1") && !Versions.isNewer("3.5.0", "3.5.1") && Versions.isNewer("3.10.0", "3.9.9"), "VER5. tag v3.5.x so với versionName 3.5.1");
    }
}
