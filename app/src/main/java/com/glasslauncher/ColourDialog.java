package com.glasslauncher;

import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

/**
 * A colour chooser in the glass look: a colour wheel (angle is the hue, distance from the centre the saturation),
 * saturation and brightness sliders, and a hex code that can be copied and pasted.
 */
final class ColourDialog {
    interface Listener {
        void picked(int colour);
    }

    private ColourDialog() { }

    /** The wheel itself. It edits the shared hsv array. */
    private static final class Wheel extends View {
        private final float[] hsv;
        private final Runnable changed;
        private final Paint hue = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint white = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private float cx;
        private float cy;
        private float r;

        Wheel(Context c, float[] hsv, Runnable changed) {
            super(c);
            this.hsv = hsv;
            this.changed = changed;
            this.density = c.getResources().getDisplayMetrics().density;
            ring.setStyle(Paint.Style.STROKE);
            dot.setStyle(Paint.Style.FILL);
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            cx = w / 2f;
            cy = h / 2f;
            r = Math.min(w, h) / 2f - 14 * density;
            int[] cols = new int[7];
            for (int i = 0; i < 7; i++) {
                cols[i] = Color.HSVToColor(new float[]{i * 60f, 1f, 1f});
            }
            hue.setShader(new SweepGradient(cx, cy, cols, null));
            white.setShader(new RadialGradient(cx, cy, Math.max(1f, r), 0xFFFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawCircle(cx, cy, r, hue);
            canvas.drawCircle(cx, cy, r, white);
            dim.setColor(Color.argb(Math.round((1f - hsv[2]) * 255f), 0, 0, 0));
            canvas.drawCircle(cx, cy, r, dim);
            ring.setColor(0x66FFFFFF);
            ring.setStrokeWidth(1.5f * density);
            canvas.drawCircle(cx, cy, r, ring);
            double a = Math.toRadians(hsv[0]);
            float px = cx + (float) Math.cos(a) * hsv[1] * r;
            float py = cy + (float) Math.sin(a) * hsv[1] * r;
            dot.setColor(Color.HSVToColor(hsv));
            canvas.drawCircle(px, py, 13 * density, dot);
            ring.setColor(0xFF000000);
            ring.setStrokeWidth(4.5f * density);
            canvas.drawCircle(px, py, 13 * density, ring);
            ring.setColor(0xFFFFFFFF);
            ring.setStrokeWidth(2.5f * density);
            canvas.drawCircle(px, py, 13 * density, ring);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
                getParent().requestDisallowInterceptTouchEvent(true);
                float dx = e.getX() - cx;
                float dy = e.getY() - cy;
                float h = (float) Math.toDegrees(Math.atan2(dy, dx));
                if (h < 0) {
                    h += 360f;
                }
                hsv[0] = h >= 360f ? 0f : h;
                hsv[1] = Math.max(0f, Math.min(1f, (float) Math.hypot(dx, dy) / Math.max(1f, r)));
                changed.run();
                return true;
            }
            return a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL || super.onTouchEvent(e);
        }
    }

    /** "#RRGGBB", "RRGGBB", "#RGB" or Android's "#AARRGGBB" as an opaque colour; null if it is not a colour. */
    static Integer parseHex(String text) {
        if (text == null) {
            return null;
        }
        String s = text.trim();
        if (s.startsWith("#")) {
            s = s.substring(1);
        }
        if (s.length() == 3) {
            s = "" + s.charAt(0) + s.charAt(0) + s.charAt(1) + s.charAt(1) + s.charAt(2) + s.charAt(2);
        }
        if (s.length() == 8) {
            s = s.substring(2);
        }
        if (s.length() != 6) {
            return null;
        }
        try {
            return 0xFF000000 | Integer.parseInt(s, 16);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    interface AlphaListener {
        void picked(int colour, int opacityPct);
    }

    static void show(Context c, String title, int initial, Listener listener) {
        showImpl(c, title, initial, -1, listener, null);
    }

    /** The same chooser with an Opacity slider (0 to 100 per cent) under the other two. */
    static void showWithOpacity(Context c, String title, int initial, int opacityPct, AlphaListener listener) {
        showImpl(c, title, initial, LPrefs.clamp(opacityPct, 0, 100), null, listener);
    }

    private static void showImpl(final Context c, String title, int initial, int opacityStart, final Listener listener,
                                 final AlphaListener alphaListener) {
        final int[] opacity = {Math.max(0, opacityStart)};
        final boolean withOpacity = opacityStart >= 0;
        final float density = c.getResources().getDisplayMetrics().density;
        final float[] hsv = new float[3];
        Color.colorToHSV(initial | 0xFF000000, hsv);
        final int original = initial | 0xFF000000;

        final Dialog dlg = new Dialog(c, android.R.style.Theme_Material_Dialog_NoActionBar);
        Window win = dlg.getWindow();
        win.setBackgroundDrawable(Skin.panel(c, density, 28 * density));
        win.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        final LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * density);
        box.setPadding(pad, pad, pad, pad - Math.round(4 * density));

        TextView head = new TextView(c);
        head.setText(title);
        head.setTextColor(0xFFFFFFFF);
        head.setTextSize(20);
        head.setTypeface(null, android.graphics.Typeface.BOLD);
        box.addView(head);

        // old colour on the left, new one on the right
        LinearLayout sw = new LinearLayout(c);
        final View oldSwatch = new View(c);
        final View newSwatch = new View(c);
        sw.addView(oldSwatch, new LinearLayout.LayoutParams(0, Math.round(36 * density), 1f));
        sw.addView(newSwatch, new LinearLayout.LayoutParams(0, Math.round(36 * density), 1f));
        LinearLayout.LayoutParams swp = new LinearLayout.LayoutParams(-1, -2);
        swp.topMargin = Math.round(12 * density);
        box.addView(sw, swp);
        GradientDrawable og = new GradientDrawable();
        og.setColor(withOpacity ? (original & 0xFFFFFF) | (Math.round(opacity[0] * 2.55f) << 24) : original);
        og.setCornerRadii(new float[]{10 * density, 10 * density, 0, 0, 0, 0, 10 * density, 10 * density});
        oldSwatch.setBackground(og);

        final EditText hex = new EditText(c);
        final SeekBar[] bars = new SeekBar[4];       // saturation, lightness, hue, opacity
        final EditText[] nums = new EditText[4];     // hue, saturation, lightness, opacity
        final int[] editing = {-1};
        final GradientDrawable[] tracks = new GradientDrawable[2];
        final boolean[] busy = {false};
        final boolean[] typing = {false};
        final Wheel[] wheel = new Wheel[1];
        final Runnable refresh = () -> {
            int col = Color.HSVToColor(hsv);
            GradientDrawable g = new GradientDrawable();
            g.setColor(withOpacity ? (col & 0xFFFFFF) | (Math.round(opacity[0] * 2.55f) << 24) : col);
            g.setCornerRadii(new float[]{0, 0, 10 * density, 10 * density, 10 * density, 10 * density, 0, 0});
            newSwatch.setBackground(g);
            busy[0] = true;
            if (!typing[0]) {
                hex.setText(String.format("#%06X", col & 0xFFFFFF));
            }
            bars[0].setProgress(Math.round(hsv[1] * 100f));
            bars[1].setProgress(Math.round(hsv[2] * 100f));
            bars[2].setProgress(Math.min(359, Math.round(hsv[0])));
            if (bars[3] != null) {
                bars[3].setProgress(opacity[0]);
            }
            int[] vals = {Math.min(359, Math.round(hsv[0])), Math.round(hsv[1] * 100f), Math.round(hsv[2] * 100f), opacity[0]};
            for (int k = 0; k < 4; k++) {
                if (nums[k] != null && k != editing[0]) {
                    String t = String.valueOf(vals[k]);
                    if (!t.contentEquals(nums[k].getText())) {
                        nums[k].setText(t);
                    }
                }
            }
            float[] full = {hsv[0], 1f, 1f};
            int pure = Color.HSVToColor(full);
            tracks[0].setColors(new int[]{0xFFFFFFFF, pure});
            tracks[1].setColors(new int[]{0xFF000000, pure});
            busy[0] = false;
            wheel[0].invalidate();
        };

        wheel[0] = new Wheel(c, hsv, refresh);
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(Math.round(260 * density), Math.round(260 * density));
        wlp.gravity = Gravity.CENTER_HORIZONTAL;
        wlp.topMargin = Math.round(8 * density);
        box.addView(wheel[0], wlp);

        final java.util.function.BiConsumer<Integer, Integer> apply = (k, v) -> {
            switch (k) {
                case 0:
                    hsv[0] = Math.min(359, v);
                    break;
                case 1:
                    hsv[1] = v / 100f;
                    break;
                case 2:
                    hsv[2] = v / 100f;
                    break;
                default:
                    opacity[0] = v;
                    break;
            }
        };
        String[] names = {"Hue", "Saturation", "Lightness", "Opacity"};
        int[] maxes = {359, 100, 100, 100};
        for (int i = 0; i < (withOpacity ? 4 : 3); i++) {
            final int idx = i;
            final int max = maxes[i];
            TextView label = new TextView(c);
            label.setText(names[i]);
            label.setTextColor(0xCCFFFFFF);
            label.setTextSize(13);
            label.setPadding(Math.round(4 * density), Math.round(6 * density), 0, 0);
            box.addView(label);
            SeekBar bar = new SeekBar(c);
            bar.setMax(max);
            GradientDrawable track;
            if (i == 0) {
                track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                        new int[]{0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000});
            } else if (i == 3) {
                track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0x00FFFFFF, 0xFFFFFFFF});
            } else {
                track = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{0xFFFFFFFF, 0xFFFF0000});
                tracks[i - 1] = track;
            }
            track.setCornerRadius(8 * density);
            track.setStroke(Math.round(density), 0x55FFFFFF);
            track.setSize(0, Math.round(14 * density));
            bar.setProgressDrawable(track);
            bar.setSplitTrack(false);
            bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int p, boolean fromUser) {
                    if (fromUser) {
                        apply.accept(idx, p);
                        refresh.run();
                    }
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) { }

                @Override
                public void onStopTrackingTouch(SeekBar sb) { }
            });
            bars[i == 0 ? 2 : i == 3 ? 3 : i - 1] = bar;

            // a number field beside the slider, for typing the value in
            final EditText num = new EditText(c);
            num.setInputType(InputType.TYPE_CLASS_NUMBER);
            num.setSingleLine(true);
            num.setGravity(Gravity.CENTER);
            num.setTextColor(0xFFFFFFFF);
            num.setTextSize(15);
            GradientDrawable numBg = new GradientDrawable();
            numBg.setCornerRadius(12 * density);
            numBg.setColor(0x26FFFFFF);
            numBg.setStroke(Math.round(density), 0x40FFFFFF);
            num.setBackground(numBg);
            num.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
            nums[i] = num;
            num.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence t, int a, int b2, int c2) { }

                @Override
                public void onTextChanged(CharSequence t, int a, int b2, int c2) { }

                @Override
                public void afterTextChanged(Editable e) {
                    if (busy[0] || e.length() == 0) {
                        return;
                    }
                    int v;
                    try {
                        v = Integer.parseInt(e.toString().trim());
                    } catch (NumberFormatException ex) {
                        return;
                    }
                    apply.accept(idx, Math.max(0, Math.min(max, v)));
                    editing[0] = idx;
                    refresh.run();
                    editing[0] = -1;
                }
            });
            num.setOnEditorActionListener((tv, action, ev) -> {
                android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                        c.getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) {
                    imm.hideSoftInputFromWindow(tv.getWindowToken(), 0);
                }
                return true;
            });
            num.setOnFocusChangeListener((v2, focus) -> {
                if (!focus) {
                    refresh.run();       // tidy up what was typed (a value out of range is pulled back in)
                }
            });
            LinearLayout line = new LinearLayout(c);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.addView(bar, new LinearLayout.LayoutParams(0, Math.round(36 * density), 1f));
            LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(Math.round(72 * density), Math.round(44 * density));
            np.leftMargin = Math.round(8 * density);
            line.addView(num, np);
            box.addView(line, new LinearLayout.LayoutParams(-1, -2));
        }

        // hex code with glass copy and paste buttons
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hex.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hex.setSingleLine(true);
        hex.setHint("#RRGGBB");
        hex.setHintTextColor(0x88FFFFFF);
        hex.setTextColor(0xFFFFFFFF);
        hex.setTextSize(18);
        hex.setTypeface(android.graphics.Typeface.MONOSPACE, android.graphics.Typeface.BOLD);
        hex.setGravity(Gravity.CENTER);
        hex.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        GradientDrawable fieldBg = new GradientDrawable();
        fieldBg.setCornerRadius(14 * density);
        fieldBg.setColor(0x26FFFFFF);
        fieldBg.setStroke(Math.round(density), 0x40FFFFFF);
        hex.setBackground(fieldBg);
        hex.setPadding(Math.round(8 * density), 0, Math.round(8 * density), 0);
        row.addView(hex, new LinearLayout.LayoutParams(0, Math.round(46 * density), 1f));
        TextView copy = GlassButton.text(c, "Copy", v -> {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            String code = String.format("#%06X", Color.HSVToColor(hsv) & 0xFFFFFF);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Colour", code));
            }
            Toast.makeText(c, "Copied " + code, Toast.LENGTH_SHORT).show();
        });
        TextView paste = GlassButton.text(c, "Paste", v -> {
            ClipboardManager cm = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
            Integer col = null;
            if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip() != null && cm.getPrimaryClip().getItemCount() > 0) {
                CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(c);
                col = parseHex(t == null ? null : t.toString());
            }
            if (col == null) {
                Toast.makeText(c, "The clipboard does not hold a colour code such as #8E939C", Toast.LENGTH_SHORT).show();
                return;
            }
            Color.colorToHSV(col, hsv);
            hex.clearFocus();
            refresh.run();
        });
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, Math.round(46 * density));
        bp.leftMargin = Math.round(8 * density);
        row.addView(copy, bp);
        row.addView(paste, bp);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
        rp.topMargin = Math.round(10 * density);
        box.addView(row, rp);

        hex.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int d) { }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int d) { }

            @Override
            public void afterTextChanged(Editable e) {
                if (busy[0]) {
                    return;
                }
                String t = e.toString().trim();
                if (t.startsWith("#") ? t.length() != 7 : t.length() != 6) {
                    return;       // not a full code yet
                }
                Integer col = parseHex(t);
                if (col != null) {
                    Color.colorToHSV(col, hsv);
                    typing[0] = true;
                    refresh.run();
                    typing[0] = false;
                }
            }
        });
        hex.setOnEditorActionListener((tv, action, ev) -> {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager)
                    c.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.hideSoftInputFromWindow(tv.getWindowToken(), 0);
            }
            return true;
        });

        LinearLayout buttons = new LinearLayout(c);
        buttons.setGravity(Gravity.END);
        TextView cancel = GlassButton.text(c, "Cancel", v -> dlg.dismiss());
        TextView ok = GlassButton.text(c, "OK", v -> {
            dlg.dismiss();
            if (alphaListener != null) {
                alphaListener.picked(Color.HSVToColor(hsv), opacity[0]);
            } else {
                listener.picked(Color.HSVToColor(hsv));
            }
        });
        LinearLayout.LayoutParams okp = new LinearLayout.LayoutParams(-2, Math.round(46 * density));
        okp.leftMargin = Math.round(10 * density);
        buttons.addView(cancel, new LinearLayout.LayoutParams(-2, Math.round(46 * density)));
        buttons.addView(ok, okp);
        LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, -2);
        bl.topMargin = Math.round(16 * density);
        box.addView(buttons, bl);

        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(false);
        sv.addView(box);
        dlg.setContentView(sv);
        refresh.run();
        dlg.show();
        int w = Math.min(c.getResources().getDisplayMetrics().widthPixels - Math.round(24 * density),
                Math.round(420 * density));
        win.setLayout(w, ViewGroup.LayoutParams.WRAP_CONTENT);
    }
}
