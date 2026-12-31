package dev.slatetv.iconpack;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.util.List;
import java.util.Map;

/**
 * Exported background ContentProvider allowing compatible TV launchers to pull
 * BOTH 16:9 banners and 1:1 transparent icons — plus live Settings format and
 * per-app/QR-uploaded overrides — WITHOUT ever opening the icon pack UI.
 *
 * URIs:
 *   content://dev.slatetv.iconpack.provider/state
 *     -> Cursor with single column "json" containing full live pack metadata & overrides
 *   content://dev.slatetv.iconpack.provider/banner/<packageName>
 *     -> Streams 16:9 Banner PNG (override -> custom -> built-in match)
 *   content://dev.slatetv.iconpack.provider/icon/<packageName>
 *     -> Streams 1:1 Icon PNG (override -> custom -> built-in match)
 */
public class SlatePackProvider extends ContentProvider {

    public static final String AUTHORITY = "dev.slatetv.iconpack.provider";
    public static final String ACTION_PACK_UPDATED = "dev.slatetv.iconpack.ACTION_PACK_UPDATED";

    public static void notifyPackUpdated(Context ctx) {
        try {
            Intent intent = new Intent(ACTION_PACK_UPDATED);
            ctx.sendBroadcast(intent);
            ctx.getContentResolver().notifyChange(Uri.parse("content://" + AUTHORITY + "/state"), null);
        } catch (Exception ignored) {
        }
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        Context ctx = getContext();
        if (ctx == null) return null;
        AppStore store = new AppStore(ctx);

        List<String> segs = uri.getPathSegments();
        if (segs.size() >= 1 && "state".equals(segs.get(0))) {
            JSONObject root = new JSONObject();
            try {
                root.put("version", BuildConfig.VERSION_NAME);
                root.put("activePack", store.getActivePackPackage());
                root.put("defaultPackInstalled", store.isDefaultPackInstalled());
                JSONArray packsArr = new JSONArray();
                for (AppStore.PackInfo p : store.getInstalledPacks()) {
                    JSONObject po = new JSONObject();
                    po.put("packageName", p.packageName);
                    po.put("packId", p.packId);
                    po.put("name", p.name);
                    po.put("description", p.description);
                    po.put("versionName", p.versionName);
                    po.put("versionCode", p.versionCode);
                    packsArr.put(po);
                }
                root.put("installedPacks", packsArr);
                root.put("defaultFormat", store.getDefaultFormat());
                root.put("bannerOverrides", new JSONObject(store.getOverrides(AppStore.TYPE_BANNER)));
                root.put("iconOverrides", new JSONObject(store.getOverrides(AppStore.TYPE_ICON)));
                root.put("disabledBasic", new JSONArray(store.getDisabledBasicDrawables()));
                JSONArray items = new JSONArray();
                for (AppStore.BuiltinItem b : store.getBuiltinItems()) {
                    JSONObject o = new JSONObject();
                    o.put("packPackage", b.packPackage);
                    o.put("name", b.name);
                    o.put("banner", b.drawable);
                    o.put("icon", b.iconDrawable);
                    o.put("category", b.category);
                    o.put("color", b.color);
                    o.put("enabled", store.isBasicEnabled(b.drawable));
                    o.put("components", new JSONArray(b.components));
                    items.put(o);
                }
                root.put("items", items);
            } catch (Exception ignored) {
            }
            MatrixCursor c = new MatrixCursor(new String[]{"json"});
            c.addRow(new Object[]{root.toString()});
            return c;
        }
        return null;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        Context ctx = getContext();
        if (ctx == null) throw new FileNotFoundException("No context");
        List<String> segs = uri.getPathSegments();
        if (segs.size() < 2) throw new FileNotFoundException("Expected /<banner|icon>/<packageName>");

        String type = AppStore.TYPE_ICON.equals(segs.get(0)) ? AppStore.TYPE_ICON : AppStore.TYPE_BANNER;
        String pkg = segs.get(1);
        AppStore store = new AppStore(ctx);

        // 1. Explicit per-app override ALWAYS wins (even over Basic Pack or if Basic Pack toggle is OFF)
        Map<String, String> overrides = store.getOverrides(type);
        String ov = overrides.get(pkg);
        if (ov != null) {
            if (ov.startsWith("custom:")) {
                File f = store.getCustomFile(type, ov.substring("custom:".length()));
                if (f.exists()) return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
            } else if (ov.startsWith("builtin:")) {
                String[] spec = store.parseBuiltinSpec(ov);
                if (spec != null) {
                    String drw = store.drawableNameFor(spec[1], type);
                    File cached = materializePackDrawable(ctx, store, spec[0], drw, spec[1]);
                    if (cached != null) return ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY);
                }
            }
        }

        // 2. Fallback to built-in package match (only when enabled in Basic Pack)
        AppStore.BuiltinItem matched = store.findBuiltinForPackage(pkg);
        if (matched != null && store.isBasicEnabled(matched.drawable)) {
            String drw = AppStore.TYPE_ICON.equals(type) ? matched.iconDrawable : matched.drawable;
            File cached = materializePackDrawable(ctx, store, matched.packPackage, drw, matched.drawable);
            if (cached != null) return ParcelFileDescriptor.open(cached, ParcelFileDescriptor.MODE_READ_ONLY);
        }
        throw new FileNotFoundException("No enabled " + type + " found for " + pkg);
    }

    private File materializePackDrawable(Context ctx, AppStore store, String packPkg,
                                         String drawableName, String fallbackName) {
        String effectivePkg = (packPkg != null && !packPkg.isEmpty()) ? packPkg : store.getActivePackPackage();
        if (effectivePkg == null || effectivePkg.isEmpty()) return null;

        int verCode = 0;
        AppStore.PackInfo info = store.findInstalledPack(effectivePkg);
        if (info != null) verCode = info.versionCode;

        File cacheDir = new File(ctx.getCacheDir(), "provider_png");
        if (!cacheDir.exists()) cacheDir.mkdirs();
        String safeKey = AppStore.sanitizeId(effectivePkg) + "_v" + verCode + "_" + drawableName;
        File out = new File(cacheDir, safeKey + ".png");
        if (out.exists() && out.length() > 0) return out;

        Bitmap bmp = store.loadPackBitmap(effectivePkg, drawableName);
        if (bmp == null && fallbackName != null && !fallbackName.equals(drawableName)) {
            bmp = store.loadPackBitmap(effectivePkg, fallbackName);
        }
        if (bmp == null) return null;
        try (FileOutputStream fos = new FileOutputStream(out)) {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            return out;
        } catch (Exception e) {
            return null;
        } finally {
            bmp.recycle();
        }
    }

    @Override
    public String getType(Uri uri) {
        List<String> segs = uri.getPathSegments();
        if (!segs.isEmpty() && "state".equals(segs.get(0))) return "application/json";
        return "image/png";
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
