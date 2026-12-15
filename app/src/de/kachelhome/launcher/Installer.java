package de.kachelhome.launcher;

import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;

/** Prueft eine geladene APK und uebergibt sie an Android. Android fragt danach selbst noch einmal. */
final class Installer {

    static final String ACTION = "de.kachelhome.launcher.INSTALL_RESULT";

    private Installer() {
    }

    /**
     * Sicherheitskette: Pruefsumme laut Katalog, richtiges Paket, richtige Version und dasselbe
     * Signaturzertifikat wie alle Orbit-Apps. Wirft eine Ausnahme, sobald etwas nicht stimmt.
     */
    static void verify(Context context, AppEntry app, File apk) throws IOException {
        if (apk.length() != app.size) {
            throw new IOException("Falsche Dateigroesse");
        }
        if (!sha256(apk).equals(app.sha256)) {
            throw new IOException("Pruefsumme stimmt nicht");
        }
        PackageInfo info = context.getPackageManager().getPackageArchiveInfo(
                apk.getAbsolutePath(), PackageManager.GET_SIGNING_CERTIFICATES);
        if (info == null || info.signingInfo == null) {
            throw new IOException("Datei ist keine gueltige App");
        }
        if (!app.pkg.equals(info.packageName)) {
            throw new IOException("Falsches Paket in der Datei");
        }
        if (info.getLongVersionCode() != app.versionCode) {
            throw new IOException("Falsche Version in der Datei");
        }
        if (info.signingInfo.hasMultipleSigners()) {
            throw new IOException("Mehrere Signaturen");
        }
        Signature[] signers = info.signingInfo.getApkContentsSigners();
        if (signers.length != 1 || !Config.CERT_SHA256.equals(sha256(signers[0].toByteArray()))) {
            throw new IOException("Signatur gehoert nicht zu Orbit");
        }
    }

    /** Uebergibt die geprueften Daten an den Paketinstaller; das Ergebnis kommt beim InstallReceiver an. */
    static void install(Context context, AppEntry app, File apk) throws IOException {
        PackageInstaller installer = context.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(app.pkg);
        params.setSize(apk.length());
        int id = installer.createSession(params);
        try (PackageInstaller.Session session = installer.openSession(id)) {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite(app.pkg + ".apk", 0, apk.length())) {
                byte[] buffer = new byte[64 * 1024];
                int n;
                while ((n = in.read(buffer)) > 0) {
                    out.write(buffer, 0, n);
                }
                session.fsync(out);
            }
            // Ausdruecklich an den Empfaenger gerichtet. Nur mit Aktion und Paket haette Android
            // die Rueckmeldung nirgends abgeliefert, weil der Empfaenger keinen intent-filter hat;
            // dann kaeme nie der Dialog "Installieren?".
            Intent result = new Intent(context, InstallReceiver.class).setAction(ACTION);
            PendingIntent pending = PendingIntent.getBroadcast(context, id, result,
                    PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            session.commit(pending.getIntentSender());
        } catch (IOException | RuntimeException e) {
            installer.abandonSession(id);
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        }
    }

    private static String sha256(File file) throws IOException {
        try (InputStream in = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[64 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0) {
                digest.update(buffer, 0, n);
            }
            return hex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static String sha256(byte[] data) throws IOException {
        try {
            return hex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder();
        for (byte b : bytes) {
            out.append(String.format("%02x", b));
        }
        return out.toString();
    }
}
