package it.verbale.core;

import java.io.*;
import java.util.ArrayList;
import java.util.List;

/** Taglia un file AAC (ADTS) tra un frame e l'altro, senza ricodificare. */
public final class Adts {
    private Adts() {}

    public static List<File> split(File source, File dir, int framesPerPart) throws IOException {
        List<File> parts = new ArrayList<>();
        OutputStream out = null;
        try (InputStream in = new BufferedInputStream(new FileInputStream(source))) {
            byte[] frame = new byte[8192];
            int frames = 0;
            while (fill(in, frame, 0, 7)) {
                if ((frame[0] & 0xFF) != 0xFF || (frame[1] & 0xF0) != 0xF0) break;
                int len = ((frame[3] & 3) << 11) | ((frame[4] & 0xFF) << 3) | ((frame[5] & 0xFF) >> 5);
                // un ultimo frame a metà (app chiusa durante la registrazione) viene scartato
                if (len < 7 || !fill(in, frame, 7, len - 7)) break;
                if (out == null || frames == framesPerPart) {
                    if (out != null) out.close();
                    File part = new File(dir, "part" + parts.size() + ".aac");
                    parts.add(part);
                    out = new BufferedOutputStream(new FileOutputStream(part));
                    frames = 0;
                }
                out.write(frame, 0, len);
                frames++;
            }
        } finally {
            if (out != null) out.close();
        }
        return parts;
    }

    private static boolean fill(InputStream in, byte[] b, int off, int len) throws IOException {
        while (len > 0) {
            int n = in.read(b, off, len);
            if (n < 0) return false;
            off += n;
            len -= n;
        }
        return true;
    }
}
