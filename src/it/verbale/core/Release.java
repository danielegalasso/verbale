package it.verbale.core;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** L'ultima release pubblicata su GitHub. */
public final class Release {
    public final String version, notes, apk;

    private Release(String version, String notes, String apk) {
        this.version = version;
        this.notes = notes;
        this.apk = apk;
    }

    public static Release latest(String repo) throws IOException {
        HttpURLConnection c = open("https://api.github.com/repos/" + repo + "/releases/latest");
        c.setRequestProperty("Accept", "application/vnd.github+json");
        if (c.getResponseCode() != 200) throw new IOException("GitHub risponde " + c.getResponseCode());
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in = c.getInputStream()) { copy(in, out, 2_000_000); }
        return parse(out.toString("UTF-8"), repo);
    }

    /** Accetta solo un APK allegato a una release di questa repository. */
    public static Release parse(String json, String repo) throws IOException {
        try {
            JSONObject o = new JSONObject(json);
            JSONArray assets = o.getJSONArray("assets");
            for (int i = 0; i < assets.length(); i++) {
                String url = assets.getJSONObject(i).getString("browser_download_url");
                if (url.endsWith(".apk") && url.startsWith("https://github.com/" + repo + "/releases/download/")) {
                    String notes = o.isNull("body") ? "" : o.optString("body", "").trim();
                    return new Release(o.getString("tag_name").replaceFirst("^[vV]", ""), notes, url);
                }
            }
            throw new IOException("La release non contiene un APK");
        } catch (JSONException e) {
            throw new IOException("Risposta inattesa da GitHub");
        }
    }

    public void download(File to) throws IOException {
        HttpURLConnection c = open(apk);
        if (c.getResponseCode() != 200) throw new IOException("GitHub risponde " + c.getResponseCode());
        long expected = c.getContentLength();
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(to)) {
            copy(in, out, 100_000_000);
        }
        if (expected > 0 && to.length() != expected) throw new IOException("Download incompleto");
    }

    /** Confronta i numeri uno a uno: 2.10 viene dopo 2.9. */
    public static boolean newer(String candidate, String current) {
        String[] a = candidate.split("\\."), b = current.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = number(a, i), y = number(b, i);
            if (x != y) return x > y;
        }
        return false;
    }

    private static int number(String[] parts, int i) {
        if (i >= parts.length) return 0;
        String digits = parts[i].replaceFirst("[^0-9].*$", "");
        try { return Integer.parseInt(digits); } catch (NumberFormatException e) { return 0; }
    }

    private static HttpURLConnection open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15_000);
        c.setReadTimeout(30_000);
        return c;
    }

    private static void copy(InputStream in, OutputStream out, long max) throws IOException {
        byte[] buf = new byte[64 * 1024];
        long total = 0;
        for (int n; (n = in.read(buf)) > 0; ) {
            total += n;
            if (total > max) throw new IOException("File troppo grande");
            out.write(buf, 0, n);
        }
    }
}
