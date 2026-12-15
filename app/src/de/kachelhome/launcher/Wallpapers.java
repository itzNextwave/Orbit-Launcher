package de.kachelhome.launcher;

/** Die waehlbaren Hintergruende; erzeugt von design/MakeWallpapers.java. */
final class Wallpapers {

    static final String[] IDS = {
            "karten", "daemmerung", "aurora", "wellen", "duenen",
            "kosmos", "lichter", "farben", "nacht", "glas",
            "berge", "ozean", "morgen", "wald", "graphit",
    };

    static String name(int index) {
        String[] names = L.english
                ? new String[]{"Cards", "Dusk", "Aurora", "Waves", "Dunes",
                        "Cosmos", "Lights", "Colors", "Night", "Glass",
                        "Mountains", "Ocean", "Morning", "Forest", "Graphite"}
                : new String[]{"Karten", "Dämmerung", "Polarlicht", "Wellen", "Dünen",
                        "Kosmos", "Lichter", "Farben", "Nacht", "Glas",
                        "Berge", "Ozean", "Morgen", "Wald", "Graphit"};
        return names[index];
    }

    static final int[] IMAGES = {
            R.drawable.bg_karten, R.drawable.bg_daemmerung, R.drawable.bg_aurora,
            R.drawable.bg_wellen, R.drawable.bg_duenen, R.drawable.bg_kosmos,
            R.drawable.bg_lichter, R.drawable.bg_farben, R.drawable.bg_nacht,
            R.drawable.bg_glas, R.drawable.bg_berge, R.drawable.bg_ozean,
            R.drawable.bg_morgen, R.drawable.bg_wald, R.drawable.bg_graphit,
    };
    static final int[] BLURS = {
            R.drawable.bg_karten_blur, R.drawable.bg_daemmerung_blur, R.drawable.bg_aurora_blur,
            R.drawable.bg_wellen_blur, R.drawable.bg_duenen_blur, R.drawable.bg_kosmos_blur,
            R.drawable.bg_lichter_blur, R.drawable.bg_farben_blur, R.drawable.bg_nacht_blur,
            R.drawable.bg_glas_blur, R.drawable.bg_berge_blur, R.drawable.bg_ozean_blur,
            R.drawable.bg_morgen_blur, R.drawable.bg_wald_blur, R.drawable.bg_graphit_blur,
    };

    /** Unbekannte oder fehlende Wahl ergibt den ersten Hintergrund. */
    static int index(String id) {
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) {
                return i;
            }
        }
        return 0;
    }

    private Wallpapers() {
    }
}
