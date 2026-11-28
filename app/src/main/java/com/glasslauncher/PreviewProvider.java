package com.glasslauncher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.hardware.display.DisplayManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.util.Log;
import android.view.Display;
import android.view.SurfaceControlViewHost;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Lets the phone's wallpaper app show the real home screen in its preview. That app asks whichever app is the home screen
 * for a picture of it (the same arrangement the Pixel Launcher uses). The launcher keeps a snapshot of its desktop, without
 * the wallpaper, and hands it over; the wallpaper app puts it on top of the picture being chosen.
 */
public final class PreviewProvider extends ContentProvider {
    private static final String TAG = "GlassPreview";
    private static volatile Bitmap snapshot;

    /** Remembers what the desktop looks like (half size), in memory and on disk for after the process is restarted. */
    static void store(final Context c, final Bitmap b) {
        snapshot = b;
        final Context app = c.getApplicationContext();
        new Thread(() -> {
            try (FileOutputStream out = new FileOutputStream(new File(app.getFilesDir(), "home_preview.png"))) {
                b.compress(Bitmap.CompressFormat.PNG, 90, out);
            } catch (Exception | OutOfMemoryError e) {
                Log.w(TAG, "could not keep the preview snapshot", e);
            }
        }).start();
    }

    private Bitmap current() {
        return latest(getContext());
    }

    /** The most recent snapshot of the desktop (half size), from memory or from disk; null if none has been taken yet. */
    static Bitmap latest(Context c) {
        Bitmap b = snapshot;
        if (b == null) {
            try {
                File f = new File(c.getFilesDir(), "home_preview.png");
                if (f.exists()) {
                    b = BitmapFactory.decodeFile(f.getPath());
                    snapshot = b;
                }
            } catch (RuntimeException | OutOfMemoryError ignored) {
                b = null;
            }
        }
        return b;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    /** The wallpaper app's request: host token, display, width and height in, a surface package and a callback out. */
    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        Log.i(TAG, "call " + method + " extras=" + (extras == null ? "null" : extras.keySet()));
        if (!"get_preview".equals(method) || extras == null) {
            return null;
        }
        final IBinder hostToken = extras.getBinder("host_token");
        final int displayId = extras.getInt("display_id", Display.DEFAULT_DISPLAY);
        final int width = Math.max(1, extras.getInt("width", 1));
        final int height = Math.max(1, extras.getInt("height", 1));
        if (hostToken == null) {
            return null;
        }
        final Context c = getContext();
        final Bitmap pic = current();
        final Object[] made = new Object[2];
        final CountDownLatch done = new CountDownLatch(1);
        new Handler(Looper.getMainLooper()).post(() -> {
            try {
                DisplayManager dm = (DisplayManager) c.getSystemService(Context.DISPLAY_SERVICE);
                Display display = dm.getDisplay(displayId);
                if (display == null) {
                    display = dm.getDisplay(Display.DEFAULT_DISPLAY);
                }
                Context dc = c.createDisplayContext(display);
                ImageView v = new ImageView(dc);
                v.setScaleType(ImageView.ScaleType.FIT_XY);
                if (pic != null) {
                    v.setImageBitmap(pic);
                }
                SurfaceControlViewHost host = new SurfaceControlViewHost(dc, display, hostToken);
                host.setView(v, width, height);
                made[0] = host;
                made[1] = host.getSurfacePackage();
            } catch (Exception e) {
                Log.w(TAG, "could not draw the preview", e);
            } finally {
                done.countDown();
            }
        });
        try {
            if (!done.await(5, TimeUnit.SECONDS) || made[1] == null) {
                return null;
            }
        } catch (InterruptedException e) {
            return null;
        }
        final SurfaceControlViewHost host = (SurfaceControlViewHost) made[0];
        // when the wallpaper app is done with the preview it sends the message back, which lets the surface go
        Handler release = new Handler(Looper.getMainLooper(), m -> {
            host.release();
            return true;
        });
        Message cb = Message.obtain();
        cb.replyTo = new Messenger(release);
        Bundle result = new Bundle();
        result.putParcelable("surface_package", (SurfaceControlViewHost.SurfacePackage) made[1]);
        result.putParcelable("callback", cb);
        Log.i(TAG, "preview handed over " + width + "x" + height + " snapshot=" + (pic != null));
        return result;
    }

    /** The wallpaper app also asks which grid sizes there are; this launcher has just the one, so the answer is an empty list. */
    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Log.i(TAG, "query " + uri);
        return new MatrixCursor(new String[]{"name", "grid_title", "rows", "cols", "preview_count", "is_default"});
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
