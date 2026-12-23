package com.grape.play;

import org.junit.Test;
import org.w3c.dom.*;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.File;
import java.util.*;
import static org.junit.Assert.*;

/** Đọc AndroidManifest.xml thật: bộ lọc Intent khớp danh sách định dạng bộ phát hỗ trợ. */
public class ManifestIntentTests {
    private static List<String> attrs(Element f, String tag, String name) {
        List<String> out = new ArrayList<>();
        NodeList l = f.getElementsByTagName(tag);
        for (int i = 0; i < l.getLength(); i++) { String v = ((Element) l.item(i)).getAttribute(name); if (!v.isEmpty()) out.add(v); }
        return out;
    }
    private static Element filter(String action) throws Exception {
        File m = new File("src/main/AndroidManifest.xml");
        if (!m.exists()) m = new File("app/src/main/AndroidManifest.xml");
        NodeList l = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(m).getElementsByTagName("intent-filter");
        for (int i = 0; i < l.getLength(); i++) if (attrs((Element) l.item(i), "action", "android:name").contains(action)) return (Element) l.item(i);
        throw new AssertionError("thiếu bộ lọc " + action);
    }

    @Test public void viewFilterHandlesContentAndFile() throws Exception {
        Element f = filter("android.intent.action.VIEW");
        assertEquals(Arrays.asList("content", "file"), attrs(f, "data", "android:scheme"));
        assertTrue(attrs(f, "category", "android:name").contains("android.intent.category.DEFAULT"));
    }
    @Test public void everyDeclaredMimeIsSupportedAndNoWildcards() throws Exception {
        for (String a : new String[]{"android.intent.action.VIEW", "android.intent.action.SEND", "android.intent.action.SEND_MULTIPLE"}) {
            List<String> mimes = attrs(filter(a), "data", "android:mimeType");
            assertFalse(mimes.isEmpty());
            for (String m : mimes) assertNotNull(m, ExternalAudioRules.fromMime(m));
        }
    }
    @Test public void launcherFilterUnchanged() throws Exception {
        Element f = filter("android.intent.action.MAIN");
        assertTrue(attrs(f, "category", "android:name").contains("android.intent.category.LAUNCHER"));
        assertTrue(attrs(f, "data", "android:mimeType").isEmpty());
    }
    @Test public void chooserLabelBreaksButLauncherStaysSearchable() throws Exception {
        for (String a : new String[]{"android.intent.action.VIEW", "android.intent.action.SEND"})
            assertEquals("@string/chooser_label", filter(a).getAttribute("android:label"));
        File m = new File("src/main/AndroidManifest.xml");
        File f = new File("src/main/res/values/strings.xml");
        if (!m.exists()) { m = new File("app/src/main/AndroidManifest.xml"); f = new File("app/src/main/res/values/strings.xml"); }
        Element app = (Element) DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(m).getElementsByTagName("application").item(0);
        assertEquals("@string/chooser_label", app.getAttribute("android:label"));
        // Launcher và tìm kiếm lấy nhãn của activity: phải là chuỗi sạch.
        Element act = (Element) app.getElementsByTagName("activity").item(0);
        assertEquals("GRAPE2Play", act.getAttribute("android:label"));
        String v = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f).getElementsByTagName("string").item(0).getTextContent();
        assertEquals("GRAPE\\u200B2Play", v);
    }
}
