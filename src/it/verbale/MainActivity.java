package it.verbale;

import android.Manifest;
import android.app.Activity;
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

/** Due modalità, "Registra" e "Carica MP3": elenco sopra, comandi in basso a portata di pollice. */
public class MainActivity extends Activity {
    private static final String[] QUICK = {"it", "en", "auto"};

    private final Handler handler = new Handler();
    private final TextView[] languages = new TextView[QUICK.length];
    private RecordButton record;
    private Trace trace;
    private TextView timer, hint;
    private LinearLayout list;
    private String shown;
    private final TextView[] tabs = new TextView[2];
    private final View[] marks = new View[2];
    private TextView pick, upload;
    private boolean files;   // vero in modalità "Carica MP3"
    private int ticks;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            boolean recording = RecordService.current != null;
            record.setRecording(recording);
            trace.setVisibility(recording && !files ? View.VISIBLE : View.GONE);
            timer.setVisibility(recording && !files ? View.VISIBLE : View.GONE);
            upload.setVisibility(recording || files ? View.GONE : View.VISIBLE);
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
        top.setPadding(side, Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 8));
        TextView name = Ui.text(this, "Verbale", 28, R.color.ink);
        Ui.medium(name);
        top.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        top.addView(Ui.button(this, "Impostazioni", Ui.QUIET, new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, SettingsActivity.class));
            }
        }));
        screen.addView(top);

        LinearLayout modes = Ui.row(this);
        modes.setPadding(Ui.dp(this, 6), 0, side, Ui.dp(this, 12));
        String[] names = {"Registra", "Carica MP3"};
        for (int i = 0; i < 2; i++) {
            final boolean toFiles = i == 1;
            LinearLayout tab = Ui.column(this);
            tabs[i] = Ui.button(this, names[i], Ui.QUIET, new View.OnClickListener() {
                @Override public void onClick(View v) { showMode(toFiles); }
            });
            tab.addView(tabs[i]);
            marks[i] = new View(this);
            marks[i].setBackground(Ui.box(this, getColor(R.color.signal), 2));
            LinearLayout.LayoutParams mark = new LinearLayout.LayoutParams(-1, Ui.dp(this, 3));
            mark.leftMargin = mark.rightMargin = Ui.dp(this, 14);
            tab.addView(marks[i], mark);
            modes.addView(tab, new LinearLayout.LayoutParams(-2, -2));
        }
        screen.addView(modes);

        ScrollView scroll = new ScrollView(this);
        list = Ui.column(this);
        list.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), Ui.dp(this, 12));
        scroll.addView(list);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout deck = Ui.column(this);
        deck.setGravity(Gravity.CENTER_HORIZONTAL);
        deck.setPadding(side, Ui.dp(this, 16), side, Ui.dp(this, 16));
        android.graphics.drawable.GradientDrawable panel = Ui.box(this, getColor(R.color.surface), 0);
        float r = Ui.dp(this, 28);
        panel.setCornerRadii(new float[] {r, r, r, r, 0, 0, 0, 0});
        deck.setBackground(panel);

        trace = new Trace(this);
        deck.addView(trace, new LinearLayout.LayoutParams(-1, Ui.dp(this, 48)));
        timer = Ui.text(this, "", 40, R.color.ink);
        timer.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        timer.setFontFeatureSettings("tnum");
        deck.addView(timer, new LinearLayout.LayoutParams(-2, -2));

        LinearLayout choice = Ui.row(this);
        choice.setBackground(Ui.box(this, getColor(R.color.bg), 14));
        int pad = Ui.dp(this, 3);
        choice.setPadding(pad, pad, pad, pad);
        for (int i = 0; i < QUICK.length; i++) {
            languages[i] = Ui.button(this, Ui.languageName(QUICK[i]), Ui.QUIET, null);
            choice.addView(languages[i], new LinearLayout.LayoutParams(0, -2, 1));
        }
        deck.addView(choice, Ui.wide(this, 4));

        record = new RecordButton(this);
        record.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggle(); }
        });
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(Ui.dp(this, 84), Ui.dp(this, 84));
        size.topMargin = Ui.dp(this, 16);
        deck.addView(record, size);
        pick = Ui.button(this, "Scegli gli MP3 dal telefono", Ui.PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) { pickFiles(); }
        });
        pick.setMinHeight(Ui.dp(this, 56));
        deck.addView(pick, Ui.wide(this, 16));
        hint = Ui.text(this, "", 13, R.color.muted);
        hint.setGravity(Gravity.CENTER);
        deck.addView(hint, Ui.wide(this, 8));
        // scorciatoia dalla schermata iniziale: apre subito la scelta dei file
        upload = Ui.button(this, "Trascrivi un MP3 dal telefono", Ui.SECONDARY, new View.OnClickListener() {
            @Override public void onClick(View v) { showMode(true); pickFiles(); }
        });
        deck.addView(upload, Ui.wide(this, 12));
        screen.addView(deck);
        setContentView(screen);
        showMode(b != null && b.getBoolean("files"));
        if (b == null) receive(getIntent());
    }

    @Override protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putBoolean("files", files);
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        receive(i);
    }

    @Override protected void onStart() {
        super.onStart();
        Updater.checkQuietly(this);
    }

    private void showMode(boolean toFiles) {
        files = toFiles;
        for (int i = 0; i < 2; i++) {
            boolean on = (i == 1) == files;
            tabs[i].setSelected(on);
            tabs[i].setTextColor(getColor(on ? R.color.ink : R.color.muted));
            marks[i].setVisibility(on ? View.VISIBLE : View.INVISIBLE);
        }
        record.setVisibility(files ? View.GONE : View.VISIBLE);
        pick.setVisibility(files ? View.VISIBLE : View.GONE);
        shown = null;
        ticks = 0;
        handler.removeCallbacks(tick);
        handler.post(tick);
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
        showMode(true);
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
        String current = new Config(this).language();
        for (int i = 0; i < QUICK.length; i++) {
            boolean on = QUICK[i].equals(current);
            languages[i].setSelected(on);
            languages[i].setTextColor(getColor(on ? R.color.bg : R.color.muted));
            Ui.clickable(this, languages[i], Ui.box(this, on ? getColor(R.color.ink) : 0, 12),
                    languageClick(QUICK[i]));
        }
    }

    private View.OnClickListener languageClick(final String code) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                new Config(MainActivity.this).setLanguage(code);
                showLanguage();
            }
        };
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
        hint.setText(RecordService.current != null ? (files ? "Registrazione in corso" : "Puoi spegnere lo schermo")
                : noKey ? "Per trascrivere, aggiungi la chiave API in Impostazioni"
                : files ? "Vanno bene anche M4A, WAV e OGG. Puoi usare anche Condividi da un'altra app." : "Tocca per registrare");

        File[] all = Store.list(this);
        StringBuilder state = new StringBuilder();
        for (File d : all) {
            if (Store.imported(d) != files) continue;
            state.append(Store.title(d)).append(Store.duration(d)).append(d.getName()).append(Store.status(d))
                 .append(new File(d, "transcript.txt").lastModified()).append(d.equals(RecordService.current));
        }
        if (state.toString().equals(shown)) return;
        shown = state.toString();
        list.removeAllViews();
        for (File d : all) {
            if (Store.imported(d) == files && !d.equals(RecordService.current)) list.addView(item(d), Ui.wide(this, 8));
        }
        if (list.getChildCount() == 0) {
            TextView empty = Ui.text(this, files ? "I file che trascrivi compariranno qui."
                    : "Le registrazioni compariranno qui.", 16, R.color.muted);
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
