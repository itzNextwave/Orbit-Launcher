package de.kachelhome.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.ViewConfiguration;
import android.view.accessibility.AccessibilityEvent;

/**
 * Kurzer Druck auf Home: Orbit. Langer Druck: Google TV.
 *
 * Laeuft in einem eigenen Prozess, damit ein Absturz oder Haenger der Oberflaeche den Dienst
 * nicht mitreisst. Meldet sich Orbit nach einem kurzen Druck nicht, oeffnet er Google TV.
 */
public class HomeKeyService extends AccessibilityService {

    /** Von Orbit gesendet, sobald die Startseite wirklich laeuft. */
    static final String SHOWN = "de.kachelhome.launcher.SHOWN";
    /** Von Orbit gesendet, um die Uebernahme abzuschalten. */
    static final String TURN_OFF = "de.kachelhome.launcher.HOME_OFF";

    private static final String GOOGLE_TV = "com.google.android.apps.tv.launcherx";
    private static final long ANSWER_MS = 2500; // auch fuer einen Kaltstart genug

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable fallback = this::openGoogleTv;
    private boolean listening;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            handler.removeCallbacks(fallback);
            if (TURN_OFF.equals(intent.getAction())) {
                disableSelf(); // nimmt nur den eigenen Dienst aus der Liste
            }
        }
    };

    @Override
    protected void onServiceConnected() {
        IntentFilter filter = new IntentFilter(SHOWN);
        filter.addAction(TURN_OFF);
        registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        listening = true;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(fallback);
        if (listening) {
            unregisterReceiver(receiver);
            listening = false;
        }
        super.onDestroy();
    }

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_HOME) {
            return false;
        }
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            handler.removeCallbacks(fallback);
            long held = event.getEventTime() - event.getDownTime();
            if (held >= ViewConfiguration.getLongPressTimeout()) {
                openGoogleTv();
            } else {
                openOrbit();
            }
        }
        return true;
    }

    private void openOrbit() {
        try {
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            handler.postDelayed(fallback, ANSWER_MS);
        } catch (RuntimeException e) {
            openGoogleTv();
        }
    }

    private void openGoogleTv() {
        try {
            startActivity(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME)
                    .setPackage(GOOGLE_TV)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            performGlobalAction(GLOBAL_ACTION_HOME);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
    }

    @Override
    public void onInterrupt() {
    }
}
