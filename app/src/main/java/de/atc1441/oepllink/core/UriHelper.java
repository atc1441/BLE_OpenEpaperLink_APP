package de.atc1441.oepllink.core;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;

/** A file somebody picked, with the two things that matter about it: its name and its bytes. */
public final class UriHelper {
    private final Context context;
    private final Uri uri;
    private final String fileName;

    private UriHelper(final Context context, final Uri uri, final String fileName) {
        this.context = context;
        this.uri = uri;
        this.fileName = fileName;
    }

    public static UriHelper get(final Uri uri, final Context context) throws IOException {
        if (uri == null) {
            throw new IOException("no file given");
        }
        return new UriHelper(context, uri, nameOf(context, uri));
    }

    public String getFileName() {
        return fileName;
    }

    public Uri getUri() {
        return uri;
    }

    public InputStream openInputStream() throws FileNotFoundException {
        final InputStream in = context.getContentResolver().openInputStream(uri);
        if (in == null) {
            throw new FileNotFoundException(uri.toString());
        }
        return in;
    }

    private static String nameOf(final Context context, final Uri uri) {
        if ("content".equals(uri.getScheme())) {
            try (Cursor cursor = context.getContentResolver().query(uri,
                    new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                    return cursor.getString(0);
                }
            } catch (final Exception ignored) {
                // fall through to the path
            }
        }
        final String path = uri.getLastPathSegment();
        return path == null ? uri.toString() : path;
    }
}
