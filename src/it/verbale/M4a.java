package it.verbale;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/** Mette l'audio AAC in un contenitore .m4a (OpenAI e Groq non accettano .aac). */
final class M4a {
    /** Taglia un file con audio AAC (.m4a) in pezzi, senza ricodificare. Lista vuota se il formato è un altro. */
    static List<File> split(File source, File dir, long secondsPerPart) throws IOException {
        List<File> parts = new ArrayList<>();
        MediaExtractor in = new MediaExtractor();
        MediaMuxer out = null;
        try {
            in.setDataSource(source.getAbsolutePath());
            MediaFormat format = null;
            for (int i = 0; i < in.getTrackCount() && format == null; i++) {
                if (MediaFormat.MIMETYPE_AUDIO_AAC.equals(in.getTrackFormat(i).getString(MediaFormat.KEY_MIME))) {
                    format = in.getTrackFormat(i);
                    in.selectTrack(i);
                }
            }
            if (format == null) return parts;
            ByteBuffer buf = ByteBuffer.allocate(256 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long start = 0;
            int track = 0;
            for (int n; (n = in.readSampleData(buf, 0)) >= 0; in.advance()) {
                long time = in.getSampleTime();
                if (out == null || time - start >= secondsPerPart * 1_000_000L) {
                    if (out != null) { out.stop(); out.release(); out = null; }
                    File part = new File(dir, "part" + parts.size() + ".m4a");
                    out = new MediaMuxer(part.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
                    track = out.addTrack(format);
                    out.start();
                    parts.add(part);
                    start = time;
                }
                info.set(0, n, time - start, 1);
                out.writeSampleData(track, buf, info);
            }
            if (out != null) out.stop();
            return parts;
        } finally {
            in.release();
            if (out != null) out.release();
        }
    }

    static void convert(File aac, File m4a) throws IOException {
        MediaExtractor in = new MediaExtractor();
        MediaMuxer out = null;
        try {
            in.setDataSource(aac.getAbsolutePath());
            MediaFormat format = in.getTrackFormat(0);
            in.selectTrack(0);
            out = new MediaMuxer(m4a.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            int track = out.addTrack(format);
            out.start();
            ByteBuffer buf = ByteBuffer.allocate(64 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long frame = 0;
            long rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE);
            for (int n; (n = in.readSampleData(buf, 0)) >= 0; in.advance()) {
                // un frame AAC = 1024 campioni; il flag 1 indica un fotogramma chiave
                info.set(0, n, frame++ * 1024 * 1_000_000L / rate, 1);
                out.writeSampleData(track, buf, info);
            }
            out.stop();
        } finally {
            in.release();
            if (out != null) out.release();
        }
    }
}
