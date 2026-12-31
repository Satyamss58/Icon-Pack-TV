package dev.slatetv.iconpack;

import android.app.Activity;
import android.app.AlertDialog;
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
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Opened from Home -> Section 1 (APPLY BASIC PACK -> ICON or BANNER).
 * Shows the 52 built-in pack assets + apply instructions for Projectivy/FLauncher.
 */
public class BasicPackActivity extends Activity {

    public static final String EXTRA_MODE = "mode"; // AppStore.TYPE_ICON or AppStore.TYPE_BANNER

    private AppStore store;
    private String mode;
    private String selectedCategory = "all";
    private final List<TextView> chipViews = new ArrayList<>();
    private GridLayout grid;
    private TextView subtitle;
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
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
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
        chipScroll.addView(chipRow);
        root.addView(chipScroll);
        updateChips();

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

    private void updateChips() {
        for (TextView chip : chipViews) {
            boolean active = selectedCategory.equals(chip.getTag());
            chip.setSelected(active);
            chip.setTextColor(active ? Color.parseColor("#0B111A") : getColor(R.color.text_primary));
        }
    }

    private void renderGrid() {
        grid.removeAllViews();
        boolean isBanner = AppStore.TYPE_BANNER.equals(mode);
        int cols = isBanner ? 4 : 6;
        int gap = UiHelpers.dp(this, 12);
        int usable = screenWidthPx - UiHelpers.dp(this, 72) - gap * (cols - 1);
        int cardW = Math.max(UiHelpers.dp(this, 110), usable / cols);
        int imgH = isBanner ? (cardW * 9 / 16) : cardW;

        int count = 0;
        for (AppStore.BuiltinItem item : store.getBuiltinItems()) {
            if (!"all".equals(selectedCategory) && !selectedCategory.equals(item.category)) continue;
            count++;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.card_bg);
            card.setPadding(UiHelpers.dp(this, 8), UiHelpers.dp(this, 8),
                    UiHelpers.dp(this, 8), UiHelpers.dp(this, 8));
            card.setFocusable(true);
            card.setClickable(true);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            UiHelpers.attachFocusScale(card, 1.05f);

            int resId = getResources().getIdentifier(item.drawable, "drawable", getPackageName());
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            if (resId != 0) img.setImageResource(resId);
            card.addView(img, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, imgH - UiHelpers.dp(this, 12)));

            TextView name = new TextView(this);
            name.setText(item.name);
            name.setTextColor(getColor(R.color.text_primary));
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            name.setSingleLine(true);
            name.setEllipsize(TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER);
            name.setPadding(0, UiHelpers.dp(this, 5), 0, 0);
            card.addView(name);

            card.setOnClickListener(v -> showItemDetail(item, resId));

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = cardW;
            glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            glp.rightMargin = ((count - 1) % cols < cols - 1) ? gap : 0;
            glp.bottomMargin = gap;
            grid.addView(card, glp);
        }
        subtitle.setText(count + " built-in " + (isBanner ? "banners" : "icons")
                + "  •  Active pack: " + getString(R.string.app_name));
    }

    private void showItemDetail(AppStore.BuiltinItem item, int resId) {
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(UiHelpers.dp(this, 24), UiHelpers.dp(this, 18),
                UiHelpers.dp(this, 24), UiHelpers.dp(this, 10));

        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (resId != 0) preview.setImageResource(resId);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelpers.dp(this, 148));
        plp.bottomMargin = UiHelpers.dp(this, 12);
        body.addView(preview, plp);

        TextView meta = new TextView(this);
        meta.setText("Category: " + item.categoryLabel
                + "\nDrawable: " + item.drawable
                + "\nAccent: " + item.color
                + "\n\nMapped ComponentInfo:\n• " + TextUtils.join("\n• ", item.components));
        meta.setTextColor(getColor(R.color.text_muted));
        meta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        body.addView(meta);

        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(item.name)
                .setView(body)
                .setPositiveButton("Close", null)
                .show();
    }

    private void showApplyDialog() {
        boolean wantBanner = AppStore.TYPE_BANNER.equals(mode);
        String targetPkg = wantBanner ? "dev.slatetv.iconpack" : "dev.slatetv.iconpack.square";
        String targetName = wantBanner ? "Slate TV Icons" : "Slate TV Icons (Square)";
        boolean companionInstalled = UiHelpers.isInstalled(this, targetPkg);
        List<String> launchers = UiHelpers.detectLaunchers(this);

        StringBuilder msg = new StringBuilder();
        if (companionInstalled) {
            msg.append("✓ ").append(targetName).append(" is installed on this TV.\n\n");
        } else {
            msg.append("Note: ").append(targetName).append(" (").append(targetPkg)
                    .append(") is not installed separately yet.\nYou can currently apply ")
                    .append(getString(R.string.app_name)).append(" or install the companion flavor APK.\n\n");
        }
        msg.append("Projectivy Launcher:\n")
                .append("Settings → Appearance → Cards → Icon Pack → ").append(targetName)
                .append("\n\nDetected launchers: ")
                .append(launchers.isEmpty() ? "None detected" : TextUtils.join(", ", launchers));

        AlertDialog.Builder b = new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Apply " + (wantBanner ? "Banner Pack" : "Icon Pack"))
                .setMessage(msg.toString())
                .setPositiveButton("OK", null);
        if (UiHelpers.isInstalled(this, "com.spocky.projengmenu")) {
            b.setNeutralButton("Open Projectivy", (d, w) ->
                    UiHelpers.openPackage(this, "com.spocky.projengmenu"));
        }
        b.show();
    }
}
