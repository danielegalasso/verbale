package it.verbale;

import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.widget.Toast;

/** Esito dell'installazione e avviso ad aggiornamento finito. */
public class UpdateReceiver extends BroadcastReceiver {
    static final String RESULT = "it.verbale.UPDATE_RESULT";

    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) {
            ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).notify(3,
                    Notify.builder(c, "update", "Aggiornamenti", true)
                            .setContentTitle("Verbale è aggiornato alla " + Updater.version(c))
                            .setContentText("Tocca per riaprirlo")
                            .setAutoCancel(true)
                            .setContentIntent(Notify.open(c, new Intent(c, MainActivity.class), 3))
                            .build());
            return;
        }
        if (!RESULT.equals(i.getAction())) return;
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm != null) c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS && status != PackageInstaller.STATUS_FAILURE_ABORTED) {
            Toast.makeText(c, "Aggiornamento non riuscito: "
                    + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE), Toast.LENGTH_LONG).show();
        }
    }
}
