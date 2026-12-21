package it.verbale;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.MediaRecorder;
import android.os.BatteryManager;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.SystemClock;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;

/** Registra a schermo spento. Formato AAC/ADTS: il file resta leggibile anche se l'app viene chiusa. */
public class RecordService extends Service {
    static final String STOP = "it.verbale.STOP";
    static File current;
    static long startedAt;

    private static RecordService running;
    private MediaRecorder recorder;
    private int batteryAtStart;
    private PowerManager.WakeLock lock;

    /** Volume del microfono, da 0 a 32767, per il tracciato sullo schermo. */
    static int level() {
        RecordService s = running;
        if (s == null || s.recorder == null) return 0;
        try { return s.recorder.getMaxAmplitude(); } catch (RuntimeException e) { return 0; }
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && STOP.equals(intent.getAction())) {
            finish();
        } else if (recorder == null) {
            begin();
        }
        return START_NOT_STICKY;
    }

    private void begin() {
        PendingIntent stop = PendingIntent.getService(this, 1,
                new Intent(this, RecordService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        Notification n = Notify.builder(this, "rec", "Registrazione", false)
                .setContentTitle("Registrazione in corso")
                .setUsesChronometer(true)
                .setOngoing(true)
                .setContentIntent(Notify.open(this, new Intent(this, MainActivity.class), 0))
                .addAction(R.drawable.stat, "Stop", stop)
                .build();
        File dir = null;
        try {
            startForeground(1, n);
            dir = Store.create(this);
            recorder = new MediaRecorder();
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.AAC_ADTS);
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);
            recorder.setAudioChannels(1);
            recorder.setAudioSamplingRate(16000);
            recorder.setAudioEncodingBitRate(32000);   // circa 15 MB l'ora
            recorder.setOutputFile(new File(dir, "audio.aac").getAbsolutePath());
            recorder.setOnErrorListener(new MediaRecorder.OnErrorListener() {
                @Override public void onError(MediaRecorder r, int what, int extra) { finish(); }
            });
            recorder.prepare();
            recorder.start();
            lock = ((PowerManager) getSystemService(Context.POWER_SERVICE))
                    .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "verbale:rec");
            lock.acquire();
            running = this;
            current = dir;
            startedAt = SystemClock.elapsedRealtime();
            batteryAtStart = battery();
            Widget.update(this);
        } catch (Exception e) {
            Toast.makeText(this, "Impossibile registrare: " + e.getMessage(), Toast.LENGTH_LONG).show();
            release();
            if (dir != null) Store.delete(dir);
            stopSelf();
        }
    }

    private void finish() {
        File done = current;
        long seconds = (SystemClock.elapsedRealtime() - startedAt) / 1000;
        release();
        if (done != null && new File(done, "audio.aac").length() > 0) {
            try { Store.write(done, "duration.txt", String.valueOf(seconds)); } catch (IOException ignored) { }
            int used = batteryAtStart - battery();
            if (used >= 0) {
                try { Store.write(done, "battery.txt", String.valueOf(used)); } catch (IOException ignored) { }
            }
            Config cfg = new Config(this);
            if (cfg.autoTranscribe()) {
                ProcessService.enqueue(this, done, cfg.language());
            }
        }
        stopForeground(true);
        stopSelf();
    }

    private void release() {
        if (recorder != null) {
            try { recorder.stop(); } catch (RuntimeException ignored) { }
            recorder.release();
            recorder = null;
        }
        if (lock != null && lock.isHeld()) lock.release();
        lock = null;
        current = null;
        running = null;
        Widget.update(this);
    }

    private int battery() {
        return ((BatteryManager) getSystemService(Context.BATTERY_SERVICE))
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
    }

    @Override public void onDestroy() {
        release();
        super.onDestroy();
    }
}
