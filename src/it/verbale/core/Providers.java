package it.verbale.core;

/**
 * Elenco dei servizi. Per aggiungerne uno compatibile OpenAI basta una riga qui sotto.
 * Un servizio con un formato diverso richiede anche un metodo in Api.java.
 */
public final class Providers {
    public static final class Provider {
        public final String id, name, kind, baseUrl, model;
        Provider(String id, String name, String kind, String baseUrl, String model) {
            this.id = id; this.name = name; this.kind = kind; this.baseUrl = baseUrl; this.model = model;
        }
        @Override public String toString() { return name; }
    }

    public static final Provider[] TRANSCRIPTION = {
        new Provider("deepgram", "Deepgram (distingue chi parla)", "deepgram", "https://api.deepgram.com/v1", "nova-3"),
        new Provider("openai", "OpenAI", "openai", "https://api.openai.com/v1", "gpt-transcribe"),
        new Provider("openrouter", "OpenRouter", "openai", "https://openrouter.ai/api/v1", "openai/whisper-large-v3"),
        new Provider("groq", "Groq", "openai", "https://api.groq.com/openai/v1", "whisper-large-v3-turbo"),
        new Provider("mistral", "Mistral", "openai", "https://api.mistral.ai/v1", "voxtral-mini-latest"),
        new Provider("custom", "Personalizzato (compatibile OpenAI)", "openai", "", ""),
    };

    public static Provider find(Provider[] list, String id) {
        for (Provider p : list) if (p.id.equals(id)) return p;
        return list[0];
    }
}
