package dev.slatetv.iconpack;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimal, zero-dependency, D-pad friendly Android TV companion browser
 * for Slate TV Icon Pack (both 16:9 Banner and 1:1 Square flavors).
 */
public class MainActivity extends Activity {

    private static final String ALL_CATEGORY = "all";

    private static final class AppEntry {
        final String name;
        final String drawable;
        final String category;
        final String categoryLabel;
        final String color;
        final String tag;
        final List<String> components;

        AppEntry(String name, String drawable, String category, String categoryLabel,
                 String color, String tag, List<String> components) {
            this.name = name;
            this.drawable = drawable;
            this.category = category;
            this.categoryLabel = categoryLabel;
            this.color = color;
            this.tag = tag;
            this.components = components;
        }
    }

    private final List<AppEntry> allApps = new ArrayList<>();
    private final Map<String, String> categories = new LinkedHashMap<>();
    private final List<TextView> chipViews = new ArrayList<>();
    private String selectedCategory = ALL_CATEGORY;
    private GridLayout iconGrid;
    private TextView countSubtitle;
    private int screenWidthPx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        screenWidthPx = getResources().getDisplayMetrics().widthPixels;
        loadCatalog();
        setContentView(buildRootView());
        renderGrid();
    }

    private void loadCatalog() {
        categories.put(ALL_CATEGORY, "All");
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(getAssets().open("catalog_runtime.json"), StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line);
            }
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
                for (int j = 0; j < comps.length(); j++) {
                    compList.add(comps.getString(j));
                }
                allApps.add(new AppEntry(
                        a.getString("name"),
                        a.getString("drawable"),
                        a.getString("category"),
                        a.getString("category_label"),
                        a.getString("color"),
                        a.getString("tag"),
                        compList
                ));
            }
        } catch (Exception e) {
            Toast.makeText(this, "Could not load icon catalog", Toast.LENGTH_LONG).show();
        }
    }

    private View buildRootView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.brand_bg));
        int padH = dp(36);
        int padV = dp(24);
        root.setPadding(padH, padV, padH, dp(12));

        // Header row
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(18));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(48), dp(48));
        logoLp.rightMargin = dp(16);
        header.addView(logo, logoLp);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleBox.addView(title);

        countSubtitle = new TextView(this);
        countSubtitle.setTextColor(getColor(R.color.text_muted));
        countSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        countSubtitle.setPadding(0, dp(2), 0, 0);
        updateSubtitle(allApps.size());
        titleBox.addView(countSubtitle);
        header.addView(titleBox, titleLp);

        Button applyBtn = new Button(this);
        applyBtn.setText("How to Apply");
        applyBtn.setAllCaps(false);
        applyBtn.setTextColor(Color.parseColor("#0B111A"));
        applyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        applyBtn.setTypeface(Typeface.DEFAULT_BOLD);
        applyBtn.setBackgroundResource(R.drawable.btn_primary_bg);
        applyBtn.setPadding(dp(22), dp(10), dp(22), dp(10));
        applyBtn.setFocusable(true);
        applyBtn.setOnClickListener(v -> showApplyDialog());
        header.addView(applyBtn, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(header);

        // Category filter chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setPadding(0, 0, 0, dp(16));
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);

        for (Map.Entry<String, String> entry : categories.entrySet()) {
            final String catId = entry.getKey();
            TextView chip = new TextView(this);
            chip.setText(entry.getValue());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setBackgroundResource(R.drawable.chip_bg);
            chip.setPadding(dp(18), dp(8), dp(18), dp(8));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setTag(catId);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = dp(10);
            chip.setOnClickListener(v -> {
                selectedCategory = catId;
                updateChipStates();
                renderGrid();
            });
            chipViews.add(chip);
            chipRow.addView(chip, clp);
        }
        chipScroll.addView(chipRow);
        root.addView(chipScroll);
        updateChipStates();

        // Scrollable icon grid
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        iconGrid = new GridLayout(this);
        iconGrid.setColumnCount(BuildConfig.IS_BANNER_VARIANT ? 4 : 6);
        iconGrid.setUseDefaultMargins(false);
        scroll.addView(iconGrid, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        return root;
    }

    private void updateChipStates() {
        for (TextView chip : chipViews) {
            boolean active = selectedCategory.equals(chip.getTag());
            chip.setSelected(active);
            chip.setTextColor(active ? Color.parseColor("#0B111A") : getColor(R.color.text_primary));
        }
    }

    private void updateSubtitle(int visibleCount) {
        String variant = getString(R.string.pack_variant);
        countSubtitle.setText(variant + "  •  " + visibleCount + " icons  •  v" + BuildConfig.VERSION_NAME);
    }

    private void renderGrid() {
        iconGrid.removeAllViews();
        int cols = BuildConfig.IS_BANNER_VARIANT ? 4 : 6;
        int gap = dp(12);
        int usableWidth = screenWidthPx - dp(72) - (gap * (cols - 1));
        int cardWidth = Math.max(dp(110), usableWidth / cols);
        int imageHeight = BuildConfig.IS_BANNER_VARIANT ? (cardWidth * 9 / 16) : cardWidth;

        int shown = 0;
        for (AppEntry app : allApps) {
            if (!ALL_CATEGORY.equals(selectedCategory) && !selectedCategory.equals(app.category)) {
                continue;
            }
            shown++;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.card_bg);
            card.setPadding(dp(8), dp(8), dp(8), dp(10));
            card.setFocusable(true);
            card.setClickable(true);
            card.setGravity(Gravity.CENTER_HORIZONTAL);

            int resId = getResources().getIdentifier(app.drawable, "drawable", getPackageName());
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (resId != 0) {
                img.setImageResource(resId);
            }
            card.addView(img, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, imageHeight - dp(12)));

            TextView label = new TextView(this);
            label.setText(app.name);
            label.setTextColor(getColor(R.color.text_primary));
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            label.setPadding(dp(2), dp(6), dp(2), 0);
            card.addView(label, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            card.setOnFocusChangeListener((v, hasFocus) -> {
                float scale = hasFocus ? 1.05f : 1.0f;
                v.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
                v.setElevation(hasFocus ? dp(8) : 0);
            });
            card.setOnClickListener(v -> showIconDetail(app, resId));

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = cardWidth;
            glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            int colIdx = (shown - 1) % cols;
            glp.rightMargin = colIdx < cols - 1 ? gap : 0;
            glp.bottomMargin = gap;
            iconGrid.addView(card, glp);
        }
        updateSubtitle(shown);
    }

    private void showIconDetail(AppEntry app, int resId) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(20), dp(24), dp(12));
        body.setBackgroundColor(getColor(R.color.surface));

        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (resId != 0) preview.setImageResource(resId);
        int ph = BuildConfig.IS_BANNER_VARIANT ? dp(146) : dp(156);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ph);
        plp.bottomMargin = dp(14);
        body.addView(preview, plp);

        TextView meta = new TextView(this);
        meta.setText(
                "Category: " + app.categoryLabel + "\n"
                        + "Drawable: " + app.drawable + "\n"
                        + "Accent: " + app.color + "\n\n"
                        + "Mapped ComponentInfo:\n• " + TextUtils.join("\n• ", app.components)
        );
        meta.setTextColor(getColor(R.color.text_muted));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        meta.setLineSpacing(dp(2), 1.0f);
        body.addView(meta);

        // Small color swatch bar
        View swatch = new View(this);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(Color.parseColor(app.color));
        gd.setCornerRadius(dp(4));
        swatch.setBackground(gd);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(dp(48), dp(6));
        slp.topMargin = dp(12);
        body.addView(swatch, slp);

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.name)
                .setView(body)
                .setPositiveButton("Close", null)
                .show();
    }

    private void showApplyDialog() {
        List<String> detected = detectLaunchers();
        StringBuilder msg = new StringBuilder();
        msg.append("This pack uses the standard ADW / Nova / Projectivy icon pack format with ")
                .append(allApps.size()).append(" custom minimal icons.\n\n")
                .append("Projectivy Launcher:\n")
                .append("Settings → Appearance → Cards → Icon Pack → ")
                .append(getString(R.string.app_name)).append("\n\n")
                .append("Tip: Pair with a dark card background (#141821) for seamless edges.\n\n");

        if (!detected.isEmpty()) {
            msg.append("Detected launchers: ").append(TextUtils.join(", ", detected));
        } else {
            msg.append("No supported third-party TV launchers detected yet. Install Projectivy Launcher or FLauncher to apply.");
        }

        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Apply " + getString(R.string.app_name))
                .setMessage(msg.toString())
                .setPositiveButton("OK", null);

        if (isInstalled("com.spocky.projengmenu")) {
            builder.setNeutralButton("Open Projectivy", (d, w) -> {
                Intent launch = getPackageManager().getLeanbackLaunchIntentForPackage("com.spocky.projengmenu");
                if (launch == null) {
                    launch = getPackageManager().getLaunchIntentForPackage("com.spocky.projengmenu");
                }
                if (launch != null) {
                    startActivity(launch);
                }
            });
        }
        builder.show();
    }

    private List<String> detectLaunchers() {
        String[][] known = {
                {"com.spocky.projengmenu", "Projectivy Launcher"},
                {"me.efesser.flauncher", "FLauncher"},
                {"tv.dumbtv.home", "dumbtv home"},
                {"com.klevico.monet", "Monet"},
                {"com.teslacoilsw.launcher", "Nova Launcher"},
                {"org.adw.launcher", "ADW Launcher"},
        };
        List<String> found = new ArrayList<>();
        for (String[] pair : known) {
            if (isInstalled(pair[0])) {
                found.add(pair[1]);
            }
        }
        return found;
    }

    private boolean isInstalled(String pkg) {
        try {
            getPackageManager().getPackageInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
