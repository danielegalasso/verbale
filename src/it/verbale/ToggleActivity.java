package it.verbale;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.widget.Toast;

/**
 * Schermata invisibile aperta dal widget. Android permette di avviare il microfono
 * in modo affidabile solo se l'app è in primo piano, anche per un istante.
 */
public class ToggleActivity extends Activity {
    static final String START = "it.verbale.widget.START";
    static final String STOP = "it.verbale.widget.STOP";

    @Override protected void onResume() {
        super.onResume();
        boolean recording = RecordService.current != null;
        if (STOP.equals(getIntent().getAction())) {
            if (recording) {
                startService(new Intent(this, RecordService.class).setAction(RecordService.STOP));
            } else {
                // il widget era rimasto indietro: non far partire nulla di nascosto
                toast("La registrazione si era già interrotta");
                Widget.update(this);
            }
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            toast("Registra una volta dall'app per dare il permesso del microfono");
            startActivity(new Intent(this, MainActivity.class));
        } else if (!recording) {
            Notify.startService(this, new Intent(this, RecordService.class));
        } else {
            Widget.update(this);
        }
        finish();
    }

    private void toast(String s) { Toast.makeText(getApplicationContext(), s, Toast.LENGTH_LONG).show(); }
}
