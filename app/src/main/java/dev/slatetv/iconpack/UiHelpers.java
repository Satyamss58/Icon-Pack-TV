package dev.slatetv.iconpack;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/** Small shared UI, TV-safe scrollable dialog, and launcher-detection helpers. */
public final class UiHelpers {

    private UiHelpers() {}

    public static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    public static void attachFocusScale(View view, float scale) {
        view.setOnFocusChangeListener((v, hasFocus) -> {
            float target = hasFocus ? scale : 1.0f;
            v.animate().scaleX(target).scaleY(target).setDuration(110).start();
            v.setElevation(hasFocus ? dp(v.getContext(), 8) : 0);
        });
    }

    public static GradientDrawable roundRect(int fillColor, int strokeColor, float strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fillColor);
        gd.setCornerRadius(radiusPx);
        if (strokePx > 0) {
            gd.setStroke(Math.round(strokePx), strokeColor);
        }
        return gd;
    }

    public static GradientDrawable pill(String fillHex) {
        return roundRect(Color.parseColor(fillHex), 0, 0, 999f);
    }

    public static boolean isInstalled(Context ctx, String pkg) {
        try {
            ctx.getPackageManager().getPackageInfo(pkg, PackageManager.MATCH_DISABLED_COMPONENTS);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    public static List<String> detectLaunchers(Context ctx) {
        String[][] known = {
                {"com.spocky.projengmenu", "Projectivy Launcher"},
                {"me.efesser.flauncher", "FLauncher"},
                {"com.wolf.google.lm", "Wolf Launcher"},
                {"tv.dumbtv.home", "dumbtv home"},
                {"com.klevico.monet", "Monet"},
                {"com.teslacoilsw.launcher", "Nova Launcher"},
                {"org.adw.launcher", "ADW Launcher"},
        };
        List<String> found = new ArrayList<>();
        for (String[] pair : known) {
            if (isInstalled(ctx, pair[0])) found.add(pair[1]);
        }
        try {
            PackageManager pm = ctx.getPackageManager();
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo def = pm.resolveActivity(home, PackageManager.MATCH_DEFAULT_ONLY);
            if (def != null && def.activityInfo != null) {
                String pkg = def.activityInfo.packageName;
                if (!"android".equals(pkg)) {
                    String label = String.valueOf(def.loadLabel(pm));
                    String entry = label + " (active home)";
                    boolean dup = false;
                    for (String f : found) {
                        if (f.equalsIgnoreCase(label)) {
                            dup = true;
                            break;
                        }
                    }
                    if (!dup) found.add(entry);
                }
            }
        } catch (Exception ignored) {
        }
        return found;
    }

    public static boolean openPackage(Context ctx, String pkg) {
        PackageManager pm = ctx.getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(pkg);
        if (launch == null) launch = pm.getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ctx.startActivity(launch);
            return true;
        }
        return false;
    }

    /** Convert simple GitHub Release markdown into clean plain text for TV dialogs. */
    public static String formatReleaseNotes(String raw) {
        if (raw == null || raw.trim().isEmpty()) return "";
        String[] lines = raw.replace("\r\n", "\n").split("\n");
        StringBuilder out = new StringBuilder();
        for (String line : lines) {
            String s = line.trim();
            if (s.startsWith("### ")) s = s.substring(4);
            else if (s.startsWith("## ")) s = s.substring(3);
            else if (s.startsWith("# ")) s = s.substring(2);
            s = s.replace("**", "").replace("`", "");
            if (s.startsWith("- ")) s = "• " + s.substring(2);
            else if (s.startsWith("* ")) s = "• " + s.substring(2);
            if (out.length() > 0) out.append('\n');
            out.append(s);
        }
        return out.toString().trim();
    }

    /** ScrollView that clamps its maximum height so dialog headers & buttons never clip on TV. */
    private static final class MaxHeightScrollView extends ScrollView {
        private final int maxHeightPx;

        MaxHeightScrollView(Context ctx, int maxHeightPx) {
            super(ctx);
            this.maxHeightPx = maxHeightPx;
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int mode = MeasureSpec.getMode(heightMeasureSpec);
            int size = MeasureSpec.getSize(heightMeasureSpec);
            int capped = (mode == MeasureSpec.UNSPECIFIED || size > maxHeightPx)
                    ? maxHeightPx : size;
            super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(capped, MeasureSpec.AT_MOST));
        }
    }

    public static final class DialogButton {
        public final String label;
        public final Runnable onClick;
        public final boolean primary;

        public DialogButton(String label, boolean primary, Runnable onClick) {
            this.label = label;
            this.primary = primary;
            this.onClick = onClick;
        }
    }

    /**
     * Show a dark Android TV dialog with a pinned title header, bounded scrollable body,
     * and pinned bottom button bar that is guaranteed never to be pushed off-screen.
     */
    public static Dialog showTvDialog(Activity activity, String title, String message,
                                      View customHeader, View customBody,
                                      List<DialogButton> buttons) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;

        DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        int dialogW = Math.min(dp(activity, 580), Math.round(dm.widthPixels * 0.80f));
        int maxBodyH = Math.min(dp(activity, 290), Math.round(dm.heightPixels * 0.50f));
        if (customHeader != null) {
            maxBodyH = Math.min(dp(activity, 230), Math.round(dm.heightPixels * 0.39f));
        }

        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundRect(Color.parseColor("#161B26"), Color.parseColor("#2D374B"),
                dp(activity, 1), dp(activity, 18)));
        card.setPadding(dp(activity, 24), dp(activity, 20), dp(activity, 24), dp(activity, 16));

        // Pinned Title
        TextView tvTitle = new TextView(activity);
        tvTitle.setText(title);
        tvTitle.setTextColor(Color.parseColor("#F1F5F9"));
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
        tvTitle.setTypeface(Typeface.DEFAULT_BOLD);
        tvTitle.setPadding(0, 0, 0, dp(activity, 12));
        card.addView(tvTitle);

        // Optional pinned header (e.g. preview image + ON/OFF Switch)
        if (customHeader != null) {
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.bottomMargin = dp(activity, 10);
            card.addView(customHeader, hlp);
        }

        // Subtle divider above scrollable content
        View divTop = new View(activity);
        divTop.setBackgroundColor(Color.parseColor("#252E40"));
        LinearLayout.LayoutParams dtlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1));
        dtlp.bottomMargin = dp(activity, 10);
        card.addView(divTop, dtlp);

        // Bounded scrollable middle body
        MaxHeightScrollView scroll = new MaxHeightScrollView(activity, maxBodyH);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setFocusable(true);
        scroll.setDescendantFocusability(ViewGroup.FOCUS_AFTER_DESCENDANTS);
        scroll.setPadding(0, 0, dp(activity, 6), 0);

        LinearLayout bodyWrap = new LinearLayout(activity);
        bodyWrap.setOrientation(LinearLayout.VERTICAL);

        if (message != null && !message.isEmpty()) {
            TextView tvMsg = new TextView(activity);
            tvMsg.setText(message);
            tvMsg.setTextColor(Color.parseColor("#CBD5E1"));
            tvMsg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tvMsg.setLineSpacing(dp(activity, 3), 1.0f);
            bodyWrap.addView(tvMsg);
        }
        if (customBody != null) {
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (message != null && !message.isEmpty()) blp.topMargin = dp(activity, 10);
            bodyWrap.addView(customBody, blp);
        }
        scroll.addView(bodyWrap, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Subtle divider above pinned buttons
        View divBot = new View(activity);
        divBot.setBackgroundColor(Color.parseColor("#252E40"));
        LinearLayout.LayoutParams dblp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 1));
        dblp.topMargin = dp(activity, 10);
        dblp.bottomMargin = dp(activity, 12);
        card.addView(divBot, dblp);

        // Pinned footer button row
        LinearLayout btnRow = new LinearLayout(activity);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);

        Button firstPrimary = null;
        for (int i = 0; i < buttons.size(); i++) {
            DialogButton spec = buttons.get(i);
            Button btn = new Button(activity);
            btn.setText(spec.label);
            btn.setAllCaps(false);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            btn.setTypeface(Typeface.DEFAULT_BOLD);
            btn.setFocusable(true);
            btn.setPadding(dp(activity, 18), dp(activity, 9), dp(activity, 18), dp(activity, 9));
            if (spec.primary) {
                btn.setTextColor(Color.parseColor("#0B111A"));
                btn.setBackgroundResource(R.drawable.btn_primary_bg);
                if (firstPrimary == null) firstPrimary = btn;
            } else {
                btn.setTextColor(Color.parseColor("#E2E8F0"));
                btn.setBackgroundResource(R.drawable.card_bg);
            }
            attachFocusScale(btn, 1.04f);
            btn.setOnClickListener(v -> {
                dialog.dismiss();
                if (spec.onClick != null) spec.onClick.run();
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i > 0) blp.leftMargin = dp(activity, 10);
            btnRow.addView(btn, blp);
        }
        card.addView(btnRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(card, new ViewGroup.LayoutParams(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT));
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(dialogW, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
        dialog.show();
        if (firstPrimary != null) {
            firstPrimary.requestFocus();
        }
        return dialog;
    }

    public static Dialog showTvMessage(Activity activity, String title, String message,
                                       List<DialogButton> buttons) {
        return showTvDialog(activity, title, message, null, null, buttons);
    }
}
