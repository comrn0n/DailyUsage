package com.dailyusage;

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
 * Expõe apenas o APK de atualização baixado no cache interno para o instalador do Android,
 * sem precisar de dependências externas.
 */
public class ApkFileProvider extends ContentProvider {

    static final String AUTHORITY = "com.dailyusage.fileprovider";
    static final String APK_NAME = "DailyUsage-update.apk";

    static Uri getApkUri() {
        return Uri.parse("content://" + AUTHORITY + "/update.apk");
    }

    static File getApkFile(android.content.Context ctx) {
        return new File(ctx.getCacheDir(), APK_NAME);
    }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"/update.apk".equals(uri.getPath())) {
            throw new FileNotFoundException("Arquivo inválido: " + uri);
        }
        File file = getApkFile(getContext());
        if (!file.exists()) throw new FileNotFoundException("APK não encontrado");
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public String getType(Uri uri) {
        return "application/vnd.android.package-archive";
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File file = getApkFile(getContext());
        MatrixCursor cursor = new MatrixCursor(new String[]{ OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE });
        cursor.addRow(new Object[]{ "DailyUsage.apk", file.exists() ? file.length() : 0L });
        return cursor;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
