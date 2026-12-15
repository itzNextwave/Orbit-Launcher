package de.kachelhome.launcher;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Breite App-Kacheln: erste Reihe in einer Glasleiste. Oben links Profil und Uhr,
 * oben rechts das WLAN. Profil: Seitenmenue mit Google Home, Play Store und Einstellungen.
 * OK lange halten: Menue zum Verschieben, Umbenennen, Ausblenden und Loeschen. Plus-Kachel: Apps einblenden.
 */
public class MainActivity extends Activity {

    private static final String[] DEFAULT_APPS = {
            "com.apple.atve.androidtv.appletv",
            "com.netflix.ninja",
            "com.disney.disneyplus",
            "com.google.android.youtube.tv",
            "com.spotify.tv.android",
            "tv.twitch.android.app",
            "de.prosiebensat1digital.seventv",
            "com.boost.airplay.receiver",
    };

    private static final String STORE = "com.android.vending";
    private static final String OPEN_GOOGLE_HOME =
            "com.google.android.libraries.tv.smarthome.intent.action.OPEN_SMART_HOME";
    /** Diese stehen im Seitenmenue und nicht in den Kacheln. */
    private static final List<String> IN_SIDEBAR =
            Arrays.asList(STORE, "com.android.tv.settings");

    /** Diese lassen sich hier nie loeschen. */
    private static final List<String> PROTECTED = Arrays.asList(
            "com.spocky.projengmenu",
            "com.google.android.apps.tv.launcherx",
            "com.google.android.tvlauncher");

    /** Kein Paketname: die Kachel zum Verwalten steht immer am Ende. */
    private static final String ADD = "+";

    private static final int COLUMNS = 6;
    private static final int GAP_DP = 20;
    private static final int PAD_DP = 20;
    private static final int SIDE_DP = 38;
    private static final int DOCK_TOP_DP = 390;

    private Tiles tiles;
    private Profiles profiles;
    private Overlays overlays;
    private LinearLayout rows;
    private View profileRow;
    private ImageView wallpaper;
    private ImageView haze;                // weicher Hintergrund beim Rollen
    private View home;
    private int lastDx, lastDy;            // letzte Richtung fuer die Neigung
    private View profile;
    private ScrollView scroll;
    private View hint;
    private TextView hintText;
    private List<String> shown;

    private String moving;                 // Paketname waehrend des Verschiebens
    private List<String> beforeMove;       // gespeicherte Reihenfolge zum Abbrechen
    private boolean confirmPressed;
    private ObjectAnimator wobble;

    private FrameLayout root;
    private View wifi;                     // WLAN oben rechts
    private WifiIcon wifiIcon;
    private StorageIcon storageIcon;       // Speicher als SD-Karte, ganz rechts in der Gruppe
    private RemoteBatteryIcon batteryIcon;   // Akku der Fernbedienung, links vom WLAN
    private View statusPill;                 // Glas-Kapsel hinter den drei Symbolen
    private final android.os.Handler batteryHandler = new android.os.Handler(
            android.os.Looper.getMainLooper());
    private android.hardware.input.InputManager.InputDeviceListener batteryListener;
    private final Runnable batteryTick = new Runnable() {
        @Override
        public void run() {
            refreshRemoteBattery();
            batteryHandler.postDelayed(this, 5 * 60 * 1000L); // der Stand aendert sich nur langsam
        }
    };
    private ConnectivityManager.NetworkCallback network;
    private boolean launching;             // App wird gerade geoeffnet
    private View launched;
    private boolean askProfile;            // nach dem Ausschalten fragen, wer schaut
    private Sounds sounds;
    private OrbitUpdater updater;
    private int unlocked = -1;             // Profil, dessen PIN seit dem Ausschalten schon stimmte
    private int failedPins;                // falsche Eingaben hintereinander
    private long lockedUntil;              // bis dahin keine neue Eingabe

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        tiles = new Tiles(this);
        profiles = new Profiles(this, getPreferences(MODE_PRIVATE));
        tiles.setProfile(profiles.current());
        L.english = profiles.english();

        FrameLayout root = new FrameLayout(this);
        this.root = root;
        root.setClipChildren(false);

        wallpaper = new ImageView(this);
        wallpaper.setScaleType(ImageView.ScaleType.CENTER_CROP);
        root.addView(wallpaper);

        // Vorab weichgezeichnet; wird beim Rollen nur eingeblendet.
        haze = new ImageView(this);
        haze.setScaleType(ImageView.ScaleType.CENTER_CROP);
        haze.setColorFilter(0x59000000);
        haze.setAlpha(0f);
        root.addView(haze);
        showWallpaper(currentWallpaper(), false); // vor der ersten Glasflaeche

        scroll = new ScrollView(this) {
            @Override
            protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) {
                return 0; // gerollt wird zeilenweise, siehe scrollToRow
            }
        };
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setVerticalFadingEdgeEnabled(false);
        scroll.setClipChildren(false);

        rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setClipChildren(false);
        rows.setClipToPadding(false);
        rows.setPadding(dp(SIDE_DP), dp(DOCK_TOP_DP), dp(SIDE_DP), dp(220));
        scroll.addView(rows);
        // Die Glasflaechen zeigen den Ausschnitt an ihrer Position: beim Rollen neu zeichnen.
        scroll.setOnScrollChangeListener((view, x, y, oldX, oldY) -> {
            // Profil und Uhr machen den Kacheln Platz.
            updateFade();
            for (int i = 0; i < rows.getChildCount(); i++) {
                rows.getChildAt(i).invalidate();
            }
        });
        // Alles Bedienbare liegt in "home", damit offene Menues den Fokus dort sperren.
        FrameLayout home = new FrameLayout(this);
        this.home = home;
        home.setClipChildren(false);
        home.addView(scroll);
        FrameLayout.LayoutParams profileParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        profileParams.setMargins(dp(SIDE_DP + 6), dp(30), 0, 0);
        overlays = new Overlays(this, tiles, root, home);
        IntentFilter removed = new IntentFilter(Intent.ACTION_PACKAGE_REMOVED);
        removed.addDataScheme("package");
        registerReceiver(packageRemoved, removed);
        overlays.setPicture(profiles.picture(profiles.current()));
        profile = createProfile();
        // Dauerhafte Glasflaechen im Stil der Menues: eine hinter Bild und Uhrzeit,
        // eine hinter den drei Symbolen (vorab weichgezeichnet, zur Laufzeit kein Blur).
        Glass profilePill = new Glass(this, 28, 0x24FFFFFF);
        profilePill.setGravity(Gravity.CENTER_VERTICAL);
        profilePill.setClipChildren(false);
        profilePill.setClipToPadding(false);
        profilePill.setPadding(dp(8), dp(8), dp(22), dp(8));
        profilePill.addView(createProfileRow());
        profileRow = profilePill;
        profileParams.setMargins(dp(SIDE_DP + 6 - 8), dp(22), 0, 0);
        home.addView(profileRow, profileParams);
        statusPill = new Glass(this, 28, 0x24FFFFFF);
        FrameLayout.LayoutParams pillParams = new FrameLayout.LayoutParams(
                dp(132), dp(64), Gravity.TOP | Gravity.END);
        pillParams.setMargins(0, dp(22), dp(SIDE_DP + 6 - 14), 0);
        home.addView(statusPill, pillParams);
        wifi = createWifi();
        wifi.setElevation(dp(11)); // ueber der Glasflaeche (Elevation 10dp)
        FrameLayout.LayoutParams wifiParams = new FrameLayout.LayoutParams(
                dp(48), dp(48), Gravity.TOP | Gravity.END);
        wifiParams.setMargins(0, dp(30), dp(SIDE_DP + 6 + 68), 0); // links von Fernbedienung und SD-Karte
        home.addView(wifi, wifiParams);
        batteryIcon = new RemoteBatteryIcon(this);
        batteryIcon.setPercent(-1); // immer sichtbar; "?" solange Android keinen Stand meldet
        // Von rechts nach links: Speicher, Fernbedienung, WLAN; alle auf einer Mittellinie.
        FrameLayout.LayoutParams batteryParams = new FrameLayout.LayoutParams(
                dp(23), dp(36), Gravity.TOP | Gravity.END);
        batteryParams.setMargins(0, dp(36), dp(SIDE_DP + 6 + 41), 0);
        batteryIcon.setElevation(dp(11));
        home.addView(batteryIcon, batteryParams);
        storageIcon = new StorageIcon(this);
        FrameLayout.LayoutParams storageParams = new FrameLayout.LayoutParams(
                dp(27), dp(36), Gravity.TOP | Gravity.END);
        storageParams.setMargins(0, dp(36), dp(SIDE_DP + 6), 0);
        storageIcon.setElevation(dp(11));
        home.addView(storageIcon, storageParams);
        refreshStorage();
        root.addView(home);

        // Nach dem Ausschalten (und beim allerersten Start) fragen, wer schaut.
        askProfile = state == null;
        IntentFilter screen = new IntentFilter(Intent.ACTION_SCREEN_OFF);
        screen.addAction(Intent.ACTION_SCREEN_ON);
        registerReceiver(screenChanged, screen);

        hint = createHint();
        FrameLayout.LayoutParams hintParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        hintParams.topMargin = dp(250);
        root.addView(hint, hintParams);

        setContentView(root);

        // Die Profilflaeche schiebt sich beim Oeffnen des Menues nach links aus dem Bild und
        // beim Schliessen wieder herein.
        overlays.onOpenChanged(opened -> {
            profileRow.animate().cancel();
            if (opened) {
                profileRow.animate().translationX(-dp(90)).setStartDelay(0).setDuration(220)
                        .setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
            } else {
                profileRow.animate().translationX(0).setStartDelay(120).setDuration(380)
                        .setInterpolator(new android.view.animation.OvershootInterpolator(0.8f)).start();
            }
        });

        // Menuetoene: Weiterbewegen innerhalb eines offenen Menues.
        sounds = new Sounds(this);
        updater = new OrbitUpdater(this);
        sounds.enabled = profiles.sounds();
        root.getViewTreeObserver().addOnGlobalFocusChangeListener((oldFocus, newFocus) -> {
            if (oldFocus != null && newFocus != null && overlays.contains(oldFocus)
                    && overlays.contains(newFocus)) {
                sounds.move();
            }
        });
    }

    /** Rundes Profilsymbol: oeffnet das Seitenmenue. */
    private View createProfile() {
        ImageView button = overlays.avatar();
        button.setContentDescription(profiles.name(profiles.current()));
        button.setFocusable(true);
        button.setClickable(true);
        button.setDefaultFocusHighlightEnabled(false);
        button.setOnClickListener(view -> showSidebar(0));
        button.setOnKeyListener((view, code, event) -> {
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && shown != null) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    focusFirst();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_RIGHT) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    wifi.requestFocus();
                }
                return true;
            }
            return false;
        });
        return button;
    }

    /** WLAN-Staerke oben rechts; OK oeffnet die WLAN-Einstellungen. */
    private View createWifi() {
        FrameLayout button = new FrameLayout(this);
        button.setFocusable(true);
        button.setClickable(true);
        button.setDefaultFocusHighlightEnabled(false);
        wifiIcon = new WifiIcon(this);
        button.addView(wifiIcon, new FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER));
        button.setOnFocusChangeListener((view, focused) -> {
            android.graphics.drawable.GradientDrawable circle = null;
            if (focused) {
                circle = new android.graphics.drawable.GradientDrawable();
                circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                circle.setColor(0xF2FFFFFF);
            }
            view.setBackground(circle);
            wifiIcon.setColor(focused ? 0xFF111216 : Color.WHITE);
            // Keine Vergroesserung: Zeichen und Kreis behalten ihre Groesse, nur der Schatten hebt ab.
            view.animate().translationZ(focused ? dp(12) : 0).setDuration(180)
                    .setInterpolator(new DecelerateInterpolator()).start();
        });
        button.setOnKeyListener((view, code, event) -> {
            boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
            if (code == KeyEvent.KEYCODE_DPAD_LEFT) {
                if (down) {
                    profile.requestFocus();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_DOWN && shown != null) {
                if (down) {
                    focusFirst(Math.min(COLUMNS, shown.size()) - 1);
                }
                return true;
            }
            return code == KeyEvent.KEYCODE_DPAD_RIGHT || code == KeyEvent.KEYCODE_DPAD_UP;
        });
        button.setOnClickListener(view -> openWifiSettings());
        return button;
    }

    /** Akku der Fernbedienung: beim Start, bei neuen Geraeten und danach alle paar Minuten. */
    private void watchRemoteBattery() {
        if (batteryListener == null) {
            batteryListener = RemoteBattery.listener(() ->
                    batteryHandler.postDelayed(this::refreshRemoteBattery, 2000));
            getSystemService(android.hardware.input.InputManager.class)
                    .registerInputDeviceListener(batteryListener, batteryHandler);
        }
        batteryHandler.removeCallbacks(batteryTick);
        batteryTick.run();
    }

    private void stopWatchingRemoteBattery() {
        batteryHandler.removeCallbacksAndMessages(null);
        if (batteryListener != null) {
            getSystemService(android.hardware.input.InputManager.class)
                    .unregisterInputDeviceListener(batteryListener);
            batteryListener = null;
        }
    }

    /** Belegten Speicher lesen; geht ohne Berechtigung und kostet fast nichts. */
    private void refreshStorage() {
        try {
            android.os.StatFs stat = new android.os.StatFs(
                    android.os.Environment.getDataDirectory().getPath());
            long total = stat.getTotalBytes();
            if (total > 0) {
                storageIcon.setPercent(Math.round(
                        (total - stat.getAvailableBytes()) * 100f / total));
            }
        } catch (RuntimeException e) {
            // Stand unbekannt: die Karte bleibt leer
        }
    }

    private void refreshRemoteBattery() {
        refreshStorage();
        int percent = RemoteBattery.read();
        batteryIcon.setPercent(percent);
    }

    private void openWifiSettings() {
        for (String action : new String[]{Settings.ACTION_WIFI_SETTINGS,
                Settings.ACTION_WIRELESS_SETTINGS, Settings.ACTION_SETTINGS}) {
            try {
                startActivity(new Intent(action));
                return;
            } catch (ActivityNotFoundException e) {
                // naechsten Weg versuchen
            }
        }
    }

    /** Verbindung beobachten, solange Orbit sichtbar ist. */
    private void watchNetwork() {
        ConnectivityManager connectivity = getSystemService(ConnectivityManager.class);
        if (connectivity == null || network != null) {
            return;
        }
        showNetwork(connectivity.getNetworkCapabilities(connectivity.getActiveNetwork()));
        network = new ConnectivityManager.NetworkCallback() {
            @Override
            public void onCapabilitiesChanged(Network net, NetworkCapabilities capabilities) {
                showNetwork(capabilities);
            }

            @Override
            public void onLost(Network net) {
                showNetwork(null);
            }
        };
        try {
            connectivity.registerDefaultNetworkCallback(network, new Handler(Looper.getMainLooper()));
        } catch (RuntimeException e) {
            network = null;
        }
    }

    private void stopWatchingNetwork() {
        if (network == null) {
            return;
        }
        try {
            getSystemService(ConnectivityManager.class).unregisterNetworkCallback(network);
        } catch (RuntimeException e) {
            // war schon abgemeldet
        }
        network = null;
    }

    private void showNetwork(NetworkCapabilities capabilities) {
        int level;
        if (capabilities == null) {
            level = WifiIcon.OFFLINE;
        } else if (capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            level = wifiLevel(capabilities.getSignalStrength());
        } else {
            level = WifiIcon.WIRED;
        }
        wifiIcon.setLevel(level);
        wifi.setContentDescription(level == WifiIcon.OFFLINE ? L.t("Keine Verbindung", "Offline")
                : level == WifiIcon.WIRED ? L.t("Kabelverbindung", "Wired connection")
                : L.t("WLAN", "Wi-Fi"));
    }

    /** Stufe 1 bis 3 aus der Signalstaerke (dBm). */
    @SuppressWarnings("deprecation")
    private int wifiLevel(int rssi) {
        WifiManager manager = getApplicationContext().getSystemService(WifiManager.class);
        if (manager == null) {
            return 3;
        }
        if (rssi == NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) {
            try {
                rssi = manager.getConnectionInfo().getRssi();
            } catch (RuntimeException e) {
                return 3;
            }
        }
        int max = manager.getMaxSignalLevel();
        if (rssi <= -127 || max <= 0) {
            return 3;
        }
        int level = manager.calculateSignalLevel(rssi);
        return Math.max(1, Math.min(3, 1 + Math.round(2f * level / max)));
    }

    /** App oeffnen: die Kachel waechst, die Startseite blendet aus, dann startet die App. */
    private void launch(View tile, String pkg) {
        Intent intent = tiles.launchIntent(pkg);
        if (intent == null || launching) {
            return;
        }
        launching = true;
        launched = tile;
        if (tile != null) {
            tile.animate().scaleX(1.3f).scaleY(1.3f).translationZ(dp(40)).setDuration(220)
                    .setInterpolator(new AccelerateInterpolator(1.4f)).start();
        }
        home.animate().alpha(0f).setDuration(240).setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> {
                    try {
                        startActivity(intent);
                    } catch (ActivityNotFoundException | SecurityException e) {
                        restoreHome();
                        return;
                    }
                    // Falls die App nicht erscheint, kommt die Startseite zurueck.
                    home.postDelayed(() -> {
                        if (launching && hasWindowFocus()) {
                            restoreHome();
                        }
                    }, 3000);
                }).start();
    }

    private void restoreHome() {
        launching = false;
        home.animate().cancel();
        home.setAlpha(1f);
        if (launched != null) {
            boolean focused = launched.isFocused();
            launched.animate().cancel();
            launched.setScaleX(focused ? 1.15f : 1f);
            launched.setScaleY(focused ? 1.15f : 1f);
            launched.setTranslationZ(focused ? dp(28) : 0);
            launched = null;
        }
    }

    /** Beim Ausschalten merken; beim naechsten Zeigen der Startseite fragen, wer schaut. */
    private final BroadcastReceiver screenChanged = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction())) {
                askProfile = true;
                unlocked = -1;
            } else if (hasWindowFocus()) {
                maybeAskProfile(); // Orbit war beim Einschalten schon zu sehen
            }
        }
    };

    private void maybeAskProfile() {
        if (!askProfile) {
            return;
        }
        askProfile = false;
        // Hat das aktuelle Profil eine PIN, muss man sich vorher ausweisen, auch ohne "Wer schaut?".
        boolean locked = profiles.hasPin(profiles.current());
        if ((profiles.askOnWake() || locked) && profiles.ids().size() > 1 && moving == null) {
            showChooser(locked);
        }
    }

    /** "mustChoose": Zurueck fuehrt nicht am gesperrten Profil vorbei. */
    private void showChooser(boolean mustChoose) {
        List<Integer> ids = profiles.ids();
        List<String> names = new ArrayList<>();
        List<Integer> pictures = new ArrayList<>();
        List<Boolean> locks = new ArrayList<>();
        for (int id : ids) {
            names.add(profiles.name(id));
            pictures.add(profiles.picture(id));
            locks.add(profiles.hasPin(id));
        }
        overlays.chooser(names, pictures, locks, ids.indexOf(profiles.current()),
                index -> {
                    int id = ids.get(index);
                    requestSwitch(id, () -> switchProfile(id), () -> showChooser(mustChoose));
                },
                () -> {
                    if (mustChoose) {
                        // Erst nach dem Schliessen neu zeigen, und nur wenn nichts anderes offen ist.
                        root.post(() -> {
                            if (!overlays.isOpen() && profiles.hasPin(profiles.current())
                                    && unlocked != profiles.current()) {
                                showChooser(true);
                            }
                        });
                    } else if (shown != null) {
                        focusFirst();
                    }
                });
    }

    /**
     * Wechsel zu einem Profil: Mit PIN wird jedes Mal gefragt, auch wenn sie frueher schon stimmte.
     * Nur das gerade aktive, freigeschaltete Profil erneut zu waehlen braucht sie nicht.
     */
    private void requestSwitch(int id, Runnable ok, Runnable back) {
        if (!profiles.hasPin(id) || (id == profiles.current() && unlocked == id)) {
            ok.run();
            return;
        }
        askPin(id, ok, back);
    }

    /** Fuehrt "ok" aus, sobald die PIN des Profils stimmt; ohne PIN sofort. */
    private void requestUnlock(int id, Runnable ok, Runnable back) {
        if (!profiles.hasPin(id) || unlocked == id) {
            ok.run();
            return;
        }
        askPin(id, ok, back);
    }

    /** Fragt die PIN des Profils immer ab. Nach fuenf Fehlern 30 Sekunden Pause. */
    private void askPin(int id, Runnable ok, Runnable back) {
        overlays.pin(L.t("PIN für " + profiles.name(id), "PIN for " + profiles.name(id)),
                L.t("Gib die PIN ein", "Enter the PIN"),
                pin -> {
                    long wait = (lockedUntil - System.currentTimeMillis() + 999) / 1000;
                    if (wait > 0) {
                        return L.t("Bitte " + wait + " Sekunden warten",
                                "Please wait " + wait + " seconds");
                    }
                    if (profiles.checkPin(id, pin)) {
                        failedPins = 0;
                        unlocked = id;
                        ok.run();
                        return null;
                    }
                    if (++failedPins >= 5) {
                        failedPins = 0;
                        lockedUntil = System.currentTimeMillis() + 30000;
                        return L.t("Zu viele Versuche. 30 Sekunden warten.",
                                "Too many attempts. Wait 30 seconds.");
                    }
                    return L.t("Falsche PIN", "Wrong PIN");
                },
                () -> profile.requestFocus());
        overlays.onBack(back);
    }

    /** Neue PIN waehlen und zur Kontrolle wiederholen. */
    private void askNewPin(int id, Runnable done, Runnable back) {
        overlays.pin(L.t("Neue PIN", "New PIN"),
                L.t("Wähle eine vierstellige PIN", "Choose a four-digit PIN"),
                first -> {
                    overlays.pin(L.t("PIN wiederholen", "Repeat PIN"),
                            L.t("Gib die PIN noch einmal ein", "Enter the PIN again"),
                            again -> {
                                if (!again.equals(first)) {
                                    return L.t("Die PINs stimmen nicht überein",
                                            "The PINs do not match");
                                }
                                profiles.setPin(id, again);
                                if (id == profiles.current()) {
                                    unlocked = id;
                                }
                                done.run();
                                return null;
                            },
                            () -> profile.requestFocus());
                    overlays.onBack(() -> askNewPin(id, done, back));
                    return null;
                },
                () -> profile.requestFocus());
        overlays.onBack(back);
    }

    /**
     * Menuepunkte fuer die PIN eines Profils; "first" ist der Index des ersten davon,
     * "reopen" oeffnet das Menue mit dieser Auswahl wieder.
     */
    private void addPinItems(int id, int first, List<String> labels, List<Integer> icons,
            List<Runnable> actions, java.util.function.IntConsumer reopen) {
        Runnable again = () -> reopen.accept(first);
        if (!profiles.hasPin(id)) {
            labels.add(L.t("PIN festlegen", "Set PIN"));
            icons.add(R.drawable.ic_lock);
            actions.add(() -> {
                if (!profiles.canLock(id)) {
                    Toast.makeText(this, L.t(
                            "Mindestens ein Profil bleibt ohne PIN. Lege zuerst ein weiteres an.",
                            "At least one profile stays without a PIN. Add another one first."),
                            Toast.LENGTH_LONG).show();
                    again.run();
                    return;
                }
                askNewPin(id, again, again);
            });
            return;
        }
        labels.add(L.t("PIN ändern", "Change PIN"));
        icons.add(R.drawable.ic_lock);
        actions.add(() -> askPin(id, () -> askNewPin(id, again, again), again));
        labels.add(L.t("PIN entfernen", "Remove PIN"));
        icons.add(R.drawable.ic_reset);
        actions.add(() -> askPin(id, () -> {
            profiles.clearPin(id);
            again.run();
        }, again));
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    /** Das Smart-Home-Menue von Google TV (Kameras, Lampen, Szenen). */
    private void openGoogleHome() {
        try {
            startActivity(new Intent(OPEN_GOOGLE_HOME));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, L.t("Google Home ist nicht verfügbar", "Google Home is not available"), Toast.LENGTH_SHORT).show();
        }
    }

    private void showSidebar(int selected) {
        List<Overlays.Item> items = new ArrayList<>();
        items.add(Overlays.Item.row("Google Home", R.drawable.ic_home, this::openGoogleHome));
        items.add(Overlays.Item.row("Play Store", R.drawable.ic_store, () -> {
            Intent intent = tiles.launchIntent(STORE);
            if (intent != null) {
                startActivity(intent);
            }
        }));
        items.add(Overlays.Item.row("Orbit Store", R.drawable.ic_download, this::openOrbitStore));
        items.add(Overlays.Item.section(L.t("Einstellungen", "Settings")));
        items.add(Overlays.Item.row(L.t("Orbit-Einstellungen", "Orbit settings"),
                R.drawable.ic_orbit, () -> showOrbitMenu(0)));
        items.add(Overlays.Item.row(L.t("Android-Einstellungen", "Android settings"),
                R.drawable.ic_settings, () -> startActivity(new Intent(Settings.ACTION_SETTINGS))));
        items.add(Overlays.Item.row(L.t("Abmelden", "Sign out"), R.drawable.ic_logout, this::signOut));
        overlays.sidebar(profiles.name(profiles.current()), () -> showProfiles(-1), items,
                selected, () -> profile.requestFocus());
    }

    /**
     * Abmelden: die Freigabe des Profils verfaellt und die Profilauswahl fuellt den Bildschirm.
     * Hat das Profil eine PIN, fuehrt Zurueck nicht daran vorbei; ohne PIN bleibt man im Profil.
     */
    private void signOut() {
        unlocked = -1;
        showChooser(profiles.hasPin(profiles.current()));
    }

    /** Der Store ist Teil von Orbit und zeigt Updates zuerst. */
    private void openOrbitStore() {
        startActivity(new Intent(this, StoreActivity.class));
    }

    /**
     * Untermenue im selben Stil, gegliedert in Einstellungen dieses Profils und solche fuer alle.
     * Zurueck fuehrt ins Hauptmenue.
     */
    private void showOrbitMenu(int selected) {
        int id = profiles.current();
        boolean ask = profiles.askOnWake();
        List<Overlays.Item> items = new ArrayList<>();
        items.add(Overlays.Item.section(L.t("Für ", "For ") + profiles.name(id)));
        items.add(Overlays.Item.row(L.t("Profil-Einstellungen", "Profile settings"),
                R.drawable.ic_profile, () -> showProfileMenu(0)));
        items.add(Overlays.Item.row(L.t("Hintergrund", "Wallpaper"), R.drawable.ic_image,
                this::showWallpapers).value(Wallpapers.name(currentWallpaper())));
        items.add(Overlays.Item.row(L.t("Apps verwalten", "Manage apps"), R.drawable.ic_add,
                this::showPicker));
        items.add(Overlays.Item.row(L.t("Sprache", "Language"), R.drawable.ic_globe,
                () -> showLanguageMenu(L.english ? 1 : 0)).value(L.english ? "English" : "Deutsch"));
        items.add(Overlays.Item.section(L.t("Alle Profile", "All profiles")
                + "  ·  Orbit " + versionName()));
        // Aktualisiert Orbit direkt hier: kein eigener Bildschirm, der Zustand steht in der Zeile.
        Overlays.Item update = Overlays.Item.row(L.t("Update", "Update"), R.drawable.ic_download,
                updater::press).keep().value(updater.label());
        updater.bind(update);
        updater.check(false);
        items.add(update);
        items.add(Overlays.Item.row(L.t("Home-Taste", "Home key"), R.drawable.ic_home,
                () -> showHomeKeyMenu(homeKeyOn())).value(onOff(homeKeyOn())));
        items.add(Overlays.Item.row(L.t("Wer schaut?", "Who's watching?"), R.drawable.ic_profile,
                () -> {
                    profiles.setAskOnWake(!ask);
                    showOrbitMenu(6);
                }).toggle(ask));
        boolean sound = profiles.sounds();
        items.add(Overlays.Item.row(L.t("Menütöne", "Menu sounds"), R.drawable.ic_sound,
                () -> {
                    profiles.setSounds(!sound);
                    sounds.enabled = !sound;
                    showOrbitMenu(7);
                }).toggle(sound));
        overlays.sidebar(L.t("Orbit-Einstellungen", "Orbit settings"), null, items, selected,
                () -> profile.requestFocus());
        if (updater.detail() != null) {
            overlays.note(updater.detail());
        }
        overlays.onBack(() -> showSidebar(3));
    }

    private static String onOff(boolean on) {
        return on ? L.t("An", "On") : L.t("Aus", "Off");
    }

    /** Steht der eigene Dienst in Androids Liste der aktiven Bedienungshilfen? Nur lesend. */
    private boolean homeKeyOn() {
        if (Settings.Secure.getInt(getContentResolver(),
                Settings.Secure.ACCESSIBILITY_ENABLED, 0) != 1) {
            return false;
        }
        String enabled = Settings.Secure.getString(getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        ComponentName own = new ComponentName(this, HomeKeyService.class);
        for (String entry : String.valueOf(enabled).split(":")) {
            if (own.equals(ComponentName.unflattenFromString(entry))) {
                return true;
            }
        }
        return false;
    }

    /** "on" ist der angezeigte Zustand; nach dem Ausschalten wird er kurz danach geprueft. */
    private void showHomeKeyMenu(boolean on) {
        List<Overlays.Item> items = new ArrayList<>();
        items.add(Overlays.Item.row(L.t("Orbit als Home", "Orbit as Home"), R.drawable.ic_home,
                on ? this::turnHomeKeyOff : this::openAccessibilitySettings).toggle(on));
        overlays.sidebar(L.t("Home-Taste", "Home key"), null, items, 0,
                () -> profile.requestFocus());
        overlays.note(on
                ? L.t("Orbit übernimmt die Home-Taste.", "Orbit handles the Home key.")
                : L.t("Zum Einschalten im nächsten Bildschirm „Orbit: Home-Taste“ aktivieren.",
                        "To turn it on, enable “Orbit: Home-Taste” on the next screen."));
        overlays.note(L.t("Langes Drücken öffnet immer Google TV.",
                "A long press always opens Google TV."));
        overlays.note(L.t("Wenn Projectivy die Home-Taste noch übernimmt, bitte dort die Option "
                        + "zum Überschreiben des aktuellen Launchers abschalten, sonst "
                        + "konkurrieren beide Dienste.",
                "If Projectivy still handles the Home key, turn off its option to override the "
                        + "current launcher, otherwise both services compete."));
        overlays.onBack(() -> showOrbitMenu(5));
    }

    private void openAccessibilitySettings() {
        try {
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        } catch (ActivityNotFoundException e) {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        }
    }

    /** Der Dienst schaltet sich selbst ab; klappt das nicht, hilft der Systembildschirm. */
    private void turnHomeKeyOff() {
        sendBroadcast(new Intent(HomeKeyService.TURN_OFF).setPackage(getPackageName()));
        showHomeKeyMenu(false);
        rows.postDelayed(() -> {
            // Hat sich der Dienst nicht abgeschaltet, hilft der Systembildschirm.
            if (hasWindowFocus() && homeKeyOn()) {
                openAccessibilitySettings();
            }
        }, 800);
    }

    /** Dem Dienst melden, dass Orbit laeuft; erst nach einem Durchlauf der Oberflaeche. */
    private void reportShown() {
        getWindow().getDecorView().post(() ->
                sendBroadcast(new Intent(HomeKeyService.SHOWN).setPackage(getPackageName())));
    }

    private static String moveHint() {
        return L.t("◀ ▶ ▲ ▼  Verschieben      OK  Fertig      Zurück  Abbrechen",
                "◀ ▶ ▲ ▼  Move      OK  Done      Back  Cancel");
    }

    private void showLanguageMenu(int selected) {
        overlays.sidebar(L.t("Sprache", "Language"), null,
                new String[]{"Deutsch", "English"},
                new int[]{L.english ? R.drawable.ic_globe : R.drawable.ic_check,
                        L.english ? R.drawable.ic_check : R.drawable.ic_globe},
                new Runnable[]{() -> setLanguage(false), () -> setLanguage(true)},
                selected,
                () -> profile.requestFocus());
        overlays.onBack(() -> showOrbitMenu(3));
    }

    /** Die Sprache gehoert zum aktiven Profil. */
    private void setLanguage(boolean english) {
        profiles.setEnglish(english);
        L.english = english;
        hintText.setText(moveHint());
        profile.setContentDescription(profiles.name(profiles.current()));
        watchNetworkLabel();
        buildRows(null); // Beschriftung der Kacheln
        showLanguageMenu(english ? 1 : 0);
    }

    private void showProfileMenu(int selected) {
        int id = profiles.current();
        List<String> labels = new ArrayList<>(Arrays.asList(
                L.t("Name ändern", "Change name"), L.t("Profilbild ändern", "Change picture")));
        List<Integer> icons = new ArrayList<>(Arrays.asList(
                R.drawable.ic_rename, R.drawable.ic_profile));
        List<Runnable> actions = new ArrayList<>(Arrays.asList(
                () -> requestUnlock(id,
                        () -> showNameDialog(id, () -> showProfileMenu(0), () -> showProfileMenu(0)),
                        () -> showProfileMenu(0)),
                () -> requestUnlock(id,
                        () -> showPictureChooser(id, () -> showProfileMenu(1),
                                () -> showProfileMenu(1)),
                        () -> showProfileMenu(1))));
        addPinItems(id, 2, labels, icons, actions, this::showProfileMenu);
        overlays.sidebar(L.t("Profil-Einstellungen", "Profile settings"), null,
                labels.toArray(new String[0]),
                icons.stream().mapToInt(Integer::intValue).toArray(),
                actions.toArray(new Runnable[0]),
                selected,
                () -> profile.requestFocus());
        overlays.onBack(() -> showOrbitMenu(0));
    }

    /** Auswahl der Profile; "focused" kleiner 0 waehlt das aktive Profil vor. */
    private void showProfiles(int focused) {
        List<Integer> ids = profiles.ids();
        List<String> names = new ArrayList<>();
        List<Integer> pictures = new ArrayList<>();
        List<Boolean> locks = new ArrayList<>();
        for (int id : ids) {
            names.add(profiles.name(id));
            pictures.add(profiles.picture(id));
            locks.add(profiles.hasPin(id));
        }
        int current = ids.indexOf(profiles.current());
        overlays.profiles(names, pictures, locks, current, focused < 0 ? current : focused,
                index -> requestSwitch(ids.get(index), () -> switchProfile(ids.get(index)),
                        () -> showProfiles(index)),
                index -> showEditProfile(ids.get(index), 0),
                () -> showEditProfile(profiles.add(), 0),
                () -> profile.requestFocus());
        overlays.onBack(() -> showSidebar(0));
    }

    /** Ein beliebiges Profil bearbeiten, ohne zu ihm zu wechseln. */
    private void showEditProfile(int id, int selected) {
        List<String> labels = new ArrayList<>(Arrays.asList(
                L.t("Name ändern", "Change name"), L.t("Profilbild ändern", "Change picture")));
        List<Integer> icons = new ArrayList<>(Arrays.asList(
                R.drawable.ic_rename, R.drawable.ic_profile));
        List<Runnable> actions = new ArrayList<>(Arrays.asList(
                () -> requestUnlock(id,
                        () -> showNameDialog(id, () -> showEditProfile(id, 0),
                                () -> showEditProfile(id, 0)),
                        () -> showEditProfile(id, 0)),
                () -> requestUnlock(id,
                        () -> showPictureChooser(id, () -> showEditProfile(id, 1),
                                () -> showEditProfile(id, 1)),
                        () -> showEditProfile(id, 1))));
        addPinItems(id, 2, labels, icons, actions, selectedItem -> showEditProfile(id, selectedItem));
        if (profiles.ids().size() > 1) {
            int deleteIndex = labels.size();
            labels.add(L.t("Profil löschen", "Delete profile"));
            icons.add(R.drawable.ic_delete);
            // Ohne PIN-Abfrage: So bleibt es ein Ausweg, falls eine PIN vergessen wurde.
            actions.add(() -> {
                if (!profiles.canDelete(id)) {
                    Toast.makeText(this, L.t(
                            "Mindestens ein Profil muss ohne PIN bleiben. Entferne zuerst eine PIN.",
                            "At least one profile must stay without a PIN. Remove a PIN first."),
                            Toast.LENGTH_LONG).show();
                    showEditProfile(id, deleteIndex);
                    return;
                }
                confirmDelete(id);
            });
        }
        overlays.sidebar(profiles.name(id), null,
                labels.toArray(new String[0]),
                icons.stream().mapToInt(Integer::intValue).toArray(),
                actions.toArray(new Runnable[0]),
                selected,
                () -> profile.requestFocus());
        overlays.onBack(() -> showProfiles(profiles.ids().indexOf(id)));
    }

    private void confirmDelete(int id) {
        overlays.sidebar(L.t(profiles.name(id) + " löschen?",
                        "Delete " + profiles.name(id) + "?"), null,
                new String[]{L.t("Abbrechen", "Cancel"), L.t("Ja, löschen", "Yes, delete")},
                new int[]{R.drawable.ic_reset, R.drawable.ic_delete},
                new Runnable[]{
                        () -> showEditProfile(id, deleteRow(id)),
                        () -> {
                            boolean active = id == profiles.current();
                            profiles.delete(id);
                            if (active) {
                                switchProfile(profiles.firstOpen());
                            }
                            showProfiles(-1);
                        },
                },
                0,
                () -> profile.requestFocus());
        overlays.onBack(() -> showEditProfile(id, deleteRow(id)));
    }

    /** Position von "Profil löschen" im Menü eines Profils (hinter Name, Bild und PIN). */
    private int deleteRow(int id) {
        return profiles.hasPin(id) ? 4 : 3;
    }

    private void showNameDialog(int id, Runnable done, Runnable back) {
        overlays.rename(L.t("Name ändern", "Change name"),
                L.t("Name dieses Profils", "Name of this profile"), profiles.name(id),
                L.t("Standardname", "Default name"),
                name -> {
                    profiles.rename(id, name);
                    profile.setContentDescription(profiles.name(profiles.current()));
                    done.run();
                },
                () -> profile.requestFocus());
        overlays.onBack(back);
    }

    private void showPictureChooser(int id, Runnable done, Runnable back) {
        overlays.pictures(profiles.picture(id), index -> {
            profiles.setPicture(id, index);
            if (id == profiles.current()) {
                showPortrait();
            }
            done.run();
        }, () -> profile.requestFocus());
        overlays.onBack(back);
    }

    private void showPortrait() {
        int picture = profiles.picture(profiles.current());
        overlays.setPicture(picture);
        ((ImageView) profile).setImageBitmap(overlays.portrait(picture));
    }

    /** Alles Sichtbare auf das gewaehlte Profil umstellen. */
    private void switchProfile(int id) {
        boolean changed = id != profiles.current();
        if (changed && unlocked != id) {
            unlocked = -1; // die Freigabe gilt nur fuer das Profil, dessen PIN gerade stimmte
        }
        profiles.select(id);
        tiles.setProfile(id);
        L.english = profiles.english();
        hintText.setText(moveHint());
        watchNetworkLabel();
        showPortrait();
        profile.setContentDescription(profiles.name(id));
        showWallpaper(currentWallpaper(), changed);
        hint.invalidate();
        scroll.scrollTo(0, 0);
        buildRows(null);
        if (changed) {
            animateRowsIn();
        }
    }

    /** Beschriftung des WLAN-Zeichens in der Sprache des Profils. */
    private void watchNetworkLabel() {
        ConnectivityManager connectivity = getSystemService(ConnectivityManager.class);
        if (connectivity != null) {
            showNetwork(connectivity.getNetworkCapabilities(connectivity.getActiveNetwork()));
        }
    }

    private int currentWallpaper() {
        return Wallpapers.index(profiles.prefs.getString(
                Profiles.key(Profiles.WALLPAPER, profiles.current()), null));
    }

    /** Mit "fade" blendet das alte Bild weich in das neue ueber. */
    private void showWallpaper(int index, boolean fade) {
        if (fade && wallpaper.getDrawable() != null
                && wallpaper.getDrawable().getConstantState() != null) {
            ImageView old = new ImageView(this);
            old.setScaleType(ImageView.ScaleType.CENTER_CROP);
            old.setImageDrawable(wallpaper.getDrawable().getConstantState().newDrawable());
            root.addView(old, 1); // ueber dem Hintergrund, unter allem anderen
            old.animate().alpha(0f).setDuration(450)
                    .withEndAction(() -> root.removeView(old)).start();
        }
        wallpaper.setImageResource(Wallpapers.IMAGES[index]);
        haze.setImageResource(Wallpapers.BLURS[index]);
        Glass.use(this, Wallpapers.BLURS[index]);
    }

    private void showWallpapers() {
        // Startseite ausblenden, damit der gewaehlte Hintergrund zu sehen ist.
        home.setVisibility(View.INVISIBLE);
        overlays.wallpapers(currentWallpaper(), index -> {
            profiles.prefs.edit()
                    .putString(Profiles.key(Profiles.WALLPAPER, profiles.current()),
                            Wallpapers.IDS[index])
                    .apply();
            showWallpaper(index, true);
        }, () -> {
            home.setVisibility(View.VISIBLE);
            for (int i = 0; i < rows.getChildCount(); i++) {
                rows.getChildAt(i).invalidate();
            }
            hint.invalidate();
            profile.requestFocus();
        });
        overlays.onBack(() -> showOrbitMenu(1));
    }

    /** Profilbild mit kleiner Uhr daneben; bei Auswahl waechst das Bild, die Uhr verschwindet. */
    private View createProfileRow() {
        LinearLayout box = new LinearLayout(this);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setClipChildren(false);
        box.setClipToPadding(false);
        box.addView(profile, new LinearLayout.LayoutParams(dp(48), dp(48)));

        TextClock time = new TextClock(this);
        time.setFormat24Hour("HH:mm");
        time.setFormat12Hour("h:mm");
        time.setTextSize(21);
        time.setTextColor(Color.WHITE);
        time.setTypeface(Overlays.weight(700));
        time.setFontFeatureSettings("tnum");
        time.setShadowLayer(dp(8), 0, dp(1), 0x66000000);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMarginStart(dp(14));
        box.addView(time, params);

        profile.setOnFocusChangeListener((view, focused) -> {
            view.setForeground(focused ? overlays.edge(2.5f, Color.WHITE)
                    : overlays.edge(1, 0x66FFFFFF));
            view.animate()
                    .scaleX(focused ? 1.38f : 1f)
                    .scaleY(focused ? 1.38f : 1f)
                    .translationZ(focused ? dp(12) : 0)
                    .setDuration(180)
                    .start();
            time.animate().alpha(focused ? 0f : 1f).setDuration(180).start();
        });
        return box;
    }

    /**
     * Oben steht nur die Leiste. Beim Rollen erscheinen die weiteren Reihen, der Hintergrund
     * wird weich und das Profil macht den Kacheln Platz.
     */
    private void updateFade() {
        float t = Math.min(1f, scroll.getScrollY() / (float) dp(140));
        haze.setAlpha(t);
        profileRow.setAlpha(1 - t);
        wifi.setAlpha(1 - t);
        batteryIcon.setAlpha(1 - t);
        storageIcon.setAlpha(1 - t);
        statusPill.setAlpha(1 - t);
        for (int i = 1; i < rows.getChildCount(); i++) {
            rows.getChildAt(i).setAlpha(t);
        }
    }

    private View createHint() {
        Glass pill = new Glass(this, 22, 0x24FFFFFF);
        pill.setPadding(dp(22), dp(11), dp(22), dp(11));
        TextView text = new TextView(this);
        text.setText(moveHint());
        hintText = text;
        text.setTextSize(14);
        text.setTextColor(Color.WHITE);
        text.setTypeface(Overlays.weight(600));
        pill.addView(text);
        pill.setVisibility(View.INVISIBLE);
        return pill;
    }

    /** Das Loeschen kann erst nach der Rueckkehr fertig werden: dann neu aufbauen. */
    private final BroadcastReceiver packageRemoved = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (shown != null && !overlays.isOpen() && moving == null
                    && !visibleApps().equals(shown)) {
                buildRows(null);
            }
        }
    };

    @Override
    protected void onDestroy() {
        unregisterReceiver(packageRemoved);
        unregisterReceiver(screenChanged);
        sounds.release();
        updater.release();
        super.onDestroy();
    }

    @Override
    protected void onStart() {
        super.onStart();
        watchNetwork();
        watchRemoteBattery();
    }

    @Override
    protected void onResume() {
        super.onResume();
        reportShown();
        restoreHome();
        if (!overlays.isOpen() && !visibleApps().equals(shown)) {
            buildRows(null);
        }
        animateRowsIn();
        maybeAskProfile();
    }

    /** Die Kacheln steigen sanft auf. */
    private void animateRowsIn() {
        rows.setAlpha(0f);
        rows.setTranslationY(dp(22));
        rows.animate().alpha(1f).translationY(0).setDuration(380)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopWatchingNetwork();
        stopWatchingRemoteBattery();
        endMove(false);
        overlays.close();
        restoreHome();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        reportShown();
        // Home gedrueckt, waehrend der Launcher sichtbar ist: zurueck an den Anfang.
        endMove(false);
        overlays.close();
        if (hasWindowFocus() && shown != null) {
            focusFirst();
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN) {
            int code = event.getKeyCode();
            // Auswaehlen im Menue, oder Menue und WLAN oeffnen.
            if ((code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER)
                    && event.getRepeatCount() == 0 && moving == null
                    && (overlays.isOpen() || profile.isFocused() || wifi.isFocused())) {
                sounds.select();
            }
            lastDx = code == KeyEvent.KEYCODE_DPAD_RIGHT ? 1
                    : code == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 0;
            lastDy = code == KeyEvent.KEYCODE_DPAD_DOWN ? 1
                    : code == KeyEvent.KEYCODE_DPAD_UP ? -1 : 0;
        }
        if (moving == null) {
            return super.dispatchKeyEvent(event);
        }
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_DPAD_LEFT:
                if (down) moveBy(-1);
                return true;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                if (down) moveBy(1);
                return true;
            case KeyEvent.KEYCODE_DPAD_UP:
                if (down) moveBy(-COLUMNS);
                return true;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                if (down) moveBy(COLUMNS);
                return true;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
                // Nur ein Druck, der im Verschiebemodus begonnen hat, speichert.
                if (down && event.getRepeatCount() == 0) {
                    confirmPressed = true;
                } else if (!down && confirmPressed) {
                    endMove(true);
                }
                return true;
            case KeyEvent.KEYCODE_BACK:
                if (!down) endMove(false);
                return true;
            default:
                return super.dispatchKeyEvent(event);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // Zurueck geht nur durch die Menues; der Launcher selbst wird nicht verlassen.
        if (overlays.isOpen()) {
            sounds.back();
        }
        overlays.back();
    }

    /** Gewaehlte Apps in gespeicherter Reihenfolge, auch gerade deinstallierte. */
    private List<String> savedApps() {
        String saved = profiles.prefs.getString(
                Profiles.key(Profiles.APPS, profiles.current()), null);
        if (saved == null) {
            return new ArrayList<>(Arrays.asList(DEFAULT_APPS));
        }
        List<String> apps = new ArrayList<>(Arrays.asList(saved.split("\n")));
        apps.remove("");
        return apps;
    }

    private void save(List<String> apps) {
        profiles.prefs.edit()
                .putString(Profiles.key(Profiles.APPS, profiles.current()),
                        String.join("\n", apps))
                .apply();
    }

    private List<String> visibleApps() {
        List<String> apps = new ArrayList<>();
        for (String pkg : savedApps()) {
            if (!IN_SIDEBAR.contains(pkg) && tiles.launchIntent(pkg) != null) {
                apps.add(pkg);
            }
        }
        return apps;
    }

    private void buildRows(String focusPkg) {
        stopWobble();
        shown = visibleApps();
        rows.removeAllViews();
        LinearLayout line = null;
        for (int i = 0; i < shown.size(); i++) {
            if (i % COLUMNS == 0) {
                line = createLine(i == 0);
            }
            line.addView(createCell(shown.get(i), i % COLUMNS, i / COLUMNS));
        }
        if (shown.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText(L.t("Keine Apps. Du kannst sie unter Orbit-Einstellungen, Apps verwalten einblenden.",
                    "No apps. You can show them under Orbit settings, Manage apps."));
            empty.setTextSize(15);
            empty.setTypeface(Overlays.weight(600));
            empty.setTextColor(0xB3FFFFFF);
            empty.setPadding(dp(PAD_DP), dp(24), dp(PAD_DP), 0);
            rows.addView(empty);
        }
        updateFade();
        if (focusPkg != null && shown.contains(focusPkg)) {
            focus(focusPkg);
        } else {
            focusFirst();
        }
    }

    /** Fokus auf die erste Kachel (oder die mit dem Index); ohne Kacheln auf das Profil. */
    private void focusFirst() {
        focusFirst(0);
    }

    private void focusFirst(int index) {
        if (shown == null || shown.isEmpty()) {
            profile.requestFocus();
        } else {
            focus(shown.get(Math.min(index, shown.size() - 1)));
        }
    }

    private void focus(String pkg) {
        View tile = rows.findViewWithTag(pkg);
        if (tile != null) {
            tile.requestFocus();
        }
    }

    private LinearLayout createLine(boolean dock) {
        LinearLayout line = dock ? new Glass(this, 28, 0x24FFFFFF) : new LinearLayout(this);
        line.setClipChildren(false);
        line.setClipToPadding(false);
        // In der Leiste ist der Abstand zum Rand an allen vier Seiten gleich.
        if (dock) {
            line.setGravity(Gravity.CENTER_HORIZONTAL); // auch bei weniger als sechs Apps
        }
        line.setPadding(dp(PAD_DP), dp(dock ? PAD_DP : 14), dp(PAD_DP), dock ? dp(PAD_DP) : 0);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dock ? 0 : dp(4);
        rows.addView(line, params);
        return line;
    }

    private View createCell(String pkg, int column, int rowIndex) {
        boolean topRow = rowIndex == 0;
        boolean add = pkg.equals(ADD);
        CharSequence name = add ? L.t("Apps verwalten", "Manage apps") : tiles.name(pkg);

        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setClipChildren(false);

        TextView label = new TextView(this);
        label.setText(name);
        label.setTextSize(13);
        label.setTypeface(Overlays.weight(600));
        label.setTextColor(Color.WHITE);
        label.setShadowLayer(dp(5), 0, dp(1), 0xCC000000);
        label.setGravity(Gravity.CENTER);
        label.setSingleLine(true);
        label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setAlpha(0f);

        ImageView tile = tiles.view(add ? tiles.add() : tiles.app(pkg));
        tile.setTag(pkg);
        tile.setContentDescription(name);
        tile.setFocusable(true);
        tile.setDefaultFocusHighlightEnabled(false);
        tile.setOnFocusChangeListener((view, focused) -> {
            view.setForeground(focused ? tiles.sheen(Tiles.H_DP) : null);
            if (focused) {
                // Kurz in die Bewegungsrichtung kippen und zurueckfedern.
                view.setRotationY(lastDx * 12f);
                view.setRotationX(-lastDy * 12f);
                scrollToRow(rowIndex);
            }
            view.animate()
                    .scaleX(focused ? 1.15f : 1f)
                    .scaleY(focused ? 1.15f : 1f)
                    .translationZ(focused ? dp(28) : 0)
                    .rotationX(0)
                    .rotationY(0)
                    .setDuration(focused ? 340 : 200)
                    .setInterpolator(new DecelerateInterpolator(1.6f))
                    .start();
            label.animate()
                    .alpha(focused ? 1f : 0f)
                    .translationY(focused ? dp(3) : 0)
                    .setDuration(220)
                    .start();
        });
        // Kurzes Eindruecken beim Betaetigen.
        tile.setOnKeyListener((view, code, event) -> {
            if (topRow && code == KeyEvent.KEYCODE_DPAD_UP) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) {
                    scrollToRow(0);
                    (column >= COLUMNS / 2 ? wifi : profile).requestFocus();
                }
                return true;
            }
            if (code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER) {
                float scale = event.getAction() == KeyEvent.ACTION_DOWN ? 1.09f : 1.15f;
                view.animate().scaleX(scale).scaleY(scale).setDuration(90).start();
            }
            return false;
        });
        tile.setOnClickListener(view -> {
            if (add) {
                showPicker();
                return;
            }
            launch(view, pkg);
        });
        if (!add) {
            tile.setOnLongClickListener(view -> {
                showMenu(view, pkg);
                return true;
            });
        }

        if (moving != null) {
            if (pkg.equals(moving)) {
                startWobble(tile);
            } else {
                tile.setAlpha(0.55f);
            }
        }

        cell.addView(tile, new LinearLayout.LayoutParams(dp(Tiles.W_DP), dp(Tiles.H_DP)));
        LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                dp(Tiles.W_DP + 2 * GAP_DP), ViewGroup.LayoutParams.WRAP_CONTENT);
        // Der Name darf in die Luecken neben der Kachel ragen.
        labelParams.leftMargin = -dp(GAP_DP);
        labelParams.rightMargin = -dp(GAP_DP);
        labelParams.topMargin = dp(11);
        // In der Leiste oben stehen keine Namen.
        if (!topRow) {
            cell.addView(label, labelParams);
        }

        LinearLayout.LayoutParams cellParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cellParams.setMarginStart(column == 0 ? 0 : dp(GAP_DP));
        cell.setLayoutParams(cellParams);
        return cell;
    }

    private void startWobble(View tile) {
        wobble = ObjectAnimator.ofFloat(tile, View.ROTATION, -1.8f, 1.8f);
        wobble.setDuration(260);
        wobble.setRepeatCount(ValueAnimator.INFINITE);
        wobble.setRepeatMode(ValueAnimator.REVERSE);
        wobble.start();
    }

    private void stopWobble() {
        if (wobble != null) {
            wobble.cancel();
            wobble = null;
        }
    }

    private void showMenu(View tile, String pkg) {
        List<String> labels = new ArrayList<>(Arrays.asList(
                L.t("Öffnen", "Open"), L.t("Verschieben", "Move"),
                L.t("Umbenennen", "Rename"), L.t("Ausblenden", "Hide")));
        List<Integer> icons = new ArrayList<>(Arrays.asList(
                R.drawable.ic_open, R.drawable.ic_move, R.drawable.ic_rename,
                R.drawable.ic_hide));
        List<Runnable> actions = new ArrayList<>(Arrays.asList(
                () -> {
                    focus(pkg);
                    launch(rows.findViewWithTag(pkg), pkg);
                },
                () -> startMove(pkg),
                () -> overlays.rename(L.t("Umbenennen", "Rename"), tiles.originalName(pkg), tiles.name(pkg),
                        L.t("Originalname", "Original name"), name -> {
                            tiles.rename(pkg, name);
                            buildRows(pkg);
                        }, () -> focus(pkg)),
                () -> hide(pkg)));
        if (mayUninstall(pkg)) {
            labels.add(L.t("Löschen", "Delete"));
            icons.add(R.drawable.ic_delete);
            actions.add(() -> uninstall(pkg));
        }
        overlays.menu(tile, pkg,
                labels.toArray(new String[0]),
                icons.stream().mapToInt(Integer::intValue).toArray(),
                actions.toArray(new Runnable[0]),
                () -> focus(pkg));
    }

    /** Nur selbst installierte Apps; die Wege zurueck zu Google TV und Projectivy bleiben. */
    private boolean mayUninstall(String pkg) {
        if (PROTECTED.contains(pkg) || pkg.equals(getPackageName())) {
            return false;
        }
        try {
            ApplicationInfo app = getPackageManager().getApplicationInfo(pkg, 0);
            return (app.flags & ApplicationInfo.FLAG_SYSTEM) == 0;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /** Android fragt selbst noch einmal nach, bevor etwas geloescht wird. */
    private void uninstall(String pkg) {
        focus(pkg);
        try {
            startActivity(new Intent(Intent.ACTION_DELETE, Uri.fromParts("package", pkg, null)));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, L.t("Löschen ist nicht möglich", "Deleting is not possible"), Toast.LENGTH_SHORT).show();
        }
    }

    /** Oben bleibt alles stehen; weiter unten ruecken die Reihen in die Bildmitte. */
    private void scrollToRow(int row) {
        int target = row == 0 ? 0 : dp(230 + (row - 1) * 112);
        scroll.post(() -> scroll.smoothScrollTo(0, target));
    }

    private void hide(String pkg) {
        int index = shown.indexOf(pkg);
        List<String> apps = savedApps();
        apps.remove(pkg);
        save(apps);
        // Fokus auf die Nachbarkachel.
        List<String> rest = visibleApps();
        buildRows(rest.isEmpty() ? null : rest.get(Math.min(index, rest.size() - 1)));
    }

    private void startMove(String pkg) {
        moving = pkg;
        beforeMove = savedApps();
        confirmPressed = false;
        hint.setVisibility(View.VISIBLE);
        buildRows(pkg);
    }

    private void moveBy(int step) {
        List<String> visible = new ArrayList<>(shown);
        int from = visible.indexOf(moving);
        int to = Math.max(0, Math.min(visible.size() - 1, from + step));
        if (from < 0 || from == to) {
            return;
        }
        String target = visible.get(to);
        List<String> apps = savedApps();
        apps.remove(moving);
        apps.add(apps.indexOf(target) + (to > from ? 1 : 0), moving);
        save(apps);
        buildRows(moving);
    }

    private void endMove(boolean keep) {
        if (moving == null) {
            return;
        }
        String pkg = moving;
        moving = null;
        if (!keep) {
            save(beforeMove);
        }
        hint.setVisibility(View.INVISIBLE);
        buildRows(pkg);
    }

    /** Alle startbaren Apps; jede Aenderung wird sofort gespeichert. */
    private void showPicker() {
        PackageManager pm = getPackageManager();
        Map<String, String> names = new HashMap<>();
        for (String category : new String[]{
                Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER}) {
            Intent query = new Intent(Intent.ACTION_MAIN).addCategory(category);
            for (ResolveInfo found : pm.queryIntentActivities(query, 0)) {
                String pkg = found.activityInfo.packageName;
                if (!pkg.equals(getPackageName()) && !IN_SIDEBAR.contains(pkg)
                        && !names.containsKey(pkg)) {
                    names.put(pkg, tiles.name(pkg).toString());
                }
            }
        }
        List<String> packages = new ArrayList<>(names.keySet());
        packages.sort((a, b) -> names.get(a).compareToIgnoreCase(names.get(b)));

        overlays.picker(packages, savedApps(), pkg -> {
            List<String> apps = savedApps();
            boolean show = !apps.remove(pkg);
            if (show) {
                apps.add(pkg);
            }
            save(apps);
            return show;
        }, () -> {
            buildRows(null);
        });
    }

    private int dp(float value) {
        return tiles.dp(value);
    }
}
