package com.glasslauncher;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/**
 * Translations of the settings. The English text is the key: assets/tr/en.txt lists every translatable string as "number, tab, text",
 * and assets/tr/&lt;code&gt;.txt gives the same numbers in another language. Anything without a translation stays in English.
 */
final class Strings {
    private static String loadedFor = "";
    private static Map<String, String> table = new HashMap<>();

    private Strings() { }

    static synchronized String tr(Context c, String english) {
        if (english == null || english.isEmpty()) {
            return english;
        }
        String code = LPrefs.language(c);
        if ("en".equals(code)) {
            return english;
        }
        if (!code.equals(loadedFor)) {
            table = load(c.getApplicationContext().getAssets(), code);
            loadedFor = code;
        }
        String t = table.get(english);
        return t == null ? english : t;
    }

    static String[] trAll(Context c, String[] english) {
        String[] out = new String[english.length];
        for (int i = 0; i < out.length; i++) {
            out[i] = tr(c, english[i]);
        }
        return out;
    }

    private static Map<String, String> load(AssetManager am, String code) {
        Map<String, String> out = new HashMap<>();
        try {
            Map<Integer, String> en = read(am, "tr/en.txt");
            Map<Integer, String> to = read(am, "tr/" + code + ".txt");
            for (Map.Entry<Integer, String> e : en.entrySet()) {
                String t = to.get(e.getKey());
                if (t != null && !t.trim().isEmpty()) {
                    out.put(e.getValue(), t);
                }
            }
        } catch (Exception ignored) {
            // no table for this language: the settings stay in English
        }
        return out;
    }

    private static Map<Integer, String> read(AssetManager am, String path) throws Exception {
        Map<Integer, String> m = new HashMap<>();
        try (InputStream in = am.open(path);
             BufferedReader r = new BufferedReader(new InputStreamReader(in, "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) {
                int tab = line.indexOf('\t');
                if (tab <= 0) {
                    continue;
                }
                try {
                    m.put(Integer.parseInt(line.substring(0, tab).trim()), line.substring(tab + 1));
                } catch (NumberFormatException ignored) {
                    // a stray line
                }
            }
        }
        return m;
    }
}
