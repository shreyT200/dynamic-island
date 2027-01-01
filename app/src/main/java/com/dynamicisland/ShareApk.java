package com.dynamicisland;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Hands this app's own installer file, and nothing else, to the app picked in the share sheet. */
public class ShareApk extends ContentProvider {
    static final String TYPE = "application/vnd.android.package-archive";

    static Uri file(Context c) {
        return Uri.parse("content://" + c.getPackageName() + (Host.LITE ? ".share/DynamicIslandLite.apk" : ".share/DynamicIsland.apk"));
    }

    private File apk() {
        return new File(getContext().getApplicationInfo().sourceDir);
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return ParcelFileDescriptor.open(apk(), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String where, String[] args, String order) {
        MatrixCursor cursor = new MatrixCursor(
                columns != null ? columns : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.newRow() // columns that were not asked for are ignored
                .add(OpenableColumns.DISPLAY_NAME, file(getContext()).getLastPathSegment())
                .add(OpenableColumns.SIZE, apk().length());
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return TYPE;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String where, String[] args) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String where, String[] args) {
        throw new UnsupportedOperationException();
    }
}
