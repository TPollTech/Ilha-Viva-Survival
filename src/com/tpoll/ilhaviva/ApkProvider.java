package com.tpoll.ilhaviva;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;

/**
 * Provedor mínimo (sem AndroidX) para entregar o APK baixado ao instalador
 * do Android via content:// — file:// é bloqueado desde o Android 7.
 * Serve apenas o arquivo de atualização na pasta do próprio app.
 */
public class ApkProvider extends ContentProvider {
    static final String AUTHORITY = "com.tpoll.ilhaviva.fileprovider";

    private File resolve(Uri uri) {
        String name = uri.getLastPathSegment();
        if (name == null || name.contains("/") || name.contains("..")) return null;
        File ext = getContext().getExternalFilesDir(null);
        if (ext != null) {
            File f = new File(new File(ext, "updates"), name);
            if (f.exists()) return f;
        }
        File f = new File(new File(getContext().getCacheDir(), "updates"), name);
        return f.exists() ? f : null;
    }

    @Override public boolean onCreate() { return true; }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode)
            throws FileNotFoundException {
        File f = resolve(uri);
        if (f == null) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] selectionArgs, String sortOrder) {
        File f = resolve(uri);
        MatrixCursor cursor = new MatrixCursor(
                new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        if (f != null) cursor.addRow(new Object[]{f.getName(), f.length()});
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int update(Uri uri, ContentValues values, String s, String[] a) { return 0; }
    @Override public int delete(Uri uri, String s, String[] a) { return 0; }
}
