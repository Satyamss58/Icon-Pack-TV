package dev.slatetv.iconpack;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Screen 3 dialog: Displays a real scannable QR code + local Wi-Fi URL + PIN
 * so a phone on the same Wi-Fi can upload a custom icon/banner (or restore a backup ZIP).
 */
public final class UploadQrDialog {

    public interface Listener {
        void onAssetUploaded(AppStore.CustomAsset asset, String targetPkg);
        void onBackupRestored(BackupManager.RestoreResult result);
    }

    private UploadQrDialog() {}

    public static void show(Activity activity, AppStore store, BackupManager backupManager,
                            String defaultMode, String targetPkg, String targetAppName,
                            boolean restoreFocus, Listener listener) {
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        final TextView[] liveStatusRef = new TextView[1];
        final LocalUploadServer server = new LocalUploadServer(
                activity, store, backupManager, defaultMode, targetPkg, targetAppName,
                new LocalUploadServer.Callback() {
                    @Override
                    public void onImageUploaded(AppStore.CustomAsset asset, String pkg) {
                        String sub = AppStore.TYPE_BANNER.equals(asset.type) ? "banners" : "icons";
                        if (liveStatusRef[0] != null) {
                            liveStatusRef[0].setText("✓  Saved \"" + asset.fileName + "\" → Downloads/SlateTVIcons/" + sub + "/");
                            liveStatusRef[0].setTextColor(Color.parseColor("#38BDF8"));
                        }
                        Toast.makeText(activity, "Saved \"" + asset.fileName + "\" to " + sub + "!", Toast.LENGTH_SHORT).show();
                        if (listener != null) listener.onAssetUploaded(asset, pkg);
                    }

                    @Override
                    public void onBackupRestored(BackupManager.RestoreResult result) {
                        if (liveStatusRef[0] != null) {
                            liveStatusRef[0].setText((result.ok ? "✓  " : "✕  ") + result.message);
                            liveStatusRef[0].setTextColor(Color.parseColor(result.ok ? "#38BDF8" : "#F87171"));
                        }
                        if (listener != null) listener.onBackupRestored(result);
                    }
                }
        );

        String url;
        String displayAddr;
        String errMsg = null;
        try {
            server.start();
            url = server.getUploadUrl();
            displayAddr = server.getDisplayAddress();
        } catch (Exception e) {
            url = null;
            displayAddr = "Server unavailable";
            errMsg = e.getMessage();
        }

        int p24 = UiHelpers.dp(activity, 24);
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiHelpers.roundRect(
                Color.parseColor("#141821"), Color.parseColor("#2A3244"),
                UiHelpers.dp(activity, 1.5f > 0 ? 1 : 1), UiHelpers.dp(activity, 18)));
        card.setPadding(p24, p24, p24, UiHelpers.dp(activity, 18));

        // Title bar
        TextView title = new TextView(activity);
        if (restoreFocus) {
            title.setText("Restore Backup from Phone");
        } else if (targetAppName != null && !targetAppName.isEmpty()) {
            title.setText("Upload Custom " + (AppStore.TYPE_BANNER.equals(defaultMode) ? "Banner" : "Icon")
                    + " — " + targetAppName);
        } else {
            title.setText("Upload Specific Icon / Banner");
        }
        title.setTextColor(Color.parseColor("#F1F5F9"));
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(title);

        // Body row: QR left + Instructions/URL right
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = UiHelpers.dp(activity, 18);
        card.addView(row, rowLp);

        // Left: QR Box
        LinearLayout qrBox = new LinearLayout(activity);
        qrBox.setOrientation(LinearLayout.VERTICAL);
        qrBox.setGravity(Gravity.CENTER);
        qrBox.setBackground(UiHelpers.roundRect(Color.WHITE, 0, 0, UiHelpers.dp(activity, 14)));
        qrBox.setPadding(UiHelpers.dp(activity, 10), UiHelpers.dp(activity, 10),
                UiHelpers.dp(activity, 10), UiHelpers.dp(activity, 10));

        ImageView qrImg = new ImageView(activity);
        int qrSize = UiHelpers.dp(activity, 196);
        if (url != null) {
            Bitmap bmp = QrCodeGenerator.renderBitmap(url, qrSize);
            qrImg.setImageBitmap(bmp);
            qrImg.setScaleType(ImageView.ScaleType.FIT_CENTER);
        }
        qrBox.addView(qrImg, new LinearLayout.LayoutParams(qrSize, qrSize));
        row.addView(qrBox);

        // Right: Web address, PIN, instructions, live status
        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(
                UiHelpers.dp(activity, 320), ViewGroup.LayoutParams.WRAP_CONTENT);
        infoLp.leftMargin = UiHelpers.dp(activity, 24);
        row.addView(info, infoLp);

        TextView step1 = new TextView(activity);
        step1.setText("1. Scan the QR code with your phone\n2. Or open this address on the same Wi-Fi:");
        step1.setTextColor(Color.parseColor("#CBD5E1"));
        step1.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        step1.setLineSpacing(UiHelpers.dp(activity, 3), 1.0f);
        info.addView(step1);

        TextView addrView = new TextView(activity);
        addrView.setText(displayAddr);
        addrView.setTextColor(Color.parseColor("#38BDF8"));
        addrView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
        addrView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        addrView.setBackground(UiHelpers.roundRect(
                Color.parseColor("#0F141D"), Color.parseColor("#2A3244"), 1, UiHelpers.dp(activity, 10)));
        addrView.setPadding(UiHelpers.dp(activity, 12), UiHelpers.dp(activity, 8),
                UiHelpers.dp(activity, 12), UiHelpers.dp(activity, 8));
        LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addrLp.topMargin = UiHelpers.dp(activity, 10);
        info.addView(addrView, addrLp);

        TextView pinView = new TextView(activity);
        pinView.setText("PIN:  " + server.getPin() + "   (auto-filled when scanning QR)");
        pinView.setTextColor(Color.parseColor("#94A3B8"));
        pinView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        pinView.setPadding(0, UiHelpers.dp(activity, 8), 0, 0);
        info.addView(pinView);

        TextView tip = new TextView(activity);
        tip.setText(restoreFocus
                ? "On the phone page, tap 'Restore Backup ZIP' and pick your saved slate-tv-backup file."
                : "Select any PNG, JPG, or WebP on your phone and tap Upload. Files save to Downloads/SlateTVIcons/.");
        tip.setTextColor(Color.parseColor("#8B95A8"));
        tip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tip.setLineSpacing(UiHelpers.dp(activity, 2), 1.0f);
        tip.setPadding(0, UiHelpers.dp(activity, 12), 0, 0);
        info.addView(tip);

        final TextView liveStatus = new TextView(activity);
        liveStatusRef[0] = liveStatus;
        liveStatus.setText(errMsg != null ? ("Error: " + errMsg) : "●  Waiting for phone connection...");
        liveStatus.setTextColor(errMsg != null ? Color.parseColor("#F87171") : Color.parseColor("#4ADE80"));
        liveStatus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        liveStatus.setTypeface(Typeface.DEFAULT_BOLD);
        liveStatus.setPadding(0, UiHelpers.dp(activity, 14), 0, 0);
        info.addView(liveStatus);

        // Close button
        LinearLayout footer = new LinearLayout(activity);
        footer.setGravity(Gravity.END);
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        flp.topMargin = UiHelpers.dp(activity, 18);

        Button closeBtn = new Button(activity);
        closeBtn.setText("Done");
        closeBtn.setAllCaps(false);
        closeBtn.setTextColor(Color.parseColor("#0B111A"));
        closeBtn.setTypeface(Typeface.DEFAULT_BOLD);
        closeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        closeBtn.setBackgroundResource(R.drawable.btn_primary_bg);
        closeBtn.setPadding(UiHelpers.dp(activity, 28), UiHelpers.dp(activity, 10),
                UiHelpers.dp(activity, 28), UiHelpers.dp(activity, 10));
        closeBtn.setFocusable(true);
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        footer.addView(closeBtn);
        card.addView(footer, flp);

        // Wire live feedback before showing
        // (LocalUploadServer uses constructor callback; toast & status update via wrapper below)
        dialog.setOnDismissListener(d -> server.stop());
        dialog.setContentView(card);
        dialog.show();
        closeBtn.requestFocus();

        if (errMsg != null) {
            Toast.makeText(activity, "Could not start local upload server: " + errMsg, Toast.LENGTH_LONG).show();
        }
    }
}
