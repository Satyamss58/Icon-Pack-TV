package dev.slatetv.iconpack;

import android.content.ContentResolver;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Full ZIP backup & restore manager for Slate TV Icon Pack v2.0.0.
 * Saves/loads slate-tv-backup-YYYYMMDD-HHmm.zip in Downloads/ (MediaStore on API 29+).
 */
public final class BackupManager {

    public static final class BackupEntry {
        public final String name;
        public final long sizeBytes;
        public final Uri uri;
        public final File file;

        BackupEntry(String name, long sizeBytes, Uri uri, File file) {
            this.name = name;
            this.sizeBytes = sizeBytes;
            this.uri = uri;
            this.file = file;
        }
    }

    public static final class RestoreResult {
        public final boolean ok;
        public final int customFilesRestored;
        public final String message;

        RestoreResult(boolean ok, int customFilesRestored, String message) {
            this.ok = ok;
            this.customFilesRestored = customFilesRestored;
            this.message = message;
        }
    }

    private final Context context;
    private final AppStore store;

    public BackupManager(Context context, AppStore store) {
        this.context = context.getApplicationContext();
        this.store = store;
    }

    public byte[] buildBackupZipBytes() throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        try (ZipOutputStream zos = new ZipOutputStream(bos)) {
            // 1. config.json
            byte[] cfg = store.exportConfigJson().toString(2).getBytes(StandardCharsets.UTF_8);
            ZipEntry cfgEntry = new ZipEntry("config.json");
            zos.putNextEntry(cfgEntry);
            zos.write(cfg);
            zos.closeEntry();

            // 2. custom icons & banners
            addFolderToZip(zos, store.getCustomDir(AppStore.TYPE_ICON), "custom/icons/");
            addFolderToZip(zos, store.getCustomDir(AppStore.TYPE_BANNER), "custom/banners/");
        }
        return bos.toByteArray();
    }

    private void addFolderToZip(ZipOutputStream zos, File dir, String prefix) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) return;
        byte[] buf = new byte[8192];
        for (File f : files) {
            if (!f.isFile()) continue;
            zos.putNextEntry(new ZipEntry(prefix + f.getName()));
            try (FileInputStream fis = new FileInputStream(f)) {
                int len;
                while ((len = fis.read(buf)) > 0) zos.write(buf, 0, len);
            }
            zos.closeEntry();
        }
    }

    /** Create backup zip inside device Downloads/ folder and return its display path. */
    public String saveBackupToDownloads() throws Exception {
        byte[] zipBytes = buildBackupZipBytes();
        String ts = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(new Date());
        String fileName = "slate-tv-backup-" + ts + ".zip";

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver cr = context.getContentResolver();
            ContentValues cv = new ContentValues();
            cv.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
            cv.put(MediaStore.Downloads.MIME_TYPE, "application/zip");
            cv.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
            if (uri == null) throw new IllegalStateException("Could not create backup file in Downloads");
            try (OutputStream os = cr.openOutputStream(uri)) {
                if (os == null) throw new IllegalStateException("Could not open Downloads output stream");
                os.write(zipBytes);
            }
            return "Downloads/" + fileName;
        } else {
            File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            if (!dl.exists()) dl.mkdirs();
            File out = new File(dl, fileName);
            try (FileOutputStream fos = new FileOutputStream(out)) {
                fos.write(zipBytes);
            }
            return out.getAbsolutePath();
        }
    }

    public List<BackupEntry> listBackupsInDownloads() {
        List<BackupEntry> list = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentResolver cr = context.getContentResolver();
            String[] proj = {
                    MediaStore.Downloads._ID,
                    MediaStore.Downloads.DISPLAY_NAME,
                    MediaStore.Downloads.SIZE
            };
            String sel = MediaStore.Downloads.DISPLAY_NAME + " LIKE ?";
            String[] args = {"slate-tv-backup-%.zip"};
            try (Cursor c = cr.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, proj, sel, args,
                    MediaStore.Downloads.DATE_MODIFIED + " DESC")) {
                if (c != null) {
                    while (c.moveToNext()) {
                        long id = c.getLong(0);
                        String name = c.getString(1);
                        long size = c.getLong(2);
                        Uri uri = ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, id);
                        list.add(new BackupEntry(name, size, uri, null));
                    }
                }
            } catch (Exception ignored) {
            }
        }
        // Fallback/also inspect public Downloads directory directly
        File dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
        File[] files = dl.listFiles((dir, name) -> name.startsWith("slate-tv-backup-") && name.endsWith(".zip"));
        if (files != null) {
            for (File f : files) {
                boolean dup = false;
                for (BackupEntry e : list) {
                    if (e.name.equals(f.getName())) {
                        dup = true;
                        break;
                    }
                }
                if (!dup) list.add(new BackupEntry(f.getName(), f.length(), null, f));
            }
        }
        Collections.sort(list, Comparator.comparing((BackupEntry e) -> e.name).reversed());
        return list;
    }

    public RestoreResult restoreFromEntry(BackupEntry entry) {
        try {
            InputStream is;
            if (entry.uri != null) {
                is = context.getContentResolver().openInputStream(entry.uri);
            } else if (entry.file != null) {
                is = new FileInputStream(entry.file);
            } else {
                return new RestoreResult(false, 0, "Backup source unavailable");
            }
            if (is == null) return new RestoreResult(false, 0, "Could not open backup stream");
            try (InputStream managed = is) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = managed.read(buf)) > 0) bos.write(buf, 0, n);
                return restoreFromZipBytes(bos.toByteArray());
            }
        } catch (Exception e) {
            return new RestoreResult(false, 0, "Restore failed: " + e.getMessage());
        }
    }

    public RestoreResult restoreFromUri(Uri uri) {
        return restoreFromEntry(new BackupEntry("selected-backup.zip", 0L, uri, null));
    }

    public RestoreResult restoreFromZipBytes(byte[] zipBytes) {
        int restoredFiles = 0;
        boolean configLoaded = false;

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
            ZipEntry entry;
            byte[] buf = new byte[8192];
            while ((entry = zis.getNextEntry()) != null) {
                String name = entry.getName();
                // Strict Zip Slip guard
                if (name.contains("..") || name.startsWith("/") || name.contains("\\")) {
                    zis.closeEntry();
                    continue;
                }
                if (entry.isDirectory()) {
                    zis.closeEntry();
                    continue;
                }
                if ("config.json".equals(name)) {
                    ByteArrayOutputStream cfgOut = new ByteArrayOutputStream();
                    int n;
                    while ((n = zis.read(buf)) > 0) cfgOut.write(buf, 0, n);
                    configLoaded = store.importConfigJson(cfgOut.toString(StandardCharsets.UTF_8.name()));
                } else if (name.startsWith("custom/icons/") && name.endsWith(".png")) {
                    String fn = new File(name).getName();
                    File out = new File(store.getCustomDir(AppStore.TYPE_ICON), fn);
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                    restoredFiles++;
                } else if (name.startsWith("custom/banners/") && name.endsWith(".png")) {
                    String fn = new File(name).getName();
                    File out = new File(store.getCustomDir(AppStore.TYPE_BANNER), fn);
                    try (FileOutputStream fos = new FileOutputStream(out)) {
                        int n;
                        while ((n = zis.read(buf)) > 0) fos.write(buf, 0, n);
                    }
                    restoredFiles++;
                }
                zis.closeEntry();
            }
        } catch (Exception e) {
            return new RestoreResult(false, restoredFiles, "Invalid backup ZIP: " + e.getMessage());
        }

        if (!configLoaded && restoredFiles == 0) {
            return new RestoreResult(false, 0, "No Slate TV settings or icons found in ZIP");
        }
        return new RestoreResult(true, restoredFiles,
                "Restored settings + " + restoredFiles + " custom image(s)");
    }
}
