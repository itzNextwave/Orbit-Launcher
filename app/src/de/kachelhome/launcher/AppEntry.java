package de.kachelhome.launcher;

/** Ein Eintrag aus catalog.json. */
final class AppEntry {
    String id;
    String pkg;
    String name;
    String description;
    String versionName;
    int versionCode;
    long size;
    String sha256;
    String apk;    // Pfad relativ zu Config.BASE
    String banner; // Pfad relativ zu Config.BASE, darf fehlen
}
