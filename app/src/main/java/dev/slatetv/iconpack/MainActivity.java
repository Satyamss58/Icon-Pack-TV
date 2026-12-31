package dev.slatetv.iconpack;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Slate TV Icon Pack startup panel — faithful to user's hand-sketched 4-screen spec:
 *
 *   Header: Logo + Slate TV Icons                                 [⚙ Settings]
 *   [1] APPLY BASIC PACK
 *         [ BANNER (16:9) ]         [ ICON (1:1) ]
 *   [2] SELECT ICON FOR INDIVIDUAL APP
 *         [ BANNER (16:9) ]         [ ICON (1:1) ]
 *   [3] UPLOAD SPECIFIC ICON / BANNER  (opens QR + Local Wi-Fi phone uploader)
 */
public class MainActivity extends Activity {

    private AppStore store;
    private BackupManager backupManager;
    private TextView statsSubtitle;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new AppStore(this);
        backupManager = new BackupManager(this, store);
        setContentView(buildRootView());
        scanLeftoversAsync();
    }

    private void scanLeftoversAsync() {
        new Thread(() -> {
            int imported = store.importLeftoverAssetsFromDownloads();
            int backups = (store.getCustomAssetCount() == 0 && store.getTotalOverrideCount() == 0)
                    ? backupManager.listBackupsInDownloads().size()
                    : 0;
            if (imported > 0 || backups > 0) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (statsSubtitle != null) updateStats();
                    if (imported > 0) {
                        Toast.makeText(this,
                                "Found & imported " + imported + " custom image(s) from Downloads/SlateTVIcons/",
                                Toast.LENGTH_LONG).show();
                    } else if (backups > 0) {
                        Toast.makeText(this,
                                "Found backup ZIP in Downloads/ — open Settings → Restore to reload it",
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (statsSubtitle != null) updateStats();
    }

    private void updateStats() {
        statsSubtitle.setText("v" + BuildConfig.VERSION_NAME
                + "  •  " + store.getBuiltinItems().size() + " built-in"
                + "  •  " + store.getCustomAssetCount() + " custom"
                + "  •  " + store.getTotalOverrideCount() + " assigned");
    }

    private View buildRootView() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.brand_bg));
        int padH = UiHelpers.dp(this, 44);
        int padV = UiHelpers.dp(this, 24);
        root.setPadding(padH, padV, padH, UiHelpers.dp(this, 20));

        // ── Top Header + Crisp Settings Gear Icon ──
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, UiHelpers.dp(this, 18));

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 46), UiHelpers.dp(this, 46));
        logoLp.rightMargin = UiHelpers.dp(this, 14);
        header.addView(logo, logoLp);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(getString(R.string.app_name));
        title.setTextColor(getColor(R.color.text_primary));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 23);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titleBox.addView(title);

        statsSubtitle = new TextView(this);
        statsSubtitle.setTextColor(getColor(R.color.text_muted));
        statsSubtitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        statsSubtitle.setPadding(0, UiHelpers.dp(this, 2), 0, 0);
        updateStats();
        titleBox.addView(statsSubtitle);
        header.addView(titleBox, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Crisp Settings gear icon (top-right corner per sketch)
        ImageView settingsBtn = new ImageView(this);
        settingsBtn.setImageResource(R.drawable.ic_settings);
        settingsBtn.setBackgroundResource(R.drawable.card_bg);
        settingsBtn.setPadding(UiHelpers.dp(this, 11), UiHelpers.dp(this, 11),
                UiHelpers.dp(this, 11), UiHelpers.dp(this, 11));
        settingsBtn.setFocusable(true);
        settingsBtn.setClickable(true);
        settingsBtn.setContentDescription("Settings");
        UiHelpers.attachFocusScale(settingsBtn, 1.08f);
        settingsBtn.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        header.addView(settingsBtn, new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 48), UiHelpers.dp(this, 48)));

        root.addView(header);

        // ── Scrollable Startup Panel Content ──
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(body, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Section 1: APPLY BASIC PACK
        body.addView(sectionHeader("1", "APPLY BASIC PACK",
                "Single unified pack — 16:9 Banners default in appfilter.xml (plus 1:1 Icons bundled)"));

        LinearLayout row1 = twoColRow();
        View firstBtn = optionCard(
                "BANNER",
                "16:9 Transparent Banners  •  " + store.getBuiltinItems().size() + " apps",
                "#818CF8",
                R.drawable.ic_banner_wide,
                v -> openBasicPack(AppStore.TYPE_BANNER)
        );
        View iconBasicBtn = optionCard(
                "ICON",
                "1:1 Transparent Icons  •  " + store.getBuiltinItems().size() + " apps",
                "#38BDF8",
                R.drawable.ic_grid_square,
                v -> openBasicPack(AppStore.TYPE_ICON)
        );
        addTwoColChildren(row1, firstBtn, iconBasicBtn);
        body.addView(row1);

        // Section 2: SELECT ICON FOR INDIVIDUAL APP
        LinearLayout sec2 = sectionHeader("2", "SELECT ICON FOR INDIVIDUAL APP",
                "Swap any app's Banner or Icon separately (e.g. put Spotify's icon on YouTube)");
        LinearLayout.LayoutParams s2lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        s2lp.topMargin = UiHelpers.dp(this, 20);
        body.addView(sec2, s2lp);

        LinearLayout row2 = twoColRow();
        addTwoColChildren(row2,
                optionCard(
                        "BANNER",
                        "Pick 16:9 banner for one installed app",
                        "#A78BFA",
                        R.drawable.ic_banner_wide,
                        v -> openAppPicker(AppStore.TYPE_BANNER)
                ),
                optionCard(
                        "ICON",
                        "Pick 1:1 icon for one installed app",
                        "#2DD4BF",
                        R.drawable.ic_grid_square,
                        v -> openAppPicker(AppStore.TYPE_ICON)
                )
        );
        body.addView(row2);

        // Section 3: UPLOAD SPECIFIC ICON / BANNER
        LinearLayout uploadCard = new LinearLayout(this);
        uploadCard.setOrientation(LinearLayout.HORIZONTAL);
        uploadCard.setGravity(Gravity.CENTER_VERTICAL);
        uploadCard.setBackgroundResource(R.drawable.card_bg);
        uploadCard.setPadding(UiHelpers.dp(this, 20), UiHelpers.dp(this, 18),
                UiHelpers.dp(this, 20), UiHelpers.dp(this, 18));
        uploadCard.setFocusable(true);
        uploadCard.setClickable(true);
        UiHelpers.attachFocusScale(uploadCard, 1.02f);
        uploadCard.setOnClickListener(v -> UploadQrDialog.show(
                this, store, backupManager, store.getLastBasicType(), "", "", false,
                new UploadQrDialog.Listener() {
                    @Override
                    public void onAssetUploaded(AppStore.CustomAsset asset, String targetPkg) {
                        updateStats();
                    }

                    @Override
                    public void onBackupRestored(BackupManager.RestoreResult result) {
                        updateStats();
                    }
                }
        ));

        TextView badge3 = numberBadge("3", "#F43F5E");
        LinearLayout.LayoutParams b3lp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 30), UiHelpers.dp(this, 30));
        b3lp.rightMargin = UiHelpers.dp(this, 14);
        uploadCard.addView(badge3, b3lp);

        ImageView upIcon = new ImageView(this);
        upIcon.setImageResource(R.drawable.ic_qr_upload);
        LinearLayout.LayoutParams uilp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 34), UiHelpers.dp(this, 34));
        uilp.rightMargin = UiHelpers.dp(this, 16);
        uploadCard.addView(upIcon, uilp);

        LinearLayout upText = new LinearLayout(this);
        upText.setOrientation(LinearLayout.VERTICAL);
        TextView upTitle = new TextView(this);
        upTitle.setText("UPLOAD SPECIFIC ICON / BANNER");
        upTitle.setTextColor(getColor(R.color.text_primary));
        upTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        upTitle.setTypeface(Typeface.DEFAULT_BOLD);
        upText.addView(upTitle);

        TextView upSub = new TextView(this);
        upSub.setText("Open QR code & local Wi-Fi link to upload any custom image straight from your phone");
        upSub.setTextColor(getColor(R.color.text_muted));
        upSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        upSub.setPadding(0, UiHelpers.dp(this, 2), 0, 0);
        upText.addView(upSub);
        uploadCard.addView(upText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView upArrow = new TextView(this);
        upArrow.setText("QR  ›");
        upArrow.setTextColor(Color.parseColor("#38BDF8"));
        upArrow.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        upArrow.setTypeface(Typeface.DEFAULT_BOLD);
        uploadCard.addView(upArrow);

        LinearLayout.LayoutParams uclp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        uclp.topMargin = UiHelpers.dp(this, 20);
        body.addView(uploadCard, uclp);

        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        firstBtn.requestFocus();
        return root;
    }

    private LinearLayout sectionHeader(String num, String title, String subtitle) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.HORIZONTAL);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(0, 0, 0, UiHelpers.dp(this, 10));

        TextView badge = numberBadge(num, "#38BDF8");
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 28), UiHelpers.dp(this, 28));
        blp.rightMargin = UiHelpers.dp(this, 12);
        box.addView(badge, blp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tvTitle = new TextView(this);
        tvTitle.setText(title);
        tvTitle.setTextColor(getColor(R.color.text_primary));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(getColor(R.color.text_muted));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        textCol.addView(tvSub);

        box.addView(textCol);
        return box;
    }

    private TextView numberBadge(String num, String hex) {
        TextView b = new TextView(this);
        b.setText(num);
        b.setGravity(Gravity.CENTER);
        b.setTextColor(Color.parseColor("#0B111A"));
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackground(UiHelpers.pill(hex));
        return b;
    }

    private LinearLayout twoColRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private void addTwoColChildren(LinearLayout row, View left, View right) {
        int gap = UiHelpers.dp(this, 14);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = gap / 2;
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.leftMargin = gap / 2;
        row.addView(left, lp1);
        row.addView(right, lp2);
    }

    private View optionCard(String label, String subtitle, String accentHex,
                            int iconRes, View.OnClickListener onClick) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(R.drawable.card_bg);
        card.setPadding(UiHelpers.dp(this, 20), UiHelpers.dp(this, 20),
                UiHelpers.dp(this, 20), UiHelpers.dp(this, 20));
        card.setFocusable(true);
        card.setClickable(true);
        UiHelpers.attachFocusScale(card, 1.03f);
        card.setOnClickListener(onClick);

        View accentBar = new View(this);
        accentBar.setBackground(UiHelpers.pill(accentHex));
        LinearLayout.LayoutParams ablp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 5), UiHelpers.dp(this, 42));
        ablp.rightMargin = UiHelpers.dp(this, 16);
        card.addView(accentBar, ablp);

        ImageView icon = new ImageView(this);
        icon.setImageResource(iconRes);
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                UiHelpers.dp(this, 36), UiHelpers.dp(this, 36));
        ilp.rightMargin = UiHelpers.dp(this, 16);
        card.addView(icon, ilp);

        LinearLayout textCol = new LinearLayout(this);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tvTitle = new TextView(this);
        tvTitle.setText(label);
        tvTitle.setTextColor(getColor(R.color.text_primary));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        textCol.addView(tvTitle);

        TextView tvSub = new TextView(this);
        tvSub.setText(subtitle);
        tvSub.setTextColor(getColor(R.color.text_muted));
        tvSub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tvSub.setPadding(0, UiHelpers.dp(this, 2), 0, 0);
        textCol.addView(tvSub);

        card.addView(textCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return card;
    }

    private void openBasicPack(String mode) {
        Intent i = new Intent(this, BasicPackActivity.class);
        i.putExtra(BasicPackActivity.EXTRA_MODE, mode);
        startActivity(i);
    }

    private void openAppPicker(String mode) {
        Intent i = new Intent(this, AppPickerActivity.class);
        i.putExtra(AppPickerActivity.EXTRA_MODE, mode);
        startActivity(i);
    }
}
