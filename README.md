# Verbale

Registra a schermo spento o prende un file audio, trascrive, fa riascoltare l'audio, copia il testo o lo salva in .txt. Android 8 o successivo.

## Installazione
1. Scarica `verbale.apk` dall'[ultima release](https://github.com/danielegalasso/verbale/releases/latest), aprilo e consenti l'installazione da quella fonte.
2. Impostazioni: scegli chi trascrive e incolla la chiave API.
3. Tocca "Consenti l'uso in background". Su Xiaomi attiva anche "Avvio automatico" e
   batteria "Nessuna restrizione".
4. Fai una prova di 15 minuti a schermo spento.

## File audio
Tocca "Trascrivi un MP3 dal telefono" oppure la scheda "Carica MP3", poi scegli uno o più file (MP3, M4A, WAV, OGG…): vengono copiati nell'app e trascritti nella
lingua selezionata. Da WhatsApp, File e altre app puoi anche usare Condividi, "Trascrivi con Verbale".
Oltre 20 MB, i servizi diversi da Deepgram accettano solo MP3 e M4A.

## Nomi
"Rinomina" dentro la registrazione, oppure tieni premuto su una voce dell'elenco. Nome vuoto: torna la data.

## Aggiornamenti
All'apertura l'app controlla (al massimo ogni 6 ore) se su GitHub c'è una release più recente e chiede se installarla.
La prima volta Android chiede di autorizzare Verbale a installare app. Registrazioni, testi e chiavi restano.
"Più tardi" rimanda di un giorno; "Cerca aggiornamenti" è in Impostazioni.

## Widget
Impostazioni, "Aggiungi il widget alla Home" (oppure tieni premuto sulla Home, Widget, Verbale).
Tre misure: 1×1, 2×2 e 4×1, tutte ridimensionabili. Un tocco registra, il successivo ferma e avvia la trascrizione.

## Batteria
Si registra a schermo spento, in mono a 16 kHz, e la trascrizione la fa il servizio online.
Per ogni registrazione vedi quanta batteria ha consumato il telefono nel frattempo.

## Da sapere
- La trascrizione parte allo Stop (si può disattivare) e serve internet. Se fallisce, "Trascrivi di nuovo".
- Solo Deepgram distingue le persone. Gli altri ricevono l'audio a pezzi di 10 minuti.
- Durante una telefonata il microfono può essere silenziato da Android.
- Le chiavi sono cifrate nel telefono. Audio e testo restano nella memoria privata dell'app:
  disinstallandola si perdono.
- L'audio va al servizio scelto per la trascrizione.
- La lingua indica quella parlata nell'audio: non traduce.
- L'ascolto si ferma se spegni lo schermo o esci dalla registrazione.

## Aggiungere un servizio
Compatibile OpenAI: una riga in `src/it/verbale/core/Providers.java`, oppure usa "Personalizzato"
senza toccare il codice. Formato diverso: aggiungi anche un metodo in `core/Api.java` e il suo ramo
in `ProcessService.java`.

## Compilare
`./build.sh` (i pacchetti necessari sono elencati nello script).
`debug.keystore` firma l'APK e non è nella repository: tienine una copia al sicuro e non pubblicarla.
Senza, i telefoni rifiutano gli aggiornamenti e bisogna reinstallare l'app perdendo i dati.
Se manca, `build.sh` ne crea una nuova: va bene solo per prove.

## Pubblicare una versione
1. Alza `versionCode` e `versionName` in `AndroidManifest.xml` e fai il commit.
2. `./release.sh "Cosa cambia"`: compila, controlla la firma e crea la release con l'APK.
