package com.litetv.launcher;

import android.content.Context;
import android.content.Intent;
import android.provider.Settings;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

// XGIMI projectors on Android TV (built for the Horizon S Pro). The stock launcher stays installed,
// so uninstalling Lite TV brings it straight back.
final class Device {

    static final List<String> CATEGORIES = Arrays.asList(Intent.CATEGORY_LEANBACK_LAUNCHER);

    static final Set<String> EXCLUDED = new LinkedHashSet<>(Arrays.asList(
            "com.android.tv.settings", "com.xgimi.misckey"));
    static final String DEFAULT_ORDER = "com.google.android.youtube.tv,in.startv.hotstar,"
            + "com.amazon.amazonvideo.livingroom,com.disney.disneyplus,com.sonyliv,com.graymatrix.did,"
            + "com.apple.atve.androidtv.appletv,com.spotify.tv.android,com.surfshark.vpnclient.android";
    // Preinstalled extras; still one click away under "Hidden apps".
    static final String DEFAULT_HIDDEN = "com.google.android.play.games,com.google.android.videos,"
            + "com.google.android.youtube.tvmusic,com.ted.android.tv,com.xgimi.doubanfm";

    private static final String XGIMI_INPUTS = "com.xgimi.misckey";

    private Device() {}

    static Intent settings(Context context) {
        return new Intent(Settings.ACTION_SETTINGS);
    }

    // Both XGIMI and the stock launcher answer VIEW_INPUTS, which would show a chooser every time.
    static Intent inputs(Context context) {
        Intent xgimi = new Intent().setClassName(XGIMI_INPUTS, XGIMI_INPUTS + ".MainActivity");
        if (xgimi.resolveActivity(context.getPackageManager()) != null) return xgimi;
        return new Intent("com.android.tv.action.VIEW_INPUTS");
    }
}
