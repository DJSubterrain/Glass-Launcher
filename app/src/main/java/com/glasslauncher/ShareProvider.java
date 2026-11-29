package com.glasslauncher;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;

/** Lets the share sheet read the one backup file made for sharing (kept in the app's cache). */
public class ShareProvider extends ContentProvider {
    static String authority(Context c) {
        return c.getPackageName() + ".share";
    }

    private static File dir(Context c) {
        File d = new File(c.getCacheDir(), "share");
        if (!d.isDirectory()) {
            d.mkdirs();
        }
        return d;
    }

    /** Writes a fresh backup and opens the share sheet for it. */
    static void shareBackup(Context c) throws Exception {
        File d = dir(c);
        File[] old = d.listFiles();
        if (old != null) {
            for (File f : old) {
                f.delete();
            }
        }
        File out = new File(d, Backup.fileName());
        try (FileOutputStream fo = new FileOutputStream(out)) {
            fo.write(Backup.snapshot(c));
        }
        Uri uri = Uri.parse("content://" + authority(c) + "/" + Uri.encode(out.getName()));
        Intent send = new Intent(Intent.ACTION_SEND).setType("application/json")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .putExtra(Intent.EXTRA_SUBJECT, "Pinnacle Launcher backup")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        Intent chooser = Intent.createChooser(send, "Share the backup");
        chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        c.startActivity(chooser);
    }

    private File fileFor(Uri uri) throws FileNotFoundException {
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")) {
            throw new FileNotFoundException();
        }
        File f = new File(dir(getContext()), name);
        if (!f.isFile()) {
            throw new FileNotFoundException();
        }
        return f;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(fileFor(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] args, String sort) {
        try {
            File f = fileFor(uri);
            MatrixCursor c = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
            c.addRow(new Object[]{f.getName(), f.length()});
            return c;
        } catch (FileNotFoundException e) {
            return null;
        }
    }

    @Override
    public String getType(Uri uri) {
        return "application/json";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] args) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] args) {
        return 0;
    }
}
