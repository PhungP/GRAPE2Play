package com.grape.play;

import static org.junit.Assert.*;
import org.junit.Test;

public class KeyEventLogTests {
    @Test public void recordsSourceAndRepeat() {
        KeyEventLog.clear();
        KeyEventLog.record(1000, "Activity", 22, 0x06cb, 0x1594, "PLAY_PAUSE", 0, 3, true);
        String d = KeyEventLog.dump();
        assertTrue(d, d.contains("06cb:1594"));
        assertTrue(d, d.contains("PLAY_PAUSE DOWN rep=3 phát=có"));
        assertTrue(d, d.contains("dev=22"));
    }
    @Test public void capsBuffer() {
        KeyEventLog.clear();
        for (int i = 0; i < KeyEventLog.CAP + 50; i++) KeyEventLog.record(i, "Activity", 1, 0, 0, "K", 0, 0, false);
        assertTrue(KeyEventLog.dump().contains("Số dòng: " + KeyEventLog.CAP));
    }
    @Test public void emptyMessage() { KeyEventLog.clear(); assertTrue(KeyEventLog.dump().contains("chưa nhận")); }
    @Test public void noteIsKept() { KeyEventLog.clear(); KeyEventLog.note(5, "PWR true lý do=USER_REQUEST"); assertTrue(KeyEventLog.dump().contains("PWR true lý do=USER_REQUEST")); }
}
