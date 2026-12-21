import com.sun.net.httpserver.HttpServer;
import it.verbale.core.*;
import java.io.*;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.util.*;

public class ApiTest {
    static String lastPath, lastBody, lastHeaders;
    static int code = 200;
    static String reply;

    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
        System.out.println("OK  " + what);
    }

    public static void main(String[] args) {
        try { run(args); System.exit(0); } catch (Throwable e) { e.printStackTrace(); System.exit(1); }
    }

    static void run(String[] args) throws Exception {
        HttpServer s = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        s.createContext("/", x -> {
            lastPath = x.getRequestURI().toString();
            lastHeaders = x.getRequestHeaders().entrySet().toString().toLowerCase();
            lastBody = new String(x.getRequestBody().readAllBytes(), "ISO-8859-1");
            byte[] b = reply.getBytes("UTF-8");
            x.sendResponseHeaders(code, b.length);
            x.getResponseBody().write(b);
            x.close();
        });
        s.start();
        String base = "http://127.0.0.1:" + s.getAddress().getPort() + "/v1";
        File audio = new File(args[0]);

        reply = "{\"results\":{\"utterances\":[{\"speaker\":0,\"start\":1.2,\"transcript\":\"Ciao.\"},"
              + "{\"speaker\":0,\"start\":2,\"transcript\":\"Come va?\"},{\"speaker\":1,\"start\":3700,\"transcript\":\"Bene, perché?\"}]}}";
        String t = Api.deepgram(base, "K", "nova-3", "it", audio);
        check(t.equals("[00:01] Persona 1: Ciao. Come va?\n\n[1:01:40] Persona 2: Bene, perché?"), "Deepgram: testo diviso per persona");
        check(lastPath.startsWith("/v1/listen?model=nova-3&language=it") && lastPath.contains("diarize_model=latest"), "Deepgram: parametri");
        check(lastHeaders.contains("token k") && lastBody.length() == audio.length(), "Deepgram: chiave e audio intero");
        Api.deepgram(base, "K", "nova-3", "auto", audio);
        check(lastPath.contains("language=multi"), "Deepgram: lingua automatica");

        reply = "{\"text\":\" prova \"}";
        check(Api.openaiTranscribe(base, "K", "gpt-transcribe", "it", audio).equals("prova"), "OpenAI: risposta");
        check(lastPath.equals("/v1/audio/transcriptions") && lastBody.contains("name=\"languages[]\"") && lastBody.contains("filename=\"audio.aac"), "OpenAI: richiesta multipart");
        Api.openaiTranscribe(base, "K", "whisper-large-v3", "it", audio);
        check(lastBody.contains("name=\"language\"\r\n\r\nit"), "Whisper: campo language");

        File opus = File.createTempFile("vocale", ".opus");
        Api.openaiTranscribe(base, "K", "whisper-large-v3", "it", opus);
        check(lastBody.contains("filename=\"audio.ogg\"\r\nContent-Type: audio/ogg"), "Vocale .opus inviato come .ogg");

        code = 400; reply = "{\"error\":\"modello inesistente\"}";
        try { Api.openaiTranscribe(base, "K", "m", "it", audio); check(false, "errore"); }
        catch (IOException e) { check(e.getMessage().contains("400") && e.getMessage().contains("modello inesistente"), "Errore HTTP leggibile"); }
        code = 401;
        try { Api.openaiTranscribe(base, "K", "m", "it", audio); check(false, "errore"); }
        catch (IOException e) { check(e.getMessage().startsWith("Chiave API rifiutata"), "Chiave errata segnalata"); }
        code = 302;
        try { Api.deepgram(base, "K", "m", "it", audio); check(false, "redirect"); }
        catch (IOException e) { check(e.getMessage().contains("302"), "Redirect non seguito"); }
        s.stop(0);

        // Taglio dell'audio: i pezzi ricomposti devono essere identici all'originale
        File dir = Files.createTempDirectory("parts").toFile();
        List<File> parts = Adts.split(audio, dir, 100);
        ByteArrayOutputStream joined = new ByteArrayOutputStream();
        for (File p : parts) joined.write(Files.readAllBytes(p.toPath()));
        check(parts.size() > 1 && Arrays.equals(joined.toByteArray(), Files.readAllBytes(audio.toPath())), "Taglio AAC senza perdite (" + parts.size() + " pezzi)");
        File cut = new File(dir, "cut.aac");
        Files.write(cut.toPath(), Arrays.copyOf(Files.readAllBytes(audio.toPath()), (int) audio.length() - 13));
        File d2 = Files.createTempDirectory("parts2").toFile();
        check(Adts.split(cut, d2, 100).size() >= 1, "File interrotto a metà: si recupera");

        // MP3: argomenti = file e durata attesa in secondi
        for (int i = 1; i + 1 < args.length; i += 2) {
            File mp3 = new File(args[i]);
            File d = new File(mp3.getPath() + ".parts");
            d.mkdirs();
            List<File> p = Mp3.split(mp3, d, 60);
            int expected = (int) Math.ceil(Double.parseDouble(args[i + 1]) / 60);
            check(p.size() == expected, "Taglio MP3 " + mp3.getName() + ": " + p.size() + " pezzi");
        }

        check(Release.newer("2.10", "2.9") && Release.newer("3", "2.9.1") && !Release.newer("2.2", "2.2")
                && !Release.newer("2.1", "2.2") && !Release.newer("2.2.0", "2.2"), "Versioni: confronto");
        String url = "https://github.com/a/b/releases/download/v2.3/verbale.apk";
        String json = "{\"tag_name\":\"v2.3\",\"body\":null,\"assets\":[{\"browser_download_url\":\"" + url + "\"}]}";
        Release r = Release.parse(json, "a/b");
        check(r.version.equals("2.3") && r.notes.isEmpty() && r.apk.equals(url), "Release: lettura");
        try { Release.parse(json, "x/y"); check(false, "altra repository"); }
        catch (IOException e) { check(true, "Release: APK di un'altra repository rifiutato"); }
    }
}
