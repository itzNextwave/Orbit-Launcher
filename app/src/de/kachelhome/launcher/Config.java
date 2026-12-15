package de.kachelhome.launcher;

/** Woher der in Orbit eingebaute Store seine Daten holt und wem er traut. */
final class Config {

    /** Ordner mit catalog.json, apks/ und banners/ im Repository. */
    static final String BASE = "https://raw.githubusercontent.com/itzNextwave/Orbit-Launcher/main/store/";

    /** Nur diese Pakete darf der Store installieren. */
    static final String PACKAGE_PREFIX = "de.kachelhome.";

    /**
     * SHA-256 des Signaturzertifikats, mit dem alle Orbit-Apps signiert sind. Eine heruntergeladene
     * App wird nur installiert, wenn sie mit genau diesem Zertifikat signiert ist, auch dann,
     * wenn jemand den Katalog im Repository veraendert.
     */
    static final String CERT_SHA256 = "61f65833f5bab5d563542f1196fc634c0b5a92b5de0465c0dc8ca830bd762080";

    private Config() {
    }
}
