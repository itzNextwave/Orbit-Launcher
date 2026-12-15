package de.kachelhome.launcher;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Netzzugriff: nur HTTPS, nur der Ordner aus Config.BASE. */
final class Net {

    interface Progress {
        void at(long done, long total);
    }

    private static final int MAX_CATALOG = 256 * 1024;
    private static final int MAX_BANNER = 2 * 1024 * 1024;
    private static final long MAX_APK = 64L * 1024 * 1024;

    private Net() {
    }

    /** Die Apps fuer den Store; Orbit selbst steht getrennt als "launcher" und nur fuer Updates da. */
    static final class Catalog {
        final List<AppEntry> apps = new ArrayList<>();
        AppEntry launcher;
    }

    static Catalog catalog() throws IOException, JSONException {
        JSONObject root = new JSONObject(new String(
                bytes("catalog.json", MAX_CATALOG), StandardCharsets.UTF_8));
        if (root.optInt("schema") != 1) {
            throw new IOException("Unbekanntes Katalogformat");
        }
        Catalog catalog = new Catalog();
        JSONArray list = root.getJSONArray("apps");
        for (int i = 0; i < list.length(); i++) {
            AppEntry app = entry(list.getJSONObject(i));
            if (app != null) {
                catalog.apps.add(app);
            }
        }
        JSONObject launcher = root.optJSONObject("launcher");
        if (launcher != null) {
            catalog.launcher = entry(launcher);
        }
        return catalog;
    }

    /** Liest einen Eintrag; Fremdes und seltsame Pfade liefern null und werden nie angezeigt. */
    private static AppEntry entry(JSONObject o) throws JSONException {
        AppEntry app = new AppEntry();
        app.id = o.getString("id");
        app.pkg = o.getString("package");
        app.name = o.getString("name");
        app.description = o.optString("description", "");
        app.versionName = o.getString("versionName");
        app.versionCode = o.getInt("versionCode");
        app.size = o.getLong("size");
        app.sha256 = o.getString("sha256").toLowerCase();
        app.apk = o.getString("apk");
        app.banner = o.optString("banner", "");
        boolean fine = app.pkg.startsWith(Config.PACKAGE_PREFIX) && safe(app.apk)
                && (app.banner.isEmpty() || safe(app.banner))
                && app.sha256.matches("[0-9a-f]{64}") && app.size > 0 && app.size <= MAX_APK;
        return fine ? app : null;
    }

    static byte[] banner(String path) throws IOException {
        return bytes(path, MAX_BANNER);
    }

    /** Laedt eine APK in die Datei und meldet den Fortschritt. */
    static void download(String path, File target, long expected, Progress progress)
            throws IOException {
        HttpURLConnection connection = open(path);
        try (InputStream in = connection.getInputStream();
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[16 * 1024];
            long done = 0;
            int n;
            while ((n = in.read(buffer)) > 0) {
                done += n;
                if (done > expected + 1024 || done > MAX_APK) {
                    throw new IOException("Datei ist groesser als im Katalog angegeben");
                }
                out.write(buffer, 0, n);
                progress.at(done, expected);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static boolean safe(String path) {
        return !path.isEmpty() && !path.startsWith("/") && !path.contains("..")
                && !path.contains(":") && !path.contains("\\");
    }

    private static byte[] bytes(String path, int max) throws IOException {
        HttpURLConnection connection = open(path);
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
                if (out.size() > max) {
                    throw new IOException("Antwort zu gross");
                }
            }
            return out.toByteArray();
        } finally {
            connection.disconnect();
        }
    }

    private static HttpURLConnection open(String path) throws IOException {
        if (!safe(path)) {
            throw new IOException("Ungueltiger Pfad");
        }
        // Der Katalog bekommt einen Minuten-Zaehler, damit GitHubs Zwischenspeicher
        // (rund 5 Minuten) neue Versionen nicht verzoegert.
        String fresh = "catalog.json".equals(path) ? "?t=" + System.currentTimeMillis() / 60000 : "";
        URL url = new URL(Config.BASE + path + fresh);
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(20000);
        connection.setRequestProperty("User-Agent", "OrbitStore");
        int code = connection.getResponseCode();
        if (code != HttpURLConnection.HTTP_OK) {
            connection.disconnect();
            throw new IOException("HTTP " + code);
        }
        if (!"https".equals(connection.getURL().getProtocol())) {
            connection.disconnect();
            throw new IOException("Nur HTTPS erlaubt");
        }
        return connection;
    }
}
