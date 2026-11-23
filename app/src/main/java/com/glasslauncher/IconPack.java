package com.glasslauncher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.drawable.Drawable;

import org.xmlpull.v1.XmlPullParser;
import org.xmlpull.v1.XmlPullParserFactory;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** An icon pack installed on the phone (the common ADW/Nova/Apex format). */
final class IconPack {
    private static final String[] ACTIONS = {
            "org.adw.launcher.THEMES", "com.novalauncher.THEME", "com.anddoes.launcher.THEME",
            "com.fede.launcher.THEME_ICONPACK"};
    private static final Map<String, IconPack> CACHE = new HashMap<>();

    final String pkg;
    private Resources res;
    private final Map<String, String> map = new HashMap<>();
    private final List<String> backs = new ArrayList<>();
    private String mask;
    private String upon;
    private float scale = 1f;

    private IconPack(String pkg) {
        this.pkg = pkg;
    }

    /** Package name to label, for every icon pack found. */
    static Map<String, String> list(Context c) {
        PackageManager pm = c.getPackageManager();
        Map<String, String> out = new LinkedHashMap<>();
        for (String action : ACTIONS) {
            try {
                for (ResolveInfo r : pm.queryIntentActivities(new Intent(action), 0)) {
                    String p = r.activityInfo.packageName;
                    if (!out.containsKey(p)) {
                        out.put(p, pm.getApplicationLabel(r.activityInfo.applicationInfo).toString());
                    }
                }
            } catch (RuntimeException ignored) {
                // skip an action the system refuses to answer
            }
        }
        return out;
    }

    static synchronized IconPack get(Context c, String pkg) {
        if (pkg == null || pkg.isEmpty() || Skin.GLASS_PACK.equals(pkg)) {
            return null;        // "Glass icons" is drawn by the launcher itself, not read from an app
        }
        if (CACHE.containsKey(pkg)) {
            return CACHE.get(pkg);
        }
        IconPack p = null;
        try {
            p = new IconPack(pkg);
            p.parse(c);
        } catch (Exception e) {
            p = null;
        }
        CACHE.put(pkg, p);
        return p;
    }

    static synchronized void forget() {
        CACHE.clear();
    }

    private void parse(Context c) throws Exception {
        PackageManager pm = c.getPackageManager();
        res = pm.getResourcesForApplication(pkg);
        XmlPullParser xp = null;
        int id = res.getIdentifier("appfilter", "xml", pkg);
        if (id != 0) {
            xp = res.getXml(id);
        } else {
            InputStream in = res.getAssets().open("appfilter.xml");
            xp = XmlPullParserFactory.newInstance().newPullParser();
            xp.setInput(in, null);
        }
        int ev = xp.getEventType();
        while (ev != XmlPullParser.END_DOCUMENT) {
            if (ev == XmlPullParser.START_TAG) {
                String n = xp.getName();
                if ("item".equals(n)) {
                    String comp = xp.getAttributeValue(null, "component");
                    String dr = xp.getAttributeValue(null, "drawable");
                    if (comp != null && dr != null && comp.startsWith("ComponentInfo{") && comp.endsWith("}")) {
                        map.put(comp.substring(14, comp.length() - 1), dr);
                    }
                } else if ("iconback".equals(n)) {
                    for (int i = 0; i < xp.getAttributeCount(); i++) {
                        if (xp.getAttributeName(i).startsWith("img")) {
                            backs.add(xp.getAttributeValue(i));
                        }
                    }
                } else if ("iconmask".equals(n)) {
                    mask = firstImg(xp);
                } else if ("iconupon".equals(n)) {
                    upon = firstImg(xp);
                } else if ("scale".equals(n)) {
                    try {
                        scale = Float.parseFloat(xp.getAttributeValue(null, "factor"));
                    } catch (Exception ignored) {
                        scale = 1f;
                    }
                }
            }
            ev = xp.next();
        }
    }

    private static String firstImg(XmlPullParser xp) {
        for (int i = 0; i < xp.getAttributeCount(); i++) {
            if (xp.getAttributeName(i).startsWith("img")) {
                return xp.getAttributeValue(i);
            }
        }
        return null;
    }

    private Drawable drawable(String name) {
        if (name == null) {
            return null;
        }
        int id = res.getIdentifier(name, "drawable", pkg);
        if (id == 0) {
            id = res.getIdentifier(name, "mipmap", pkg);
        }
        if (id == 0) {
            return null;
        }
        try {
            return res.getDrawable(id, null);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap draw(Drawable d, int px) {
        Bitmap b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, px, px);
        d.draw(new Canvas(b));
        return b;
    }

    /** Every icon the pack draws for an app, by drawable name (for choosing one by hand). */
    List<String> names() {
        java.util.TreeSet<String> set = new java.util.TreeSet<>(map.values());
        return new ArrayList<>(set);
    }

    /** One icon of the pack by its drawable name, or null. */
    Bitmap named(String name, int px) {
        Drawable d = drawable(name);
        if (d == null) {
            return null;
        }
        try {
            return draw(d, px);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The pack's own icon for this app, or null if the pack has none. */
    Bitmap icon(ComponentName cn, int px) {
        String name = map.get(cn.flattenToString());
        if (name == null) {
            name = map.get(cn.getPackageName() + "/" + cn.getClassName());
        }
        Drawable d = drawable(name);
        if (d == null) {
            return null;
        }
        try {
            return draw(d, px);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The app's own icon dressed in the pack's back, mask and overlay, or null if the pack has none. */
    Bitmap fallback(Drawable app, int px) {
        Drawable back = backs.isEmpty() ? null : drawable(backs.get(Math.abs(app.hashCode()) % backs.size()));
        Drawable m = drawable(mask);
        Drawable up = drawable(upon);
        if (back == null && m == null && up == null) {
            return null;
        }
        Bitmap out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        if (back != null) {
            back.setBounds(0, 0, px, px);
            back.draw(cv);
        }
        int s = Math.round(px * Math.max(0.3f, Math.min(1f, scale)));
        int o = (px - s) / 2;
        app.setBounds(o, o, o + s, o + s);
        app.draw(cv);
        if (m != null) {
            Paint dstIn = new Paint(Paint.ANTI_ALIAS_FLAG);
            dstIn.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_IN));
            cv.drawBitmap(draw(m, px), 0, 0, dstIn);
        }
        if (up != null) {
            up.setBounds(0, 0, px, px);
            up.draw(cv);
        }
        return out;
    }
}
