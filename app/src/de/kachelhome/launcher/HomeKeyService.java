package de.kachelhome.launcher;

import android.accessibilityservice.AccessibilityService;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;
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

    /** Nach dem Neustart landet Android auf Google TV; Orbit oeffnet sich dann selbst. */
    private static final long BOOT_WINDOW_MS = 5 * 60 * 1000L; // Dienst startet kurz nach dem Hochfahren
    private static final long BOOT_DELAY_MS = 10_000;          // Google TV soll zuerst fertig sein
    private static final long BOOT_RETRY_MS = 20_000;          // zweiter Versuch, falls Orbit sich nicht meldet
    private static final long BOOT_ANSWER_MS = 8000;           // Kaltstart nach dem Hochfahren ist langsam
    private static final String TAG = "OrbitHome";

    private static boolean bootHandled; // pro Prozess nur einmal, damit ein Neustart des Dienstes nichts stoert

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable fallback = this::openGoogleTv;
    private boolean listening;
    private boolean shownSinceBoot;

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            handler.removeCallbacks(fallback);
            if (SHOWN.equals(intent.getAction())) {
                shownSinceBoot = true;
            }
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
        if (!bootHandled && SystemClock.elapsedRealtime() < BOOT_WINDOW_MS) {
            bootHandled = true;
            Log.i(TAG, "Neustart erkannt, Orbit oeffnet in " + BOOT_DELAY_MS / 1000 + " s");
            handler.postDelayed(this::openOrbitAfterBoot, BOOT_DELAY_MS);
        }
    }

    /** Oeffnet Orbit nach dem Hochfahren, ein zweites Mal nur, wenn es sich nicht gemeldet hat. */
    private void openOrbitAfterBoot() {
        if (shownSinceBoot) {
            return;
        }
        Log.i(TAG, "Oeffne Orbit nach dem Neustart");
        openOrbit(BOOT_ANSWER_MS);
        handler.postDelayed(() -> {
            if (!shownSinceBoot) {
                Log.i(TAG, "Orbit hat sich nicht gemeldet, zweiter Versuch");
                openOrbit(BOOT_ANSWER_MS);
            }
        }, BOOT_RETRY_MS);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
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
        openOrbit(ANSWER_MS);
    }

    private void openOrbit(long waitMs) {
        try {
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            handler.removeCallbacks(fallback);
            handler.postDelayed(fallback, waitMs);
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
