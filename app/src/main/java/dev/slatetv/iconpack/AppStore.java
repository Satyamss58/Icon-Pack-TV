package dev.slatetv.iconpack;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Shared local persistence & catalog manager for Slate TV Icon Pack v2.0.0.
 * Handles built-in catalog items, installed TV apps, per-app icon/banner overrides,
 * and custom uploaded PNG assets mirrored to Downloads/SlateTVIcons/.
 */
public final class AppStore {

    public static final String TYPE_ICON = "icon";
    public static final String TYPE_BANNER = "banner";

    public static final String DEFAULT_PACK_PKG = "dev.slatetv.iconpack.pack";
    public static final String ACTION_ICON_PACK = "dev.slatetv.iconpack.ICON_PACK";
    public static final String META_PACK_FORMAT = "dev.slatetv.iconpack.PACK_FORMAT";
    public static final String META_PACK_ID = "dev.slatetv.iconpack.PACK_ID";
    public static final String META_PACK_NAME = "dev.slatetv.iconpack.PACK_NAME";
    public static final String META_PACK_DESC = "dev.slatetv.iconpack.PACK_DESCRIPTION";

    private static final String PREFS = "slate_tv_prefs";
    private static final String KEY_ICON_OVERRIDES = "icon_overrides";
    private static final String KEY_BANNER_OVERRIDES = "banner_overrides";
    private static final String KEY_DISABLED_BASIC = "disabled_basic_drawables";
    private static final String KEY_CUSTOM_META = "custom_meta";
    private static final String KEY_LAST_BASIC_TYPE = "last_basic_type";
    private static final String KEY_DEFAULT_FORMAT = "default_format";
    private static final String KEY_GOOGLE_EMAIL = "google_email";
    private static final String KEY_ACTIVE_PACK = "active_pack_pkg";

    public static final String FORMAT_BANNER = "banner";
    public static final String FORMAT_ICON = "icon";
    public static final String FORMAT_BOTH = "both";

    public static final class PackInfo {
        public final String packageName;
        public final String packId;
        public final String name;
        public final String description;
        public final String versionName;
        public final int versionCode;

        PackInfo(String packageName, String packId, String name, String description,
                 String versionName, int versionCode) {
            this.packageName = packageName;
            this.packId = packId;
            this.name = name;
            this.description = description;
            this.versionName = versionName;
            this.versionCode = versionCode;
        }
    }

    public static final class BuiltinItem {
        public final String packPackage;
        public final String name;
        public final String drawable;
        public final String iconDrawable;
        public final String category;
        public final String categoryLabel;
        public final String color;
        public final String tag;
        public final List<String> components;

        BuiltinItem(String packPackage, String name, String drawable, String iconDrawable,
                    String category, String categoryLabel, String color, String tag,
                    List<String> components) {
            this.packPackage = packPackage;
            this.name = name;
            this.drawable = drawable;
            this.iconDrawable = iconDrawable;
            this.category = category;
            this.categoryLabel = categoryLabel;
            this.color = color;
            this.tag = tag;
            this.components = components;
        }
    }

    public static final class InstalledApp {
        public final String packageName;
        public final String componentName;
        public final String label;
        public final Drawable icon;

        InstalledApp(String packageName, String componentName, String label, Drawable icon) {
            this.packageName = packageName;
            this.componentName = componentName;
            this.label = label;
            this.icon = icon;
        }
    }

    public static final class CustomAsset {
        public final String id;
        public final String type; // TYPE_ICON or TYPE_BANNER
        public final String displayName;
        public final String fileName;
        public final long createdAt;

        CustomAsset(String id, String type, String displayName, String fileName, long createdAt) {
            this.id = id;
            this.type = type;
            this.displayName = displayName;
            this.fileName = (fileName != null && !fileName.isEmpty()) ? fileName : (id + ".png");
            this.createdAt = createdAt;
        }
    }

    public static final class SaveResult {
        public final boolean ok;
        public final boolean conflict;
        public final String error;
        public final CustomAsset asset;
        public final String downloadsPath;

        SaveResult(boolean ok, boolean conflict, String error, CustomAsset asset, String downloadsPath) {
            this.ok = ok;
            this.conflict = conflict;
            this.error = error;
            this.asset = asset;
            this.downloadsPath = downloadsPath;
        }
    }

    private final Context context;
    private final SharedPreferences prefs;
    private final List<PackInfo> installedPacks = new ArrayList<>();
    private final List<BuiltinItem> builtinItems = new ArrayList<>();
    private final Map<String, String> categories = new LinkedHashMap<>();
    private String activePackPackage = "";

    public AppStore(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        reloadCatalog();
    }

    /** Re-scan installed Slate TV Icon Pack APKs and reload the active pack catalog. */
    public void reloadCatalog() {
        installedPacks.clear();
        installedPacks.addAll(discoverInstalledPacks());

        String saved = prefs.getString(KEY_ACTIVE_PACK, "");
        activePackPackage = "";
        if (!saved.isEmpty() && findInstalledPack(saved) != null) {
            activePackPackage = saved;
        } else if (findInstalledPack(DEFAULT_PACK_PKG) != null) {
            activePackPackage = DEFAULT_PACK_PKG;
        } else if (!installedPacks.isEmpty()) {
            activePackPackage = installedPacks.get(0).packageName;
        }

        categories.clear();
        builtinItems.clear();
        categories.put("all", "All");
        if (!activePackPackage.isEmpty()) {
            loadBuiltinCatalogFromPack(activePackPackage);
        }
    }

    @SuppressWarnings("deprecation")
    public List<PackInfo> discoverInstalledPacks() {
        Map<String, PackInfo> found = new LinkedHashMap<>();
        PackageManager pm = context.getPackageManager();

        try {
            Intent query = new Intent(ACTION_ICON_PACK);
            List<ResolveInfo> resolved = pm.queryIntentActivities(query, PackageManager.GET_META_DATA);
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg == null || pkg.equals(context.getPackageName()) || found.containsKey(pkg)) continue;
                PackInfo info = readPackInfo(pm, pkg);
                if (info != null) found.put(pkg, info);
            }
        } catch (Exception ignored) {
        }

        if (!found.containsKey(DEFAULT_PACK_PKG)) {
            PackInfo def = readPackInfo(pm, DEFAULT_PACK_PKG);
            if (def != null) found.put(DEFAULT_PACK_PKG, def);
        }

        List<PackInfo> list = new ArrayList<>(found.values());
        Collections.sort(list, (a, b) -> {
            boolean aDef = DEFAULT_PACK_PKG.equals(a.packageName);
            boolean bDef = DEFAULT_PACK_PKG.equals(b.packageName);
            if (aDef != bDef) return aDef ? -1 : 1;
            return a.name.toLowerCase(java.util.Locale.US).compareTo(b.name.toLowerCase(java.util.Locale.US));
        });
        return list;
    }

    @SuppressWarnings("deprecation")
    private PackInfo readPackInfo(PackageManager pm, String pkg) {
        try {
            android.content.pm.PackageInfo pi = pm.getPackageInfo(pkg, PackageManager.GET_META_DATA);
            android.content.pm.ApplicationInfo ai = pi.applicationInfo;
            android.os.Bundle meta = ai != null ? ai.metaData : null;
            String label = ai != null ? String.valueOf(pm.getApplicationLabel(ai)) : pkg;
            String name = (meta != null && meta.getString(META_PACK_NAME) != null)
                    ? meta.getString(META_PACK_NAME) : label;
            String packId = (meta != null && meta.getString(META_PACK_ID) != null)
                    ? meta.getString(META_PACK_ID) : pkg;
            String desc = (meta != null && meta.getString(META_PACK_DESC) != null)
                    ? meta.getString(META_PACK_DESC) : "";
            String verName = pi.versionName != null ? pi.versionName : "0.0.0";
            int verCode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P
                    ? (int) pi.getLongVersionCode() : pi.versionCode;
            return new PackInfo(pkg, packId, name, desc, verName, verCode);
        } catch (Exception e) {
            return null;
        }
    }

    public List<PackInfo> getInstalledPacks() {
        return installedPacks;
    }

    public PackInfo findInstalledPack(String pkg) {
        if (pkg == null || pkg.isEmpty()) return null;
        for (PackInfo p : installedPacks) {
            if (pkg.equals(p.packageName)) return p;
        }
        return null;
    }

    public PackInfo getDefaultPackInfo() {
        return readPackInfo(context.getPackageManager(), DEFAULT_PACK_PKG);
    }

    public boolean isDefaultPackInstalled() {
        return getDefaultPackInfo() != null;
    }

    public String getActivePackPackage() {
        return activePackPackage;
    }

    public PackInfo getActivePack() {
        return findInstalledPack(activePackPackage);
    }

    public void setActivePackPackage(String pkg) {
        prefs.edit().putString(KEY_ACTIVE_PACK, pkg == null ? "" : pkg).apply();
        reloadCatalog();
        SlatePackProvider.notifyPackUpdated(context);
    }

    private void loadBuiltinCatalogFromPack(String packPkg) {
        try {
            Context packCtx = context.createPackageContext(packPkg, 0);
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(packCtx.getAssets().open("catalog_runtime.json"), StandardCharsets.UTF_8))) {
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) sb.append(line);
                JSONObject root = new JSONObject(sb.toString());
                JSONArray cats = root.getJSONArray("categories");
                for (int i = 0; i < cats.length(); i++) {
                    JSONObject c = cats.getJSONObject(i);
                    categories.put(c.getString("id"), c.getString("label"));
                }
                JSONArray apps = root.getJSONArray("apps");
                for (int i = 0; i < apps.length(); i++) {
                    JSONObject a = apps.getJSONObject(i);
                    JSONArray comps = a.getJSONArray("components");
                    List<String> compList = new ArrayList<>();
                    for (int j = 0; j < comps.length(); j++) compList.add(comps.getString(j));
                    builtinItems.add(new BuiltinItem(
                            packPkg,
                            a.getString("name"),
                            a.getString("drawable"),
                            a.optString("icon_drawable", a.getString("drawable") + "_icon"),
                            a.getString("category"),
                            a.getString("category_label"),
                            a.getString("color"),
                            a.getString("tag"),
                            compList
                    ));
                }
            }
        } catch (Exception ignored) {
        }
    }

    public Bitmap loadPackBitmap(String packPkg, String drawableName) {
        String targetPkg = (packPkg != null && !packPkg.isEmpty()) ? packPkg : activePackPackage;
        if (targetPkg == null || targetPkg.isEmpty() || drawableName == null || drawableName.isEmpty()) {
            return null;
        }
        try {
            android.content.res.Resources res = context.getPackageManager().getResourcesForApplication(targetPkg);
            int resId = res.getIdentifier(drawableName, "drawable", targetPkg);
            if (resId == 0) return null;
            return BitmapFactory.decodeResource(res, resId);
        } catch (Exception e) {
            return null;
        }
    }

    /** Parse "builtin:<drawable>" or "builtin:<packPkg>:<drawable>" into [packPkg, drawable]. */
    public String[] parseBuiltinSpec(String value) {
        if (value == null || !value.startsWith("builtin:")) return null;
        String rest = value.substring("builtin:".length());
        int colon = rest.indexOf(':');
        if (colon > 0 && colon < rest.length() - 1) {
            return new String[]{rest.substring(0, colon), rest.substring(colon + 1)};
        }
        return new String[]{activePackPackage, rest};
    }

    public String makeBuiltinOverrideValue(BuiltinItem item) {
        if (item == null) return null;
        String pkg = (item.packPackage != null && !item.packPackage.isEmpty()) ? item.packPackage : activePackPackage;
        return (pkg != null && !pkg.isEmpty())
                ? ("builtin:" + pkg + ":" + item.drawable)
                : ("builtin:" + item.drawable);
    }

    public List<BuiltinItem> getBuiltinItems() {
        return builtinItems;
    }

    public Map<String, String> getCategories() {
        return categories;
    }

    public BuiltinItem findBuiltin(String drawable) {
        for (BuiltinItem b : builtinItems) {
            if (b.drawable.equals(drawable)) return b;
        }
        return null;
    }

    public BuiltinItem findBuiltinForPackage(String packageName) {
        if (packageName == null || packageName.isEmpty()) return null;
        String prefix = packageName + "/";
        for (BuiltinItem b : builtinItems) {
            for (String comp : b.components) {
                if (comp.startsWith(prefix)) return b;
            }
        }
        return null;
    }

    public File getCustomDir(String type) {
        String sub = TYPE_BANNER.equals(type) ? "banners" : "icons";
        File dir = new File(context.getFilesDir(), "custom/" + sub);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public File getCustomFile(String type, String id) {
        return new File(getCustomDir(type), sanitizeId(id) + ".png");
    }

    public static String sanitizeId(String raw) {
        if (raw == null || raw.isEmpty()) return "custom_" + UUID.randomUUID().toString().substring(0, 8);
        String clean = raw.toLowerCase().replaceAll("[^a-z0-9_]", "_");
        if (clean.length() > 48) clean = clean.substring(0, 48);
        return clean.isEmpty() ? "item" : clean;
    }

    /** Sanitize a user-entered image name for safe cross-platform filenames while preserving case & spaces. */
    public static String cleanDisplayName(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        // Strip trailing image extension if user typed one (e.g. Netflix.png -> Netflix)
        String lower = s.toLowerCase(java.util.Locale.US);
        if (lower.endsWith(".png")) s = s.substring(0, s.length() - 4).trim();
        else if (lower.endsWith(".jpg")) s = s.substring(0, s.length() - 4).trim();
        else if (lower.endsWith(".jpeg")) s = s.substring(0, s.length() - 5).trim();
        else if (lower.endsWith(".webp")) s = s.substring(0, s.length() - 5).trim();
        s = s.replaceAll("[\\\\/:*?\"<>|]", "").replaceAll("\\s+", " ").trim();
        while (s.startsWith(".") || s.endsWith(".")) {
            if (s.startsWith(".")) s = s.substring(1).trim();
            if (s.endsWith(".")) s = s.substring(0, s.length() - 1).trim();
        }
        if (s.length() > 48) s = s.substring(0, 48).trim();
        return s;
    }

    public static String exactFileNameFor(String cleanName) {
        return cleanName + ".png";
    }

    /** Check case-insensitively whether an image with this name already exists in app storage or Downloads/SlateTVIcons/<type>/. */
    public boolean hasCustomNameConflict(String type, String rawName) {
        String clean = cleanDisplayName(rawName);
        if (clean.isEmpty()) return false;
        String id = sanitizeId(clean);
        String targetBaseLower = clean.toLowerCase(java.util.Locale.US);
        String sub = TYPE_BANNER.equals(type) ? "banners" : "icons";

        // 1. Check internal custom storage metadata & file
        if (getCustomFile(type, id).exists()) return true;
        for (CustomAsset a : getCustomAssets(type)) {
            if (a.id.equalsIgnoreCase(id)
                    || a.displayName.equalsIgnoreCase(clean)
                    || stripExt(a.fileName).equalsIgnoreCase(targetBaseLower)) {
                return true;
            }
        }

        // 2. Check MediaStore Downloads/SlateTVIcons/<icons|banners>/
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                ContentResolver cr = context.getContentResolver();
                String[] proj = {MediaStore.Downloads.DISPLAY_NAME};
                String rel = Environment.DIRECTORY_DOWNLOADS + "/SlateTVIcons/" + sub + "/";
                try (android.database.Cursor c = cr.query(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, proj,
                        MediaStore.Downloads.RELATIVE_PATH + "=?",
                        new String[]{rel}, null)) {
                    if (c != null) {
                        while (c.moveToNext()) {
                            String name = c.getString(0);
                            if (name != null && isSupportedImageName(name)
                                    && stripExt(name).equalsIgnoreCase(targetBaseLower)) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
        }

        // 3. Check direct Downloads/SlateTVIcons/<icons|banners>/ folder
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_DOWNLOADS), "SlateTVIcons/" + sub);
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && isSupportedImageName(f.getName())
                            && stripExt(f.getName()).equalsIgnoreCase(targetBaseLower)) {
                        return true;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private static boolean isSupportedImageName(String name) {
        String l = name.toLowerCase(java.util.Locale.US);
        return l.endsWith(".png") || l.endsWith(".jpg") || l.endsWith(".jpeg") || l.endsWith(".webp");
    }

    private static String stripExt(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /** Decode, normalize, reject duplicates, store internally, and mirror to Downloads/SlateTVIcons/<type>/<ExactName>.png. */
    public SaveResult saveCustomImageDetailed(byte[] imageBytes, String type, String label, String targetPkg) {
        String sub = TYPE_BANNER.equals(type) ? "banners" : "icons";
        String cleanName = cleanDisplayName(label);
        if (cleanName.isEmpty()) {
            return new SaveResult(false, false,
                    "Please enter a name for this image (e.g. Netflix).", null, null);
        }
        String fileName = exactFileNameFor(cleanName);
        if (hasCustomNameConflict(type, cleanName)) {
            return new SaveResult(false, true,
                    "File \"" + fileName + "\" already exists in " + sub + " folder. Choose a different name.",
                    null, null);
        }

        Bitmap src = BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.length);
        if (src == null) {
            return new SaveResult(false, false,
                    "Unsupported image. Use PNG, JPG, or WebP.", null, null);
        }

        int targetW = TYPE_BANNER.equals(type) ? 640 : 512;
        int targetH = TYPE_BANNER.equals(type) ? 360 : 512;
        Bitmap normalized = normalizeBitmap(src, targetW, targetH, TYPE_BANNER.equals(type));
        if (normalized != src) src.recycle();

        String id = sanitizeId(cleanName);
        File outFile = getCustomFile(type, id);
        try (FileOutputStream fos = new FileOutputStream(outFile)) {
            normalized.compress(Bitmap.CompressFormat.PNG, 100, fos);
        } catch (Exception e) {
            normalized.recycle();
            return new SaveResult(false, false, "Could not save image: " + e.getMessage(), null, null);
        }

        // Mirror to Downloads/SlateTVIcons/<icons|banners>/<ExactName>.png
        boolean mirrored = mirrorBitmapToDownloads(normalized, type, fileName);
        normalized.recycle();

        CustomAsset asset = new CustomAsset(id, type, cleanName, fileName, System.currentTimeMillis());
        addCustomAssetMeta(asset);

        if (targetPkg != null && !targetPkg.trim().isEmpty()) {
            setOverride(type, targetPkg.trim(), "custom:" + id);
        }
        String dlPath = mirrored ? ("Downloads/SlateTVIcons/" + sub + "/" + fileName) : null;
        return new SaveResult(true, false, null, asset, dlPath);
    }

    public CustomAsset saveCustomImage(byte[] imageBytes, String type, String label, String targetPkg) {
        return saveCustomImageDetailed(imageBytes, type, label, targetPkg).asset;
    }

    private Bitmap normalizeBitmap(Bitmap src, int targetW, int targetH, boolean isBanner) {
        Bitmap out = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        c.drawColor(Color.TRANSPARENT);

        float srcAspect = (float) src.getWidth() / Math.max(1, src.getHeight());
        float dstAspect = (float) targetW / targetH;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);

        if (isBanner && Math.abs(srcAspect - dstAspect) < 0.35f) {
            // Cover-crop cleanly for wide images
            float scale = Math.max((float) targetW / src.getWidth(), (float) targetH / src.getHeight());
            float dw = src.getWidth() * scale;
            float dh = src.getHeight() * scale;
            RectF dst = new RectF((targetW - dw) / 2f, (targetH - dh) / 2f, (targetW + dw) / 2f, (targetH + dh) / 2f);
            c.drawBitmap(src, new Rect(0, 0, src.getWidth(), src.getHeight()), dst, p);
        } else {
            // Preserve full image centered with subtle padding
            float pad = isBanner ? 20f : 12f;
            float maxW = targetW - pad * 2f;
            float maxH = targetH - pad * 2f;
            float scale = Math.min(maxW / src.getWidth(), maxH / src.getHeight());
            float dw = src.getWidth() * scale;
            float dh = src.getHeight() * scale;
            RectF dst = new RectF((targetW - dw) / 2f, (targetH - dh) / 2f, (targetW + dw) / 2f, (targetH + dh) / 2f);
            c.drawBitmap(src, new Rect(0, 0, src.getWidth(), src.getHeight()), dst, p);
        }
        return out;
    }

    public String drawableNameFor(String baseDrawable, String type) {
        return TYPE_ICON.equals(type) ? (baseDrawable + "_icon") : baseDrawable;
    }

    /** Export a built-in pack drawable from the active icon pack APK into Downloads/SlateTVIcons/. */
    public boolean exportBuiltinForApp(String type, String packageName, String drawableName) {
        return exportBuiltinForApp(type, packageName, activePackPackage, drawableName);
    }

    public boolean exportBuiltinForApp(String type, String packageName, String packPkg, String drawableName) {
        String resolved = drawableNameFor(drawableName, type);
        Bitmap bmp = loadPackBitmap(packPkg, resolved);
        if (bmp == null) bmp = loadPackBitmap(packPkg, drawableName);
        if (bmp == null) return false;
        String fileName = sanitizeId(packageName) + "_" + resolved + ".png";
        boolean ok = mirrorBitmapToDownloads(bmp, type, fileName);
        bmp.recycle();
        return ok;
    }

    /** Return exact Downloads/SlateTVIcons/<type>/<fileName> path (ensuring file exists in Downloads without messy duplicate names). */
    public String exportCustomForApp(String type, String packageName, String customId) {
        String sub = TYPE_BANNER.equals(type) ? "banners" : "icons";
        String exactName = sanitizeId(customId) + ".png";
        for (CustomAsset a : getCustomAssets(type)) {
            if (a.id.equals(customId)) {
                exactName = a.fileName;
                break;
            }
        }
        File direct = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), "SlateTVIcons/" + sub + "/" + exactName);
        if (direct.exists() && direct.length() > 0) {
            return "Downloads/SlateTVIcons/" + sub + "/" + exactName;
        }
        File src = getCustomFile(type, customId);
        if (!src.exists()) return null;
        Bitmap bmp = BitmapFactory.decodeFile(src.getAbsolutePath());
        if (bmp == null) return null;
        boolean ok = mirrorBitmapToDownloads(bmp, type, exactName);
        bmp.recycle();
        return ok ? ("Downloads/SlateTVIcons/" + sub + "/" + exactName) : null;
    }

    public boolean mirrorBitmapToDownloads(Bitmap bmp, String type, String fileName) {
        String sub = TYPE_BANNER.equals(type) ? "banners" : "icons";
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentResolver cr = context.getContentResolver();
                String rel = Environment.DIRECTORY_DOWNLOADS + "/SlateTVIcons/" + sub;
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                cv.put(MediaStore.Downloads.MIME_TYPE, "image/png");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, rel);
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return false;
                try (OutputStream os = cr.openOutputStream(uri)) {
                    if (os == null) return false;
                    return bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
                }
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "SlateTVIcons/" + sub);
                if (!dir.exists()) dir.mkdirs();
                try (FileOutputStream fos = new FileOutputStream(new File(dir, fileName))) {
                    return bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                }
            }
        } catch (Exception e) {
            return false;
        }
    }

    private void addCustomAssetMeta(CustomAsset asset) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_META, "[]"));
            JSONObject obj = new JSONObject();
            obj.put("id", asset.id);
            obj.put("type", asset.type);
            obj.put("name", asset.displayName);
            obj.put("fileName", asset.fileName);
            obj.put("createdAt", asset.createdAt);
            arr.put(obj);
            prefs.edit().putString(KEY_CUSTOM_META, arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public void deleteCustomAsset(CustomAsset asset) {
        if (asset == null) return;
        File f = getCustomFile(asset.type, asset.id);
        if (f.exists()) f.delete();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_META, "[]"));
            JSONArray next = new JSONArray();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                boolean match = asset.id.equals(o.optString("id"))
                        && asset.type.equals(o.optString("type", TYPE_ICON));
                if (!match) next.put(o);
            }
            prefs.edit().putString(KEY_CUSTOM_META, next.toString()).apply();
        } catch (Exception ignored) {
        }
        // Clear any override referencing this deleted asset
        Map<String, String> ovs = getOverrides(asset.type);
        String needle = "custom:" + asset.id;
        for (Map.Entry<String, String> e : new ArrayList<>(ovs.entrySet())) {
            if (needle.equals(e.getValue())) {
                setOverride(asset.type, e.getKey(), null);
            }
        }
        SlatePackProvider.notifyPackUpdated(context);
    }

    public List<CustomAsset> getCustomAssets(String type) {
        List<CustomAsset> list = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_META, "[]"));
            for (int i = arr.length() - 1; i >= 0; i--) {
                JSONObject o = arr.getJSONObject(i);
                String t = o.optString("type", TYPE_ICON);
                if (type == null || type.equals(t)) {
                    String id = o.getString("id");
                    if (getCustomFile(t, id).exists()) {
                        String name = o.optString("name", id);
                        String fn = o.optString("fileName", id + ".png");
                        list.add(new CustomAsset(id, t, name, fn, o.optLong("createdAt", 0)));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return list;
    }

    public int getCustomAssetCount() {
        return getCustomAssets(null).size();
    }

    public Map<String, String> getOverrides(String type) {
        String key = TYPE_BANNER.equals(type) ? KEY_BANNER_OVERRIDES : KEY_ICON_OVERRIDES;
        Map<String, String> map = new HashMap<>();
        try {
            JSONObject obj = new JSONObject(prefs.getString(key, "{}"));
            JSONArray names = obj.names();
            if (names != null) {
                for (int i = 0; i < names.length(); i++) {
                    String k = names.getString(i);
                    map.put(k, obj.getString(k));
                }
            }
        } catch (Exception ignored) {
        }
        return map;
    }

    public void setOverride(String type, String packageName, String value) {
        String key = TYPE_BANNER.equals(type) ? KEY_BANNER_OVERRIDES : KEY_ICON_OVERRIDES;
        Map<String, String> map = getOverrides(type);
        if (value == null || value.isEmpty()) {
            map.remove(packageName);
        } else {
            map.put(packageName, value);
        }
        prefs.edit().putString(key, new JSONObject(map).toString()).apply();
        SlatePackProvider.notifyPackUpdated(context);
    }

    public int getTotalOverrideCount() {
        return getOverrides(TYPE_ICON).size() + getOverrides(TYPE_BANNER).size();
    }

    public Set<String> getDisabledBasicDrawables() {
        Set<String> set = new HashSet<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_DISABLED_BASIC, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                String s = arr.optString(i, "");
                if (!s.isEmpty()) set.add(s);
            }
        } catch (Exception ignored) {
        }
        return set;
    }

    public boolean isBasicEnabled(String drawable) {
        if (drawable == null || drawable.isEmpty()) return true;
        return !getDisabledBasicDrawables().contains(drawable);
    }

    public void setBasicEnabled(String drawable, boolean enabled) {
        if (drawable == null || drawable.isEmpty()) return;
        Set<String> set = getDisabledBasicDrawables();
        if (enabled) {
            set.remove(drawable);
        } else {
            set.add(drawable);
        }
        prefs.edit().putString(KEY_DISABLED_BASIC, new JSONArray(set).toString()).apply();
        SlatePackProvider.notifyPackUpdated(context);
    }

    public int getDisabledBasicCount() {
        return getDisabledBasicDrawables().size();
    }

    public void resetAllBasicEnabled() {
        prefs.edit().putString(KEY_DISABLED_BASIC, "[]").apply();
        SlatePackProvider.notifyPackUpdated(context);
    }

    public String getDefaultFormat() {
        return prefs.getString(KEY_DEFAULT_FORMAT, FORMAT_BANNER);
    }

    public void setDefaultFormat(String format) {
        if (!FORMAT_ICON.equals(format) && !FORMAT_BOTH.equals(format)) {
            format = FORMAT_BANNER;
        }
        prefs.edit().putString(KEY_DEFAULT_FORMAT, format).apply();
        SlatePackProvider.notifyPackUpdated(context);
    }

    public String getLastBasicType() {
        return prefs.getString(KEY_LAST_BASIC_TYPE, TYPE_BANNER);
    }

    public void setLastBasicType(String type) {
        prefs.edit().putString(KEY_LAST_BASIC_TYPE, type).apply();
    }

    public String getGoogleEmail() {
        return prefs.getString(KEY_GOOGLE_EMAIL, "");
    }

    public void setGoogleEmail(String email) {
        prefs.edit().putString(KEY_GOOGLE_EMAIL, email == null ? "" : email.trim()).apply();
    }

    public Bitmap loadOverrideBitmap(String value, String type) {
        if (value == null || value.isEmpty()) return null;
        if (value.startsWith("builtin:")) {
            String[] spec = parseBuiltinSpec(value);
            if (spec == null) return null;
            String packPkg = spec[0];
            String baseDrw = spec[1];
            String drw = drawableNameFor(baseDrw, type);
            Bitmap bmp = loadPackBitmap(packPkg, drw);
            if (bmp == null) bmp = loadPackBitmap(packPkg, baseDrw);
            return bmp;
        } else if (value.startsWith("custom:")) {
            String id = value.substring("custom:".length());
            File f = getCustomFile(type, id);
            if (f.exists()) return BitmapFactory.decodeFile(f.getAbsolutePath());
        }
        return null;
    }

    public String describeOverride(String value) {
        if (value == null || value.isEmpty()) return "Default";
        if (value.startsWith("builtin:")) {
            String[] spec = parseBuiltinSpec(value);
            if (spec == null) return value;
            String drw = spec[1];
            BuiltinItem b = findBuiltin(drw);
            return b != null ? b.name + " (pack)" : drw;
        }
        if (value.startsWith("custom:")) {
            String id = value.substring("custom:".length());
            for (CustomAsset a : getCustomAssets(null)) {
                if (a.id.equals(id)) return a.displayName + " (custom)";
            }
            return "Custom image";
        }
        return value;
    }

    /** Query installed TV & standard launchable apps (excluding this app). */
    public List<InstalledApp> getInstalledApps() {
        PackageManager pm = context.getPackageManager();
        Map<String, InstalledApp> unique = new HashMap<>();

        String[] cats = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
        for (String cat : cats) {
            Intent query = new Intent(Intent.ACTION_MAIN);
            query.addCategory(cat);
            List<ResolveInfo> resolved = pm.queryIntentActivities(query, 0);
            for (ResolveInfo ri : resolved) {
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(context.getPackageName()) || unique.containsKey(pkg)) continue;
                String comp = pkg + "/" + ri.activityInfo.name;
                String label = String.valueOf(ri.loadLabel(pm));
                Drawable icon = ri.loadIcon(pm);
                unique.put(pkg, new InstalledApp(pkg, comp, label, icon));
            }
        }
        List<InstalledApp> list = new ArrayList<>(unique.values());
        Collections.sort(list, Comparator.comparing(a -> a.label.toLowerCase()));
        return list;
    }

    /** Export a custom appfilter_custom.xml reflecting disabled Basic Pack apps & individual overrides. */
    public String exportCustomAppfilterToDownloads() {
        try {
            Set<String> disabled = getDisabledBasicDrawables();
            Map<String, String> bannerOv = getOverrides(TYPE_BANNER);
            Map<String, String> iconOv = getOverrides(TYPE_ICON);
            Map<String, String> compByPkg = new HashMap<>();
            for (InstalledApp app : getInstalledApps()) {
                compByPkg.put(app.packageName, app.componentName);
            }

            StringBuilder xml = new StringBuilder();
            xml.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
            xml.append("<!-- Slate TV Icons custom appfilter generated v").append(BuildConfig.VERSION_NAME).append(" -->\n");
            xml.append("<resources>\n");

            xml.append("    <!-- Built-in Basic Pack entries -->\n");
            for (BuiltinItem b : builtinItems) {
                boolean off = disabled.contains(b.drawable);
                for (String comp : b.components) {
                    String pkg = comp.contains("/") ? comp.substring(0, comp.indexOf('/')) : comp;
                    boolean overridden = bannerOv.containsKey(pkg) || iconOv.containsKey(pkg);
                    if (off) {
                        xml.append("    <!-- DISABLED: ").append(b.name).append(" -->\n");
                    } else if (overridden) {
                        xml.append("    <!-- OVERRIDDEN BELOW: ").append(comp).append(" -->\n");
                    } else {
                        xml.append("    <item component=\"ComponentInfo{").append(comp).append("}\" drawable=\"").append(b.drawable).append("\" />\n");
                    }
                }
            }

            xml.append("\n    <!-- Individual App Overrides (banner takes priority, else icon) -->\n");
            Set<String> ovPkgs = new HashSet<>();
            ovPkgs.addAll(bannerOv.keySet());
            ovPkgs.addAll(iconOv.keySet());
            for (String pkg : ovPkgs) {
                String ov = bannerOv.containsKey(pkg) ? bannerOv.get(pkg) : iconOv.get(pkg);
                String comp = compByPkg.containsKey(pkg) ? compByPkg.get(pkg) : (pkg + "/MainActivity");
                String drw;
                if (ov != null && ov.startsWith("builtin:")) {
                    String[] spec = parseBuiltinSpec(ov);
                    if (spec == null) continue;
                    drw = spec[1];
                } else if (ov != null && ov.startsWith("custom:")) {
                    drw = "custom_" + sanitizeId(ov.substring("custom:".length()));
                } else {
                    continue;
                }
                xml.append("    <item component=\"ComponentInfo{").append(comp).append("}\" drawable=\"").append(drw).append("\" />\n");
            }

            xml.append("</resources>\n");
            byte[] bytes = xml.toString().getBytes(StandardCharsets.UTF_8);
            String fileName = "appfilter_custom.xml";

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ContentResolver cr = context.getContentResolver();
                String rel = Environment.DIRECTORY_DOWNLOADS + "/SlateTVIcons";
                try {
                    cr.delete(MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            MediaStore.Downloads.DISPLAY_NAME + "=? AND " + MediaStore.Downloads.RELATIVE_PATH + "=?",
                            new String[]{fileName, rel + "/"});
                } catch (Exception ignored) {
                }
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                cv.put(MediaStore.Downloads.MIME_TYPE, "text/xml");
                cv.put(MediaStore.Downloads.RELATIVE_PATH, rel);
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return null;
                try (OutputStream os = cr.openOutputStream(uri)) {
                    if (os == null) return null;
                    os.write(bytes);
                }
                return "Downloads/SlateTVIcons/" + fileName;
            } else {
                File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                        "SlateTVIcons");
                if (!dir.exists()) dir.mkdirs();
                File out = new File(dir, fileName);
                try (FileOutputStream fos = new FileOutputStream(out)) {
                    fos.write(bytes);
                }
                return out.getAbsolutePath();
            }
        } catch (Exception e) {
            return null;
        }
    }

    public JSONObject exportConfigJson() {
        JSONObject root = new JSONObject();
        try {
            root.put("format", "slate-tv-backup-v4");
            root.put("version", BuildConfig.VERSION_NAME);
            root.put("exportedAt", System.currentTimeMillis());
            root.put("defaultFormat", getDefaultFormat());
            root.put("lastBasicType", getLastBasicType());
            root.put("activePackPackage", getActivePackPackage());
            root.put("googleEmail", getGoogleEmail());
            root.put("iconOverrides", new JSONObject(prefs.getString(KEY_ICON_OVERRIDES, "{}")));
            root.put("bannerOverrides", new JSONObject(prefs.getString(KEY_BANNER_OVERRIDES, "{}")));
            root.put("disabledBasic", new JSONArray(prefs.getString(KEY_DISABLED_BASIC, "[]")));
            root.put("customMeta", new JSONArray(prefs.getString(KEY_CUSTOM_META, "[]")));
        } catch (Exception ignored) {
        }
        return root;
    }

    public boolean importConfigJson(String json) {
        try {
            JSONObject root = new JSONObject(json);
            SharedPreferences.Editor ed = prefs.edit();
            if (root.has("defaultFormat")) ed.putString(KEY_DEFAULT_FORMAT, root.getString("defaultFormat"));
            if (root.has("lastBasicType")) ed.putString(KEY_LAST_BASIC_TYPE, root.getString("lastBasicType"));
            if (root.has("activePackPackage")) ed.putString(KEY_ACTIVE_PACK, root.getString("activePackPackage"));
            if (root.has("googleEmail")) ed.putString(KEY_GOOGLE_EMAIL, root.getString("googleEmail"));
            if (root.has("iconOverrides")) ed.putString(KEY_ICON_OVERRIDES, root.getJSONObject("iconOverrides").toString());
            if (root.has("bannerOverrides")) ed.putString(KEY_BANNER_OVERRIDES, root.getJSONObject("bannerOverrides").toString());
            if (root.has("disabledBasic")) ed.putString(KEY_DISABLED_BASIC, root.getJSONArray("disabledBasic").toString());
            if (root.has("customMeta")) ed.putString(KEY_CUSTOM_META, root.getJSONArray("customMeta").toString());
            ed.apply();
            reloadCatalog();
            SlatePackProvider.notifyPackUpdated(context);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private boolean hasCustomAssetId(String id) {
        try {
            JSONArray arr = new JSONArray(prefs.getString(KEY_CUSTOM_META, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o != null && id.equals(o.optString("id", ""))) return true;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private boolean importSingleLeftover(String type, String fileName, File directFile, Uri mediaUri) {
        if (!isSupportedImageName(fileName)) return false;
        String cleanName = cleanDisplayName(fileName);
        if (cleanName.isEmpty()) return false;
        String id = sanitizeId(cleanName);
        File target = getCustomFile(type, id);
        if (target.exists() || hasCustomAssetId(id)) return false;

        Bitmap src = null;
        try {
            if (mediaUri != null) {
                try (java.io.InputStream is = context.getContentResolver().openInputStream(mediaUri)) {
                    if (is != null) src = BitmapFactory.decodeStream(is);
                }
            } else if (directFile != null && directFile.isFile()) {
                src = BitmapFactory.decodeFile(directFile.getAbsolutePath());
            }
            if (src == null) return false;
            try (FileOutputStream fos = new FileOutputStream(target)) {
                src.compress(Bitmap.CompressFormat.PNG, 100, fos);
            }
            String exactFn = stripExt(fileName) + ".png";
            addCustomAssetMeta(new CustomAsset(id, type, cleanName, exactFn, System.currentTimeMillis()));
            return true;
        } catch (Exception e) {
            if (target.exists()) target.delete();
            return false;
        } finally {
            if (src != null) src.recycle();
        }
    }

    /**
     * Scan Downloads/SlateTVIcons/icons and /banners for custom images left behind
     * by an earlier installation and import any new ones into internal storage.
     */
    public int importLeftoverAssetsFromDownloads() {
        int imported = 0;
        String[] types = {TYPE_ICON, TYPE_BANNER};
        for (String type : types) {
            String sub = TYPE_BANNER.equals(type) ? "banners" : "icons";
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    ContentResolver cr = context.getContentResolver();
                    String[] proj = {
                            MediaStore.Downloads._ID,
                            MediaStore.Downloads.DISPLAY_NAME,
                            MediaStore.Downloads.RELATIVE_PATH
                    };
                    String rel = Environment.DIRECTORY_DOWNLOADS + "/SlateTVIcons/" + sub + "/";
                    String sel = MediaStore.Downloads.RELATIVE_PATH + "=?";
                    try (android.database.Cursor c = cr.query(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI, proj, sel, new String[]{rel}, null)) {
                        if (c != null) {
                            while (c.moveToNext()) {
                                long rowId = c.getLong(0);
                                String name = c.getString(1);
                                if (name == null) continue;
                                Uri uri = android.content.ContentUris.withAppendedId(
                                        MediaStore.Downloads.EXTERNAL_CONTENT_URI, rowId);
                                if (importSingleLeftover(type, name, null, uri)) imported++;
                            }
                        }
                    }
                } catch (Exception ignored) {
                }
            }
            try {
                File dir = new File(Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS), "SlateTVIcons/" + sub);
                File[] files = dir.listFiles();
                if (files != null) {
                    for (File f : files) {
                        if (f.isFile() && importSingleLeftover(type, f.getName(), f, null)) imported++;
                    }
                }
            } catch (Exception ignored) {
            }
        }
        return imported;
    }
}
