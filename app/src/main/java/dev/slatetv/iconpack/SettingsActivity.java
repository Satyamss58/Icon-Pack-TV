package dev.slatetv.iconpack;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Screen 4: Settings screen matching the user's exact 5-row vertical layout:
 *   1. Log in (Google Sign-In status / configuration)
 *   2. Backup (Export ZIP to Downloads/)
 *   3. Restore (Pick ZIP from Downloads/ OR restore from phone via QR)
 *   4. Update (Check GitHub Releases for newer APK)
 *   5. Info (Version, counts, detected launchers, setup guide, license)
 */
public class SettingsActivity extends Activity {

    private static final String RELEASES_LIST_API =
            "https://api.github.com/repos/Satyamss58/Icon-Pack-TV/releases?per_page=15";
    private static final int REQUEST_PICK_BACKUP_ZIP = 1042;

    private AppStore store;
    private BackupManager backupManager;
    private TextView formatSub;
    private TextView loginSub;
    private TextView backupSub;
    private TextView packUpdateSub;
    private File pendingInstallApk;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new AppStore(this);
        backupManager = new BackupManager(this, store);
        setContentView(buildUi());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store != null) store.reloadCatalog();
        if (packUpdateSub != null) packUpdateSub.setText(packUpdateSummary());
        if (pendingInstallApk != null && pendingInstallApk.exists()) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getPackageManager().canRequestPackageInstalls()) {
                File apk = pendingInstallApk;
                pendingInstallApk = null;
                launchApkInstaller(apk);
            }
        }
    }

    private String packUpdateSummary() {
        AppStore.PackInfo def = store.getDefaultPackInfo();
        int totalPacks = store.getInstalledPacks().size();
        if (def == null) {
            return totalPacks > 0
                    ? (totalPacks + " custom pack(s) installed  •  Tap to install default Slate TV Icons pack")
                    : "Not installed yet  •  Download & install Icon Pack APK directly";
        }
        return "Installed v" + def.versionName
                + (totalPacks > 1 ? (" (+" + (totalPacks - 1) + " more)") : "")
                + "  •  Download & install new icon packs directly";
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.brand_bg));
        root.setPadding(UiHelpers.dp(this, 44), UiHelpers.dp(this, 28),
                UiHelpers.dp(this, 44), UiHelpers.dp(this, 24));

        // Top header bar
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, UiHelpers.dp(this, 22));

        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setBackgroundResource(R.drawable.card_bg);
        back.setPadding(UiHelpers.dp(this, 10), UiHelpers.dp(this, 10),
                UiHelpers.dp(this, 10), UiHelpers.dp(this, 10));
        back.setFocusable(true);
        back.setClickable(true);
        back.setContentDescription("Back");
        back.setOnClickListener(v -> finish());
        UiHelpers.attachFocusScale(back, 1.06f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 44), UiHelpers.dp(this, 44));
        blp.rightMargin = UiHelpers.dp(this, 16);
        header.addView(back, blp);

        TextView title = new TextView(this);
        title.setText("Settings");
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, UiHelpers.dp(this, 6), UiHelpers.dp(this, 36));
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Default Format to Pass (Banner by default)
        TextView[] fmtHolder = addRow(list, "Default format to pass",
                defaultFormatLabel(store.getDefaultFormat()),
                R.drawable.ic_banner_wide, v -> showDefaultFormatDialog());
        formatSub = fmtHolder[1];

        // 1. Log in
        String email = store.getGoogleEmail();
        TextView[] loginHolder = addRow(list, "Log in",
                email.isEmpty() ? "Google account sync (configure OAuth or save profile)" : "Profile: " + email,
                R.drawable.ic_account, v -> showLoginDialog());
        loginSub = loginHolder[1];

        // 2. Backup
        TextView[] backupHolder = addRow(list, "Backup",
                backupSummary(),
                R.drawable.ic_backup, v -> performBackup());
        backupSub = backupHolder[1];

        // 3. Restore
        addRow(list, "Restore",
                "Restore saved settings, custom icons & banners from Downloads or phone",
                R.drawable.ic_restore, v -> showRestoreDialog());

        // 4. Update main app (Manager APK)
        addRow(list, "Update",
                "Download & install Manager app updates directly (current v" + BuildConfig.VERSION_NAME + ")",
                R.drawable.ic_update, v -> checkForUpdates(false));

        // 5. Update icon pack (hidden Icon Pack APK)
        TextView[] packUpdateHolder = addRow(list, "Update icon pack",
                packUpdateSummary(),
                R.drawable.ic_grid_square, v -> checkForUpdates(true));
        packUpdateSub = packUpdateHolder[1];

        // 6. Info
        addRow(list, "Info",
                "Version, installed packs, ContentProvider API & detected TV launchers",
                R.drawable.ic_info, v -> showInfoDialog());

        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private TextView[] addRow(LinearLayout parent, String title, String subtitle,
                              int iconRes, View.OnClickListener click) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.card_bg);
        row.setPadding(UiHelpers.dp(this, 22), UiHelpers.dp(this, 16),
                UiHelpers.dp(this, 22), UiHelpers.dp(this, 16));
        row.setFocusable(true);
        row.setClickable(true);
        UiHelpers.attachFocusScale(row, 1.015f);
        row.setOnClickListener(click);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 28), UiHelpers.dp(this, 28));
        ilp.rightMargin = UiHelpers.dp(this, 18);
        row.addView(icon, ilp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(getColor(R.color.text_primary));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(getColor(R.color.text_muted));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tvSub.setPadding(0, UiHelpers.dp(this, 2), 0, 0);
        textCol.addView(tvSub);

        row.addView(textCol, tlp);

        TextView chevron = new TextView(this);
        chevron.setText("›");
        chevron.setTextColor(getColor(R.color.text_muted));
        chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        row.addView(chevron);

        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = UiHelpers.dp(this, 12);
        parent.addView(row, rlp);
        return new TextView[]{tvTitle, tvSub};
    }

    private String defaultFormatLabel(String fmt) {
        if (AppStore.FORMAT_ICON.equals(fmt)) {
            return "Icon only (1:1)  •  For compatible smart launchers";
        }
        if (AppStore.FORMAT_BOTH.equals(fmt)) {
            return "Both (Banner + Icon separately)  •  For dual-format launchers";
        }
        return "Banner (16:9 default)  •  Standard launchers always read appfilter.xml Banners";
    }

    private void showDefaultFormatDialog() {
        String[] labels = {
                "Banner (16:9 — Default)",
                "Icon (1:1 — Smart launchers)",
                "Both (Banner for Home + Icon for Menu — Smart launchers)"
        };
        String[] values = {
                AppStore.FORMAT_BANNER,
                AppStore.FORMAT_ICON,
                AppStore.FORMAT_BOTH
        };
        int checked = 0;
        String current = store.getDefaultFormat();
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(current)) checked = i;
        }
        final int[] picked = {checked};

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Default format to pass")
                .setSingleChoiceItems(labels, checked, (d, which) -> picked[0] = which)
                .setPositiveButton("Save", (d, w) -> {
                    store.setDefaultFormat(values[picked[0]]);
                    formatSub.setText(defaultFormatLabel(values[picked[0]]));
                    Toast.makeText(this, "Saved format preference (notified compatible launchers)",
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private String backupSummary() {
        return "Save ZIP to Downloads/ (" + store.getCustomAssetCount() + " custom image(s), "
                + store.getTotalOverrideCount() + " app override(s))";
    }

    private void showLoginDialog() {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(UiHelpers.dp(this, 24), UiHelpers.dp(this, 16),
                UiHelpers.dp(this, 24), UiHelpers.dp(this, 8));

        TextView note = new TextView(this);
        note.setText("Google Sign-In OAuth is prepared for cloud backup sync in a future update.\n\n"
                + "Right now, all backups work locally via Downloads/ or phone Wi-Fi QR.\n"
                + "You can optionally record your account email below for your backup profile:");
        note.setTextColor(getColor(R.color.text_muted));
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        note.setLineSpacing(UiHelpers.dp(this, 2), 1.0f);
        body.addView(note);

        EditText input = new EditText(this);
        input.setHint("name@gmail.com");
        input.setText(store.getGoogleEmail());
        input.setTextColor(getColor(R.color.text_primary));
        input.setHintTextColor(getColor(R.color.text_muted));
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ilp.topMargin = UiHelpers.dp(this, 12);
        body.addView(input, ilp);

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Google Sign-In (Profile)")
                .setView(body)
                .setPositiveButton("Save Profile", (d, w) -> {
                    String em = input.getText().toString().trim();
                    store.setGoogleEmail(em);
                    loginSub.setText(em.isEmpty()
                            ? "Google account sync (configure OAuth or save profile)"
                            : "Profile: " + em);
                    Toast.makeText(this, em.isEmpty() ? "Profile cleared" : "Saved profile " + em,
                            Toast.LENGTH_SHORT).show();
                })
                .setNeutralButton("Clear", (d, w) -> {
                    store.setGoogleEmail("");
                    loginSub.setText("Google account sync (configure OAuth or save profile)");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void performBackup() {
        new Thread(() -> {
            try {
                String path = backupManager.saveBackupToDownloads();
                runOnUiThread(() -> {
                    backupSub.setText(backupSummary());
                    new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle("Backup Saved")
                            .setMessage("Saved all settings, individual app overrides, and custom icons/banners to:\n\n"
                                    + path + "\n\nCustom images: " + store.getCustomAssetCount()
                                    + "\nApp overrides: " + store.getTotalOverrideCount())
                            .setPositiveButton("OK", null)
                            .setNeutralButton("Download on Phone", (d, w) ->
                                    UploadQrDialog.show(this, store, backupManager,
                                            AppStore.TYPE_ICON, "", "", true, null))
                            .show();
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        "Backup failed: " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void showRestoreDialog() {
        List<BackupManager.BackupEntry> entries = backupManager.listBackupsInDownloads();
        List<String> options = new ArrayList<>();
        for (BackupManager.BackupEntry e : entries) {
            long kb = Math.max(1, e.sizeBytes / 1024);
            options.add(e.name + "  (" + kb + " KB)");
        }
        options.add("Browse Downloads for Backup ZIP...");
        options.add("Scan Downloads/SlateTVIcons/ for Leftover Icons");
        options.add("Restore Backup ZIP from Phone (QR Code)...");

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Restore Backup")
                .setItems(options.toArray(new String[0]), (d, which) -> {
                    if (which < entries.size()) {
                        BackupManager.RestoreResult res = backupManager.restoreFromEntry(entries.get(which));
                        Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
                        backupSub.setText(backupSummary());
                    } else {
                        String choice = options.get(which);
                        if (choice.startsWith("Browse Downloads")) {
                            try {
                                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                                pick.addCategory(Intent.CATEGORY_OPENABLE);
                                pick.setType("*/*");
                                pick.putExtra(Intent.EXTRA_MIME_TYPES,
                                        new String[]{"application/zip", "application/x-zip-compressed", "application/octet-stream"});
                                startActivityForResult(pick, REQUEST_PICK_BACKUP_ZIP);
                            } catch (Exception e) {
                                Toast.makeText(this,
                                        "No file picker available on this TV — use QR Restore from Phone instead.",
                                        Toast.LENGTH_LONG).show();
                            }
                        } else if (choice.startsWith("Scan Downloads/SlateTVIcons")) {
                            Toast.makeText(this, "Scanning Downloads/SlateTVIcons/...", Toast.LENGTH_SHORT).show();
                            new Thread(() -> {
                                int count = store.importLeftoverAssetsFromDownloads();
                                runOnUiThread(() -> {
                                    if (!isUiAlive()) return;
                                    backupSub.setText(backupSummary());
                                    List<UiHelpers.DialogButton> btns = new ArrayList<>();
                                    btns.add(new UiHelpers.DialogButton("View Library", false,
                                            () -> startActivity(new Intent(this, CustomLibraryActivity.class))));
                                    btns.add(new UiHelpers.DialogButton("OK", true, null));
                                    UiHelpers.showTvMessage(this, "Downloads Scan Complete",
                                            count > 0
                                                    ? ("Imported " + count + " leftover custom image(s) with their exact names from Downloads/SlateTVIcons/ into this app.")
                                                    : "No new leftover images were found in Downloads/SlateTVIcons/icons or /banners.\n\nIf you saved a full backup ZIP earlier, choose \"Browse Downloads for Backup ZIP...\" instead.",
                                            btns);
                                });
                            }).start();
                        } else {
                            UploadQrDialog.show(this, store, backupManager,
                                    AppStore.TYPE_ICON, "", "", true,
                                    new UploadQrDialog.Listener() {
                                        @Override
                                        public void onAssetUploaded(AppStore.CustomAsset asset, String targetPkg) {}

                                        @Override
                                        public void onBackupRestored(BackupManager.RestoreResult result) {
                                            Toast.makeText(SettingsActivity.this, result.message, Toast.LENGTH_LONG).show();
                                            backupSub.setText(backupSummary());
                                        }
                                    });
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_PICK_BACKUP_ZIP && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            BackupManager.RestoreResult res = backupManager.restoreFromUri(uri);
            Toast.makeText(this, res.message, Toast.LENGTH_LONG).show();
            if (backupSub != null) backupSub.setText(backupSummary());
        }
    }

    private static class ApkAsset {
        final String name;
        final String downloadUrl;
        final long sizeBytes;

        ApkAsset(String name, String downloadUrl, long sizeBytes) {
            this.name = name;
            this.downloadUrl = downloadUrl;
            this.sizeBytes = sizeBytes;
        }
    }

    private ApkAsset pickManagerApkAsset(JSONArray assets) {
        if (assets == null) return null;
        ApkAsset legacyFallback = null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            String name = a.optString("name", "");
            String url = a.optString("browser_download_url", "");
            long size = a.optLong("size", 0L);
            if (url.isEmpty() || !name.toLowerCase(Locale.US).endsWith(".apk")) continue;
            String lower = name.toLowerCase(Locale.US);
            if (lower.contains("pack")) continue;
            if (lower.startsWith("slate-tv-manager-")) {
                return new ApkAsset(name, url, size);
            }
            if (lower.startsWith("slate-tv-icons-") && !lower.contains("banners") && !lower.contains("square")) {
                legacyFallback = new ApkAsset(name, url, size);
            }
        }
        return legacyFallback;
    }

    private ApkAsset pickPackApkAsset(JSONArray assets) {
        if (assets == null) return null;
        for (int i = 0; i < assets.length(); i++) {
            JSONObject a = assets.optJSONObject(i);
            if (a == null) continue;
            String name = a.optString("name", "");
            String url = a.optString("browser_download_url", "");
            long size = a.optLong("size", 0L);
            if (url.isEmpty() || !name.toLowerCase(Locale.US).endsWith(".apk")) continue;
            String lower = name.toLowerCase(Locale.US);
            if (lower.startsWith("slate-tv-pack-") || lower.contains("-pack-")) {
                return new ApkAsset(name, url, size);
            }
        }
        return null;
    }

    private static String normalizeTagVersion(String tag) {
        if (tag == null) return "0.0.0";
        return tag.trim()
                .replaceFirst("(?i)^pack[-_]?v?", "")
                .replaceFirst("(?i)^manager[-_]?v?", "")
                .replaceFirst("(?i)^v", "");
    }

    private static String formatMb(long bytes) {
        return String.format(Locale.US, "%.1f MB", Math.max(0L, bytes) / (1024.0 * 1024.0));
    }

    private static String sanitizeApkName(String name) {
        String clean = name.replaceAll("[^a-zA-Z0-9._-]", "_");
        if (!clean.toLowerCase(Locale.US).endsWith(".apk")) {
            clean = clean + ".apk";
        }
        return clean;
    }

    private HttpURLConnection openFollowingRedirects(String startUrl, String acceptHeader,
                                                     int connectTimeoutMs, int readTimeoutMs) throws Exception {
        String current = startUrl;
        for (int i = 0; i < 6; i++) {
            URL url = new URL(current);
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(connectTimeoutMs);
            conn.setReadTimeout(readTimeoutMs);
            conn.setRequestProperty("User-Agent", "SlateTVIcons/" + BuildConfig.VERSION_NAME);
            if (acceptHeader != null && !acceptHeader.isEmpty()) {
                conn.setRequestProperty("Accept", acceptHeader);
            }
            int code = conn.getResponseCode();
            if (code == HttpURLConnection.HTTP_MOVED_PERM
                    || code == HttpURLConnection.HTTP_MOVED_TEMP
                    || code == HttpURLConnection.HTTP_SEE_OTHER
                    || code == 307
                    || code == 308) {
                String loc = conn.getHeaderField("Location");
                conn.disconnect();
                if (loc == null || loc.isEmpty()) {
                    throw new IllegalStateException("Redirect missing Location header");
                }
                current = new URL(url, loc).toString();
                continue;
            }
            return conn;
        }
        throw new IllegalStateException("Too many redirects");
    }

    private boolean isUiAlive() {
        return !isFinishing() && !isDestroyed();
    }

    private void checkForUpdates(boolean forPack) {
        String label = forPack ? "Icon Pack" : "Manager app";
        Toast.makeText(this, "Checking for " + label + " updates...", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            HttpURLConnection conn = null;
            try {
                conn = openFollowingRedirects(RELEASES_LIST_API, "application/vnd.github+json", 8000, 8000);
                int code = conn.getResponseCode();
                if (code == 404) {
                    runOnUiThread(() -> {
                        if (!isUiAlive()) return;
                        List<UiHelpers.DialogButton> btns = new ArrayList<>();
                        btns.add(new UiHelpers.DialogButton("OK", true, null));
                        UiHelpers.showTvMessage(this, label + " Updates",
                                "No releases published yet.", btns);
                    });
                    return;
                }
                if (code != HttpURLConnection.HTTP_OK) throw new IllegalStateException("HTTP " + code);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader r = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = r.readLine()) != null) sb.append(line);
                }

                JSONArray releases = new JSONArray(sb.toString());
                JSONObject matchedRel = null;
                ApkAsset matchedApk = null;
                for (int i = 0; i < releases.length(); i++) {
                    JSONObject rel = releases.optJSONObject(i);
                    if (rel == null || rel.optBoolean("draft", false) || rel.optBoolean("prerelease", false)) {
                        continue;
                    }
                    ApkAsset candidate = forPack
                            ? pickPackApkAsset(rel.optJSONArray("assets"))
                            : pickManagerApkAsset(rel.optJSONArray("assets"));
                    if (candidate != null) {
                        matchedRel = rel;
                        matchedApk = candidate;
                        break;
                    }
                }

                if (matchedRel == null || matchedApk == null) {
                    final String notFoundMsg = forPack
                            ? "No separate Icon Pack APK (slate-tv-pack-*.apk) was found in recent releases yet.\n\nPublish a v4.0.0+ or pack-v* release with slate-tv-pack-*.apk attached."
                            : "No Manager APK update found in recent releases.";
                    runOnUiThread(() -> {
                        if (!isUiAlive()) return;
                        List<UiHelpers.DialogButton> btns = new ArrayList<>();
                        btns.add(new UiHelpers.DialogButton("OK", true, null));
                        UiHelpers.showTvMessage(this, label + " Updates", notFoundMsg, btns);
                    });
                    return;
                }

                final String tag = matchedRel.optString("tag_name", "");
                final String notes = UiHelpers.formatReleaseNotes(matchedRel.optString("body", ""));
                final ApkAsset apk = matchedApk;
                final String latestClean = normalizeTagVersion(tag);
                final AppStore.PackInfo installedPack = forPack ? store.getDefaultPackInfo() : null;
                final boolean packMissing = forPack && installedPack == null;
                final String currentVer = forPack
                        ? (installedPack != null ? installedPack.versionName : "Not installed")
                        : BuildConfig.VERSION_NAME;
                final boolean newer = packMissing
                        || (!latestClean.equals(currentVer) && isNewerVersion(latestClean, currentVer));

                runOnUiThread(() -> {
                    if (!isUiAlive()) return;
                    String sizeLine = apk.sizeBytes > 0
                            ? ("\nAPK: " + apk.name + " (" + formatMb(apk.sizeBytes) + ")")
                            : ("\nAPK: " + apk.name);
                    String title;
                    String msg;
                    List<UiHelpers.DialogButton> btns = new ArrayList<>();

                    if (packMissing) {
                        title = "Install Icon Pack " + tag;
                        msg = "The hidden Icon Pack APK (" + AppStore.DEFAULT_PACK_PKG + ") is not installed yet."
                                + sizeLine
                                + (notes.isEmpty() ? "" : "\n\n" + notes);
                        btns.add(new UiHelpers.DialogButton("Later", false, null));
                        btns.add(new UiHelpers.DialogButton("Download & Install", true, () -> downloadAndInstallApk(apk)));
                    } else if (newer) {
                        title = label + " Update: " + tag;
                        msg = "Current: v" + currentVer + "\nLatest: v" + latestClean + sizeLine
                                + (notes.isEmpty() ? "" : "\n\n" + notes);
                        btns.add(new UiHelpers.DialogButton("Later", false, null));
                        btns.add(new UiHelpers.DialogButton("Download & Install", true, () -> downloadAndInstallApk(apk)));
                    } else {
                        title = label + " Up to Date";
                        msg = "Installed: v" + currentVer + "\nLatest: v" + latestClean + sizeLine;
                        btns.add(new UiHelpers.DialogButton("Reinstall", false, () -> downloadAndInstallApk(apk)));
                        btns.add(new UiHelpers.DialogButton("OK", true, null));
                    }
                    UiHelpers.showTvMessage(this, title, msg, btns);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (!isUiAlive()) return;
                    List<UiHelpers.DialogButton> btns = new ArrayList<>();
                    btns.add(new UiHelpers.DialogButton("Retry", true, () -> checkForUpdates(forPack)));
                    btns.add(new UiHelpers.DialogButton("Close", false, null));
                    UiHelpers.showTvMessage(this, "Update Check Failed",
                            "Could not check for " + label + " updates.\nCheck your TV internet connection and try again.\n\n(" + e.getMessage() + ")",
                            btns);
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void downloadAndInstallApk(ApkAsset apk) {
        AtomicBoolean cancelled = new AtomicBoolean(false);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(UiHelpers.dp(this, 24), UiHelpers.dp(this, 18),
                UiHelpers.dp(this, 24), UiHelpers.dp(this, 10));

        ProgressBar progress = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progress.setMax(100);
        progress.setIndeterminate(true);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        plp.bottomMargin = UiHelpers.dp(this, 12);
        box.addView(progress, plp);

        TextView status = new TextView(this);
        status.setText("Starting download...");
        status.setTextColor(getColor(R.color.text_muted));
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        box.addView(status);

        AlertDialog dialog = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Downloading " + apk.name)
                .setView(box)
                .setCancelable(false)
                .setNegativeButton("Cancel", (d, w) -> cancelled.set(true))
                .create();
        dialog.show();

        new Thread(() -> {
            HttpURLConnection conn = null;
            File outFile = new File(UpdateApkProvider.getUpdatesDir(this), sanitizeApkName(apk.name));
            try {
                File dir = UpdateApkProvider.getUpdatesDir(this);
                File[] oldFiles = dir.listFiles();
                if (oldFiles != null) {
                    for (File f : oldFiles) {
                        if (f.isFile() && f.getName().toLowerCase(Locale.US).endsWith(".apk")) {
                            f.delete();
                        }
                    }
                }

                conn = openFollowingRedirects(apk.downloadUrl, "application/octet-stream", 12000, 30000);
                int code = conn.getResponseCode();
                if (code != HttpURLConnection.HTTP_OK) {
                    throw new IllegalStateException("HTTP " + code);
                }

                long total = -1L;
                String clHeader = conn.getHeaderField("Content-Length");
                if (clHeader != null && !clHeader.isEmpty()) {
                    try {
                        total = Long.parseLong(clHeader.trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (total <= 0) total = conn.getContentLength();
                if (total <= 0) total = apk.sizeBytes;
                final long finalTotal = total;

                long downloaded = 0L;
                long lastUiUpdate = 0L;
                byte[] buf = new byte[16 * 1024];

                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(outFile)) {
                    int read;
                    while ((read = in.read(buf)) != -1) {
                        if (cancelled.get()) {
                            throw new InterruptedException("Cancelled");
                        }
                        out.write(buf, 0, read);
                        downloaded += read;

                        long now = System.currentTimeMillis();
                        if (now - lastUiUpdate >= 80 || (finalTotal > 0 && downloaded >= finalTotal)) {
                            lastUiUpdate = now;
                            final long curBytes = downloaded;
                            runOnUiThread(() -> {
                                if (!isUiAlive() || !dialog.isShowing()) return;
                                if (finalTotal > 0) {
                                    int pct = (int) Math.min(100L, (curBytes * 100L) / finalTotal);
                                    progress.setIndeterminate(false);
                                    progress.setProgress(pct);
                                    status.setText(formatMb(curBytes) + " / " + formatMb(finalTotal) + "  (" + pct + "%)");
                                } else {
                                    progress.setIndeterminate(true);
                                    status.setText("Downloaded " + formatMb(curBytes));
                                }
                            });
                        }
                    }
                    out.flush();
                }

                if (downloaded <= 0L) {
                    throw new IllegalStateException("Downloaded file is empty");
                }

                runOnUiThread(() -> {
                    if (!isUiAlive()) return;
                    if (dialog.isShowing()) dialog.dismiss();
                    launchApkInstaller(outFile);
                });
            } catch (InterruptedException ie) {
                if (outFile.exists()) outFile.delete();
                runOnUiThread(() -> {
                    if (!isUiAlive()) return;
                    if (dialog.isShowing()) dialog.dismiss();
                    Toast.makeText(this, "Download cancelled", Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                if (outFile.exists()) outFile.delete();
                runOnUiThread(() -> {
                    if (!isUiAlive()) return;
                    if (dialog.isShowing()) dialog.dismiss();
                    List<UiHelpers.DialogButton> btns = new ArrayList<>();
                    btns.add(new UiHelpers.DialogButton("Close", false, null));
                    btns.add(new UiHelpers.DialogButton("Retry", true, () -> downloadAndInstallApk(apk)));
                    UiHelpers.showTvMessage(this, "Download Failed",
                            "Could not download " + apk.name + ".\n\n(" + e.getMessage() + ")",
                            btns);
                });
            } finally {
                if (conn != null) conn.disconnect();
            }
        }).start();
    }

    private void grantUriToHandlers(Intent intent, Uri uri) {
        try {
            List<android.content.pm.ResolveInfo> handlers = getPackageManager().queryIntentActivities(intent, 0);
            for (android.content.pm.ResolveInfo ri : handlers) {
                if (ri.activityInfo != null && ri.activityInfo.packageName != null) {
                    grantUriPermission(ri.activityInfo.packageName, uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                }
            }
        } catch (Exception ignored) {
        }
    }

    @SuppressWarnings("deprecation")
    private void launchApkInstaller(File apkFile) {
        if (apkFile == null || !apkFile.exists()) {
            Toast.makeText(this, "Update APK not found", Toast.LENGTH_LONG).show();
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            pendingInstallApk = apkFile;
            List<UiHelpers.DialogButton> btns = new ArrayList<>();
            btns.add(new UiHelpers.DialogButton("Cancel", false, () -> pendingInstallApk = null));
            btns.add(new UiHelpers.DialogButton("Open Settings", true, () -> {
                try {
                    Intent perm = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(perm);
                } catch (Exception e) {
                    pendingInstallApk = null;
                    Toast.makeText(this,
                            "Enable \"Install unknown apps\" for Slate TV Icons in TV Settings.",
                            Toast.LENGTH_LONG).show();
                }
            }));
            UiHelpers.showTvMessage(this, "Allow App Installs",
                    "Android TV requires permission for Slate TV Icons to install APKs.\n\n"
                            + "Press Open Settings, turn on \"Allow from this source\", then press Back to open the installer.",
                    btns);
            return;
        }

        Uri apkUri = UpdateApkProvider.uriForApk(apkFile.getName());
        try {
            Intent install = new Intent(Intent.ACTION_VIEW);
            install.setDataAndType(apkUri, "application/vnd.android.package-archive");
            install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
            grantUriToHandlers(install, apkUri);
            startActivity(install);
        } catch (Exception primaryError) {
            try {
                Intent fallback = new Intent(Intent.ACTION_INSTALL_PACKAGE);
                fallback.setData(apkUri);
                fallback.putExtra(Intent.EXTRA_NOT_UNKNOWN_SOURCE, true);
                fallback.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                grantUriToHandlers(fallback, apkUri);
                startActivity(fallback);
            } catch (Exception fallbackError) {
                List<UiHelpers.DialogButton> btns = new ArrayList<>();
                btns.add(new UiHelpers.DialogButton("OK", true, null));
                UiHelpers.showTvMessage(this, "Install Failed",
                        "Could not open the Android package installer.\n\n(" + fallbackError.getMessage() + ")",
                        btns);
            }
        }
    }

    private boolean isNewerVersion(String latest, String current) {
        try {
            String[] lp = latest.split("\\.");
            String[] cp = current.split("\\.");
            int max = Math.max(lp.length, cp.length);
            for (int i = 0; i < max; i++) {
                int lv = i < lp.length ? Integer.parseInt(lp[i].replaceAll("[^0-9]", "")) : 0;
                int cv = i < cp.length ? Integer.parseInt(cp[i].replaceAll("[^0-9]", "")) : 0;
                if (lv != cv) return lv > cv;
            }
        } catch (Exception ignored) {
        }
        return false;
    }

    private void showInfoDialog() {
        List<String> launchers = UiHelpers.detectLaunchers(this);
        List<AppStore.PackInfo> packs = store.getInstalledPacks();
        StringBuilder packLines = new StringBuilder();
        if (packs.isEmpty()) {
            packLines.append("• None installed (use Settings → Update icon pack)");
        } else {
            for (AppStore.PackInfo p : packs) {
                if (packLines.length() > 0) packLines.append('\n');
                packLines.append("• ").append(p.name)
                        .append(" v").append(p.versionName)
                        .append(" (").append(p.packageName).append(")");
            }
        }

        String msg = getString(R.string.app_name) + " Manager  v" + BuildConfig.VERSION_NAME
                + " (build " + BuildConfig.VERSION_CODE + ")\n"
                + "Manager package: " + getPackageName() + "\n"
                + "Default format: " + store.getDefaultFormat().toUpperCase(Locale.US) + "\n\n"
                + "Installed Icon Pack APK(s):\n" + packLines + "\n\n"
                + "Active pack icons: " + store.getBuiltinItems().size() + " (Banners + Icons)\n"
                + "Disabled in Basic Pack: " + store.getDisabledBasicCount() + "\n"
                + "Custom uploaded: " + store.getCustomAssetCount() + "\n"
                + "Individual app overrides: " + store.getTotalOverrideCount() + "\n\n"
                + "Detected TV Launchers:\n"
                + (launchers.isEmpty() ? "• None detected" : "• " + TextUtils.join("\n• ", launchers))
                + "\n\nSmart Launcher Provider:\n"
                + "content://" + SlatePackProvider.AUTHORITY + "/state"
                + "\n\nCustom images & backup files:\nDownloads/SlateTVIcons/"
                + "\n(Auto-scanned on launch & in Settings → Restore)"
                + "\n\nSource: github.com/Satyamss58/Icon-Pack-TV\nLicense: GPL-3.0";

        List<UiHelpers.DialogButton> btns = new ArrayList<>();
        if (UiHelpers.isInstalled(this, "com.spocky.projengmenu")) {
            btns.add(new UiHelpers.DialogButton("Open Projectivy", false,
                    () -> UiHelpers.openPackage(this, "com.spocky.projengmenu")));
        }
        btns.add(new UiHelpers.DialogButton("Close", true, null));
        UiHelpers.showTvMessage(this, "About Slate TV Icon Pack", msg, btns);
    }
}
