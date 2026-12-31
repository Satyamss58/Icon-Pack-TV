package dev.slatetv.iconpack;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/** Small shared UI and launcher-detection helpers for Slate TV Icon Pack v2.0.0. */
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
                {"tv.dumbtv.home", "dumbtv home"},
                {"com.klevico.monet", "Monet"},
                {"com.teslacoilsw.launcher", "Nova Launcher"},
                {"org.adw.launcher", "ADW Launcher"},
        };
        List<String> found = new ArrayList<>();
        for (String[] pair : known) {
            if (isInstalled(ctx, pair[0])) found.add(pair[1]);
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
}
