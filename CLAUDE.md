# Lumo per Fire TV

Player IPTV con login Xtream Codes per Fire TV. Uso personale; APK passato ad amici stretti.

## Riferimento Apple (sola lettura)

`~/Documents/_PROJECTS/_AI/MultiPlayer/Lumo` è la versione Swift. Serve per capire API, modelli dati e comportamento. **Non modificare mai nulla in quella cartella.**

- `Sources/Core/XtreamClient.swift`: chiamate `player_api.php`, URL di riproduzione, catch-up
- `Sources/Core/Models.swift`: modelli e decodifica tollerante
- `Sources/Core/Recommendations.swift`: Suggeriti per te
- `DESIGN.md`: identità visiva (petrolio/avorio)

## Stack

- Kotlin, Jetpack Compose for TV, Media3 ExoPlayer
- minSdk 25, solo Fire OS (Android). Niente Vega OS
- Package `it.michele.lumo`

## Regole

### Telecomando
- L'app si usa solo con il telecomando: D-pad, OK, Indietro, Menu, tasti media. Niente gesti touch.
- Il focus deve essere **sempre visibile**, su ogni schermata e in ogni stato (caricamento, errore, lista vuota, dialoghi).
- Ogni schermata ha un focus iniziale esplicito e lo ripristina al ritorno. Indietro fa sempre qualcosa di prevedibile.

### Credenziali e sicurezza
- **Nessuna credenziale, server o chiave API** nel codice, nei test, nelle risorse, nei commit.
- Credenziali salvate solo sul dispositivo, cifrate (chiave nell'Android Keystore). Escluse dai backup.
- Gli URL Xtream contengono utente e password: **mai** scriverli in log, messaggi di errore o report.
- I server HTTP (non cifrati) devono funzionare.
- Nei test si usano solo dati inventati.

### Una sola connessione simultanea
L'abbonamento IPTV consente **un solo stream alla volta**.
- Un'unica istanza di player in tutta l'app.
- Prima di aprire un nuovo stream, quello precedente va fermato e rilasciato.
- Niente anteprime video, precaricamento del canale successivo o verifiche di stream in parallelo.
- Rilasciare lo stream quando l'app va in background (tasto Home, standby).
- I tentativi di riconnessione sono sequenziali, limitati e con attesa.

### Errori
- Messaggi in italiano, chiari, che dicono cosa fare. Distinguere: rete assente, server irraggiungibile, credenziali errate, abbonamento scaduto, risposta non valida.

## Funzioni

Obiettivo: Live con guida TV, Film, Serie, ricerca, Preferiti, Da vedere (separati), Suggeriti per te.
**Niente Download.**

## Come si lavora

- Si procede a tappe; ogni tappa si prova sulla Fire TV prima della successiva.
- Prima di scrivere codice per una tappa, fare le domande necessarie.
- Interfaccia e documentazione in italiano.
- Build da terminale (non c'è un Java di sistema, si usa quello di Android Studio):
  `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew assembleDebug`
