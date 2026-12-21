package it.verbale;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.widget.Toast;
import it.verbale.core.Release;
import java.io.*;

/**
 * Cerca una versione nuova su GitHub e la installa sopra quella presente.
 * Android accetta l'aggiornamento solo se è firmato con la stessa chiave, e conserva i dati dell'app.
 */
final class Updater {
    static final String REPO = "danielegalasso/verbale";
    static final int PERMISSION = 77;
    private static final long EVERY = 6 * 60 * 60 * 1000L, LATER = 24 * 60 * 60 * 1000L;

    private static long lastCheck = -EVERY;
    private static Release waiting;   // in attesa del permesso di installare

    static String version(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "0";
        }
    }

    /** All'apertura dell'app: in silenzio se non c'è rete o se non c'è nulla di nuovo. */
    static void checkQuietly(Activity a) {
        if (busy() || SystemClock.elapsedRealtime() - lastCheck < EVERY) return;
        check(a, false);
    }

    static void check(final Activity a, final boolean asked) {
        if (asked) toast(a, "Controllo…");
        new Thread() {
            @Override public void run() {
                Release found = null;
                String error = null;
                try {
                    found = Release.latest(REPO);
                    lastCheck = SystemClock.elapsedRealtime();
                } catch (Exception e) {
                    error = "Non riesco a controllare: " + e.getMessage();
                }
                final Release r = found;
                final String problem = error;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (gone(a)) return;
                        if (r == null) {
                            if (asked) toast(a, problem);
                        } else if (!Release.newer(r.version, version(a))) {
                            if (asked) toast(a, "Hai già l'ultima versione");
                        } else if (asked || (!busy() && !postponed(a, r))) {
                            offer(a, r);
                        }
                    }
                });
            }
        }.start();
    }

    private static boolean postponed(Context c, Release r) {
        SharedPreferences p = new Config(c).p;
        long ago = System.currentTimeMillis() - p.getLong("update.laterAt", 0);
        return r.version.equals(p.getString("update.later", "")) && ago >= 0 && ago < LATER;
    }

    private static void offer(final Activity a, final Release r) {
        String notes = r.notes.length() > 600 ? r.notes.substring(0, 600) + "…" : r.notes;
        new AlertDialog.Builder(a)
                .setTitle("Vuoi aggiornare Verbale?")
                .setMessage("È uscita la versione " + r.version + "." + (notes.isEmpty() ? "" : "\n\n" + notes)
                        + "\n\nRegistrazioni, trascrizioni e chiavi restano al loro posto.")
                .setPositiveButton("Aggiorna", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { start(a, r); }
                })
                .setNegativeButton("Più tardi", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        new Config(a).p.edit().putString("update.later", r.version)
                                .putLong("update.laterAt", System.currentTimeMillis()).apply();
                    }
                })
                .show();
    }

    private static void start(final Activity a, final Release r) {
        if (allowed(a)) { download(a, r); return; }
        new AlertDialog.Builder(a)
                .setTitle("Serve un permesso")
                .setMessage("Android vuole che tu autorizzi Verbale a installare i suoi aggiornamenti. "
                        + "Attiva l'interruttore e torna indietro: si fa una volta sola.")
                .setPositiveButton("Apri", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        waiting = r;
                        try {
                            a.startActivityForResult(new Intent("android.settings.MANAGE_UNKNOWN_APP_SOURCES",
                                    Uri.parse("package:" + a.getPackageName())), PERMISSION);
                        } catch (RuntimeException e) {
                            toast(a, "Attiva \"Installa app sconosciute\" per Verbale dalle impostazioni di Android");
                        }
                    }
                })
                .setNegativeButton("Annulla", null)
                .show();
    }

    /** Da chiamare quando si torna dalla schermata del permesso. */
    static void resume(Activity a) {
        Release r = waiting;
        waiting = null;
        if (r != null && allowed(a)) download(a, r);
    }

    private static boolean allowed(Context c) {
        try {
            return (Boolean) PackageManager.class.getMethod("canRequestPackageInstalls").invoke(c.getPackageManager());
        } catch (Exception e) {
            return true;   // sarà Android a chiederlo
        }
    }

    private static void download(final Activity a, final Release r) {
        final ProgressDialog wait = new ProgressDialog(a);
        wait.setMessage("Scarico la versione " + r.version + "…");
        wait.setCancelable(false);
        wait.show();
        final Context app = a.getApplicationContext();
        new Thread() {
            @Override public void run() {
                String error = null;
                File apk = new File(app.getCacheDir(), "update.apk");
                try {
                    r.download(apk);
                    verify(app, apk);
                    // l'installazione chiude l'app: mai durante una registrazione
                    if (busy()) throw new IOException("aspetta la fine della registrazione o della trascrizione");
                    install(app, apk);
                } catch (Exception e) {
                    error = "Aggiornamento non riuscito: " + e.getMessage();
                } finally {
                    apk.delete();
                }
                final String problem = error;
                a.runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (!gone(a)) wait.dismiss();
                        if (problem != null) toast(app, problem);
                    }
                });
            }
        }.start();
    }

    private static void verify(Context c, File apk) throws Exception {
        PackageManager m = c.getPackageManager();
        PackageInfo next = m.getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        if (next == null || !c.getPackageName().equals(next.packageName)) throw new IOException("il file scaricato non è valido");
        if (next.versionCode <= m.getPackageInfo(c.getPackageName(), 0).versionCode) {
            throw new IOException("il file scaricato non è più recente");
        }
    }

    private static void install(Context c, File apk) throws IOException {
        PackageInstaller installer = c.getPackageManager().getPackageInstaller();
        for (PackageInstaller.SessionInfo old : installer.getMySessions()) {
            try { installer.abandonSession(old.getSessionId()); } catch (RuntimeException ignored) { }
        }
        PackageInstaller.SessionParams params =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        params.setAppPackageName(c.getPackageName());
        params.setSize(apk.length());
        if (Build.VERSION.SDK_INT >= 31) {
            // 2 = USER_ACTION_NOT_REQUIRED: dal secondo aggiornamento Android può evitare la conferma
            try {
                PackageInstaller.SessionParams.class.getMethod("setRequireUserAction", int.class).invoke(params, 2);
            } catch (Exception ignored) { }
        }
        PackageInstaller.Session session = installer.openSession(installer.createSession(params));
        try {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream out = session.openWrite("verbale.apk", 0, apk.length())) {
                byte[] buf = new byte[64 * 1024];
                for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
                session.fsync(out);
            }
            // 0x02000000 = FLAG_MUTABLE: Android deve poter aggiungere l'esito
            PendingIntent result = PendingIntent.getBroadcast(c, 0,
                    new Intent(c, UpdateReceiver.class).setAction(UpdateReceiver.RESULT),
                    PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? 0x02000000 : 0));
            session.commit(result.getIntentSender());
        } finally {
            session.close();
        }
    }

    private static boolean busy() { return RecordService.current != null || !ProcessService.BUSY.isEmpty(); }

    private static boolean gone(Activity a) { return a.isFinishing() || a.isDestroyed(); }

    private static void toast(Context c, String s) { Toast.makeText(c, s, Toast.LENGTH_LONG).show(); }
}
