package de.kachelhome.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.List;

/**
 * Bis zu vier Nutzer. Jeder hat Name, Bild, Hintergrund, Sprache, App-Auswahl, Reihenfolge und eigene App-Namen.
 * Profil 0 verwendet die bisherigen Schluessel ohne Zusatz: vorhandene Einstellungen bleiben.
 */
final class Profiles {

    static final int MAX = 4;
    static final String APPS = "apps";
    static final String WALLPAPER = "wallpaper";
    static final String NAME = "name";
    static final String PICTURE = "picture";
    private static final String LIST = "profiles";
    private static final String CURRENT = "current";
    static final String LANGUAGE = "language";
    private static final String ASK_ON_WAKE = "ask_on_wake";
    private static final String SOUNDS = "sounds";
    private static final String PIN = "pin";

    private final Context context;
    final SharedPreferences prefs;

    Profiles(Context context, SharedPreferences prefs) {
        this.context = context;
        this.prefs = prefs;
    }

    List<Integer> ids() {
        List<Integer> ids = new ArrayList<>();
        for (String id : prefs.getString(LIST, "0").split(",")) {
            ids.add(Integer.parseInt(id));
        }
        return ids;
    }

    int current() {
        int current = prefs.getInt(CURRENT, 0);
        return ids().contains(current) ? current : ids().get(0);
    }

    void select(int id) {
        prefs.edit().putInt(CURRENT, id).apply();
    }

    /** Sprache des aktiven Profils; ohne eigene Wahl gilt die fruehere gemeinsame. */
    boolean english() {
        String shared = prefs.getString(LANGUAGE, "de");
        return "en".equals(prefs.getString(key(LANGUAGE + "_p", current()), shared));
    }

    void setEnglish(boolean english) {
        prefs.edit().putString(key(LANGUAGE + "_p", current()), english ? "en" : "de").apply();
    }

    /** Nach dem Einschalten des Fernsehers fragen, wer schaut (gilt fuer alle Profile). */
    boolean askOnWake() {
        return prefs.getBoolean(ASK_ON_WAKE, true);
    }

    void setAskOnWake(boolean ask) {
        prefs.edit().putBoolean(ASK_ON_WAKE, ask).apply();
    }

    /** Menuetoene (gilt fuer alle Profile). */
    boolean sounds() {
        return prefs.getBoolean(SOUNDS, true);
    }

    void setSounds(boolean on) {
        prefs.edit().putBoolean(SOUNDS, on).apply();
    }

    boolean hasPin(int id) {
        return prefs.getString(key(PIN, id), null) != null;
    }

    /** Speichert nur Salz und Pruefsumme, nie die PIN selbst. */
    void setPin(int id, String pin) {
        byte[] salt = new byte[8];
        new SecureRandom().nextBytes(salt);
        String saltHex = hex(salt);
        prefs.edit().putString(key(PIN, id), saltHex + ":" + hash(saltHex, pin)).apply();
    }

    void clearPin(int id) {
        prefs.edit().remove(key(PIN, id)).apply();
    }

    boolean checkPin(int id, String pin) {
        String stored = prefs.getString(key(PIN, id), null);
        if (stored == null) {
            return true;
        }
        int split = stored.indexOf(':');
        if (split < 0) {
            return false;
        }
        String expected = stored.substring(split + 1);
        return MessageDigest.isEqual(expected.getBytes(), hash(stored.substring(0, split), pin).getBytes());
    }

    /** Mindestens ein Profil bleibt ohne PIN, damit man sich nie aussperrt. */
    boolean canLock(int id) {
        for (int other : ids()) {
            if (other != id && !hasPin(other)) {
                return true;
            }
        }
        return false;
    }

    /** Ein Profil ohne PIN darf nur gehen, wenn danach noch eines ohne PIN uebrig bleibt. */
    boolean canDelete(int id) {
        return hasPin(id) || canLock(id);
    }

    /** Erstes Profil ohne PIN, sonst das erste. */
    int firstOpen() {
        for (int id : ids()) {
            if (!hasPin(id)) {
                return id;
            }
        }
        return ids().get(0);
    }

    private static String hash(String salt, String pin) {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest((salt + ":" + pin).getBytes()));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) {
            out.append(String.format("%02x", b));
        }
        return out.toString();
    }

    /** Schluessel eines Werts fuer dieses Profil. */
    static String key(String base, int id) {
        return id == 0 ? base : base + "_" + id;
    }

    static String namesFile(int id) {
        return key("names", id);
    }

    String name(int id) {
        String fallback = L.t("Nutzer", "User") + (id == 0 ? "" : " " + (id + 1));
        return prefs.getString(key(NAME, id), fallback);
    }

    void rename(int id, String name) {
        String own = name.trim();
        if (own.isEmpty()) {
            prefs.edit().remove(key(NAME, id)).apply();
        } else {
            prefs.edit().putString(key(NAME, id), own).apply();
        }
    }

    int picture(int id) {
        int picture = prefs.getInt(key(PICTURE, id), 0);
        return picture >= 0 && picture < Overlays.PICTURES ? picture : 1;
    }

    void setPicture(int id, int picture) {
        prefs.edit().putInt(key(PICTURE, id), picture).apply();
    }

    /** Neues Profil mit Standardfigur; Apps und Hintergrund wie beim aktuellen Profil. */
    int add() {
        List<Integer> ids = ids();
        int id = 0;
        while (ids.contains(id)) {
            id++;
        }
        int from = current();
        SharedPreferences.Editor edit = prefs.edit();
        String apps = prefs.getString(key(APPS, from), null);
        if (apps != null) {
            edit.putString(key(APPS, id), apps);
        }
        String wallpaper = prefs.getString(key(WALLPAPER, from), null);
        if (wallpaper != null) {
            edit.putString(key(WALLPAPER, id), wallpaper);
        }
        edit.putString(key(LANGUAGE + "_p", id), english() ? "en" : "de");
        edit.putInt(key(PICTURE, id), 1);
        ids.add(id);
        edit.putString(LIST, join(ids)).apply();
        return id;
    }

    /** Das letzte Profil bleibt immer bestehen. */
    void delete(int id) {
        List<Integer> ids = ids();
        if (ids.size() < 2 || !ids.remove(Integer.valueOf(id))) {
            return;
        }
        prefs.edit()
                .remove(key(APPS, id)).remove(key(WALLPAPER, id))
                .remove(key(NAME, id)).remove(key(PICTURE, id))
                .remove(key(LANGUAGE + "_p", id)).remove(key(PIN, id))
                .putString(LIST, join(ids))
                .apply();
        context.getSharedPreferences(namesFile(id), Context.MODE_PRIVATE).edit().clear().apply();
    }

    private static String join(List<Integer> ids) {
        StringBuilder out = new StringBuilder();
        for (int id : ids) {
            out.append(out.length() == 0 ? "" : ",").append(id);
        }
        return out.toString();
    }
}
