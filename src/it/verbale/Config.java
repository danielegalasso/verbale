package it.verbale;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import it.verbale.core.Providers;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Impostazioni. Le chiavi API sono cifrate con una chiave che vive nell'Android Keystore. */
final class Config {
    final SharedPreferences p;

    Config(Context c) {
        p = c.getSharedPreferences("config", Context.MODE_PRIVATE);
        // la versione 1 salvava anche le chiavi per i riassunti: non servono più
        if (p.contains("key.anthropic") || p.contains("key.gemini") || p.contains("key.custom.s")) {
            p.edit().remove("key.anthropic").remove("key.gemini").remove("key.custom.s").apply();
        }
    }

    Providers.Provider transcriber() { return Providers.find(Providers.TRANSCRIPTION, p.getString("t", "deepgram")); }
    String model(Providers.Provider pr) { return p.getString("t.model." + pr.id, pr.model); }
    String baseUrl(Providers.Provider pr) { return pr.id.equals("custom") ? p.getString("t.url", "") : pr.baseUrl; }
    String keyId(Providers.Provider pr) { return pr.id.equals("custom") ? "custom.t" : pr.id; }
    boolean autoTranscribe() { return p.getBoolean("autoT", true); }
    String language() { return p.getString("language", "it"); }
    void setLanguage(String code) { p.edit().putString("language", code).apply(); }

    void setKey(String id, String key) throws Exception {
        if (key.isEmpty()) { p.edit().remove("key." + id).apply(); return; }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, master());
        String value = Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(c.doFinal(key.getBytes("UTF-8")), Base64.NO_WRAP);
        p.edit().putString("key." + id, value).apply();
    }

    String key(String id) {
        String value = p.getString("key." + id, null);
        if (value == null) return "";
        try {
            String[] parts = value.split(":");
            Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE, master(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
            return new String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), "UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static SecretKey master() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (!ks.containsAlias("verbale")) {
            KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
            g.init(new KeyGenParameterSpec.Builder("verbale",
                    KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build());
            g.generateKey();
        }
        return (SecretKey) ks.getKey("verbale", null);
    }
}
