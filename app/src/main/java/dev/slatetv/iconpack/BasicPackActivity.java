package dev.slatetv.iconpack;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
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
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Opened from Home -> Section 1 (APPLY BASIC PACK -> ICON or BANNER).
 * Loads icons & banners dynamically from installed Icon Pack APK(s).
 */
public class BasicPackActivity extends Activity {

    public static final String EXTRA_MODE = "mode"; // AppStore.TYPE_ICON or AppStore.TYPE_BANNER

    private AppStore store;
    private String mode;
    private String selectedCategory = "all";
    private final List<TextView> chipViews = new ArrayList<>();
    private GridLayout grid;
    private TextView subtitle;
    private Button switchPackBtn;
    private LinearLayout chipRow;
    private int screenWidthPx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new AppStore(this);
        mode = getIntent().getStringExtra(EXTRA_MODE);
        if (mode == null) mode = AppStore.TYPE_BANNER;
        store.setLastBasicType(mode);
        screenWidthPx = getResources().getDisplayMetrics().widthPixels;
        setContentView(buildUi());
        renderGrid();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store != null) store.reloadCatalog();
        if (switchPackBtn != null) {
            switchPackBtn.setVisibility(store.getInstalledPacks().size() > 1 ? View.VISIBLE : View.GONE);
        }
        if (chipRow != null) rebuildChips();
        if (grid != null) renderGrid();
    }

    private View buildUi() {
        boolean isBanner = AppStore.TYPE_BANNER.equals(mode);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.brand_bg));
        root.setPadding(UiHelpers.dp(this, 36), UiHelpers.dp(this, 24),
                UiHelpers.dp(this, 36), UiHelpers.dp(this, 12));

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, UiHelpers.dp(this, 16));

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
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);

        TextView title = new TextView(this);
        title.setText("Basic Pack — " + (isBanner ? "16:9 Banners" : "Square Icons"));
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        subtitle = new TextView(this);
        subtitle.setTextColor(getColor(R.color.text_muted));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        titleCol.addView(subtitle);
        header.addView(titleCol, tlp);

        switchPackBtn = new Button(this);
        switchPackBtn.setText("Switch Pack");
        switchPackBtn.setAllCaps(false);
        switchPackBtn.setTextColor(getColor(R.color.text_primary));
        switchPackBtn.setTypeface(Typeface.DEFAULT_BOLD);
        switchPackBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        switchPackBtn.setBackgroundResource(R.drawable.card_bg);
        switchPackBtn.setPadding(UiHelpers.dp(this, 18), UiHelpers.dp(this, 10),
                UiHelpers.dp(this, 18), UiHelpers.dp(this, 10));
        switchPackBtn.setFocusable(true);
        switchPackBtn.setVisibility(store.getInstalledPacks().size() > 1 ? View.VISIBLE : View.GONE);
        switchPackBtn.setOnClickListener(v -> showPackSwitcherDialog());
        LinearLayout.LayoutParams splp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        splp.rightMargin = UiHelpers.dp(this, 10);
        header.addView(switchPackBtn, splp);

        Button applyBtn = new Button(this);
        applyBtn.setText("Apply Pack");
        applyBtn.setAllCaps(false);
        applyBtn.setTextColor(Color.parseColor("#0B111A"));
        applyBtn.setTypeface(Typeface.DEFAULT_BOLD);
        applyBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        applyBtn.setBackgroundResource(R.drawable.btn_primary_bg);
        applyBtn.setPadding(UiHelpers.dp(this, 22), UiHelpers.dp(this, 10),
                UiHelpers.dp(this, 22), UiHelpers.dp(this, 10));
        applyBtn.setFocusable(true);
        applyBtn.setOnClickListener(v -> showApplyDialog());
        header.addView(applyBtn);

        root.addView(header);

        // Chips
        HorizontalScrollView chipScroll = new HorizontalScrollView(this);
        chipScroll.setHorizontalScrollBarEnabled(false);
        chipScroll.setPadding(0, 0, 0, UiHelpers.dp(this, 14));
        chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        rebuildChips();
        chipScroll.addView(chipRow);
        root.addView(chipScroll);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        grid = new GridLayout(this);
        grid.setColumnCount(isBanner ? 4 : 6);
        scroll.addView(grid, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void rebuildChips() {
        chipViews.clear();
        chipRow.removeAllViews();
        if (!store.getCategories().containsKey(selectedCategory)) {
            selectedCategory = "all";
        }
        for (Map.Entry<String, String> entry : store.getCategories().entrySet()) {
            final String catId = entry.getKey();
            TextView chip = new TextView(this);
            chip.setText(entry.getValue());
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setBackgroundResource(R.drawable.chip_bg);
            chip.setPadding(UiHelpers.dp(this, 16), UiHelpers.dp(this, 7),
                    UiHelpers.dp(this, 16), UiHelpers.dp(this, 7));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setTag(catId);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = UiHelpers.dp(this, 8);
            chip.setOnClickListener(v -> {
                selectedCategory = catId;
                updateChips();
                renderGrid();
            });
            chipViews.add(chip);
            chipRow.addView(chip, clp);
        }
        updateChips();
    }

    private void showPackSwitcherDialog() {
        List<AppStore.PackInfo> packs = store.getInstalledPacks();
        if (packs.isEmpty()) return;
        String[] labels = new String[packs.size()];
        int checked = 0;
        String activePkg = store.getActivePackPackage();
        for (int i = 0; i < packs.size(); i++) {
            AppStore.PackInfo p = packs.get(i);
            labels[i] = p.name + "  (v" + p.versionName + ")  —  " + p.packageName;
            if (p.packageName.equals(activePkg)) checked = i;
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Choose Installed Icon Pack")
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    AppStore.PackInfo picked = packs.get(which);
                    store.setActivePackPackage(picked.packageName);
                    selectedCategory = "all";
                    rebuildChips();
                    renderGrid();
                    d.dismiss();
                    Toast.makeText(this, "Switched to " + picked.name, Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void updateChips() {
        for (TextView chip : chipViews) {
            boolean active = selectedCategory.equals(chip.getTag());
            chip.setSelected(active);
            chip.setTextColor(active ? Color.parseColor("#0B111A") : getColor(R.color.text_primary));
        }
    }

    private String findOverrideForItem(AppStore.BuiltinItem item) {
        Map<String, String> overrides = store.getOverrides(mode);
        for (String comp : item.components) {
            String pkg = comp.contains("/") ? comp.substring(0, comp.indexOf('/')) : comp;
            String ov = overrides.get(pkg);
            if (ov != null) return ov;
        }
        return null;
    }

    private void renderGrid() {
        grid.removeAllViews();
        if (store.getInstalledPacks().isEmpty() || store.getBuiltinItems().isEmpty()) {
            subtitle.setText("No Icon Pack APK installed yet — install it from Settings → Update icon pack");
            LinearLayout empty = new LinearLayout(this);
            empty.setOrientation(LinearLayout.VERTICAL);
            empty.setGravity(Gravity.CENTER_HORIZONTAL);
            empty.setBackgroundResource(R.drawable.card_bg);
            empty.setPadding(UiHelpers.dp(this, 28), UiHelpers.dp(this, 28),
                    UiHelpers.dp(this, 28), UiHelpers.dp(this, 28));

            TextView msg = new TextView(this);
            msg.setText("No Icon Pack APK Installed");
            msg.setTextColor(getColor(R.color.text_primary));
            msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            msg.setTypeface(Typeface.DEFAULT_BOLD);
            msg.setGravity(Gravity.CENTER);
            empty.addView(msg);

            TextView desc = new TextView(this);
            desc.setText("Slate TV Icons uses 2 APKs: this Manager app and a separate hidden Icon Pack APK ("
                    + AppStore.DEFAULT_PACK_PKG + ") that stores all icons & banners.\n\n"
                    + "Open Settings → Update icon pack to download & install it directly.");
            desc.setTextColor(getColor(R.color.text_muted));
            desc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            desc.setGravity(Gravity.CENTER);
            desc.setPadding(0, UiHelpers.dp(this, 10), 0, UiHelpers.dp(this, 18));
            empty.addView(desc);

            Button btn = new Button(this);
            btn.setText("Open Settings");
            btn.setAllCaps(false);
            btn.setTextColor(Color.parseColor("#0B111A"));
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setBackgroundResource(R.drawable.btn_primary_bg);
            btn.setPadding(UiHelpers.dp(this, 22), UiHelpers.dp(this, 10),
                    UiHelpers.dp(this, 22), UiHelpers.dp(this, 10));
            btn.setFocusable(true);
            btn.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
            empty.addView(btn);

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.columnSpec = GridLayout.spec(0, AppStore.TYPE_BANNER.equals(mode) ? 4 : 6);
            glp.width = Math.max(UiHelpers.dp(this, 360), screenWidthPx - UiHelpers.dp(this, 72));
            glp.topMargin = UiHelpers.dp(this, 18);
            grid.addView(empty, glp);
            btn.requestFocus();
            return;
        }

        boolean isBanner = AppStore.TYPE_BANNER.equals(mode);
        int cols = isBanner ? 4 : 6;
        int gap = UiHelpers.dp(this, 12);
        int usable = screenWidthPx - UiHelpers.dp(this, 72) - gap * (cols - 1);
        int cardW = Math.max(UiHelpers.dp(this, 110), usable / cols);
        int imgH = isBanner ? (cardW * 9 / 16) : cardW;

        int count = 0;
        int offCount = 0;
        for (AppStore.BuiltinItem item : store.getBuiltinItems()) {
            if (!"all".equals(selectedCategory) && !selectedCategory.equals(item.category)) continue;
            count++;
            boolean enabled = store.isBasicEnabled(item.drawable);
            String customOv = findOverrideForItem(item);
            if (!enabled) offCount++;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.card_bg);
            card.setPadding(UiHelpers.dp(this, 8), UiHelpers.dp(this, 8),
                    UiHelpers.dp(this, 8), UiHelpers.dp(this, 8));
            card.setFocusable(true);
            card.setClickable(true);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            card.setAlpha(enabled ? 1.0f : 0.48f);
            UiHelpers.attachFocusScale(card, 1.05f);

            String drwName = isBanner ? item.drawable : item.iconDrawable;
            Bitmap bmp = store.loadPackBitmap(item.packPackage, drwName);
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (bmp != null) img.setImageBitmap(bmp);
            card.addView(img, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, imgH - UiHelpers.dp(this, 18)));

            TextView name = new TextView(this);
            name.setText(item.name);
            name.setTextColor(getColor(R.color.text_primary));
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, UiHelpers.dp(this, 4), 0, 0);
            card.addView(name);

            TextView state = new TextView(this);
            if (customOv != null) {
                state.setText("CUSTOM");
                state.setTextColor(Color.parseColor("#38BDF8"));
            } else if (!enabled) {
                state.setText("OFF");
                state.setTextColor(Color.parseColor("#F87171"));
            } else {
                state.setText("ON");
                state.setTextColor(Color.parseColor("#4ADE80"));
            }
            state.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
            state.setTypeface(Typeface.DEFAULT_BOLD);
            state.setGravity(Gravity.CENTER);
            card.addView(state);

            card.setOnClickListener(v -> showItemDetail(item, drwName));

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = cardW;
            glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            glp.rightMargin = ((count - 1) % cols < cols - 1) ? gap : 0;
            glp.bottomMargin = gap;
            grid.addView(card, glp);
        }
        AppStore.PackInfo active = store.getActivePack();
        String packLabel = active != null ? (active.name + " v" + active.versionName + "  •  ") : "";
        subtitle.setText(packLabel + (count - offCount) + " ON  •  " + offCount + " OFF  •  Click any app to turn its pack icon ON/OFF");
    }

    private void showItemDetail(AppStore.BuiltinItem item, String drwName) {
        LinearLayout pinnedTop = new LinearLayout(this);
        pinnedTop.setOrientation(LinearLayout.VERTICAL);

        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        Bitmap bmp = store.loadPackBitmap(item.packPackage, drwName);
        if (bmp != null) preview.setImageBitmap(bmp);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelpers.dp(this, 88));
        plp.bottomMargin = UiHelpers.dp(this, 10);
        pinnedTop.addView(preview, plp);

        boolean currentlyEnabled = store.isBasicEnabled(item.drawable);
        Switch toggle = new Switch(this);
        toggle.setText(currentlyEnabled
                ? "Basic Pack icon: ON"
                : "Basic Pack icon: OFF (original app icon)");
        toggle.setTextColor(getColor(R.color.text_primary));
        toggle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
        toggle.setTypeface(Typeface.DEFAULT_BOLD);
        toggle.setChecked(currentlyEnabled);
        toggle.setPadding(UiHelpers.dp(this, 10), UiHelpers.dp(this, 8),
                UiHelpers.dp(this, 10), UiHelpers.dp(this, 8));
        toggle.setBackgroundResource(R.drawable.card_bg);
        toggle.setFocusable(true);
        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            store.setBasicEnabled(item.drawable, isChecked);
            toggle.setText(isChecked
                    ? "Basic Pack icon: ON"
                    : "Basic Pack icon: OFF (original app icon)");
            String xmlPath = store.exportCustomAppfilterToDownloads();
            renderGrid();
            Toast.makeText(this,
                    item.name + " pack icon turned " + (isChecked ? "ON" : "OFF")
                            + (xmlPath != null ? "  •  updated appfilter_custom.xml" : ""),
                    Toast.LENGTH_LONG).show();
        });
        pinnedTop.addView(toggle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        String customOv = findOverrideForItem(item);
        String msg = "How toggles work on Android TV:\n"
                + "• Compatible launchers reading SlatePackProvider update live (custom individual overrides always win over Basic Pack).\n"
                + "• Standard launchers (Projectivy, FLauncher) read a static appfilter.xml inside the Icon Pack APK, so turning an app OFF exports an updated Downloads/SlateTVIcons/appfilter_custom.xml."
                + (customOv != null ? ("\n\nCurrent individual override: " + store.describeOverride(customOv)) : "")
                + "\n\nPack: " + item.packPackage
                + "\nCategory: " + item.categoryLabel
                + "  •  Banner: " + item.drawable + "  •  Icon: " + item.iconDrawable
                + "\nMapped ComponentInfo:\n• " + TextUtils.join("\n• ", item.components);

        List<UiHelpers.DialogButton> btns = new ArrayList<>();
        btns.add(new UiHelpers.DialogButton("Pick Custom...", false, () -> {
            Intent i = new Intent(this, AppPickerActivity.class);
            i.putExtra(AppPickerActivity.EXTRA_MODE, mode);
            startActivity(i);
        }));
        btns.add(new UiHelpers.DialogButton("Done", true, null));

        UiHelpers.showTvDialog(this, item.name, msg, pinnedTop, null, btns);
    }

    private void showApplyDialog() {
        boolean wantBanner = AppStore.TYPE_BANNER.equals(mode);
        List<String> launchers = UiHelpers.detectLaunchers(this);
        AppStore.PackInfo active = store.getActivePack();
        String packName = active != null ? active.name : getString(R.string.app_name);

        StringBuilder msg = new StringBuilder();
        if (active == null) {
            msg.append("No Icon Pack APK is installed yet.\n")
                    .append("Go to Settings → Update icon pack to download & install ")
                    .append(AppStore.DEFAULT_PACK_PKG).append(".\n\n");
        } else {
            msg.append("Active Icon Pack: ").append(active.name)
                    .append(" v").append(active.versionName)
                    .append(" (hidden companion APK)\n\n");
        }
        msg.append("• Standard TV launchers (Projectivy, FLauncher, etc.) discover the hidden Icon Pack APK directly and read 16:9 Banners from appfilter.xml.\n")
                .append("• Compatible dual-format launchers can pull both separately via SlatePackProvider + Settings → Default format to pass.\n\n")
                .append("Projectivy Launcher:\n")
                .append("Settings → Appearance → Cards → Icon Pack → ").append(packName)
                .append("\n\nDetected launchers: ")
                .append(launchers.isEmpty() ? "None detected" : TextUtils.join(", ", launchers));

        List<UiHelpers.DialogButton> btns = new ArrayList<>();
        if (active == null) {
            btns.add(new UiHelpers.DialogButton("Open Settings", true,
                    () -> startActivity(new Intent(this, SettingsActivity.class))));
        } else {
            if (UiHelpers.isInstalled(this, "com.spocky.projengmenu")) {
                btns.add(new UiHelpers.DialogButton("Open Projectivy", false,
                        () -> UiHelpers.openPackage(this, "com.spocky.projengmenu")));
            }
            btns.add(new UiHelpers.DialogButton("OK", true, null));
        }
        UiHelpers.showTvMessage(this,
                "Apply " + packName + (wantBanner ? " (Banners)" : " (Icons)"),
                msg.toString(), btns);
    }
}
