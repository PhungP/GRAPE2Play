package com.grape.play.wiim.api;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal strict-ish JSON reader (org.json is not available in the pure-JVM test run). Objects→Map, arrays→List, numbers→Double, null→NULL marker handled as null. */
public final class MiniJson {
    private final String s; private int i;
    private MiniJson(String s) { this.s = s; }

    /** Returns Map/List/String/Double/Boolean/null; throws IllegalArgumentException on malformed input or nesting > 32. */
    public static Object parse(String text) {
        if (text == null) throw new IllegalArgumentException("null");
        MiniJson p = new MiniJson(text);
        p.ws(); Object v = p.value(0); p.ws();
        if (p.i != p.s.length()) throw new IllegalArgumentException("trailing data");
        return v;
    }
    /** parse() that returns null instead of throwing. Note a literal JSON null also yields null. */
    public static Object tryParse(String text) { try { return parse(text); } catch (RuntimeException e) { return null; } }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> asObject(Object o) { return o instanceof Map ? (Map<String, Object>) o : null; }

    private void ws() { while (i < s.length() && " \t\r\n".indexOf(s.charAt(i)) >= 0) i++; }
    private char peek() { if (i >= s.length()) throw new IllegalArgumentException("eof"); return s.charAt(i); }
    private void expect(char c) { if (peek() != c) throw new IllegalArgumentException("expected " + c + " at " + i); i++; }

    private Object value(int depth) {
        if (depth > 32) throw new IllegalArgumentException("too deep");
        char c = peek();
        if (c == '{') {
            i++; Map<String, Object> m = new LinkedHashMap<>(); ws();
            if (peek() == '}') { i++; return m; }
            while (true) {
                ws(); String k = str(); ws(); expect(':'); ws(); m.put(k, value(depth + 1)); ws();
                char d = peek(); i++;
                if (d == '}') return m;
                if (d != ',') throw new IllegalArgumentException("bad object at " + i);
            }
        }
        if (c == '[') {
            i++; List<Object> l = new ArrayList<>(); ws();
            if (peek() == ']') { i++; return l; }
            while (true) {
                ws(); l.add(value(depth + 1)); ws();
                char d = peek(); i++;
                if (d == ']') return l;
                if (d != ',') throw new IllegalArgumentException("bad array at " + i);
            }
        }
        if (c == '"') return str();
        if (s.startsWith("true", i)) { i += 4; return Boolean.TRUE; }
        if (s.startsWith("false", i)) { i += 5; return Boolean.FALSE; }
        if (s.startsWith("null", i)) { i += 4; return null; }
        int st = i;
        while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
        if (st == i) throw new IllegalArgumentException("bad value at " + i);
        try { return Double.valueOf(s.substring(st, i)); } catch (NumberFormatException e) { throw new IllegalArgumentException("bad number"); }
    }

    private String str() {
        expect('"'); StringBuilder b = new StringBuilder();
        while (true) {
            char c = peek(); i++;
            if (c == '"') return b.toString();
            if (c != '\\') { b.append(c); continue; }
            char e = peek(); i++;
            switch (e) {
                case '"': b.append('"'); break; case '\\': b.append('\\'); break; case '/': b.append('/'); break;
                case 'b': b.append('\b'); break; case 'f': b.append('\f'); break; case 'n': b.append('\n'); break;
                case 'r': b.append('\r'); break; case 't': b.append('\t'); break;
                case 'u': {
                    if (i + 4 > s.length()) throw new IllegalArgumentException("bad \\u");
                    try { b.append((char) Integer.parseInt(s.substring(i, i + 4), 16)); } catch (NumberFormatException x) { throw new IllegalArgumentException("bad \\u"); }
                    i += 4; break;
                }
                default: throw new IllegalArgumentException("bad escape");
            }
        }
    }
}
