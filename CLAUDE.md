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
- `./gradlew testDebugUnitTest lintDebug` per test e controlli. APK di prova: `app/build/outputs/apk/debug/app-debug.apk`
- Installato solo l'SDK `android-37.0`: le versioni di Compose/AndroidX che richiedono 37.1 non compilano (Compose BOM fermo a 2026.09.00)

## Struttura (`app/src/main/java/it/michele/lumo`)

- `data/xtream/` client, indirizzo server, lettura account, errori
- `data/secure/` credenziali cifrate
- `ui/AppViewModel.kt` stato dell'app (avvio, login, home)
- `ui/components/` `TvTextField`, `LumoButton`: usare questi per avere il focus coerente
- `data/catalog/` catalogo Live e filtro adulti
- `player/` `LivePlayer` (unico player, una connessione) e tentativi di riconnessione
- `ui/login/`, `ui/home/`, `ui/live/` (lista canali, player, Replay), `ui/guide/` (guida TV), `ui/settings/` (Account)
- In arrivo: `data/library|recommend/`, `ui/movies|series|search/`

## Tappe

0 basi ✅ · 1 login ✅ · 2 Live e player ✅ (da provare con canali veri) · 3 Guida TV e Replay ✅ · 4 Film · 5 Serie · 6 Preferiti, Da vedere, Continua a guardare · 7 Ricerca · 8 Suggeriti · 9 APK firmato

## Decisioni

- Solo Media3. Per l'audio MPEG Layer II (canali Rai) c'è il decoder FFmpeg di Jellyfin (GPL-3.0: chi riceve l'APK ha diritto al sorgente)
- Media3 resta alla 1.9.x, la stessa minore del decoder FFmpeg
- Nel player giù va al canale sotto nella lista (numero successivo), su a quello sopra
- Un account per dispositivo; dati inseriti con la tastiera a schermo
- Suggeriti senza TMDB; eventuale chiave inseribile nelle impostazioni
- Filtro contenuti per adulti attivo di default
- L'app si apre sulla Home (TV, Film, Serie, Impostazioni). Il video non parte mai da solo: dopo il tasto Home o lo standby si torna alla lista canali
- Nel player: su/giù cambiano canale, sinistra apre la lista, OK le informazioni, Indietro torna alla lista

## Guida TV e Replay

- Freccia destra o Menu su un canale (lista o player) aprono la guida del canale; nel player sta sopra il video
- Guida: un giorno alla volta, sinistra/destra cambiano giorno, Indietro o Menu chiudono. Ora e dopo sotto il canale a fuoco e nella barra del player
- OK su un programma passato (in archivio) lo rivede; su quello in onda chiede diretta o dall'inizio; su quelli futuri non fa nulla
- Nel Replay: OK o play/pausa, sinistra/destra saltano di 1 minuto, Indietro o la fine del programma tornano alla guida
- Formati provati uno alla volta: HLS, TS, `timeshift.php`; l'ora è nel fuso del server
- I salti riaprono l'archivio da un altro minuto. **Non** spostarsi dentro lo stream (`seekTo`): in HLS resta in attesa per sempre, in TS il server chiude la connessione
- In HLS non usare `DefaultHlsExtractorFactory` con `FLAG_DETECT_ACCESS_UNITS`/`NON_IDR`: il video va a scatti
- La guida del fornitore contiene doppioni sfalsati di pochi minuti: il parser li unisce

## Ancora da provare

- Con il telecomando vero (finora tasti inviati via ADB), compresi play/pausa, riavvolgi e avanti
- Pausa lunga nel Replay
- Replay su canali diversi da Rai 1 HD
- "Dall'inizio" di un programma in onda, lasciato scorrere a lungo
- Schermate di errore del Replay e della guida, e guida vuota

## Fire TV di prova

- Modello AFTKRT, Fire OS 8 (Android 11, API 30). Debug ADB via Wi-Fi
- La tastiera Fire TV manda un'azione IME anche quando si chiude con Indietro: avanzare di campo solo su `onNext`/`onDone`, mai con `onAny`
- Se `adb connect` dà "No route to host" ma la porta 5555 risponde, usare un server a parte: `adb -P 5038 connect <ip>:5555`, poi `adb -P 5038 kill-server`
- Prove senza usare l'abbonamento: `assembleDebug -PprovaSuffix` crea una copia `it.michele.lumo.prova`, da collegare a un server Xtream finto e disinstallare a fine prova
- L'app scrive nel logcat (tag `Lumo`) solo id canale, codec e codici di errore: è il primo posto dove guardare per un canale che non va
- Alcuni canali sono difettosi sul server (404, solo audio, solo video): l'app lo segnala, non è un bug del player
- I log di Media3 sono spenti e i suoi tentativi automatici disattivati (in `LivePlayer`): non riattivarli
