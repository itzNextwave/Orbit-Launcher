package de.kachelhome.launcher;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import java.io.File;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Orbit aktualisiert sich selbst, ohne eigenen Bildschirm: nachsehen, laden, pruefen und an
 * Android uebergeben. Der Zustand erscheint als Wert der Zeile "Update" in den Orbit-Einstellungen.
 */
final class OrbitUpdater {

    private enum State {
        IDLE, CHECKING, CURRENT, AVAILABLE, DOWNLOADING, VERIFYING, INSTALLING, PERMISSION, FAILED
    }

    private static final String TAG = "OrbitUpdate";
    /** So lange gilt ein Ergebnis, bevor beim Oeffnen der Einstellungen neu nachgesehen wird. */
    private static final long FRESH_MS = 15 * 60 * 1000L;
    /** Kommt nach so langer Zeit keine Antwort von Android, darf man es noch einmal versuchen. */
    private static final long WAIT_MS = 45 * 1000L;

    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    private State state = State.IDLE;
    private int percent;
    private AppEntry latest;
    private String problem;
    private long checkedAt;
    private long installStarted;
    private Overlays.Item bound;

    OrbitUpdater(Context context) {
        this.context = context.getApplicationContext();
    }

    /** Die gerade sichtbare Menuezeile; sie zeigt jede Aenderung sofort. */
    void bind(Overlays.Item item) {
        bound = item;
    }

    void release() {
        bound = null;
        worker.shutdownNow();
    }

    // ---- Anzeige ----------------------------------------------------------------------------

    String label() {
        switch (state) {
            case CHECKING:
                return L.t("Sucht …", "Checking …");
            case CURRENT:
                return L.t("Aktuell", "Up to date");
            case AVAILABLE:
                return latest.versionName + L.t(" installieren", " install");
            case DOWNLOADING:
                return L.t("Lädt ", "Loading ") + percent + " %";
            case VERIFYING:
                return L.t("Prüft …", "Verifying …");
            case INSTALLING:
                return L.t("Bestätigen", "Confirm");
            case PERMISSION:
                return L.t("Erst erlauben", "Allow first");
            case FAILED:
                return L.t("Fehlgeschlagen", "Failed");
            default:
                return L.t("Prüfen", "Check");
        }
    }

    /** Erklaerung unter dem Menue, wenn etwas zu tun oder schiefgegangen ist. */
    String detail() {
        switch (state) {
            case PERMISSION:
                return problem != null ? problem : L.t(
                        "Erlaube Orbit in den Android-Einstellungen das Installieren von Apps. "
                                + "Geh dann zurück und drücke noch einmal auf Update.",
                        "Allow Orbit to install apps in the Android settings. Then come back "
                                + "and press Update again.");
            case INSTALLING:
                return L.t("Android fragt jetzt nach. Nach dem Bestätigen startet Orbit neu, "
                                + "drücke dann die Home-Taste.",
                        "Android will ask now. Orbit restarts after you confirm, then press the "
                                + "Home key.");
            case FAILED:
                return problem;
            default:
                return null;
        }
    }

    private void set(State next) {
        state = next;
        if (bound != null) {
            bound.setValue(label());
        }
    }

    private boolean busy() {
        return state == State.CHECKING || state == State.DOWNLOADING
                || state == State.VERIFYING || state == State.INSTALLING;
    }

    // ---- Nachsehen --------------------------------------------------------------------------

    /** "manual": der Nutzer hat gedrueckt, Fehler werden gezeigt. Sonst sieht Orbit still nach. */
    void check(boolean manual) {
        if (busy()) {
            return;
        }
        if (!manual) {
            boolean stale = System.currentTimeMillis() - checkedAt > FRESH_MS;
            boolean quiet = (state == State.IDLE || state == State.CURRENT
                    || state == State.AVAILABLE) && stale;
            if (!quiet) {
                return;
            }
        }
        set(State.CHECKING);
        worker.execute(() -> {
            try {
                AppEntry entry = Net.catalog().launcher;
                boolean newer = entry != null
                        && entry.pkg.equals(context.getPackageName())
                        && entry.versionCode > installedCode();
                main.post(() -> {
                    checkedAt = System.currentTimeMillis();
                    latest = newer ? entry : null;
                    problem = null;
                    set(newer ? State.AVAILABLE : State.CURRENT);
                });
            } catch (Exception e) {
                Log.w(TAG, "Nachsehen fehlgeschlagen", e);
                main.post(() -> {
                    if (manual) {
                        fail(L.t("Der Update-Server ist nicht erreichbar (",
                                "The update server is not reachable (") + e.getMessage() + ")");
                    } else {
                        checkedAt = System.currentTimeMillis(); // nicht bei jedem Menue neu fragen
                        set(State.IDLE);
                    }
                });
            }
        });
    }

    // ---- Knopf ------------------------------------------------------------------------------

    /** Ein Druck auf die Zeile: je nach Zustand nachsehen oder das Update installieren. */
    void press() {
        switch (state) {
            case AVAILABLE:
                install();
                break;
            case PERMISSION:
                if (!canInstall()) {
                    openInstallSettings();
                } else if (latest != null) {
                    install();
                } else {
                    check(true);
                }
                break;
            case INSTALLING:
                if (System.currentTimeMillis() - installStarted > WAIT_MS) {
                    set(latest != null ? State.AVAILABLE : State.IDLE); // erneut versuchen
                }
                break;
            case CHECKING:
            case DOWNLOADING:
            case VERIFYING:
                break;
            default:
                check(true);
        }
    }

    private void install() {
        AppEntry entry = latest;
        if (entry == null) {
            check(true);
            return;
        }
        if (!canInstall()) {
            problem = null;
            set(State.PERMISSION);
            openInstallSettings();
            return;
        }
        percent = 0;
        problem = null;
        set(State.DOWNLOADING);
        worker.execute(() -> {
            File dir = new File(context.getCacheDir(), "dl");
            dir.mkdirs();
            File apk = new File(dir, entry.pkg + ".apk");
            try {
                int[] last = {-1};
                Net.download(entry.apk, apk, entry.size, (done, total) -> {
                    int now = (int) (done * 100 / Math.max(1, total));
                    if (now != last[0]) {
                        last[0] = now;
                        main.post(() -> {
                            percent = now;
                            if (state == State.DOWNLOADING) {
                                set(State.DOWNLOADING);
                            }
                        });
                    }
                });
                main.post(() -> set(State.VERIFYING));
                Installer.verify(context, entry, apk);
                InstallReceiver.listener = (ok, message) -> main.post(() -> finished(ok, message));
                main.post(() -> {
                    installStarted = System.currentTimeMillis();
                    set(State.INSTALLING);
                });
                Installer.install(context, entry, apk);
            } catch (Exception e) {
                Log.w(TAG, "Installation fehlgeschlagen", e);
                InstallReceiver.listener = null;
                main.post(() -> fail(L.t("Update fehlgeschlagen: ", "Update failed: ")
                        + e.getMessage()));
            } finally {
                apk.delete();
            }
        });
    }

    /** Antwort des Paketinstallers, falls Orbit danach noch laeuft (beim Abbruch immer). */
    private void finished(boolean ok, String message) {
        if (state != State.INSTALLING) {
            return;
        }
        InstallReceiver.listener = null;
        if (ok) {
            problem = null;
            set(State.CURRENT);
        } else if (message != null && message.contains("ABORTED")) {
            fail(L.t("Installation abgebrochen.", "Installation cancelled."));
        } else {
            fail(L.t("Nicht installiert: ", "Not installed: ") + message);
        }
    }

    private void fail(String text) {
        problem = text;
        set(State.FAILED);
    }

    // ---- Hilfen -----------------------------------------------------------------------------

    private boolean canInstall() {
        return context.getPackageManager().canRequestPackageInstalls();
    }

    /** Das Recht gibt nur der Nutzer selbst in den Android-Einstellungen. */
    private void openInstallSettings() {
        problem = null;
        try {
            context.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.getPackageName()))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (RuntimeException e) {
            problem = L.t("Öffne Android-Einstellungen, Apps, Spezieller App-Zugriff, "
                            + "Unbekannte Apps installieren, und erlaube Orbit.",
                    "Open Android settings, Apps, Special app access, Install unknown apps, "
                            + "and allow Orbit.");
        }
        set(State.PERMISSION);
    }

    private long installedCode() {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0)
                    .getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return Long.MAX_VALUE; // nichts anbieten, wenn der eigene Stand unklar ist
        }
    }
}
