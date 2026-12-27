package de.planmyfamily.app;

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

/** Gibt dem Installationsfenster von Android Lesezugriff auf genau eine Datei: die geladene neue Version (siehe Updater). */
public class ApkProvider extends ContentProvider {
    static final String MIME = "application/vnd.android.package-archive";

    static Uri uri(Context c) { return Uri.parse("content://" + c.getPackageName() + ".update/PlanMyFamily.apk"); }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return MIME; }

    @Override
    public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("nur lesen");
        return ParcelFileDescriptor.open(Updater.file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri u, String[] cols, String sel, String[] args, String sort) {
        File f = Updater.file(getContext());
        String[] want = cols != null ? cols : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        Object[] row = new Object[want.length];
        for (int i = 0; i < want.length; i++)
            row[i] = OpenableColumns.DISPLAY_NAME.equals(want[i]) ? f.getName() : OpenableColumns.SIZE.equals(want[i]) ? (Object) f.length() : null;
        MatrixCursor c = new MatrixCursor(want, 1);
        c.addRow(row);
        return c;
    }

    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
}
