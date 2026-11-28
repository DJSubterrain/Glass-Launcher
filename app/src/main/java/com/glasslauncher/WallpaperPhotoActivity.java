package com.glasslauncher;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * The launcher's own wallpaper chooser for a photo: pick a picture, move and zoom it with a lock screen preview and a home screen
 * preview side by side, and choose where it goes (home screen, lock screen, or both) and whether it is also used for parallax.
 * Android's own chooser cannot show the home screen of a launcher that is not a system app, which is why this exists.
 */
public class WallpaperPhotoActivity extends Activity {
    private static final int REQ_PICK = 1;

    private Bitmap photo;
    private float fx = 0.5f;
    private float fy = 0.5f;
    private float zoom = 1f;
    private CropView lockView;
    private CropView homeView;
    private TextView status;
    private SeekBar zoomBar;
    private CheckBox cbHome;
    private CheckBox cbLock;
    private CheckBox cbPar;
    private TextView applyBtn;
    private boolean working;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        final float d = getResources().getDisplayMetrics().density;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        getWindow().setStatusBarColor(0xFF121418);
        getWindow().setNavigationBarColor(0xFF121418);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(0xFF121418);
        sv.setFillViewport(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        col.setPadding(pad, Math.round(36 * d), pad, pad);
        sv.addView(col, new ViewGroup.LayoutParams(-1, -2));

        TextView title = text("Wallpaper photo", 24, 0xFFFFFFFF);
        title.setTypeface(null, Typeface.BOLD);
        col.addView(title);
        status = text("Choose a photo to see how it will look.", 14, 0xFFB8C0D0);
        status.setPadding(0, Math.round(4 * d), 0, Math.round(12 * d));
        col.addView(status);

        float aspect = dm.heightPixels / (float) dm.widthPixels;
        LinearLayout previews = new LinearLayout(this);
        previews.setOrientation(LinearLayout.HORIZONTAL);
        lockView = new CropView(this, 1);
        homeView = new CropView(this, 2);
        int gap = Math.round(12 * d);
        int pw = (dm.widthPixels - 2 * pad - gap) / 2;
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(pw, Math.round(pw * aspect));
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(pw, Math.round(pw * aspect));
        lp2.leftMargin = gap;
        previews.addView(lockView, lp1);
        previews.addView(homeView, lp2);
        col.addView(previews);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.HORIZONTAL);
        TextView l1 = text("Lock screen (approximate)", 12, 0xFFB8C0D0);
        l1.setGravity(Gravity.CENTER);
        TextView l2 = text("Home screen", 12, 0xFFB8C0D0);
        l2.setGravity(Gravity.CENTER);
        labels.addView(l1, new LinearLayout.LayoutParams(pw, -2));
        LinearLayout.LayoutParams ll2 = new LinearLayout.LayoutParams(pw, -2);
        ll2.leftMargin = gap;
        labels.addView(l2, ll2);
        labels.setPadding(0, Math.round(6 * d), 0, Math.round(8 * d));
        col.addView(labels);

        col.addView(text("Drag a preview to move the picture. The slider zooms.", 13, 0xFFB8C0D0));
        zoomBar = new SeekBar(this);
        zoomBar.setMax(200);                  // 100% to 300%
        zoomBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                zoom = 1f + p / 100f;
                redraw();
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) { }

            @Override
            public void onStopTrackingTouch(SeekBar s) { }
        });
        col.addView(zoomBar, new LinearLayout.LayoutParams(-1, -2));

        cbHome = check("Set as the home screen wallpaper", true);
        cbLock = check("Set as the lock screen wallpaper", true);
        cbPar = check("Also use this picture for the launcher's parallax", true);
        col.addView(cbHome);
        col.addView(cbLock);
        col.addView(cbPar);
        WallpaperPicker.addParallax(this, d, col);        // the same amounts as in Wallpaper Settings, changed as they are moved
        TextView parNote = text("A small amount moves the picture only slightly. The picture also needs spare room to move in: "
                + "a higher zoom, or a picture that is not the shape of the screen, gives it more.", 12, 0xFFB8C0D0);
        parNote.setPadding(Math.round(6 * d), Math.round(4 * d), 0, 0);
        col.addView(parNote);

        applyBtn = button("Apply", 0xFF3D6FD8);
        applyBtn.setOnClickListener(v -> apply());
        TextView another = button("Choose another photo (folders)", 0xFF2A2F3A);
        another.setOnClickListener(v -> pick(true));
        TextView gallery = button("Choose from the photo gallery", 0xFF2A2F3A);
        gallery.setOnClickListener(v -> pick(false));
        TextView cancel = button("Cancel", 0xFF2A2F3A);
        cancel.setOnClickListener(v -> finish());
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, Math.round(52 * d));
        bp.topMargin = Math.round(10 * d);
        col.addView(applyBtn, bp);
        col.addView(another, bp);
        col.addView(gallery, bp);
        col.addView(cancel, bp);
        setContentView(sv);
        if (b == null) {
            pick(true);
        }
    }

    private TextView text(String s, int sp, int colour) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(colour);
        return t;
    }

    private CheckBox check(String s, boolean on) {
        CheckBox c = new CheckBox(this);
        c.setText(s);
        c.setTextColor(0xFFFFFFFF);
        c.setChecked(on);
        return c;
    }

    private TextView button(String s, int fill) {
        float d = getResources().getDisplayMetrics().density;
        TextView t = text(s, 16, 0xFFFFFFFF);
        t.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(26 * d);
        t.setBackground(g);
        return t;
    }

    /** Opens the file picker in a folder (the one the last picture came from, otherwise Pictures), or the photo gallery view. */
    private void pick(boolean folders) {
        Intent i;
        if (folders) {
            i = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            String last = getSharedPreferences("wallstate", MODE_PRIVATE).getString("last_photo", null);
            Uri start = last != null ? Uri.parse(last)
                    : Uri.parse("content://com.android.externalstorage.documents/document/primary%3APictures");
            i.putExtra(android.provider.DocumentsContract.EXTRA_INITIAL_URI, start);
            i.putExtra(Intent.EXTRA_LOCAL_ONLY, true);
        } else {
            i = new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);
            i = Intent.createChooser(i, "Choose a photo");
        }
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (RuntimeException e) {
            Toast.makeText(this, "No photo picker found.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_PICK) {
            return;
        }
        if (res != RESULT_OK || data == null || data.getData() == null) {
            if (photo == null) {
                finish();
            }
            return;
        }
        final Uri uri = data.getData();
        if ("com.android.externalstorage.documents".equals(uri.getAuthority())) {
            // the next time the folder picker opens where this one came from
            getSharedPreferences("wallstate", MODE_PRIVATE).edit().putString("last_photo", uri.toString()).apply();
        }
        status.setText("Loading the photo…");
        new Thread(() -> {
            final Bitmap bmp = decode(this, uri);
            runOnUiThread(() -> {
                if (bmp == null) {
                    Toast.makeText(this, "That picture could not be opened.", Toast.LENGTH_SHORT).show();
                    status.setText(photo == null ? "Choose a photo to see how it will look." : "Showing the previous photo.");
                    if (photo == null) {
                        finish();
                    }
                    return;
                }
                photo = bmp;
                fx = 0.5f;
                fy = 0.5f;
                zoomBar.setProgress(0);
                zoom = 1f;
                status.setText("Move and zoom the picture, then choose where it goes.");
                redraw();
            });
        }).start();
    }

    /** Reads a picture the right way up, at no more than the screen's longest side times two. */
    static Bitmap decode(Context c, Uri uri) {
        try {
            android.util.DisplayMetrics dm = c.getResources().getDisplayMetrics();
            final int limit = Math.max(dm.widthPixels, dm.heightPixels) * 2;
            if (Build.VERSION.SDK_INT >= 28) {
                android.graphics.ImageDecoder.Source src = android.graphics.ImageDecoder.createSource(c.getContentResolver(), uri);
                return android.graphics.ImageDecoder.decodeBitmap(src, (decoder, info, s) -> {
                    int big = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                    int sample = 1;
                    while (big / (sample * 2) >= limit) {
                        sample *= 2;
                    }
                    decoder.setTargetSampleSize(sample);
                    decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                });
            }
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, o);
            }
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= limit) {
                sample *= 2;
            }
            BitmapFactory.Options o2 = new BitmapFactory.Options();
            o2.inSampleSize = sample;
            Bitmap bmp;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                bmp = BitmapFactory.decodeStream(in, null, o2);
            }
            if (bmp == null) {
                return null;
            }
            int turn = 0;
            try (InputStream in = c.getContentResolver().openInputStream(uri)) {
                int o3 = new android.media.ExifInterface(in).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1);
                turn = o3 == 6 ? 90 : o3 == 3 ? 180 : o3 == 8 ? 270 : 0;
            } catch (Exception ignored) {
                turn = 0;
            }
            if (turn != 0) {
                Matrix m = new Matrix();
                m.postRotate(turn);
                bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.getWidth(), bmp.getHeight(), m, true);
            }
            return bmp;
        } catch (Exception | OutOfMemoryError e) {
            return null;
        }
    }

    private void redraw() {
        lockView.invalidate();
        homeView.invalidate();
    }

    /** Maps the picture onto a tw by th area for the current position and zoom. Returns the scale used. */
    private float fit(Matrix m, int tw, int th) {
        float iw = photo.getWidth();
        float ih = photo.getHeight();
        float scale = Math.max(tw / iw, th / ih) * zoom;
        float rw = tw / scale;
        float rh = th / scale;
        float cx = rw >= iw ? iw / 2f : Math.max(rw / 2f, Math.min(iw - rw / 2f, fx * iw));
        float cy = rh >= ih ? ih / 2f : Math.max(rh / 2f, Math.min(ih - rh / 2f, fy * ih));
        m.setScale(scale, scale);
        m.postTranslate(tw / 2f - cx * scale, th / 2f - cy * scale);
        return scale;
    }

    private final class CropView extends View {
        private final int kind;                 // 1 lock screen mock, 2 home screen
        private final Matrix m = new Matrix();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path clip = new Path();
        private float lastX;
        private float lastY;

        CropView(Context c, int kind) {
            super(c);
            this.kind = kind;
        }

        @Override
        protected void onDraw(Canvas cv) {
            float d = getResources().getDisplayMetrics().density;
            int w = getWidth();
            int h = getHeight();
            clip.reset();
            clip.addRoundRect(new RectF(0, 0, w, h), 18 * d, 18 * d, Path.Direction.CW);
            cv.clipPath(clip);
            paint.setColor(0xFF1E2128);
            paint.setStyle(Paint.Style.FILL);
            cv.drawRect(0, 0, w, h, paint);
            if (photo == null) {
                return;
            }
            fit(m, w, h);
            cv.drawBitmap(photo, m, paint);
            if (kind == 1) {
                paint.setColor(0xFFFFFFFF);
                paint.setTextAlign(Paint.Align.LEFT);
                paint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
                paint.setTextSize(w * 0.26f);
                cv.drawText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()), w * 0.08f, h * 0.15f, paint);
                paint.setTypeface(Typeface.DEFAULT);
                paint.setTextSize(w * 0.075f);
                cv.drawText(new SimpleDateFormat("EEE d MMM", Locale.getDefault()).format(new Date()), w * 0.09f, h * 0.15f + w * 0.12f, paint);
            } else {
                Bitmap snap = PreviewProvider.latest(getContext());
                if (snap != null) {
                    cv.drawBitmap(snap, null, new RectF(0, 0, w, h), paint);
                }
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (photo == null) {
                return false;
            }
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastX = e.getX();
                    lastY = e.getY();
                    getParent().requestDisallowInterceptTouchEvent(true);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float scale = Math.max(getWidth() / (float) photo.getWidth(), getHeight() / (float) photo.getHeight()) * zoom;
                    fx -= (e.getX() - lastX) / (scale * photo.getWidth());
                    fy -= (e.getY() - lastY) / (scale * photo.getHeight());
                    fx = Math.max(0f, Math.min(1f, fx));
                    fy = Math.max(0f, Math.min(1f, fy));
                    lastX = e.getX();
                    lastY = e.getY();
                    redraw();
                    return true;
                default:
                    return true;
            }
        }
    }

    private void apply() {
        if (photo == null || working) {
            return;
        }
        if (!cbHome.isChecked() && !cbLock.isChecked() && !cbPar.isChecked()) {
            Toast.makeText(this, "Tick at least one place for the picture to go.", Toast.LENGTH_SHORT).show();
            return;
        }
        working = true;
        applyBtn.setText("Applying…");
        final Context app = getApplicationContext();
        final boolean home = cbHome.isChecked();
        final boolean lock = cbLock.isChecked();
        final boolean par = cbPar.isChecked();
        final Bitmap src = photo;
        android.util.DisplayMetrics dm = getResources().getDisplayMetrics();
        final int tw = dm.widthPixels;
        final int th = dm.heightPixels;
        final Matrix m = new Matrix();
        fit(m, tw, th);
        new Thread(() -> {
            String error = null;
            try {
                if (home || lock) {
                    Bitmap out = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888);
                    Canvas cv = new Canvas(out);
                    cv.drawBitmap(src, m, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
                    int which = (home ? WallpaperManager.FLAG_SYSTEM : 0) | (lock ? WallpaperManager.FLAG_LOCK : 0);
                    WallpaperManager.getInstance(app).setBitmap(out, null, true, which);
                    out.recycle();
                    PageWall.noteWallpaper(app);          // so the picture kept for parallax is not thrown away as out of date
                }
                File f = PageWall.baseFile(app);
                if (par) {
                    f.getParentFile().mkdirs();
                    int big = Math.max(src.getWidth(), src.getHeight());
                    int limit = Math.max(tw, th);
                    Bitmap keep = src;
                    if (big > limit) {
                        float k = limit / (float) big;
                        keep = Bitmap.createScaledBitmap(src, Math.round(src.getWidth() * k), Math.round(src.getHeight() * k), true);
                    }
                    try (FileOutputStream os = new FileOutputStream(f)) {
                        keep.compress(Bitmap.CompressFormat.JPEG, 90, os);
                    }
                    android.content.SharedPreferences p = LPrefs.get(app);
                    if (p.getInt(LPrefs.K_TILT, 0) == 0 && p.getInt(LPrefs.K_PARALLAX, 0) == 0 && !p.contains(LPrefs.K_TILT_V)) {
                        p.edit().putInt(LPrefs.K_TILT, 60).apply();     // parallax asked for but both amounts were off
                    }
                    LPrefs.bump(app);
                } else if (home && f.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            } catch (Exception | OutOfMemoryError e) {
                error = "Could not set the wallpaper: " + e.getClass().getSimpleName();
                android.util.Log.w("GlassWall", "photo wallpaper failed", e);
            }
            final String err = error;
            runOnUiThread(() -> {
                working = false;
                if (err != null) {
                    applyBtn.setText("Apply");
                    Toast.makeText(this, err, Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "Wallpaper changed.", Toast.LENGTH_SHORT).show();
                    finish();
                }
            });
        }).start();
    }
}
