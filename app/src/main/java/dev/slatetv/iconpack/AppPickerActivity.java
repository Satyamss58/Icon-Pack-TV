package dev.slatetv.iconpack;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Opened from Home -> Section 2 (SELECT ICON FOR INDIVIDUAL APP -> ICON or BANNER).
 * Lets the user pick ANY installed TV app (e.g. YouTube) and assign:
 *   - Any built-in pack icon/banner (e.g. Spotify's icon!)
 *   - Any previously uploaded custom image
 *   - A brand new image uploaded from phone via QR code
 * Assigned PNGs are mirrored to Downloads/SlateTVIcons/ so TV launchers can apply them.
 */
public class AppPickerActivity extends Activity {

    public static final String EXTRA_MODE = "mode";

    private AppStore store;
    private BackupManager backupManager;
    private String mode;
    private GridLayout appGrid;
    private TextView subtitle;
    private List<AppStore.InstalledApp> installedApps;
    private int screenWidthPx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new AppStore(this);
        backupManager = new BackupManager(this, store);
        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (mode == null) mode = AppStore.TYPE_ICON;
        screenWidthPx = getResources().getDisplayMetrics().widthPixels;
        setContentView(buildUi());
        loadAppsAsync();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store != null) store.reloadCatalog();
        if (installedApps != null) renderApps();
    }

    private View buildUi() {
        boolean isBanner = AppStore.TYPE_BANNER.equals(mode);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.brand_bg));
        root.setPadding(UiHelpers.dp(this, 36), UiHelpers.dp(this, 24),
                UiHelpers.dp(this, 36), UiHelpers.dp(this, 12));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, UiHelpers.dp(this, 18));

        ImageView back = new ImageView(this);
        back.setImageResource(R.drawable.ic_back);
        back.setBackgroundResource(R.drawable.card_bg);
        back.setPadding(UiHelpers.dp(this, 10), UiHelpers.dp(this, 10),
                UiHelpers.dp(this, 10), UiHelpers.dp(this, 10));
        back.setFocusable(true);
        back.setClickable(true);
        back.setOnClickListener(v -> finish());
        UiHelpers.attachFocusScale(back, 1.06f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 42), UiHelpers.dp(this, 42));
        blp.rightMargin = UiHelpers.dp(this, 14);
        header.addView(back, blp);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText("Individual App — Pick " + (isBanner ? "Banner" : "Icon"));
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        subtitle = new TextView(this);
        subtitle.setText("Scanning installed TV apps...");
        subtitle.setTextColor(getColor(R.color.text_muted));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        titleCol.addView(subtitle);
        header.addView(titleCol);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        appGrid = new GridLayout(this);
        appGrid.setColumnCount(3);
        scroll.addView(appGrid, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void loadAppsAsync() {
        new Thread(() -> {
            List<AppStore.InstalledApp> apps = store.getInstalledApps();
            runOnUiThread(() -> {
                installedApps = apps;
                renderApps();
            });
        }).start();
    }

    private void renderApps() {
        if (installedApps == null) return;
        appGrid.removeAllViews();
        Map<String, String> overrides = store.getOverrides(mode);

        int cols = 3;
        int gap = UiHelpers.dp(this, 12);
        int usable = screenWidthPx - UiHelpers.dp(this, 72) - gap * (cols - 1);
        int cardW = Math.max(UiHelpers.dp(this, 180), usable / cols);

        int i = 0;
        for (AppStore.InstalledApp app : installedApps) {
            String assigned = overrides.get(app.packageName);
            AppStore.BuiltinItem basic = store.findBuiltinForPackage(app.packageName);
            boolean basicOff = basic != null && !store.isBasicEnabled(basic.drawable);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.card_bg);
            card.setPadding(UiHelpers.dp(this, 14), UiHelpers.dp(this, 12),
                    UiHelpers.dp(this, 14), UiHelpers.dp(this, 12));
            card.setFocusable(true);
            card.setClickable(true);
            UiHelpers.attachFocusScale(card, 1.035f);

            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            Bitmap ovBmp = store.loadOverrideBitmap(assigned, mode);
            if (ovBmp != null) {
                img.setImageBitmap(ovBmp);
            } else {
                img.setImageDrawable(app.icon);
            }
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                    UiHelpers.dp(this, 48), UiHelpers.dp(this, 48));
            ilp.rightMargin = UiHelpers.dp(this, 12);
            card.addView(img, ilp);

            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView tvName = new TextView(this);
            tvName.setText(app.label);
            tvName.setTextColor(getColor(R.color.text_primary));
            tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
            tvName.setTypeface(Typeface.DEFAULT_BOLD);
            tvName.setSingleLine(true);
            tvName.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(tvName);

            TextView tvSub = new TextView(this);
            if (assigned != null) {
                tvSub.setText("Assigned: " + store.describeOverride(assigned)
                        + (basic != null ? " • Overrides Basic" : ""));
                tvSub.setTextColor(Color.parseColor("#38BDF8"));
            } else if (basic != null && basicOff) {
                tvSub.setText("Basic Pack OFF  •  " + app.packageName);
                tvSub.setTextColor(Color.parseColor("#F87171"));
            } else if (basic != null) {
                tvSub.setText("In Basic Pack  •  " + app.packageName);
                tvSub.setTextColor(Color.parseColor("#4ADE80"));
            } else {
                tvSub.setText(app.packageName);
                tvSub.setTextColor(getColor(R.color.text_muted));
            }
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tvSub.setSingleLine(true);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(tvSub);

            card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.setOnClickListener(v -> showAssignMenu(app, assigned, basic));

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = cardW;
            glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            glp.rightMargin = (i % cols < cols - 1) ? gap : 0;
            glp.bottomMargin = gap;
            appGrid.addView(card, glp);
            i++;
        }

        subtitle.setText(installedApps.size() + " installed apps  •  "
                + overrides.size() + " custom " + (AppStore.TYPE_BANNER.equals(mode) ? "banner" : "icon")
                + " assignment(s)  •  Select any app to override or inspect");
    }

    private void showAssignMenu(AppStore.InstalledApp app, String current, AppStore.BuiltinItem basic) {
        List<AppStore.CustomAsset> customAssets = store.getCustomAssets(mode);
        int builtinCount = store.getBuiltinItems().size();
        List<String> options = new ArrayList<>();
        if (builtinCount > 0) {
            options.add("Pick from " + builtinCount + " Built-in Pack " + (AppStore.TYPE_BANNER.equals(mode) ? "Banners" : "Icons"));
        } else {
            options.add("No Icon Pack APK installed (use Custom/QR or install in Settings)");
        }
        if (!customAssets.isEmpty()) {
            options.add("Pick from Uploaded Custom Images (" + customAssets.size() + ")");
        }
        options.add("Upload New Image via Phone QR Code...");
        options.add("Scan Downloads/SlateTVIcons/ for Custom Images");
        if (basic != null) {
            boolean enabled = store.isBasicEnabled(basic.drawable);
            options.add(enabled
                    ? ("Turn OFF Basic Pack Icon (" + basic.name + ")")
                    : ("Turn ON Basic Pack Icon (" + basic.name + ")"));
        }
        if (current != null) {
            options.add("Reset Custom Assignment");
        }
        options.add("Show ComponentInfo (for appfilter.xml)");

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(options.toArray(new String[0]), (d, which) -> {
                    String choice = options.get(which);
                    if (choice.startsWith("Pick from " + builtinCount) && builtinCount > 0) {
                        showBuiltinPicker(app);
                    } else if (choice.startsWith("No Icon Pack APK")) {
                        startActivity(new android.content.Intent(this, SettingsActivity.class));
                    } else if (choice.startsWith("Pick from Uploaded")) {
                        showCustomPicker(app, customAssets);
                    } else if (choice.startsWith("Scan Downloads")) {
                        Toast.makeText(this, "Scanning Downloads/SlateTVIcons/...", Toast.LENGTH_SHORT).show();
                        new Thread(() -> {
                            int imported = store.importLeftoverAssetsFromDownloads();
                            runOnUiThread(() -> {
                                if (isFinishing() || isDestroyed()) return;
                                Toast.makeText(this,
                                        imported > 0
                                                ? ("Imported " + imported + " image(s) from Downloads!")
                                                : "No new images found in Downloads/SlateTVIcons/",
                                        Toast.LENGTH_SHORT).show();
                                List<AppStore.CustomAsset> refreshed = store.getCustomAssets(mode);
                                if (!refreshed.isEmpty()) showCustomPicker(app, refreshed);
                            });
                        }).start();
                    } else if (choice.startsWith("Upload New")) {
                        UploadQrDialog.show(this, store, backupManager, mode,
                                app.packageName, app.label, false,
                                new UploadQrDialog.Listener() {
                                    @Override
                                    public void onAssetUploaded(AppStore.CustomAsset asset, String pkg) {
                                        String effectiveType = (asset != null && asset.type != null) ? asset.type : mode;
                                        String savedPath = store.exportCustomForApp(effectiveType, app.packageName, asset.id);
                                        store.exportCustomAppfilterToDownloads();
                                        renderApps();
                                        showHowToApplyDialog(app, asset.displayName,
                                                savedPath != null ? savedPath : ("Downloads/SlateTVIcons/" + (AppStore.TYPE_BANNER.equals(effectiveType) ? "banners" : "icons") + "/" + asset.fileName));
                                    }

                                    @Override
                                    public void onBackupRestored(BackupManager.RestoreResult result) {
                                        renderApps();
                                    }
                                });
                    } else if (choice.startsWith("Turn OFF Basic Pack") && basic != null) {
                        store.setBasicEnabled(basic.drawable, false);
                        store.exportCustomAppfilterToDownloads();
                        Toast.makeText(this, "Turned OFF Basic Pack icon for " + basic.name, Toast.LENGTH_SHORT).show();
                        renderApps();
                    } else if (choice.startsWith("Turn ON Basic Pack") && basic != null) {
                        store.setBasicEnabled(basic.drawable, true);
                        store.exportCustomAppfilterToDownloads();
                        Toast.makeText(this, "Turned ON Basic Pack icon for " + basic.name, Toast.LENGTH_SHORT).show();
                        renderApps();
                    } else if (choice.startsWith("Show ComponentInfo")) {
                        List<UiHelpers.DialogButton> btns = new ArrayList<>();
                        btns.add(new UiHelpers.DialogButton("OK", true, null));
                        UiHelpers.showTvMessage(this, app.label + " — ComponentInfo",
                                "Package:\n" + app.packageName
                                        + "\n\nExact ComponentInfo:\nComponentInfo{" + app.componentName + "}"
                                        + "\n\nBasic Pack match: " + (basic != null ? basic.name : "Not matched yet"),
                                btns);
                    } else {
                        store.setOverride(mode, app.packageName, null);
                        store.exportCustomAppfilterToDownloads();
                        Toast.makeText(this, "Removed custom assignment for " + app.label, Toast.LENGTH_SHORT).show();
                        renderApps();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showBuiltinPicker(AppStore.InstalledApp targetApp) {
        List<AppStore.BuiltinItem> items = store.getBuiltinItems();
        String[] labels = new String[items.size()];
        for (int i = 0; i < items.size(); i++) {
            labels[i] = items.get(i).name + "  (" + items.get(i).categoryLabel + ")";
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Choose Icon for " + targetApp.label)
                .setItems(labels, (d, which) -> {
                    AppStore.BuiltinItem picked = items.get(which);
                    store.setOverride(mode, targetApp.packageName, store.makeBuiltinOverrideValue(picked));
                    boolean exported = store.exportBuiltinForApp(mode, targetApp.packageName, picked.packPackage, picked.drawable);
                    store.exportCustomAppfilterToDownloads();
                    renderApps();
                    String sub = AppStore.TYPE_BANNER.equals(mode) ? "banners" : "icons";
                    showHowToApplyDialog(targetApp, picked.name,
                            exported ? ("Downloads/SlateTVIcons/" + sub + "/") : "app cache");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCustomPicker(AppStore.InstalledApp targetApp, List<AppStore.CustomAsset> assets) {
        String[] labels = new String[assets.size()];
        for (int i = 0; i < assets.size(); i++) {
            AppStore.CustomAsset a = assets.get(i);
            labels[i] = a.displayName + "  (" + a.fileName + ")";
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Choose Custom Image for " + targetApp.label)
                .setItems(labels, (d, which) -> {
                    AppStore.CustomAsset picked = assets.get(which);
                    store.setOverride(mode, targetApp.packageName, "custom:" + picked.id);
                    String exportedPath = store.exportCustomForApp(mode, targetApp.packageName, picked.id);
                    store.exportCustomAppfilterToDownloads();
                    renderApps();
                    showHowToApplyDialog(targetApp, picked.displayName,
                            exportedPath != null ? exportedPath : ("Downloads/SlateTVIcons/" + (AppStore.TYPE_BANNER.equals(mode) ? "banners" : "icons") + "/" + picked.fileName));
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showHowToApplyDialog(AppStore.InstalledApp targetApp, String imageName, String savedPath) {
        String msg = "Saved \"" + imageName + "\" for " + targetApp.label + ":\n"
                + savedPath + "\n\n"
                + "Also updated: Downloads/SlateTVIcons/appfilter_custom.xml\n\n"
                + "Important (Android TV Launcher limit):\n"
                + "Standard launchers like Projectivy & FLauncher read a static appfilter.xml inside the APK — Android does not let an icon pack rewrite its own APK at runtime.\n\n"
                + "To show it on your TV right now:\n"
                + "• Projectivy: Long-press " + targetApp.label + " → Change icon → From picture → pick the saved PNG in " + savedPath + ".\n"
                + "• Compatible launchers reading SlatePackProvider automatically show this override over Basic Pack.";
        List<UiHelpers.DialogButton> btns = new ArrayList<>();
        if (UiHelpers.isInstalled(this, "com.spocky.projengmenu")) {
            btns.add(new UiHelpers.DialogButton("Open Projectivy", false,
                    () -> UiHelpers.openPackage(this, "com.spocky.projengmenu")));
        }
        btns.add(new UiHelpers.DialogButton("OK", true, null));
        UiHelpers.showTvMessage(this, "Saved for " + targetApp.label, msg, btns);
    }
}
