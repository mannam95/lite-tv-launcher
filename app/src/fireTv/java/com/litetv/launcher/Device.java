package com.litetv.launcher;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// Amazon Fire TV (Fire OS 7/8). Some Fire TV apps, like Silk, only declare the phone launcher category.
final class Device {

    static final List<String> CATEGORIES = Arrays.asList(
            Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER);

    // Amazon system screens that expose a launcher entry but aren't apps; all reachable from Settings.
    static final Set<String> EXCLUDED = new LinkedHashSet<>(Arrays.asList(
            "com.amazon.tv.launcher", "com.amazon.tv.settings.v2", "com.amazon.ftv.profilepicker",
            "com.amazon.ftv.screensaver", "com.amazon.hedwig", "com.amazon.ssm", "com.amazon.tahoe",
            "com.amazon.firetv.troubleshooting", "com.amazon.whasettings"));
    static final String DEFAULT_ORDER = "com.surfshark.vpnclient.android,com.amazon.firetv.youtube,com.netflix.ninja,"
            + "in.startv.hotstar,com.amazon.firebat,com.zee5.amazon,com.suntv.sunnxt,"
            + "com.onemainstream.sonyliv.android,ahaflix.tv,com.amazon.cloud9,com.esaba.downloader";
    static final String DEFAULT_HIDDEN = "";

    private Device() {}

    // The standard settings intent bounces through Amazon's home screen first, which HomeGuardService then covers.
    static Intent settings(Context context) {
        Intent amazon = new Intent().setClassName("com.amazon.tv.launcher", "com.amazon.tv.launcher.ui.MainSettingsActivity");
        if (amazon.resolveActivity(context.getPackageManager()) != null) return amazon;
        return new Intent(Settings.ACTION_SETTINGS);
    }

    // Fire TV has no input picker.
    static Intent inputs(Context context) {
        return null;
    }
}
