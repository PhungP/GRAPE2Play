package com.grape.play.wiim.api;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;

/** getPlayerStatus Title/Artist/Album are hex-encoded UTF-8 (observed on Pro Plus fw 4.8.814734 by a third party; not yet verified here). */
public final class HexText {
    private HexText() {}
    /** Decodes even-length hex as strict UTF-8; anything else (not hex, odd length, invalid UTF-8) is returned unchanged. */
    public static String decodeOrSame(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.isEmpty() || (t.length() & 1) != 0 || t.length() > 4096) return s;
        byte[] b = new byte[t.length() / 2];
        for (int i = 0; i < b.length; i++) {
            int hi = Character.digit(t.charAt(2 * i), 16), lo = Character.digit(t.charAt(2 * i + 1), 16);
            if (hi < 0 || lo < 0) return s;
            b[i] = (byte) ((hi << 4) | lo);
        }
        try {
            return StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(b)).toString();
        } catch (CharacterCodingException e) { return s; }
    }
}
