package it.verbale.core;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Chiamate HTTP ai servizi. Nessuna dipendenza da Android, così si può testare sul PC. */
public final class Api {
    private Api() {}

    /** Deepgram: un'unica richiesta per tutto l'audio, così "Persona 1" resta la stessa fino alla fine. */
    public static String deepgram(String base, String key, String model, String language, File audio)
            throws IOException {
        String lang = language.equals("auto") ? "multi" : language;
        String url = base + "/listen?model=" + enc(model) + "&language=" + enc(lang)
                + "&smart_format=true&utterances=true&diarize_model=latest";
        HttpURLConnection c = open(url);
        c.setRequestProperty("Authorization", "Token " + key);
        c.setRequestProperty("Content-Type", mime(audio));
        c.setDoOutput(true);
        c.setFixedLengthStreamingMode(audio.length());
        try (OutputStream out = c.getOutputStream()) { copy(audio, out); }
        return formatDeepgram(read(c));
    }

    static String formatDeepgram(String body) throws IOException {
        try {
            JSONObject results = new JSONObject(body).getJSONObject("results");
            JSONArray u = results.optJSONArray("utterances");
            if (u == null || u.length() == 0) {
                return results.getJSONArray("channels").getJSONObject(0)
                        .getJSONArray("alternatives").getJSONObject(0).getString("transcript").trim();
            }
            StringBuilder sb = new StringBuilder();
            int last = -1;
            for (int i = 0; i < u.length(); i++) {
                JSONObject x = u.getJSONObject(i);
                int speaker = x.optInt("speaker", 0);
                if (speaker != last) {
                    if (sb.length() > 0) sb.append("\n\n");
                    sb.append('[').append(time((long) x.optDouble("start", 0))).append("] Persona ")
                      .append(speaker + 1).append(": ");
                    last = speaker;
                } else {
                    sb.append(' ');
                }
                sb.append(x.getString("transcript").trim());
            }
            return sb.toString();
        } catch (JSONException e) {
            throw new IOException("Risposta inattesa da Deepgram: " + shorten(body));
        }
    }

    /** Formato OpenAI /audio/transcriptions: OpenAI, OpenRouter, Groq, Mistral, server compatibili. */
    public static String openaiTranscribe(String base, String key, String model, String language, File audio)
            throws IOException {
        String boundary = "----verbale" + System.nanoTime();
        HttpURLConnection c = open(base + "/audio/transcriptions");
        c.setRequestProperty("Authorization", "Bearer " + key);
        c.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
        c.setDoOutput(true);
        c.setChunkedStreamingMode(64 * 1024);
        try (OutputStream out = c.getOutputStream()) {
            field(out, boundary, "model", model);
            if (!language.equals("auto")) {
                // gpt-transcribe vuole "languages[]", gli altri modelli "language"
                field(out, boundary, model.endsWith("gpt-transcribe") ? "languages[]" : "language", language);
            }
            write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; "
                    + "filename=\"audio." + extension(audio) + "\"\r\nContent-Type: " + mime(audio) + "\r\n\r\n");
            copy(audio, out);
            write(out, "\r\n--" + boundary + "--\r\n");
        }
        String body = read(c);
        try {
            return new JSONObject(body).getString("text").trim();
        } catch (JSONException e) {
            throw new IOException("Risposta inattesa: " + shorten(body));
        }
    }

    private static String extension(File f) {
        String e = f.getName().substring(f.getName().lastIndexOf('.') + 1);
        // i vocali di WhatsApp sono Ogg con estensione .opus, che i servizi non riconoscono
        return e.equals("opus") || e.equals("oga") ? "ogg" : e;
    }

    private static String mime(File f) {
        switch (extension(f)) {
            case "aac": return "audio/aac";
            case "mp3": return "audio/mpeg";
            case "m4a": case "mp4": return "audio/mp4";
            case "wav": return "audio/wav";
            case "ogg": return "audio/ogg";
            case "flac": return "audio/flac";
            case "webm": return "audio/webm";
            default: return "application/octet-stream";
        }
    }

    static String time(long s) {
        return s >= 3600 ? String.format("%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60)
                         : String.format("%02d:%02d", s / 60, s % 60);
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod("POST");
        // niente redirect: la chiave API non deve finire su un altro host
        c.setInstanceFollowRedirects(false);
        c.setConnectTimeout(30_000);
        c.setReadTimeout(900_000);
        return c;
    }

    private static String read(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (in != null) {
            try (InputStream i = in) {
                byte[] buf = new byte[8192];
                for (int n; (n = i.read(buf)) > 0; ) out.write(buf, 0, n);
            }
        }
        String body = out.toString("UTF-8");
        if (code < 200 || code >= 300) throw new IOException((code == 401 ? "Chiave API rifiutata. " : "") + "Errore HTTP " + code + ": " + shorten(body));
        return body;
    }

    private static void field(OutputStream out, String boundary, String name, String value) throws IOException {
        write(out, "--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n"
                + value + "\r\n");
    }

    private static void write(OutputStream out, String s) throws IOException { out.write(s.getBytes("UTF-8")); }

    private static void copy(File f, OutputStream out) throws IOException {
        try (InputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        }
    }

    private static String enc(String s) throws UnsupportedEncodingException { return URLEncoder.encode(s, "UTF-8"); }

    private static String shorten(String s) { return s.length() > 300 ? s.substring(0, 300) + "…" : s; }
}
