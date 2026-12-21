package it.verbale;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.format.DateUtils;
import android.text.style.StyleSpan;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Riascolta, copia, salva, trascrivi di nuovo, elimina. */
public class DetailActivity extends Activity {
    private final Handler handler = new Handler();
    private File dir;
    private TextView title, info, status, body, play, position, length;
    private SeekBar seek;
    private MediaPlayer player;
    private boolean ready, dragging;
    private long shown = -1;
    private TextView again;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refresh();
            handler.postDelayed(this, ready && player.isPlaying() ? 500 : 1000);
        }
    };

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        dir = new File(Store.root(this), new File(String.valueOf(getIntent().getStringExtra("id"))).getName());
        if (!dir.isDirectory()) { finish(); return; }

        LinearLayout screen = Ui.column(this);
        int side = Ui.dp(this, 20);
        LinearLayout head = Ui.column(this);
        head.setPadding(side, Ui.dp(this, 8), side, Ui.dp(this, 12));

        TextView back = Ui.button(this, "‹  Registrazioni", Ui.QUIET, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        back.setPadding(0, 0, Ui.dp(this, 12), 0);
        head.addView(back, new LinearLayout.LayoutParams(-2, -2));
        LinearLayout name = Ui.row(this);
        title = Ui.text(this, Store.title(dir), 24, R.color.ink);
        Ui.medium(title);
        title.setMaxLines(2);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        TextView rename = Ui.button(this, "Rinomina", Ui.QUIET, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Rename.ask(DetailActivity.this, dir, new Runnable() {
                    @Override public void run() { refresh(); }
                });
            }
        });
        rename.setPadding(Ui.dp(this, 12), 0, 0, 0);
        name.addView(rename);
        head.addView(name);
        info = Ui.text(this, "", 14, R.color.muted);
        head.addView(info);

        LinearLayout deck = Ui.column(this);
        deck.setBackground(Ui.box(this, getColor(R.color.surface), 16));
        int p = Ui.dp(this, 8);
        deck.setPadding(p, p, p, p);
        seek = new SeekBar(this);
        seek.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 8));
        seek.setContentDescription("Posizione nell'audio");
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int value, boolean fromUser) {
                if (fromUser) position.setText(clock(value));
                if (fromUser && !dragging && ready) player.seekTo(value);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { dragging = true; }
            @Override public void onStopTrackingTouch(SeekBar s) {
                dragging = false;
                if (ready) player.seekTo(s.getProgress());
            }
        });
        deck.addView(seek, Ui.wide(this, 0));
        LinearLayout times = Ui.row(this);
        times.setPadding(Ui.dp(this, 12), 0, Ui.dp(this, 12), 0);
        position = Ui.text(this, "00:00", 13, R.color.muted);
        position.setFontFeatureSettings("tnum");
        length = Ui.text(this, "", 13, R.color.muted);
        length.setFontFeatureSettings("tnum");
        length.setGravity(Gravity.RIGHT);
        times.addView(position, new LinearLayout.LayoutParams(0, -2, 1));
        times.addView(length, new LinearLayout.LayoutParams(0, -2, 1));
        deck.addView(times);
        LinearLayout controls = Ui.row(this);
        controls.addView(Ui.button(this, "− 15 s", Ui.QUIET, skip(-15_000)), Ui.share(this, 0));
        play = Ui.button(this, "Ascolta", Ui.PRIMARY, new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlay(); }
        });
        controls.addView(play, Ui.share(this, 8));
        controls.addView(Ui.button(this, "+ 15 s", Ui.QUIET, skip(15_000)), Ui.share(this, 8));
        deck.addView(controls, Ui.wide(this, 6));
        head.addView(deck, Ui.wide(this, 12));

        LinearLayout text = Ui.row(this);
        text.addView(Ui.button(this, "Copia testo", Ui.SECONDARY, new View.OnClickListener() {
            @Override public void onClick(View v) { copy(); }
        }), Ui.share(this, 0));
        text.addView(Ui.button(this, "Salva .txt", Ui.SECONDARY, new View.OnClickListener() {
            @Override public void onClick(View v) { chooseFile(); }
        }), Ui.share(this, 8));
        head.addView(text, Ui.wide(this, 12));

        LinearLayout more = Ui.row(this);
        again = Ui.button(this, "Trascrivi", Ui.QUIET, new View.OnClickListener() {
            @Override public void onClick(View v) { chooseLanguage(); }
        });
        more.addView(again, Ui.share(this, 0));
        more.addView(Ui.button(this, "Elimina", Ui.DANGER, new View.OnClickListener() {
            @Override public void onClick(View v) { confirmDelete(); }
        }), Ui.share(this, 8));
        head.addView(more, Ui.wide(this, 4));
        status = Ui.text(this, "", 14, R.color.muted);
        head.addView(status);
        screen.addView(head);

        ScrollView scroll = new ScrollView(this);
        body = Ui.text(this, "", 17, R.color.ink);
        body.setTypeface(Typeface.SERIF);
        body.setLineSpacing(0, 1.35f);
        body.setPadding(side, 0, side, Ui.dp(this, 32));
        body.setTextIsSelectable(true);
        scroll.addView(body);
        screen.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(screen);
        prepare();
    }

    @Override protected void onResume() { super.onResume(); handler.post(tick); }
    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(tick); }

    @Override protected void onStop() {
        super.onStop();
        if (ready && player.isPlaying()) player.pause();
    }

    @Override protected void onDestroy() {
        releasePlayer();
        super.onDestroy();
    }

    private void prepare() {
        File audio = Store.audio(dir);
        if (audio == null) return;   // importazione ancora in corso: si riprova da refresh()
        try {
            player = new MediaPlayer();
            player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override public void onPrepared(MediaPlayer m) {
                    ready = true;
                    int ms = m.getDuration() > 0 ? m.getDuration() : (int) (Store.seconds(dir) * 1000);
                    seek.setMax(ms);
                    length.setText(clock(ms));
                }
            });
            player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer m, int what, int extra) {
                    ready = false;
                    toast("Questo audio non si riesce a riprodurre");
                    return true;
                }
            });
            try (FileInputStream in = new FileInputStream(audio)) {
                player.setDataSource(in.getFD());
            }
            player.prepareAsync();
        } catch (Exception e) {
            toast("Questo audio non si riesce a riprodurre");
        }
    }

    private void releasePlayer() {
        ready = false;
        if (player != null) player.release();
        player = null;
    }

    private void togglePlay() {
        if (!ready) return;
        if (player.isPlaying()) player.pause(); else player.start();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    private View.OnClickListener skip(final int ms) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (!ready) return;
                player.seekTo(Math.max(0, Math.min(seek.getMax(), player.getCurrentPosition() + ms)));
                refresh();
            }
        };
    }

    private static String clock(int ms) { return DateUtils.formatElapsedTime(ms / 1000); }

    private void refresh() {
        if (player == null) prepare();
        title.setText(Store.title(dir));
        boolean playing = ready && player.isPlaying();
        play.setText(playing ? "Pausa" : "Ascolta");
        if (ready && !dragging) {
            seek.setProgress(player.getCurrentPosition());
            position.setText(clock(player.getCurrentPosition()));
        }
        String lang = Store.read(dir, "lang.txt");
        String used = Store.read(dir, "battery.txt");
        String date = Store.read(dir, "title.txt").isEmpty() ? "" : Store.date(dir) + "\n";
        String lasts = Store.duration(dir);
        info.setText(date + lasts + (lang.isEmpty() ? "" : (lasts.isEmpty() ? "Lingua: " : ", lingua: ")
                + Ui.languageName(lang))
                + (used.isEmpty() ? "" : "\nBatteria consumata dal telefono nel frattempo: " + used + "%"));
        String s = Store.status(dir);
        status.setText(s);
        status.setTextColor(getColor(s.startsWith("Errore") ? R.color.signal : R.color.muted));
        status.setVisibility(s.isEmpty() ? View.GONE : View.VISIBLE);

        long modified = new File(dir, "transcript.txt").lastModified();
        again.setText(modified == 0 ? "Trascrivi" : "Trascrivi di nuovo");
        if (modified == shown) return;
        shown = modified;
        String t = Store.read(dir, "transcript.txt");
        if (t.isEmpty()) {
            body.setText("Non c'è ancora una trascrizione.");
            return;
        }
        SpannableString styled = new SpannableString(t);
        Matcher m = Pattern.compile("(?m)^\\[[0-9:]+\\] Persona \\d+:").matcher(t);
        while (m.find()) {
            styled.setSpan(new StyleSpan(Typeface.BOLD), m.start(), m.end(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        body.setText(styled);
    }

    private void copy() {
        String t = Store.read(dir, "transcript.txt");
        if (t.isEmpty()) { toast("Non c'è ancora una trascrizione"); return; }
        try {
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("Trascrizione", t));
            toast("Copiato");
        } catch (RuntimeException e) {
            toast("Testo troppo lungo per gli appunti: usa Salva .txt");
        }
    }

    private void chooseFile() {
        if (Store.read(dir, "transcript.txt").isEmpty()) { toast("Non c'è ancora una trascrizione"); return; }
        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, (Store.read(dir, "title.txt").isEmpty()
                        ? "trascrizione-" + dir.getName()
                        : Store.title(dir).replaceAll("[\\\\/:*?\"<>|]", "-")) + ".txt"), 1);
    }

    @Override protected void onActivityResult(int code, int result, final Intent data) {
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
            out.write(Store.read(dir, "transcript.txt").getBytes("UTF-8"));
            toast("Salvato");
        } catch (Exception e) {
            toast("Salvataggio non riuscito: " + e.getMessage());
        }
    }

    private void chooseLanguage() {
        if (ProcessService.BUSY.contains(dir.getName())) { toast("La sto già trascrivendo"); return; }
        new AlertDialog.Builder(this)
                .setTitle("In che lingua si parla?")
                .setItems(Ui.NAMES, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        ProcessService.enqueue(DetailActivity.this, dir, Ui.CODES[which]);
                        refresh();
                    }
                }).show();
    }

    private void confirmDelete() {
        if (ProcessService.BUSY.contains(dir.getName())) { toast("Aspetta la fine della trascrizione"); return; }
        new AlertDialog.Builder(this)
                .setMessage("Eliminare \"" + Store.title(dir) + "\"? Si perdono audio e testo.")
                .setPositiveButton("Elimina", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        handler.removeCallbacks(tick);
                        releasePlayer();
                        Store.delete(dir);
                        finish();
                    }
                })
                .setNegativeButton("Annulla", null).show();
    }

    private void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
}
