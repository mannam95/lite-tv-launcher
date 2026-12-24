package com.litetv.launcher;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// Google TV / Android TV (built for the TCL 32V4C).
final class Device {

    static final List<String> CATEGORIES = Arrays.asList(Intent.CATEGORY_LEANBACK_LAUNCHER);

    // Shown as header chips instead of grid tiles.
    static final Set<String> EXCLUDED = new LinkedHashSet<>(Arrays.asList(
            "com.android.tv.settings", "com.tcl.suspension"));
    static final String DEFAULT_ORDER = "com.google.android.youtube.tv,in.startv.hotstar,"
            + "ahaflix.tv,com.sonyliv,com.graymatrix.did,com.jio.media.stb.ondemand,"
            + "com.netflix.ninja,com.amazon.amazonvideo.livingroom,com.android.vending";
    static final String DEFAULT_HIDDEN = "com.google.android.videos";

    private Device() {}

    static Intent settings(Context context) {
        return new Intent(Settings.ACTION_SETTINGS);
    }

    // HDMI/source picker, or null if the TV has none.
    static Intent inputs(Context context) {
        Intent inputs = new Intent("com.android.tv.action.VIEW_INPUTS");
        if (inputs.resolveActivity(context.getPackageManager()) != null) return inputs;
        return context.getPackageManager().getLaunchIntentForPackage("com.tcl.suspension");
    }
}
