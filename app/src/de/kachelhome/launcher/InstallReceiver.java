package de.kachelhome.launcher;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.util.Log;

/** Nimmt das Ergebnis des Paketinstallers entgegen. */
public class InstallReceiver extends BroadcastReceiver {

    interface Listener {
        void finished(boolean ok, String message);
    }

    /** Gesetzt, solange der Store sichtbar ist. */
    static volatile Listener listener;

    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        Log.i("OrbitInstall", "status=" + status + " "
                + intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            // Android zeigt seinen eigenen Dialog "Installieren?".
            Intent confirm = Build.VERSION.SDK_INT >= 33
                    ? intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class)
                    : intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) {
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(confirm);
            }
            return;
        }
        Listener now = listener;
        if (now != null) {
            now.finished(status == PackageInstaller.STATUS_SUCCESS,
                    intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
        }
    }
}
