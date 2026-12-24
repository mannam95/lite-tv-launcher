package com.litetv.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.NetworkRequest;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class HomeActivity extends Activity {

    // Tile size limits; see gridLayout().
    private static final int MIN_TILE_W = 90;
    private static final int MAX_TILE_W = 260;
    private static final int GAP = 8;
    private static final int ACCENT = 0xFFFFB547;
    private static final int TEXT_DIM = 0xFF8A94A6;
    private static final int STATUS_ON = 0xFF4ADE80;
    private static final int STATUS_OFF = 0x998A94A6;
    private static final int STATUS_ALERT = 0xFFFF5A5F;

    // Device-specific defaults (excluded apps, first-run order and hidden set) live in each flavor's Device.java.

    private static final class App {
        String pkg;
        ComponentName component;
        CharSequence label;
        ActivityInfo info;
        boolean system;
    }

    private SharedPreferences prefs;
    private ScrollView scroll;
    private GridLayout grid;
    private final List<App> visible = new ArrayList<>();
    private final List<App> hidden = new ArrayList<>();
    private boolean dirty = true;
    private String focusPkg;
    private ImageView netIcon;
    private TextView netLabel;
    private ImageView vpnIcon;
    private TextView vpnLabel;

    // Every network the app can see, VPNs included. Callbacks run on the main thread.
    private final Map<Network, NetworkCapabilities> networks = new HashMap<>();
    private final ConnectivityManager.NetworkCallback networkCallback = new ConnectivityManager.NetworkCallback() {
        @Override
        public void onCapabilitiesChanged(Network network, NetworkCapabilities caps) {
            networks.put(network, caps);
            updateStatus();
        }

        @Override
        public void onLost(Network network) {
            networks.remove(network);
            updateStatus();
        }
    };

    private final BroadcastReceiver packageReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            dirty = true;
            if (hasWindowFocus()) refresh();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        setContentView(buildLayout());

        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addAction(Intent.ACTION_PACKAGE_REPLACED);
        filter.addDataScheme("package");
        registerReceiver(packageReceiver, filter);

        // The default request excludes VPNs; dropping NOT_VPN makes any VPN app's connection visible.
        updateStatus();
        NetworkRequest all = new NetworkRequest.Builder()
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build();
        getSystemService(ConnectivityManager.class)
                .registerNetworkCallback(all, networkCallback, new Handler(Looper.getMainLooper()));
    }

    @Override
    protected void onDestroy() {
        getSystemService(ConnectivityManager.class).unregisterNetworkCallback(networkCallback);
        unregisterReceiver(packageReceiver);
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (dirty) refresh();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        // Home pressed while already home: jump back to the first app.
        scroll.smoothScrollTo(0, 0);
        if (grid.getChildCount() > 0) grid.getChildAt(0).findViewWithTag("card").requestFocus();
    }

    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        // Home screen has nowhere to go back to.
    }

    // Apps ship banners up to full HD; keep only a tile-sized copy so the originals can be freed.
    // Scales to cover the tile and crops the overflow, so logos never get stretched.
    private Drawable shrink(Drawable d, int w, int h) {
        Bitmap bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        int iw = d.getIntrinsicWidth();
        int ih = d.getIntrinsicHeight();
        if (iw > 0 && ih > 0) {
            float scale = Math.max((float) w / iw, (float) h / ih);
            int sw = Math.round(iw * scale);
            int sh = Math.round(ih * scale);
            int left = (w - sw) / 2;
            int top = (h - sh) / 2;
            d.setBounds(left, top, left + sw, top + sh);
        } else {
            d.setBounds(0, 0, w, h);
        }
        d.draw(new Canvas(bmp));
        return new BitmapDrawable(getResources(), bmp);
    }

    private int dp(float v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }

    private View buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(40), dp(28), dp(40), 0);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout clock = new LinearLayout(this);
        clock.setOrientation(LinearLayout.VERTICAL);
        Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL);
        TextClock time = new TextClock(this);
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("H:mm");
        time.setTextColor(Color.WHITE);
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 44);
        time.setTypeface(light);
        // Smaller and dimmer than the time, on the same baseline.
        TextClock seconds = new TextClock(this);
        seconds.setFormat12Hour(":ss");
        seconds.setFormat24Hour(":ss");
        seconds.setTextColor(TEXT_DIM);
        seconds.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        seconds.setTypeface(light);
        LinearLayout timeRow = new LinearLayout(this);
        timeRow.setOrientation(LinearLayout.HORIZONTAL);
        timeRow.addView(time);
        timeRow.addView(seconds);
        TextClock date = new TextClock(this);
        date.setFormat12Hour("EEEE, d MMMM");
        date.setFormat24Hour("EEEE, d MMMM");
        date.setTextColor(TEXT_DIM);
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        clock.addView(timeRow);
        clock.addView(date);
        header.addView(clock, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        netIcon = new ImageView(this);
        netLabel = new TextView(this);
        vpnIcon = new ImageView(this);
        vpnLabel = new TextView(this);
        header.addView(statusItem(netIcon, netLabel));
        header.addView(new View(this), new LinearLayout.LayoutParams(dp(20), 1));
        header.addView(statusItem(vpnIcon, vpnLabel));
        header.addView(new View(this), new LinearLayout.LayoutParams(dp(24), 1));

        Intent inputs = Device.inputs(this);
        if (inputs != null) {
            header.addView(chip("Inputs", v -> safeStart(inputs)));
            header.addView(new View(this), new LinearLayout.LayoutParams(dp(12), 1));
        }
        header.addView(chip("Settings", v -> safeStart(Device.settings(this))));
        root.addView(header);

        TextView title = new TextView(this);
        title.setText("APPS");
        title.setTextColor(TEXT_DIM);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        title.setLetterSpacing(0.15f);
        title.setPadding(0, dp(24), 0, dp(8));
        root.addView(title);

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(8), dp(10), dp(8), dp(24));
        scroll.setVerticalScrollBarEnabled(false);
        // Tile sizes depend on the space the grid gets, so rebuild whenever that changes.
        scroll.addOnLayoutChangeListener((v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
            if (r - l != oldR - oldL || b - t != oldB - oldT) v.post(this::refresh);
        });
        grid = new GridLayout(this);
        grid.setClipChildren(false);
        scroll.addView(grid);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.setClipChildren(false);
        return root;
    }

    // Not focusable: the remote skips straight from the grid to the chips.
    private View statusItem(ImageView icon, TextView label) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.HORIZONTAL);
        item.setGravity(Gravity.CENTER_VERTICAL);
        item.addView(icon, new LinearLayout.LayoutParams(dp(20), dp(20)));
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        label.setPadding(dp(6), 0, 0, 0);
        item.addView(label);
        return item;
    }

    private void setStatus(ImageView icon, TextView label, int drawable, String text, int color) {
        icon.setImageResource(drawable);
        icon.setImageTintList(ColorStateList.valueOf(color));
        label.setText(text);
        label.setTextColor(color);
    }

    // A VPN network also reports its underlying Wi-Fi on newer Android, so check VPN first.
    private void updateStatus() {
        boolean wifi = false, wired = false, vpn = false;
        for (NetworkCapabilities caps : networks.values()) {
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) vpn = true;
            else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) wifi = true;
            else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) wired = true;
        }
        if (wired) setStatus(netIcon, netLabel, R.drawable.ic_ethernet, "Wired", STATUS_ON);
        else if (wifi) setStatus(netIcon, netLabel, R.drawable.ic_wifi, "Wi-Fi", STATUS_ON);
        else setStatus(netIcon, netLabel, R.drawable.ic_wifi_off, "No Wi-Fi", STATUS_ALERT);
        setStatus(vpnIcon, vpnLabel, R.drawable.ic_vpn, vpn ? "VPN on" : "VPN off", vpn ? STATUS_ON : STATUS_OFF);
    }

    private TextView chip(String text, View.OnClickListener click) {
        TextView chip = new TextView(this);
        chip.setText(text);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        chip.setTextColor(Color.WHITE);
        chip.setPadding(dp(20), dp(9), dp(20), dp(9));
        chip.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(20));
        bg.setColor(0x22FFFFFF);
        chip.setBackground(bg);
        chip.setOnFocusChangeListener((v, focused) -> {
            bg.setColor(focused ? Color.WHITE : 0x22FFFFFF);
            chip.setTextColor(focused ? Color.BLACK : Color.WHITE);
        });
        chip.setOnClickListener(click);
        return chip;
    }

    private void safeStart(Intent intent) {
        if (intent == null) return;
        try {
            startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception e) {
            Toast.makeText(this, "Can't open that", Toast.LENGTH_SHORT).show();
        }
    }

    // ---- data -------------------------------------------------------------

    private List<String> csv(String key, String def) {
        String raw = prefs.getString(key, def);
        List<String> out = new ArrayList<>();
        for (String s : raw.split(",")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    private void saveCsv(String key, List<String> values) {
        prefs.edit().putString(key, String.join(",", values)).apply();
    }

    private void loadApps() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> found = new ArrayList<>();
        for (String category : Device.CATEGORIES) {
            found.addAll(pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(category), 0));
        }
        Map<String, App> byPkg = new HashMap<>();
        for (ResolveInfo ri : found) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || Device.EXCLUDED.contains(pkg) || byPkg.containsKey(pkg)) continue;
            App app = new App();
            app.pkg = pkg;
            app.component = new ComponentName(pkg, ri.activityInfo.name);
            app.label = ri.loadLabel(pm);
            app.info = ri.activityInfo;
            app.system = (ri.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0;
            byPkg.put(pkg, app);
        }

        List<String> order = csv("order", Device.DEFAULT_ORDER);
        Set<String> hiddenSet = new LinkedHashSet<>(csv("hidden", Device.DEFAULT_HIDDEN));
        List<App> ordered = new ArrayList<>();
        for (String pkg : order) if (byPkg.containsKey(pkg)) ordered.add(byPkg.remove(pkg));
        List<App> rest = new ArrayList<>(byPkg.values());
        rest.sort((a, b) -> a.label.toString().compareToIgnoreCase(b.label.toString()));
        ordered.addAll(rest);

        visible.clear();
        hidden.clear();
        for (App app : ordered) (hiddenSet.contains(app.pkg) ? hidden : visible).add(app);
    }

    private void saveOrder() {
        List<String> order = new ArrayList<>();
        for (App app : visible) order.add(app.pkg);
        for (App app : hidden) order.add(app.pkg);
        saveCsv("order", order);
    }

    // ---- grid -------------------------------------------------------------

    private void refresh() {
        if (scroll.getWidth() == 0) return; // the layout listener refreshes once sizes are known
        dirty = false;
        View focused = getCurrentFocus();
        if (focusPkg == null && focused != null && focused.getTag(R.id.pkg) != null) {
            focusPkg = (String) focused.getTag(R.id.pkg);
        }
        loadApps();
        int[] size = gridLayout(visible.size() + (hidden.isEmpty() ? 0 : 1));
        int cellW = size[1];
        int cellH = size[2];
        int w = size[3];
        int h = size[4];
        PackageManager pm = getPackageManager();
        grid.removeAllViews();
        grid.setColumnCount(size[0]);
        View toFocus = null;
        for (App app : visible) {
            Drawable banner = app.info.loadBanner(pm);
            Drawable art = banner != null ? shrink(banner, w, h) : null;
            Drawable icon = banner == null ? shrink(app.info.loadIcon(pm), h / 2, h / 2) : null;
            View cell = tile(app.label, art, icon, cellW, cellH, w, h, v -> launch(app), v -> {
                showMenu(app);
                return true;
            });
            View card = cell.findViewWithTag("card");
            card.setTag(R.id.pkg, app.pkg);
            if (app.pkg.equals(focusPkg)) toFocus = card;
            grid.addView(cell);
        }
        if (!hidden.isEmpty()) {
            grid.addView(tile("Hidden apps (" + hidden.size() + ")", null, null, cellW, cellH, w, h, v -> showHidden(), null));
        }
        focusPkg = null;
        if (toFocus == null && grid.getChildCount() > 0) toFocus = grid.getChildAt(0).findViewWithTag("card");
        if (toFocus != null) toFocus.requestFocus();
    }

    // Splits the whole grid area into equal cells (so rows and columns spread across all the free space)
    // and picks the column count with the largest tiles. Tiles flex between 16:9 (banner shape, so logos
    // are never cut at the sides) and 2:1, where only plain background is trimmed top and bottom. Below MIN_TILE_W the grid falls back to fixed 16:9 tiles and scrolls.
    // Returns {columns, cell width, cell height, tile width, tile height}.
    private int[] gridLayout(int count) {
        int n = Math.max(1, count);
        int availW = scroll.getWidth() - scroll.getPaddingLeft() - scroll.getPaddingRight();
        int availH = scroll.getHeight() - scroll.getPaddingTop() - scroll.getPaddingBottom();
        int gap = dp(GAP) * 2;
        TextView probe = nameView("Ag");
        probe.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int labelH = probe.getMeasuredHeight();
        int[] best = null;
        long bestArea = 0;
        for (int cols = 1; cols <= n; cols++) {
            int rows = (n + cols - 1) / cols;
            int cellW = availW / cols;
            int cellH = availH / rows;
            int w = Math.min(cellW - gap, dp(MAX_TILE_W));
            int h = cellH - gap - labelH;
            if (w * 9 < h * 16) h = w * 9 / 16;
            if (w > h * 2) w = h * 2;
            if (w < dp(MIN_TILE_W) || h <= 0) continue;
            if ((long) w * h > bestArea) {
                bestArea = (long) w * h;
                best = new int[]{cols, cellW, cellH, w, h};
            }
        }
        if (best == null) {
            int w = dp(MIN_TILE_W);
            int h = w * 9 / 16;
            best = new int[]{Math.max(1, availW / (w + gap)), w + gap, h + gap + labelH, w, h};
        }
        return best;
    }

    private TextView nameView(CharSequence label) {
        TextView name = new TextView(this);
        name.setText(label);
        name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        name.setTextColor(TEXT_DIM);
        name.setSingleLine(true);
        name.setGravity(Gravity.CENTER_HORIZONTAL);
        name.setPadding(0, dp(6), 0, 0);
        return name;
    }

    private View tile(CharSequence label, Drawable banner, Drawable icon, int cellW, int cellH, int w, int h,
                      View.OnClickListener click, View.OnLongClickListener longClick) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setClipChildren(false);
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = cellW;
        lp.height = cellH;
        cell.setLayoutParams(lp);

        FrameLayout card = new FrameLayout(this);
        card.setTag("card");
        card.setFocusable(true);
        card.setClickable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(10));
        bg.setColor(0xFF1E2A3A);
        card.setBackground(bg);
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), dp(10));
            }
        });
        card.setClipToOutline(true);
        card.setOutlineAmbientShadowColor(ACCENT);
        card.setOutlineSpotShadowColor(ACCENT);

        if (banner != null) {
            ImageView img = new ImageView(this);
            img.setScaleType(ImageView.ScaleType.CENTER_CROP);
            img.setImageDrawable(banner);
            card.addView(img, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else if (icon != null) {
            ImageView img = new ImageView(this);
            img.setImageDrawable(icon);
            card.addView(img, new FrameLayout.LayoutParams(h / 2, h / 2, Gravity.CENTER));
        } else {
            TextView t = new TextView(this);
            t.setText(label);
            t.setTextColor(Color.WHITE);
            t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            t.setGravity(Gravity.CENTER);
            card.addView(t, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }

        GradientDrawable ring = new GradientDrawable();
        ring.setCornerRadius(dp(10));
        ring.setStroke(dp(3), Color.WHITE);

        TextView name = nameView(label);

        card.setOnFocusChangeListener((v, focused) -> {
            float s = focused ? 1.08f : 1f;
            v.animate().scaleX(s).scaleY(s).setDuration(120).start();
            v.setElevation(focused ? dp(14) : 0);
            card.setForeground(focused ? ring : null);
            name.setTextColor(focused ? Color.WHITE : TEXT_DIM);
            if (focused) {
                int top = cell.getTop();
                int bottom = cell.getBottom();
                if (top < scroll.getScrollY() || bottom > scroll.getScrollY() + scroll.getHeight()) {
                    scroll.smoothScrollTo(0, Math.max(0, top - dp(10)));
                }
            }
        });
        card.setOnClickListener(click);
        if (longClick != null) card.setOnLongClickListener(longClick);

        cell.addView(card, new LinearLayout.LayoutParams(w, h));
        cell.addView(name, new LinearLayout.LayoutParams(w, ViewGroup.LayoutParams.WRAP_CONTENT));
        return cell;
    }

    private void launch(App app) {
        Intent intent = Intent.makeMainActivity(app.component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        safeStart(intent);
    }

    // ---- long-press menu --------------------------------------------------

    private void showMenu(App app) {
        int index = visible.indexOf(app);
        List<String> labels = new ArrayList<>();
        List<Runnable> actions = new ArrayList<>();
        if (index > 0) {
            labels.add("Move left");
            actions.add(() -> move(app, index - 1));
            labels.add("Move to start");
            actions.add(() -> move(app, 0));
        }
        if (index < visible.size() - 1) {
            labels.add("Move right");
            actions.add(() -> move(app, index + 1));
        }
        labels.add("Hide");
        actions.add(() -> setHidden(app, true));
        labels.add("App info (force stop, clear cache)");
        actions.add(() -> safeStart(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + app.pkg))));
        if (!app.system) {
            labels.add("Uninstall");
            actions.add(() -> safeStart(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + app.pkg))));
        }
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(labels.toArray(new CharSequence[0]), (d, which) -> actions.get(which).run())
                .show();
    }

    private void move(App app, int to) {
        visible.remove(app);
        visible.add(to, app);
        saveOrder();
        focusPkg = app.pkg;
        refresh();
    }

    private void setHidden(App app, boolean hide) {
        List<String> list = csv("hidden", Device.DEFAULT_HIDDEN);
        list.remove(app.pkg);
        if (hide) list.add(app.pkg);
        saveCsv("hidden", list);
        focusPkg = hide ? null : app.pkg;
        refresh();
    }

    private void showHidden() {
        CharSequence[] labels = new CharSequence[hidden.size()];
        for (int i = 0; i < hidden.size(); i++) labels[i] = hidden.get(i).label;
        List<App> snapshot = new ArrayList<>(hidden);
        new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Hidden apps")
                .setItems(labels, (d, which) -> {
                    App app = snapshot.get(which);
                    new AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                            .setTitle(app.label)
                            .setItems(new CharSequence[]{"Open", "Show on home"}, (d2, w) -> {
                                if (w == 0) launch(app);
                                else setHidden(app, false);
                            })
                            .show();
                })
                .show();
    }
}
