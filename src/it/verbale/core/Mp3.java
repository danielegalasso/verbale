package it.verbale.core;

import java.io.*;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.List;

/** Taglia un MP3 tra un frame e l'altro, senza ricodificare. */
public final class Mp3 {
    private Mp3() {}

    private static final int[] V1_L3 = {0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320};
    private static final int[] V2_L3 = {0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160};
    private static final int[] RATE = {44100, 48000, 32000};

    public static List<File> split(File source, File dir, int secondsPerPart) throws IOException {
        List<File> parts = new ArrayList<>();
        OutputStream out = null;
        try (RandomAccessFile file = new RandomAccessFile(source, "r")) {
            MappedByteBuffer b = file.getChannel().map(FileChannel.MapMode.READ_ONLY, 0, file.length());
            int pos = afterId3(b);
            double seconds = 0;
            boolean first = true;
            byte[] frame = new byte[4096];
            while (pos + 4 <= b.limit()) {
                int len = length(b, pos);
                // dopo dati estranei si riparte solo dove due frame si susseguono
                if (len == 0 || pos + len > b.limit()
                        || (first && pos + len + 4 <= b.limit() && length(b, pos + len) == 0)) {
                    pos++;
                    first = true;
                    continue;
                }
                b.position(pos);
                b.get(frame, 0, len);
                double lasts = duration(b, pos);
                pos += len;
                // il frame indice dichiara la durata dell'intero file: nei pezzi sarebbe sbagliata
                boolean index = parts.isEmpty() && isIndex(frame, len);
                first = false;
                if (index) continue;
                if (out == null || seconds >= secondsPerPart) {
                    if (out != null) out.close();
                    File part = new File(dir, "part" + parts.size() + ".mp3");
                    parts.add(part);
                    out = new BufferedOutputStream(new FileOutputStream(part));
                    seconds = 0;
                }
                out.write(frame, 0, len);
                seconds += lasts;
            }
        } finally {
            if (out != null) out.close();
        }
        return parts;
    }

    private static int afterId3(MappedByteBuffer b) {
        if (b.limit() < 10 || b.get(0) != 'I' || b.get(1) != 'D' || b.get(2) != '3') return 0;
        int size = (b.get(6) & 0x7F) << 21 | (b.get(7) & 0x7F) << 14 | (b.get(8) & 0x7F) << 7 | (b.get(9) & 0x7F);
        return Math.min(b.limit(), 10 + size);
    }

    /** Lunghezza in byte del frame Layer III che inizia qui, 0 se non è un frame. */
    private static int length(MappedByteBuffer b, int p) {
        int h = b.getInt(p);
        int version = h >> 19 & 3, layer = h >> 17 & 3, bits = h >> 12 & 15, rate = h >> 10 & 3;
        if ((h >>> 21) != 0x7FF || version == 1 || layer != 1 || bits == 0 || bits == 15 || rate == 3) return 0;
        int kbps = version == 3 ? V1_L3[bits] : V2_L3[bits];
        return (version == 3 ? 144 : 72) * kbps * 1000 / hertz(version, rate) + (h >> 9 & 1);
    }

    private static double duration(MappedByteBuffer b, int p) {
        int h = b.getInt(p);
        int version = h >> 19 & 3;
        return (version == 3 ? 1152.0 : 576.0) / hertz(version, h >> 10 & 3);
    }

    private static int hertz(int version, int rate) {
        return RATE[rate] / (version == 3 ? 1 : version == 2 ? 2 : 4);
    }

    private static boolean isIndex(byte[] f, int len) throws IOException {
        String start = new String(f, 0, Math.min(len, 60), "ISO-8859-1");
        return start.contains("Xing") || start.contains("Info") || start.contains("VBRI");
    }
}
