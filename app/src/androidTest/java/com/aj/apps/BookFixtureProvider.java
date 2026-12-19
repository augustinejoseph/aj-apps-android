package com.aj.apps;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Test APK providers run without the target APK's Kotlin runtime. Keep this fixture platform-only. */
public class BookFixtureProvider extends ContentProvider {
    private File root() {
        File result = new File(getContext().getCacheDir(), "books-fixture");
        result.mkdirs();
        return result;
    }
    private File file(String id) {
        File root = root();
        File result = id.equals("root") ? root : new File(root, id);
        try {
            if (!result.getCanonicalPath().equals(root.getCanonicalPath()) && !result.getCanonicalPath().startsWith(root.getCanonicalPath() + "/")) throw new IllegalArgumentException("Invalid fixture path");
        } catch (IOException e) { throw new IllegalStateException(e); }
        return result;
    }
    @Override public boolean onCreate() { return true; }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        String[] columns = projection != null ? projection : new String[]{Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_SIZE, Document.COLUMN_LAST_MODIFIED};
        MatrixCursor cursor = new MatrixCursor(columns);
        String id = DocumentsContract.getDocumentId(uri);
        if ("children".equals(uri.getLastPathSegment())) {
            File[] children = file(id).listFiles();
            if (children != null) for (File child : children) add(cursor, child, id.equals("root") ? child.getName() : id + "/" + child.getName());
        } else add(cursor, file(id), id);
        return cursor;
    }
    private void add(MatrixCursor cursor, File file, String id) {
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String column : cursor.getColumnNames()) {
            switch (column) {
                case Document.COLUMN_DOCUMENT_ID: row.add(id); break;
                case Document.COLUMN_DISPLAY_NAME: row.add(file.getName()); break;
                case Document.COLUMN_MIME_TYPE: row.add(file.isDirectory() ? Document.MIME_TYPE_DIR : "application/octet-stream"); break;
                case Document.COLUMN_SIZE: row.add(file.length()); break;
                case Document.COLUMN_LAST_MODIFIED: row.add(file.lastModified()); break;
                default: row.add(0);
            }
        }
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws java.io.FileNotFoundException {
        if (!mode.equals("r")) throw new IllegalArgumentException("Read only fixture");
        return ParcelFileDescriptor.open(file(DocumentsContract.getDocumentId(uri)), ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public String getType(Uri uri) { return "application/octet-stream"; }
    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { return 0; }
    @Override public int delete(Uri uri, String selection, String[] args) { return 0; }
    private void remove(File file) {
        File[] children = file.listFiles();
        if (children != null) for (File child : children) remove(child);
        file.delete();
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        switch (method) {
            case "fixture-clear": remove(root()); break;
            case "fixture-put":
                File file = file(arg); file.getParentFile().mkdirs();
                try (FileOutputStream output = new FileOutputStream(file)) { output.write(extras.getByteArray("bytes")); }
                catch (IOException e) { throw new IllegalStateException(e); }
                file.setLastModified(System.currentTimeMillis() + 2000); break;
            case "fixture-delete": remove(file(arg)); break;
            default: return super.call(method, arg, extras);
        }
        return new Bundle();
    }
}
