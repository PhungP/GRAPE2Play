package com.grape.play;

import static com.grape.play.AudioCoreTests.check;

/** Ghi chú phát hành song ngữ (cửa sổ cập nhật). */
final class ReleaseNotesTests {
    private ReleaseNotesTests() {}
    static void run() {
        String both = "# 3.3.1\n- Sửa lỗi A\n\n<!-- EN -->\n# 3.3.1\n- Fixed bug A";
        check(ReleaseNotes.pick(both, false).contains("Sửa lỗi A") && !ReleaseNotes.pick(both, false).contains("Fixed"), "RN1. giao diện Việt lấy phần tiếng Việt");
        check(ReleaseNotes.pick(both, true).contains("Fixed bug A") && !ReleaseNotes.pick(both, true).contains("Sửa lỗi"), "RN2. giao diện English lấy phần English");
        String vi = "- Chỉ tiếng Việt";
        check(ReleaseNotes.pick(vi, false).equals(vi), "RN3. bản chỉ tiếng Việt giữ nguyên khi giao diện Việt");
        check(ReleaseNotes.pick(vi, true).startsWith(ReleaseNotes.VI_ONLY) && ReleaseNotes.pick(vi, true).contains("Chỉ tiếng Việt"), "RN4. bản chỉ tiếng Việt có dòng báo khi giao diện English");
        check(ReleaseNotes.pick("", true).isEmpty() && ReleaseNotes.pick(null, true).isEmpty(), "RN5. rỗng/null không ném lỗi");
        check(ReleaseNotes.pick("--- EN ---\nOnly English", false).contains("Only English"), "RN6. thiếu phần Việt thì dùng phần English");
        check(ReleaseNotes.pick("Vi\n## English\nEn", true).equals("En"), "RN7. tiêu đề '## English' cũng là dấu phân cách");
    }
}
