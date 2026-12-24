package com.litetv.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;

// Fire OS always sends the Home button to Amazon's home screen, so cover it with ours the moment it appears.
// Amazon's Settings menu lives in the same package under a different activity, so match the class, not the package.
public class HomeGuardService extends AccessibilityService {

    private static final String AMAZON_HOME = "com.amazon.tv.launcher.ui.HomeActivity";

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence cls = event.getClassName();
        if (cls == null || !cls.toString().startsWith(AMAZON_HOME)) return;
        startActivity(new Intent(this, HomeActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override
    public void onInterrupt() {
    }
}
