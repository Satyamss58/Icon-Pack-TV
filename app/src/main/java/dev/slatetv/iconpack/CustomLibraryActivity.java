package dev.slatetv.iconpack;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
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
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * In-app gallery showing ALL custom images from Downloads/SlateTVIcons/banners and /icons
 * (and internal app storage) with their exact names, plus live Scan Downloads & Upload QR actions.
 */
public class CustomLibraryActivity extends Activity {

    private AppStore store;
    private BackupManager backupManager;
    private String selectedFilter = "all"; // "all", "banner", "icon"
    private GridLayout grid;
    private TextView subtitle;
    private TextView emptyView;
    private final List<TextView> chips = new ArrayList<>();
    private int screenWidthPx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new AppStore(this);
        backupManager = new BackupManager(this, store);
        screenWidthPx = getResources().getDisplayMetrics().widthPixels;
        setContentView(buildUi());
        scanAndRender(false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (grid != null) renderGrid();
    }

    private View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.brand_bg));
        root.setPadding(UiHelpers.dp(this, 36), UiHelpers.dp(this, 24),
                UiHelpers.dp(this, 36), UiHelpers.dp(this, 16));

        // Header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, UiHelpers.dp(this, 14));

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
        title.setText("Custom Library (Downloads/SlateTVIcons)");
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 21);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleCol.addView(title);

        subtitle = new TextView(this);
        subtitle.setTextColor(getColor(R.color.text_muted));
        subtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        titleCol.addView(subtitle);
        header.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button scanBtn = new Button(this);
        scanBtn.setText("Scan Downloads");
        scanBtn.setAllCaps(false);
        scanBtn.setTextColor(getColor(R.color.text_primary));
        scanBtn.setTypeface(Typeface.DEFAULT_BOLD);
        scanBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        scanBtn.setBackgroundResource(R.drawable.card_bg);
        scanBtn.setPadding(UiHelpers.dp(this, 16), UiHelpers.dp(this, 9),
                UiHelpers.dp(this, 16), UiHelpers.dp(this, 9));
        scanBtn.setFocusable(true);
        scanBtn.setOnClickListener(v -> scanAndRender(true));
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.rightMargin = UiHelpers.dp(this, 10);
        header.addView(scanBtn, slp);

        Button uploadBtn = new Button(this);
        uploadBtn.setText("Upload QR");
        uploadBtn.setAllCaps(false);
        uploadBtn.setTextColor(Color.parseColor("#0B111A"));
        uploadBtn.setTypeface(Typeface.DEFAULT_BOLD);
        uploadBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        uploadBtn.setBackgroundResource(R.drawable.btn_primary_bg);
        uploadBtn.setPadding(UiHelpers.dp(this, 18), UiHelpers.dp(this, 9),
                UiHelpers.dp(this, 18), UiHelpers.dp(this, 9));
        uploadBtn.setFocusable(true);
        uploadBtn.setOnClickListener(v -> UploadQrDialog.show(
                this, store, backupManager,
                AppStore.TYPE_BANNER.equals(selectedFilter) ? AppStore.TYPE_BANNER : AppStore.TYPE_ICON,
                "", "", false,
                new UploadQrDialog.Listener() {
                    @Override
                    public void onAssetUploaded(AppStore.CustomAsset asset, String targetPkg) {
                        renderGrid();
                    }

                    @Override
                    public void onBackupRestored(BackupManager.RestoreResult result) {
                        renderGrid();
                    }
                }
        ));
        header.addView(uploadBtn);
        root.addView(header);

        // Filter chips
        LinearLayout chipRow = new LinearLayout(this);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipRow.setPadding(0, 0, 0, UiHelpers.dp(this, 14));
        String[][] filters = {
                {"all", "All Custom"},
                {AppStore.TYPE_BANNER, "Banners (16:9)"},
                {AppStore.TYPE_ICON, "Icons (1:1)"}
        };
        for (String[] f : filters) {
            TextView chip = new TextView(this);
            chip.setText(f[1]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            chip.setTypeface(Typeface.DEFAULT_BOLD);
            chip.setBackgroundResource(R.drawable.chip_bg);
            chip.setPadding(UiHelpers.dp(this, 16), UiHelpers.dp(this, 7),
                    UiHelpers.dp(this, 16), UiHelpers.dp(this, 7));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setTag(f[0]);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.rightMargin = UiHelpers.dp(this, 8);
            chip.setOnClickListener(v -> {
                selectedFilter = f[0];
                updateChips();
                renderGrid();
            });
            chips.add(chip);
            chipRow.addView(chip, clp);
        }
        root.addView(chipRow);
        updateChips();

        emptyView = new TextView(this);
        emptyView.setTextColor(getColor(R.color.text_muted));
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(UiHelpers.dp(this, 24), UiHelpers.dp(this, 48),
                UiHelpers.dp(this, 24), UiHelpers.dp(this, 48));
        emptyView.setText("No custom images found yet.\n\nUse \"Upload QR\" to send a named PNG/JPG/WebP from your phone,\nor tap \"Scan Downloads\" to import leftover images from:\nDownloads/SlateTVIcons/banners/  and  Downloads/SlateTVIcons/icons/");
        emptyView.setVisibility(View.GONE);
        root.addView(emptyView);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, 0, UiHelpers.dp(this, 6), UiHelpers.dp(this, 24));
        grid = new GridLayout(this);
        grid.setColumnCount(4);
        scroll.addView(grid, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }

    private void updateChips() {
        for (TextView chip : chips) {
            boolean active = selectedFilter.equals(chip.getTag());
            chip.setSelected(active);
            chip.setTextColor(active ? Color.parseColor("#0B111A") : getColor(R.color.text_primary));
        }
    }

    private void scanAndRender(boolean showToast) {
        if (showToast) {
            Toast.makeText(this, "Scanning Downloads/SlateTVIcons/...", Toast.LENGTH_SHORT).show();
        }
        new Thread(() -> {
            int imported = store.importLeftoverAssetsFromDownloads();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                renderGrid();
                if (showToast) {
                    Toast.makeText(this,
                            imported > 0
                                    ? ("Imported " + imported + " new image(s) from Downloads/SlateTVIcons/")
                                    : "Downloads folder is up to date — no new images found",
                            Toast.LENGTH_LONG).show();
                } else if (imported > 0) {
                    Toast.makeText(this,
                            "Auto-imported " + imported + " image(s) from Downloads/SlateTVIcons/",
                            Toast.LENGTH_LONG).show();
                }
            });
        }).start();
    }

    private void renderGrid() {
        grid.removeAllViews();
        String typeFilter = "all".equals(selectedFilter) ? null : selectedFilter;
        List<AppStore.CustomAsset> assets = store.getCustomAssets(typeFilter);

        int allCount = store.getCustomAssetCount();
        int bannerCount = store.getCustomAssets(AppStore.TYPE_BANNER).size();
        int iconCount = store.getCustomAssets(AppStore.TYPE_ICON).size();
        subtitle.setText(allCount + " total  •  " + bannerCount + " banner(s)  •  " + iconCount + " icon(s)  •  Exact names preserved");

        if (assets.isEmpty()) {
            emptyView.setVisibility(View.VISIBLE);
            return;
        }
        emptyView.setVisibility(View.GONE);

        int cols = 4;
        int gap = UiHelpers.dp(this, 12);
        int usable = screenWidthPx - UiHelpers.dp(this, 78) - gap * (cols - 1);
        int cardW = Math.max(UiHelpers.dp(this, 140), usable / cols);
        int imgH = cardW * 9 / 16;

        for (int i = 0; i < assets.size(); i++) {
            AppStore.CustomAsset asset = assets.get(i);
            boolean isBanner = AppStore.TYPE_BANNER.equals(asset.type);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.card_bg);
            card.setPadding(UiHelpers.dp(this, 10), UiHelpers.dp(this, 10),
                    UiHelpers.dp(this, 10), UiHelpers.dp(this, 10));
            card.setFocusable(true);
            card.setClickable(true);
            card.setGravity(Gravity.CENTER_HORIZONTAL);
            UiHelpers.attachFocusScale(card, 1.045f);

            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.FIT_CENTER);
            File f = store.getCustomFile(asset.type, asset.id);
            if (f.exists()) {
                Bitmap bmp = BitmapFactory.decodeFile(f.getAbsolutePath());
                if (bmp != null) img.setImageBitmap(bmp);
            }
            card.addView(img, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, imgH));

            TextView tvName = new TextView(this);
            tvName.setText(asset.displayName);
            tvName.setTextColor(getColor(R.color.text_primary));
            tvName.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            tvName.setTypeface(Typeface.DEFAULT_BOLD);
            tvName.setSingleLine(true);
            tvName.setEllipsize(TextUtils.TruncateAt.END);
            tvName.setGravity(Gravity.CENTER);
            tvName.setPadding(0, UiHelpers.dp(this, 6), 0, 0);
            card.addView(tvName);

            TextView tvBadge = new TextView(this);
            tvBadge.setText((isBanner ? "BANNER  •  " : "ICON  •  ") + asset.fileName);
            tvBadge.setTextColor(Color.parseColor(isBanner ? "#A78BFA" : "#2DD4BF"));
            tvBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            tvBadge.setSingleLine(true);
            tvBadge.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            tvBadge.setGravity(Gravity.CENTER);
            card.addView(tvBadge);

            card.setOnClickListener(v -> showAssetDialog(asset, f));

            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = cardW;
            glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            glp.rightMargin = (i % cols < cols - 1) ? gap : 0;
            glp.bottomMargin = gap;
            grid.addView(card, glp);
        }
    }

    private void showAssetDialog(AppStore.CustomAsset asset, File file) {
        boolean isBanner = AppStore.TYPE_BANNER.equals(asset.type);
        String sub = isBanner ? "banners" : "icons";

        LinearLayout pinnedTop = new LinearLayout(this);
        pinnedTop.setOrientation(LinearLayout.VERTICAL);
        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (file.exists()) {
            Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath());
            if (bmp != null) preview.setImageBitmap(bmp);
        }
        pinnedTop.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiHelpers.dp(this, 110)));

        String msg = "Name: " + asset.displayName
                + "\nType: " + (isBanner ? "Banner (16:9 · 640×360)" : "Icon (1:1 · 512×512)")
                + "\nFilename: " + asset.fileName
                + "\nDownloads folder: Downloads/SlateTVIcons/" + sub + "/" + asset.fileName
                + "\n\nUse \"Assign to App\" to pick which app should use this image.";

        List<UiHelpers.DialogButton> btns = new ArrayList<>();
        btns.add(new UiHelpers.DialogButton("Remove", false, () -> {
            store.deleteCustomAsset(asset);
            Toast.makeText(this, "Removed \"" + asset.displayName + "\" from app library", Toast.LENGTH_SHORT).show();
            renderGrid();
        }));
        btns.add(new UiHelpers.DialogButton("Assign to App...", false, () -> {
            Intent i = new Intent(this, AppPickerActivity.class);
            i.putExtra(AppPickerActivity.EXTRA_MODE, asset.type);
            startActivity(i);
        }));
        btns.add(new UiHelpers.DialogButton("Done", true, null));
        UiHelpers.showTvDialog(this, asset.displayName, msg, pinnedTop, null, btns);
    }
}
