package de.kachelhome.launcher;

/** Sprache der Oberflaeche, unabhaengig von der Sprache des Geraets. */
final class L {

    static boolean english;

    static String t(String german, String english) {
        return L.english ? english : german;
    }

    private L() {
    }
}
