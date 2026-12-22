package com.grape.play;

import org.junit.Test;
import static org.junit.Assert.*;

public class TesterGateTests {
    // Mã đúng không ghi vào kho mã công khai; đã kiểm tra bằng tay trên máy ảo.
    @Test public void wrongCodesStayLocked() {
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", TesterGate.sha256("abc"));
        assertFalse(TesterGate.matches("000000"));
        assertFalse(TesterGate.matches("00000"));
        assertFalse(TesterGate.matches("0000000"));
        assertFalse(TesterGate.matches(""));
        assertFalse(TesterGate.matches(null));
    }
}
