package dev.slatetv.iconpack.pack;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Lightweight redirect activity for the hidden Icon Pack APK.
 * Contains no LAUNCHER or LEANBACK_LAUNCHER intent filter so it never clutters
 * the TV Home screen or app drawer. If a launcher opens this theme directly,
 * it forwards to the Slate TV Icons Manager app (dev.slatetv.iconpack).
 */
public class PackInfoActivity extends Activity {

    private static final String MANAGER_PKG = "dev.slatetv.iconpack";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        PackageManager pm = getPackageManager();
        Intent launch = pm.getLeanbackLaunchIntentForPackage(MANAGER_PKG);
        if (launch == null) {
            launch = pm.getLaunchIntentForPackage(MANAGER_PKG);
        }
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Toast.makeText(this,
                    "Slate TV Icons Pack v" + BuildConfig.VERSION_NAME
                            + " installed. Install Slate TV Icons Manager to customize icons.",
                    Toast.LENGTH_LONG).show();
        }
        finish();
    }
}
