package it.verbale;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Un solo elenco per registrazioni e file caricati. Sotto, una sola riga: lingua, registra, carica un MP3.
 */
public class MainActivity extends Activity {
    private final Handler handler = new Handler();
    private RecordButton record;
    private Trace trace;
    private LinearLayout meter;
    private TextView timer, hint, language, upload;
    private ScrollView scroll;
    private LinearLayout list;
    private String shown;
    private int ticks;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            boolean recording = RecordService.current != null;
            record.setRecording(recording);
            meter.setVisibility(recording ? View.VISIBLE : View.GONE);
            // mentre si registra resta solo lo Stop: niente tocchi per sbaglio
            upload.setVisibility(recording ? View.INVISIBLE : View.VISIBLE);
            if (recording) {
                trace.push(RecordService.level());
                timer.setText(DateUtils.formatElapsedTime(
                        (SystemClock.elapsedRealtime() - RecordService.startedAt) / 1000));
            } else {
                trace.clear();
            }
            if (!recording || ticks++ % 8 == 0) refresh();
            // il tracciato serve solo mentre si registra: da fermi basta un controllo al secondo
            handler.postDelayed(this, recording ? 120 : 1000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout screen = Ui.column(this);
        int side = Ui.dp(this, 20);

        LinearLayout top = Ui.row(this);
        top.setPadding(side, Ui.dp(this, 6), Ui.dp(this, 8), Ui.dp(this, 4));
        TextView heading = Ui.text(this, "Trascrizioni", 24, R.color.ink);
        Ui.medium(heading);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        top.addView(heading, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.button(this, "Impostazioni", Ui.QUIET, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        }));
        screen.addView(top);

        scroll = new ScrollView(this);
        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 12));
        scroll.addView(list);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout deck = Ui.column(this);
        deck.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        android.graphics.drawable.GradientDrawable panel = Ui.box(this, getColor(R.color.surface), 0);
        float r = Ui.dp(this, 24);
        panel.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        deck.setBackground(panel);

        meter = Ui.row(this);
        meter.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), Ui.dp(this, 8));
        timer = Ui.text(this, "", 28, R.color.ink);
        timer.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        timer.setFontFeatureSettings("tnum");
        meter.addView(timer, new LinearLayout.LayoutParams(-2, -2));
        trace = new Trace(this);
        LinearLayout.LayoutParams wave = new LinearLayout.LayoutParams(0, Ui.dp(this, 36), 1);
        wave.leftMargin = Ui.dp(this, 16);
        meter.addView(trace, wave);
        deck.addView(meter);

        hint = Ui.text(this, "Per trascrivere, aggiungi la chiave API in Impostazioni", 13, R.color.muted);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, 0, 0, Ui.dp(this, 8));
        deck.addView(hint, Ui.wide(this, 0));

        LinearLayout bar = Ui.row(this);
        language = Ui.iconButton(this, new View.OnClickListener() {
            @Override public void onClick(View v) { chooseLanguage(); }
        });
        bar.addView(language, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout center = Ui.row(this);
        center.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 8), 0);
        record = new RecordButton(this);
        record.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(); }
        });
        center.addView(record, new LinearLayout.LayoutParams(Ui.dp(this, 68), Ui.dp(this, 68)));
        bar.addView(center, new LinearLayout.LayoutParams(-2, -2));

        upload = Ui.iconButton(this, new View.OnClickListener() {
            @Override public void onClick(View v) { pickFiles(); }
        });
        Ui.icon(this, upload, R.drawable.ic_file, "Carica MP3");
        bar.addView(upload, new LinearLayout.LayoutParams(0, -2, 1));
        deck.addView(bar);
        screen.addView(deck);
        setContentView(screen);
        if (b == null) receive(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        receive(i);
    }

    @Override protected void onStart() {
        super.onStart();
        Updater.checkQuietly(this);
    }

    private void pickFiles() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*")
                    .putExtra(Intent.EXTRA_MIME_TYPES, new String[] {"audio/*", "application/ogg"})
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), 2);
        } catch (RuntimeException e) {
            Toast.makeText(this, "Non trovo un'app per scegliere i file", Toast.LENGTH_LONG).show();
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == Updater.PERMISSION) { Updater.resume(this); return; }
        if (code != 2 || result != RESULT_OK || data == null) return;
        List<Uri> chosen = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) chosen.add(data.getClipData().getItemAt(i).getUri());
        } else {
            chosen.add(data.getData());
        }
        importAll(chosen);
    }

    /** Audio arrivato con "Condividi" da un'altra app. */
    private void receive(Intent i) {
        // riaprendo l'app dalle recenti Android ripropone lo stesso intent: non va importato due volte
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        List<Uri> shared = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            shared.add((Uri) i.getParcelableExtra(Intent.EXTRA_STREAM));
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
            ArrayList<Uri> all = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (all != null) shared.addAll(all);
        } else {
            return;
        }
        importAll(shared);
    }

    private void importAll(List<Uri> uris) {
        String language = new Config(this).language();
        int refused = 0;
        for (Uri u : uris) {
            // solo file offerti da altre app: un percorso file:// potrebbe puntare ai dati di Verbale
            if (u == null || !"content".equals(u.getScheme())) { refused++; continue; }
            try {
                ProcessService.enqueueImport(this, u, language);
            } catch (RuntimeException e) {
                refused++;
            }
        }
        if (refused > 0) Toast.makeText(this, "Alcuni file non si possono leggere", Toast.LENGTH_LONG).show();
        scroll.scrollTo(0, 0);   // i file nuovi compaiono in cima
        refresh();
    }

    @Override protected void onResume() {
        super.onResume();
        shown = null;
        ticks = 0;
        showLanguage();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override protected void onPause() {
        super.onPause();
        handler.removeCallbacks(tick);
    }

    private void showLanguage() {
        String name = Ui.languageName(new Config(this).language());
        Ui.icon(this, language, R.drawable.ic_language, name);
        language.setContentDescription("Lingua parlata: " + name);
    }

    private void chooseLanguage() {
        int now = java.util.Arrays.asList(Ui.CODES).indexOf(new Config(this).language());
        new AlertDialog.Builder(this)
                .setTitle("In che lingua si parla?")
                .setSingleChoiceItems(Ui.NAMES, now, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        new Config(MainActivity.this).setLanguage(Ui.CODES[which]);
                        showLanguage();
                        d.dismiss();
                    }
                })
                .show();
    }

    private void toggle() {
        if (RecordService.current != null) {
            startService(new Intent(this, RecordService.class).setAction(RecordService.STOP));
        } else if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(Build.VERSION.SDK_INT >= 33
                    ? new String[] {Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"}
                    : new String[] {Manifest.permission.RECORD_AUDIO}, 1);
        } else {
            Notify.startService(this, new Intent(this, RecordService.class));
        }
        ticks = 0;
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 200);
    }

    @Override public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            toggle();
        } else {
            Toast.makeText(this, "Per registrare serve il permesso del microfono", Toast.LENGTH_LONG).show();
        }
    }

    /** Ridisegna l'elenco solo quando qualcosa è cambiato. */
    private void refresh() {
        Config cfg = new Config(this);
        boolean noKey = !cfg.p.contains("key." + cfg.keyId(cfg.transcriber()));
        hint.setVisibility(noKey && RecordService.current == null ? View.VISIBLE : View.GONE);

        File[] all = Store.list(this);
        StringBuilder state = new StringBuilder();
        for (File d : all) {
            state.append(Store.title(d)).append(Store.duration(d)).append(d.getName()).append(Store.status(d))
                 .append(new File(d, "transcript.txt").lastModified()).append(d.equals(RecordService.current));
        }
        if (state.toString().equals(shown)) return;
        shown = state.toString();
        list.removeAllViews();
        for (File d : all) {
            if (!d.equals(RecordService.current)) list.addView(item(d), Ui.wide(this, 8));
        }
        if (list.getChildCount() == 0) {
            TextView empty = Ui.text(this, "Registra o carica un MP3: lo troverai qui.", 16, R.color.muted);
            empty.setPadding(Ui.dp(this, 8), Ui.dp(this, 24), 0, 0);
            list.addView(empty);
        }
    }

    private View item(final File d) {
        LinearLayout box = Ui.column(this);
        int p = Ui.dp(this, 16);
        box.setPadding(p, Ui.dp(this, 12), p, Ui.dp(this, 12));
        Ui.clickable(this, box, Ui.box(this, getColor(R.color.surface), 12), new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, DetailActivity.class).putExtra("id", d.getName()));
            }
        });
        box.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                Rename.ask(MainActivity.this, d, new Runnable() {
                    @Override public void run() { refresh(); }
                });
                return true;
            }
        });
        LinearLayout head = Ui.row(this);
        TextView title = Ui.text(this, Store.title(d), 16, R.color.ink);
        Ui.medium(title);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        head.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView length = Ui.text(this, Store.duration(d), 14, R.color.muted);
        length.setFontFeatureSettings("tnum");
        length.setPadding(Ui.dp(this, 12), 0, 0, 0);
        head.addView(length);
        box.addView(head);

        if (!Store.read(d, "title.txt").isEmpty()) {
            box.addView(Ui.text(this, Store.date(d), 13, R.color.muted));
        }
        String status = Store.status(d);
        String preview = status;
        if (status.isEmpty()) {
            String t = Store.read(d, "transcript.txt");
            preview = t.isEmpty() ? "Da trascrivere"
                    : t.substring(0, Math.min(t.length(), 160)).replaceFirst("^\\[[0-9:]+\\] Persona \\d+: ", "");
        }
        TextView line = Ui.text(this, preview.replace('\n', ' '), 14,
                status.startsWith("Errore") ? R.color.signal : R.color.muted);
        line.setMaxLines(1);
        line.setEllipsize(TextUtils.TruncateAt.END);
        box.addView(line, Ui.wide(this, 2));
        return box;
    }
}
