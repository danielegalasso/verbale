package it.verbale;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import it.verbale.core.Providers;

/** Servizio e chiave. Modello e indirizzo stanno nelle opzioni avanzate. */
public class SettingsActivity extends Activity {
    private Config cfg;
    private Providers.Provider selected;
    private EditText key, model, url;
    private LinearLayout advanced, address;
    private CheckBox auto;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        cfg = new Config(this);
        LinearLayout col = Ui.column(this);
        int side = Ui.dp(this, 20);
        col.setPadding(side, Ui.dp(this, 8), side, side);

        TextView back = Ui.button(this, "‹  Indietro", Ui.QUIET, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        back.setPadding(0, 0, Ui.dp(this, 12), 0);
        col.addView(back, new LinearLayout.LayoutParams(-2, -2));
        TextView title = Ui.text(this, "Impostazioni", 24, R.color.ink);
        Ui.medium(title);
        col.addView(title);

        col.addView(Ui.text(this, "Chi trascrive", 14, R.color.muted), Ui.wide(this, 24));
        Spinner spinner = new Spinner(this);
        spinner.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
                Providers.TRANSCRIPTION));
        spinner.setMinimumHeight(Ui.dp(this, 48));
        col.addView(spinner, Ui.wide(this, 4));

        col.addView(Ui.text(this, "Chiave API", 14, R.color.muted), Ui.wide(this, 16));
        key = field(col, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        col.addView(Ui.text(this, "Lascia vuoto per tenere quella salvata. Scrivi - per cancellarla.",
                13, R.color.muted));

        final TextView toggle = Ui.button(this, "Opzioni avanzate", Ui.QUIET, new View.OnClickListener() {
            @Override public void onClick(View v) {
                advanced.setVisibility(advanced.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE);
            }
        });
        toggle.setPadding(0, 0, Ui.dp(this, 12), 0);
        col.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        advanced = Ui.column(this);
        advanced.setVisibility(View.GONE);
        advanced.addView(Ui.text(this, "Modello", 14, R.color.muted));
        model = field(advanced, InputType.TYPE_CLASS_TEXT);
        address = Ui.column(this);
        address.addView(Ui.text(this, "Indirizzo (es. https://mioserver/v1)", 14, R.color.muted));
        url = field(address, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        advanced.addView(address, Ui.wide(this, 8));
        col.addView(advanced);

        auto = new CheckBox(this);
        auto.setText("Trascrivi subito dopo lo Stop");
        auto.setChecked(cfg.autoTranscribe());
        auto.setMinHeight(Ui.dp(this, 48));
        col.addView(auto, Ui.wide(this, 24));
        col.addView(Ui.text(this, "Per risparmiare batteria puoi toglierlo e trascrivere più tardi, sotto carica.",
                13, R.color.muted));

        col.addView(Ui.button(this, "Aggiungi il widget alla Home", Ui.SECONDARY, new View.OnClickListener() {
            @Override public void onClick(View v) { chooseWidget(); }
        }), Ui.wide(this, 32));

        col.addView(Ui.text(this, "Per registrare ore a schermo spento, impedisci ad Android di chiudere l'app.",
                14, R.color.muted), Ui.wide(this, 32));
        col.addView(Ui.button(this, "Consenti l'uso in background", Ui.SECONDARY, new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName())));
                } catch (RuntimeException e) {
                    startActivity(new Intent(Settings.ACTION_SETTINGS));
                }
            }
        }), Ui.wide(this, 8));

        col.addView(Ui.text(this, "Versione " + Updater.version(this), 14, R.color.muted), Ui.wide(this, 32));
        col.addView(Ui.button(this, "Cerca aggiornamenti", Ui.SECONDARY, new View.OnClickListener() {
            @Override public void onClick(View v) { Updater.check(SettingsActivity.this, true); }
        }), Ui.wide(this, 8));

        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        setContentView(scroll);

        selected = cfg.transcriber();
        for (int i = 0; i < Providers.TRANSCRIPTION.length; i++) {
            if (Providers.TRANSCRIPTION[i] == selected) spinner.setSelection(i);
        }
        show();
        spinner.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) {
                if (Providers.TRANSCRIPTION[i] == selected) return;
                save();
                selected = Providers.TRANSCRIPTION[i];
                cfg.p.edit().putString("t", selected.id).apply();
                show();
            }
            @Override public void onNothingSelected(AdapterView<?> a) { }
        });
    }

    private void show() {
        key.setText("");
        key.setHint(cfg.key(cfg.keyId(selected)).isEmpty() ? "Incolla qui la chiave" : "Chiave salvata");
        model.setText(cfg.model(selected));
        boolean custom = selected.id.equals("custom");
        address.setVisibility(custom ? View.VISIBLE : View.GONE);
        if (custom) advanced.setVisibility(View.VISIBLE);
        url.setText(cfg.baseUrl(selected));
    }

    private void save() {
        SharedPreferences.Editor e = cfg.p.edit().putString("t", selected.id)
                .putBoolean("autoT", auto.isChecked());
        String m = model.getText().toString().trim();
        if (m.isEmpty() || m.equals(selected.model)) e.remove("t.model." + selected.id);
        else e.putString("t.model." + selected.id, m);
        if (selected.id.equals("custom")) e.putString("t.url", url.getText().toString().trim());
        e.apply();
        String k = key.getText().toString().trim();
        if (k.isEmpty()) return;
        try {
            cfg.setKey(cfg.keyId(selected), k.equals("-") ? "" : k);
        } catch (Exception ex) {
            Toast.makeText(this, "Chiave non salvata: " + ex.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == Updater.PERMISSION) Updater.resume(this);
    }

    private void chooseWidget() {
        final Class<?>[] sizes = {WidgetSmall.class, Widget.class, WidgetWide.class};
        new AlertDialog.Builder(this)
                .setTitle("Che misura?")
                .setItems(new String[] {"Piccolo, 1×1", "Quadrato, 2×2", "Largo, 4×1"},
                        new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int which) { pinWidget(sizes[which]); }
                        })
                .show();
    }

    private void pinWidget(Class<?> size) {
        boolean asked = false;
        try {
            asked = (Boolean) AppWidgetManager.class.getMethod("requestPinAppWidget",
                    ComponentName.class, Bundle.class, PendingIntent.class)
                    .invoke(AppWidgetManager.getInstance(this), new ComponentName(this, size), null, null);
        } catch (Exception ignored) { }
        if (!asked) {
            Toast.makeText(this, "Tieni premuto sulla Home, scegli Widget e poi Verbale", Toast.LENGTH_LONG).show();
        }
    }

    /** Si salva sempre uscendo dalla schermata. */
    @Override protected void onPause() {
        super.onPause();
        save();
    }

    private EditText field(LinearLayout col, int type) {
        EditText f = new EditText(this);
        f.setInputType(type);
        f.setMinHeight(Ui.dp(this, 48));
        col.addView(f, new LinearLayout.LayoutParams(-1, -2));
        return f;
    }
}
