package it.verbale;

import android.content.Context;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.Locale;

/** Una cartella per registrazione: audio.*, transcript.txt, status.txt, lang.txt, duration.txt, title.txt */
final class Store {
    static File root(Context c) {
        File f = new File(c.getFilesDir(), "rec");
        f.mkdirs();
        return f;
    }

    static File create(Context c) {
        // più file importati insieme: ognuno prende il primo secondo libero
        for (long t = System.currentTimeMillis(); ; t += 1000) {
            File dir = new File(root(c), new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date(t)));
            if (dir.mkdir() || !dir.exists()) return dir;
        }
    }

    static File[] list(Context c) {
        File[] all = root(c).listFiles();
        if (all == null) return new File[0];
        Arrays.sort(all, Collections.reverseOrder());
        return all;
    }

    /** Il nome scelto dall'utente, altrimenti data e ora. */
    static String title(File dir) {
        String t = read(dir, "title.txt");
        return t.isEmpty() ? date(dir) : t;
    }

    /** Vero per i file audio importati, falso per le registrazioni. */
    static boolean imported(File dir) { return new File(dir, "imported").exists(); }

    /** L'audio della registrazione o del file importato; null se manca. */
    static File audio(File dir) {
        File[] files = dir.listFiles();
        if (files != null) for (File f : files) {
            if (f.getName().startsWith("audio.") && !f.getName().endsWith(".tmp")) return f;
        }
        return null;
    }

    static String date(File dir) {
        try {
            Date d = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).parse(dir.getName());
            return new SimpleDateFormat("d MMMM, HH:mm", Locale.ITALY).format(d);
        } catch (Exception e) {
            return dir.getName();
        }
    }

    static String read(File dir, String name) {
        File f = new File(dir, name);
        if (!f.exists()) return "";
        try (DataInputStream in = new DataInputStream(new FileInputStream(f))) {
            byte[] b = new byte[(int) f.length()];
            in.readFully(b);
            return new String(b, "UTF-8");
        } catch (IOException e) {
            return "";
        }
    }

    static void write(File dir, String name, String text) throws IOException {
        File tmp = new File(dir, name + ".tmp");
        try (OutputStream out = new FileOutputStream(tmp)) { out.write(text.getBytes("UTF-8")); }
        if (!tmp.renameTo(new File(dir, name))) throw new IOException("Impossibile salvare " + name);
    }

    static long seconds(File dir) {
        try {
            return Long.parseLong(read(dir, "duration.txt"));
        } catch (NumberFormatException e) {
            return imported(dir) ? 0 : new File(dir, "audio.aac").length() / 4000;   // 32 kbit al secondo
        }
    }

    static String duration(File dir) {
        long s = seconds(dir);
        if (s == 0 && imported(dir)) return "";
        if (s < 60) return s + " s";
        return s < 3600 ? s / 60 + " min" : s / 3600 + " h " + s / 60 % 60 + " min";
    }

    /** Stato da mostrare; vuoto se non c'è nulla da segnalare. */
    static String status(File dir) {
        String s = read(dir, "status.txt");
        if (!ProcessService.BUSY.contains(dir.getName()) && s.endsWith("…") && !s.startsWith("Errore")) {
            return audio(dir) == null ? "Importazione interrotta. Elimina e riprova."
                    : "Interrotta. Trascrivi di nuovo.";
        }
        return s;
    }

    static void delete(File f) {
        File[] children = f.listFiles();
        if (children != null) for (File x : children) delete(x);
        f.delete();
    }
}
