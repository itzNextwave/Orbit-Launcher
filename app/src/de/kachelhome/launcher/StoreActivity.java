package de.kachelhome.launcher;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Der Orbit Store, Teil von Orbit: zeigt die Apps aus dem Katalog und installiert oder aktualisiert sie. */
public class StoreActivity extends Activity {

    private static final int GROUND = 0xFF141418;
    private static final int GREEN = 0xFF30D158;

    /** Mit true gestartet: der Store zeigt zuerst auf Orbits eigenes Update. */
    static final String EXTRA_UPDATE = "update";

    private enum Kind { UPDATE, INSTALL, OPEN, CURRENT }

    private final boolean german = "de".equals(Locale.getDefault().getLanguage());
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService network = Executors.newSingleThreadExecutor();
    private final List<Row> rows = new ArrayList<>();

    private LinearLayout list;
    private ScrollView scroll;
    private TextView subtitle;
    private boolean busy;
    private Row working;

    /** Eine Zeile der Liste. */
    private final class Row {
        final AppEntry app;
        LinearLayout view;
        TextView name;
        TextView detail;
        TextView status;
        ImageView banner;
        String transient_; // laufende Meldung, z. B. Fortschritt

        Row(AppEntry app) {
            this.app = app;
        }
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildLayout();
        InstallReceiver.listener = (ok, message) -> main.post(() -> installFinished(ok, message));
        load();
    }

    private void buildLayout() {
        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundColor(GROUND);
        addBackdrop(frame);

        // Wie in Orbits Menues: eine schmale, mittige Spalte mit kleiner Schrift.
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(0, dp(30), 0, 0);

        TextView title = text("Orbit Store", 24, Color.WHITE, 700);
        column.addView(title);
        subtitle = text(german ? "Lädt …" : "Loading …", 13, 0xB3FFFFFF, 400);
        subtitle.setPadding(0, dp(4), 0, dp(12));
        column.addView(subtitle);

        scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(0, dp(2), 0, dp(24));
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        column.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        int width = Math.min(dp(620), getResources().getDisplayMetrics().widthPixels - dp(48));
        frame.addView(column, new FrameLayout.LayoutParams(
                width, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL));
        setContentView(frame);
    }

    /** Hintergrund wie in Orbit: der gewaehlte Hintergrund, stark abgedunkelt. */
    private void addBackdrop(FrameLayout frame) {
        if (Glass.backdrop() == 0) {
            return;
        }
        ImageView backdrop = new ImageView(this);
        backdrop.setImageResource(Glass.backdrop());
        backdrop.setScaleType(ImageView.ScaleType.CENTER_CROP);
        backdrop.setColorFilter(0xB8000000);
        frame.addView(backdrop, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected void onDestroy() {
        InstallReceiver.listener = null;
        network.shutdownNow();
        super.onDestroy();
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (Row row : rows) {
            update(row);
        }
    }

    // ---- Katalog --------------------------------------------------------------------------

    private void load() {
        subtitle.setText(german ? "Lädt …" : "Loading …");
        subtitle.setTextColor(0xB3FFFFFF);
        list.removeAllViews();
        rows.clear();
        network.execute(() -> {
            try {
                List<AppEntry> apps = Net.catalog();
                main.post(() -> show(apps));
            } catch (Exception e) {
                main.post(() -> failed(e));
            }
        });
    }

    private void failed(Exception e) {
        subtitle.setText((german ? "Der Store ist nicht erreichbar (" : "The store is not reachable (")
                + e.getMessage() + ")");
        subtitle.setTextColor(0xFFFF453A);
        list.removeAllViews();
        TextView retry = text(german ? "Erneut versuchen" : "Try again", 14, Color.WHITE, 600);
        retry.setPadding(dp(18), dp(10), dp(18), dp(10));
        pill(retry, 0x33FFFFFF);
        retry.setFocusable(true);
        retry.setClickable(true);
        retry.setDefaultFocusHighlightEnabled(false);
        retry.setOnFocusChangeListener((v, has) -> {
            pill(retry, has ? 0xF2FFFFFF : 0x33FFFFFF);
            retry.setTextColor(has ? 0xFF111114 : Color.WHITE);
        });
        retry.setOnClickListener(v -> load());
        list.addView(retry, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        retry.requestFocus();
    }

    private void show(List<AppEntry> apps) {
        list.removeAllViews();
        rows.clear();
        for (AppEntry app : apps) {
            rows.add(new Row(app));
        }
        // Updates zuerst, dann neue Apps, dann bereits aktuelle.
        rows.sort((a, b) -> Integer.compare(rank(a), rank(b)));
        int updates = 0;
        for (Row row : rows) {
            if (kind(row.app) == Kind.UPDATE) {
                updates++;
            }
            build(row);
            list.addView(row.view);
        }
        subtitle.setTextColor(0xB3FFFFFF);
        subtitle.setText(updates > 0
                ? (german ? updates + (updates == 1 ? " Update verfügbar" : " Updates verfügbar")
                : updates + (updates == 1 ? " update available" : " updates available"))
                : (german ? "Alles aktuell. Neue Apps findest du hier." : "Everything is up to date."));
        Row target = rows.isEmpty() ? null : rows.get(0);
        if (getIntent().getBooleanExtra(EXTRA_UPDATE, false)) {
            // Vom Update-Knopf in Orbit: gleich auf Orbits eigenes Update zeigen, falls es eins gibt.
            for (Row row : rows) {
                if (row.app.pkg.equals(getPackageName()) && kind(row.app) == Kind.UPDATE) {
                    target = row;
                    break;
                }
            }
        }
        if (target != null) {
            target.view.requestFocus();
        }
    }

    private int rank(Row row) {
        switch (kind(row.app)) {
            case UPDATE:
                return 0;
            case INSTALL:
                return 1;
            default:
                return 2;
        }
    }

    // ---- Zeilen ---------------------------------------------------------------------------

    private void build(Row row) {
        AppEntry app = row.app;
        LinearLayout view = new LinearLayout(this);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        view.setPadding(dp(10), dp(10), dp(16), dp(10));
        view.setFocusable(true);
        view.setClickable(true);
        view.setDefaultFocusHighlightEnabled(false);
        LinearLayout.LayoutParams at = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        at.setMargins(0, 0, 0, dp(8));
        view.setLayoutParams(at);

        row.banner = new ImageView(this);
        row.banner.setScaleType(ImageView.ScaleType.CENTER_CROP);
        row.banner.setBackgroundColor(0xFF1D1D23);
        row.banner.setClipToOutline(true);
        row.banner.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View v, Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), dp(8));
            }
        });
        view.addView(row.banner, new LinearLayout.LayoutParams(dp(128), dp(72)));

        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(dp(14), 0, dp(10), 0);
        row.name = text(app.name, 17, Color.WHITE, 700);
        TextView description = text(app.description, 12, 0xCCFFFFFF, 400);
        description.setMaxLines(2);
        description.setPadding(0, dp(2), 0, 0);
        row.detail = text("", 11, 0x99FFFFFF, 600);
        row.detail.setPadding(0, dp(4), 0, 0);
        info.addView(row.name);
        info.addView(description);
        info.addView(row.detail);
        view.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.status = text("", 13, Color.WHITE, 700);
        row.status.setGravity(Gravity.CENTER);
        row.status.setPadding(dp(16), dp(8), dp(16), dp(8));
        view.addView(row.status, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        row.view = view;
        view.setTag(description);
        view.setOnFocusChangeListener((v, has) -> {
            restyle(row, has); // kein Vergroessern: der Scroll-Bereich wuerde die Zeile abschneiden
        });
        view.setOnClickListener(v -> act(row));
        update(row);

        if (!app.banner.isEmpty()) {
            network.execute(() -> {
                try {
                    byte[] data = Net.banner(app.banner);
                    Bitmap bitmap = BitmapFactory.decodeByteArray(data, 0, data.length);
                    if (bitmap != null) {
                        main.post(() -> row.banner.setImageBitmap(bitmap));
                    }
                } catch (Exception ignored) {
                    // Ohne Bild bleibt eine dunkle Flaeche; die App ist trotzdem nutzbar.
                }
            });
        }
    }

    private void update(Row row) {
        if (row.view == null) {
            return;
        }
        String installed = installedName(row.app.pkg);
        row.detail.setText((german ? "Version " : "Version ") + row.app.versionName
                + "  ·  " + size(row.app.size)
                + (installed != null && kind(row.app) == Kind.UPDATE
                ? (german ? "  ·  installiert: " : "  ·  installed: ") + installed : ""));
        String label;
        if (row.transient_ != null) {
            label = row.transient_;
        } else {
            switch (kind(row.app)) {
                case UPDATE:
                    label = german ? "Aktualisieren" : "Update";
                    break;
                case INSTALL:
                    label = german ? "Installieren" : "Install";
                    break;
                case OPEN:
                    label = german ? "Öffnen" : "Open";
                    break;
                default:
                    label = german ? "Aktuell" : "Up to date";
            }
        }
        row.status.setText(label);
        restyle(row, row.view.hasFocus());
    }

    private void restyle(Row row, boolean focused) {
        GradientDrawable ground = new GradientDrawable();
        ground.setCornerRadius(dp(16));
        ground.setColor(focused ? 0xF2FFFFFF : 0x1FFFFFFF);
        row.view.setBackground(ground);
        row.name.setTextColor(focused ? 0xFF111114 : Color.WHITE);
        ((TextView) row.view.getTag()).setTextColor(focused ? 0xB3111114 : 0xCCFFFFFF);
        row.detail.setTextColor(focused ? 0x99111114 : 0x99FFFFFF);
        boolean action = kind(row.app) == Kind.UPDATE || kind(row.app) == Kind.INSTALL;
        pill(row.status, action ? GREEN : (focused ? 0x1F000000 : 0x33FFFFFF));
        row.status.setTextColor(action ? 0xFF06210D : (focused ? 0xFF111114 : Color.WHITE));
    }

    // ---- Aktionen -------------------------------------------------------------------------

    private void act(Row row) {
        if (busy) {
            return;
        }
        switch (kind(row.app)) {
            case OPEN:
                Intent open = getPackageManager().getLeanbackLaunchIntentForPackage(row.app.pkg);
                if (open != null) {
                    startActivity(open);
                }
                return;
            case CURRENT:
                return;
            default:
                start(row);
        }
    }

    private void start(Row row) {
        if (!getPackageManager().canRequestPackageInstalls()) {
            // Das muss auf dem Fernseher selbst erlaubt werden; Orbit aendert das nicht.
            subtitle.setTextColor(0xFFFFD60A);
            subtitle.setText(german
                    ? "Erlaube Orbit zuerst das Installieren von Apps, dann geh zurück und drücke OK noch einmal."
                    : "Allow Orbit to install apps first, then come back and press OK again.");
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName())));
            } catch (RuntimeException e) {
                subtitle.setText(german
                        ? "Öffne Android-Einstellungen, Apps, Spezieller App-Zugriff, Unbekannte Apps installieren, und erlaube Orbit."
                        : "Open Android settings, Apps, Special app access, Install unknown apps, and allow Orbit.");
            }
            return;
        }
        busy = true;
        working = row;
        subtitle.setTextColor(0xB3FFFFFF);
        subtitle.setText(german ? "Bitte warten, Android fragt gleich noch einmal nach." 
                : "Please wait, Android will ask once more.");
        progress(row, 0, 1);
        File dir = new File(getCacheDir(), "dl");
        dir.mkdirs();
        File apk = new File(dir, row.app.pkg + ".apk");
        new Thread(() -> {
            try {
                int[] last = {-1};
                Net.download(row.app.apk, apk, row.app.size, (done, total) -> {
                    int percent = (int) (done * 100 / Math.max(1, total));
                    if (percent != last[0]) {
                        last[0] = percent;
                        main.post(() -> progress(row, done, total));
                    }
                });
                main.post(() -> label(row, german ? "Prüft …" : "Checking …"));
                Installer.verify(this, row.app, apk);
                main.post(() -> label(row, german ? "Installiert …" : "Installing …"));
                Installer.install(this, row.app, apk);
            } catch (Exception e) {
                main.post(() -> installFailed(row, e.getMessage()));
            } finally {
                apk.delete();
            }
        }).start();
    }

    private void progress(Row row, long done, long total) {
        label(row, (german ? "Lädt " : "Loading ") + (done * 100 / Math.max(1, total)) + " %");
    }

    private void label(Row row, String text) {
        row.transient_ = text;
        update(row);
    }

    /** Antwort des Paketinstallers: Der Dialog von Android ist durch oder abgebrochen. */
    private void installFinished(boolean ok, String message) {
        Row row = working;
        busy = false;
        working = null;
        if (row != null) {
            row.transient_ = null;
        }
        if (ok) {
            subtitle.setTextColor(GREEN);
            subtitle.setText(german ? "Installiert." : "Installed.");
        } else {
            subtitle.setTextColor(0xFFFF453A);
            subtitle.setText((german ? "Nicht installiert" : "Not installed")
                    + (message == null ? "" : ": " + message));
        }
        for (Row each : rows) {
            update(each);
        }
    }

    private void installFailed(Row row, String message) {
        busy = false;
        working = null;
        row.transient_ = null;
        subtitle.setTextColor(0xFFFF453A);
        subtitle.setText((german ? "Abgebrochen: " : "Stopped: ") + message);
        update(row);
    }

    // ---- Hilfen ---------------------------------------------------------------------------

    private long installedVersion(String pkg) {
        try {
            return getPackageManager().getPackageInfo(pkg, 0).getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            return -1;
        }
    }

    private String installedName(String pkg) {
        try {
            return getPackageManager().getPackageInfo(pkg, 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private Kind kind(AppEntry app) {
        long installed = installedVersion(app.pkg);
        if (installed < 0) {
            return Kind.INSTALL;
        }
        if (installed < app.versionCode) {
            return Kind.UPDATE;
        }
        boolean launchable = !app.pkg.equals(getPackageName())
                && getPackageManager().getLeanbackLaunchIntentForPackage(app.pkg) != null;
        return launchable ? Kind.OPEN : Kind.CURRENT;
    }

    private String size(long bytes) {
        return bytes >= 1024 * 1024
                ? String.format(Locale.ROOT, "%.1f MB", bytes / 1048576f)
                : Math.max(1, bytes / 1024) + " KB";
    }

    private TextView text(String value, int size, int color, int weight) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTypeface(Typeface.create(Typeface.SANS_SERIF, weight, false));
        return view;
    }

    private void pill(TextView view, int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(24));
        shape.setColor(color);
        view.setBackground(shape);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
