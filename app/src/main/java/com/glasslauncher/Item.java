package com.glasslauncher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** One thing placed on the home screen or dock: an app icon or a widget. */
final class Item {
    static final int HOME = 0;
    static final int DOCK = 1;
    static final String APP = "app";
    static final String WIDGET = "widget";
    static final String FOLDER = "folder";
    /** A marker where a widget from an imported layout belongs; tapping it lets the user choose the widget. */
    static final String PLACEHOLDER = "ph";

    long id;
    String type = APP;
    int container = HOME;
    int page;
    int x;
    int y;
    int spanX = 1;
    int spanY = 1;
    String pkg = "";
    String cls = "";
    int widgetId = -1;
    String name = "";
    /** For a folder: its apps, each as "package/class". */
    List<String> apps = new ArrayList<>();

    JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("t", type);
        o.put("c", container);
        o.put("p", page);
        o.put("x", x);
        o.put("y", y);
        o.put("sx", spanX);
        o.put("sy", spanY);
        o.put("pkg", pkg);
        o.put("cls", cls);
        o.put("w", widgetId);
        if (isFolder() || isPlaceholder()) {
            o.put("n", name);
        }
        if (isFolder()) {
            o.put("a", new JSONArray(apps));
        }
        return o;
    }

    static Item fromJson(JSONObject o) {
        Item i = new Item();
        i.id = o.optLong("id");
        i.type = o.optString("t", APP);
        i.container = o.optInt("c", HOME);
        i.page = o.optInt("p");
        i.x = o.optInt("x");
        i.y = o.optInt("y");
        i.spanX = Math.max(1, o.optInt("sx", 1));
        i.spanY = Math.max(1, o.optInt("sy", 1));
        i.pkg = o.optString("pkg");
        i.cls = o.optString("cls");
        i.widgetId = o.optInt("w", -1);
        i.name = o.optString("n", "");
        JSONArray a = o.optJSONArray("a");
        if (a != null) {
            for (int k = 0; k < a.length(); k++) {
                i.apps.add(a.optString(k));
            }
        }
        return i;
    }

    boolean isPlaceholder() {
        return PLACEHOLDER.equals(type);
    }

    boolean isFolder() {
        return FOLDER.equals(type);
    }

    boolean isApp() {
        return APP.equals(type);
    }

    boolean isWidget() {
        return WIDGET.equals(type);
    }
}
