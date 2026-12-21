package it.verbale;

import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import it.verbale.core.Adts;
import it.verbale.core.Api;
import it.verbale.core.Mp3;
import it.verbale.core.Providers;
import java.io.*;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Importa e trascrive in background, una registrazione alla volta. */
public class ProcessService extends Service {
    static final Set<String> BUSY = Collections.synchronizedSet(new HashSet<String>());
    private static final int FRAMES_10_MIN = 9375;   // 10 min a 16 kHz
    private static final long WHOLE = 20_000_000;    // sotto questa misura il file si manda intero

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private PowerManager.WakeLock lock;
    private int pending;
    private int lastStartId;

    static void enqueue(Context c, File dir, String language) {
        if (!BUSY.add(dir.getName())) return;
        try { Store.write(dir, "lang.txt", language); } catch (Exception ignored) { }
        status(dir, "In coda…");
        Notify.startService(c, new Intent(c, ProcessService.class)
                .putExtra("id", dir.getName()).putExtra("language", language));
    }

    /** Copia nell'app un file audio scelto o condiviso, poi lo trascrive. */
    static void enqueueImport(Context c, Uri uri, String language) {
        File dir = Store.create(c);
        BUSY.add(dir.getName());
        try {
            Store.write(dir, "imported", "");
            Store.write(dir, "lang.txt", language);
        } catch (Exception ignored) { }
        status(dir, "In coda…");
        // il permesso di lettura passa al servizio, così vale anche se si chiude la schermata
        try {
            Notify.startService(c, new Intent(c, ProcessService.class).setData(uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    .putExtra("id", dir.getName()).putExtra("language", language));
        } catch (RuntimeException e) {
            BUSY.remove(dir.getName());
            Store.delete(dir);
            throw e;
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(2, Notify.builder(this, "work", "Elaborazione", false)
                .setContentTitle("Trascrivo la registrazione…").setOngoing(true).setProgress(0, 0, true).build());
        if (intent == null) { stopSelf(); return START_NOT_STICKY; }
        if (lock == null) {
            lock = ((PowerManager) getSystemService(Context.POWER_SERVICE))
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "verbale:work");
            lock.setReferenceCounted(false);
        }
        lock.acquire(2 * 60 * 60 * 1000L);
        final File dir = new File(Store.root(this), intent.getStringExtra("id"));
        final String language = intent.getStringExtra("language");
        final Uri source = intent.getData();
        pending++;
        lastStartId = startId;
        worker.execute(new Runnable() {
            @Override public void run() {
                process(dir, language, source);
                main.post(new Runnable() {
                    @Override public void run() {
                        if (--pending == 0) {
                            if (lock.isHeld()) lock.release();
                            stopForeground(true);
                            stopSelf(lastStartId);
                        }
                    }
                });
            }
        });
        return START_NOT_STICKY;
    }

    private void process(File dir, String language, Uri source) {
        String result;
        try {
            if (source != null) {
                status(dir, "Importo il file…");
                copy(source, dir);
            }
            status(dir, "Trascrivo…");
            transcribe(new Config(this), dir, language);
            status(dir, "");
            result = "Trascrizione pronta";
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            status(dir, "Errore: " + message);
            result = "Trascrizione non riuscita";
        } finally {
            BUSY.remove(dir.getName());
        }
        int id = dir.getName().hashCode();
        ((NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE)).notify(id,
                Notify.builder(this, "done", "Trascrizioni pronte", true)
                        .setContentTitle(result)
                        .setContentText(Store.title(dir))
                        .setAutoCancel(true)
                        .setContentIntent(Notify.open(this,
                                new Intent(this, DetailActivity.class).putExtra("id", dir.getName()), id))
                        .build());
    }

    private void copy(Uri uri, File dir) throws Exception {
        String name = null;
        try (Cursor q = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (q != null && q.moveToFirst()) name = q.getString(0);
        } catch (RuntimeException ignored) { }
        if (name == null) name = "Audio importato";
        int dot = name.lastIndexOf('.');
        String ext = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.US);
        if (!ext.matches("[a-z0-9]{2,5}")) {
            ext = MimeTypeMap.getSingleton().getExtensionFromMimeType(getContentResolver().getType(uri));
            if (ext == null) ext = "bin";
            dot = -1;
        }
        // se intanto è stato rinominato, il nome scelto resta
        if (Store.read(dir, "title.txt").isEmpty()) {
            Store.write(dir, "title.txt", dot > 0 ? name.substring(0, dot) : name);
        }

        File tmp = new File(dir, "audio.tmp");
        try (InputStream in = getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(tmp)) {
            if (in == null) throw new IOException("Il file non si apre");
            byte[] buf = new byte[64 * 1024];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        } catch (SecurityException e) {
            tmp.delete();
            throw new IOException("Android non permette di leggere questo file");
        } catch (IOException e) {
            tmp.delete();
            throw e;
        }
        File audio = new File(dir, "audio." + ext);
        if (tmp.length() == 0 || !tmp.renameTo(audio)) {
            tmp.delete();
            throw new IOException("Il file è vuoto o non si può copiare");
        }
        MediaMetadataRetriever meta = new MediaMetadataRetriever();
        try {
            meta.setDataSource(audio.getAbsolutePath());
            long ms = Long.parseLong(meta.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            Store.write(dir, "duration.txt", String.valueOf(ms / 1000));
        } catch (RuntimeException ignored) {
            // durata sconosciuta: si trascrive lo stesso
        } finally {
            try { meta.release(); } catch (Exception ignored) { }
        }
    }

    /** Pezzi pronti da mandare ai servizi che hanno un limite di dimensione. */
    private static List<File> pieces(File audio, File work, String service) throws Exception {
        if (audio.length() <= WHOLE) return Collections.singletonList(audio);
        List<File> parts = audio.getName().endsWith(".mp3") ? Mp3.split(audio, work, 600)
                : audio.getName().matches(".*\\.(m4a|mp4|aac)") ? M4a.split(audio, work, 600)
                : Collections.<File>emptyList();
        if (parts.isEmpty()) {
            throw new Exception("Questo file è troppo grande per " + service + ". Convertilo in MP3 o usa Deepgram.");
        }
        return parts;
    }

    private void transcribe(Config cfg, File dir, String language) throws Exception {
        File audio = Store.audio(dir);
        if (audio == null) throw new Exception("Manca l'audio. Elimina questa voce e importa di nuovo il file.");
        Providers.Provider t = cfg.transcriber();
        String key = cfg.key(cfg.keyId(t));
        if (key.isEmpty()) throw new Exception("Manca la chiave API. Aggiungila in Impostazioni, poi trascrivi di nuovo.");
        String base = checkUrl(cfg.baseUrl(t));
        String model = cfg.model(t);
        if (t.kind.equals("deepgram")) {
            save(dir, Api.deepgram(base, key, model, language, audio));
            return;
        }
        // Gli altri hanno limiti di dimensione: pezzi da 10 minuti. I pezzi già fatti restano salvati.
        File work = new File(dir, "work-" + Integer.toHexString((base + model + language).hashCode()));
        work.mkdirs();
        boolean imported = Store.imported(dir);
        List<File> parts = imported ? pieces(audio, work, t.name) : Adts.split(audio, work, FRAMES_10_MIN);
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            status(dir, "Trascrivo la parte " + (i + 1) + " di " + parts.size() + "…");
            String done = "text" + i + ".txt";
            if (!new File(work, done).exists()) {
                File send = parts.get(i);
                if (!imported) {
                    send = new File(work, "part" + i + ".m4a");
                    M4a.convert(parts.get(i), send);
                }
                Store.write(work, done, Api.openaiTranscribe(base, key, model, language, send));
                if (!imported) send.delete();
            }
            if (text.length() > 0) text.append("\n\n");
            text.append(Store.read(work, done));
        }
        save(dir, text.toString());
        Store.delete(work);
    }

    private void save(File dir, String text) throws Exception {
        if (text.trim().isEmpty()) throw new Exception("Nessun parlato riconosciuto nell'audio");
        Store.write(dir, "transcript.txt", text);
    }

    private static String checkUrl(String url) throws Exception {
        if (!url.startsWith("https://")) throw new Exception("L'indirizzo del servizio deve iniziare con https://");
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static void status(File dir, String s) {
        try { Store.write(dir, "status.txt", s); } catch (Exception ignored) { }
    }

    @Override public void onDestroy() {
        worker.shutdown();
        if (lock != null && lock.isHeld()) lock.release();
        super.onDestroy();
    }
}
