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
            tvSub.setText(assigned != null
                    ? ("Assigned: " + store.describeOverride(assigned))
                    : app.packageName);
            tvSub.setTextColor(assigned != null
                    ? Color.parseColor("#38BDF8") : getColor(R.color.text_muted));
            tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            tvSub.setSingleLine(true);
            tvSub.setEllipsize(TextUtils.TruncateAt.END);
            col.addView(tvSub);

            card.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.setOnClickListener(v -> showAssignMenu(app, assigned));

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
                + " assignment(s)  •  Select any app to replace");
    }

    private void showAssignMenu(AppStore.InstalledApp app, String current) {
        List<AppStore.CustomAsset> customAssets = store.getCustomAssets(mode);
        List<String> options = new ArrayList<>();
        options.add("Pick from 52 Built-in Pack " + (AppStore.TYPE_BANNER.equals(mode) ? "Banners" : "Icons"));
        if (!customAssets.isEmpty()) {
            options.add("Pick from Uploaded Custom Images (" + customAssets.size() + ")");
        }
        options.add("Upload New Image via Phone QR Code...");
        if (current != null) {
            options.add("Reset to App Default");
        }

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(options.toArray(new String[0]), (d, which) -> {
                    String choice = options.get(which);
                    if (choice.startsWith("Pick from 52")) {
                        showBuiltinPicker(app);
                    } else if (choice.startsWith("Pick from Uploaded")) {
                        showCustomPicker(app, customAssets);
                    } else if (choice.startsWith("Upload New")) {
                        UploadQrDialog.show(this, store, backupManager, mode,
                                app.packageName, app.label, false,
                                new UploadQrDialog.Listener() {
                                    @Override
                                    public void onAssetUploaded(AppStore.CustomAsset asset, String pkg) {
                                        renderApps();
                                    }

                                    @Override
                                    public void onBackupRestored(BackupManager.RestoreResult result) {
                                        renderApps();
                                    }
                                });
                    } else {
                        store.setOverride(mode, app.packageName, null);
                        Toast.makeText(this, "Reset " + app.label + " to default", Toast.LENGTH_SHORT).show();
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
                    store.setOverride(mode, targetApp.packageName, "builtin:" + picked.drawable);
                    boolean exported = store.exportBuiltinForApp(mode, targetApp.packageName, picked.drawable);
                    Toast.makeText(this,
                            "Assigned " + picked.name + " to " + targetApp.label
                                    + (exported ? " (saved in Downloads/SlateTVIcons/)" : ""),
                            Toast.LENGTH_LONG).show();
                    renderApps();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showCustomPicker(AppStore.InstalledApp targetApp, List<AppStore.CustomAsset> assets) {
        String[] labels = new String[assets.size()];
        for (int i = 0; i < assets.size(); i++) {
            labels[i] = assets.get(i).displayName;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Choose Custom Image for " + targetApp.label)
                .setItems(labels, (d, which) -> {
                    AppStore.CustomAsset picked = assets.get(which);
                    store.setOverride(mode, targetApp.packageName, "custom:" + picked.id);
                    Toast.makeText(this, "Assigned \"" + picked.displayName + "\" to " + targetApp.label,
                            Toast.LENGTH_SHORT).show();
                    renderApps();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }
}
