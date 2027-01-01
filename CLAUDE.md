# Lumo per Fire TV

Player IPTV con login Xtream Codes per Fire TV. Uso personale; APK passato ad amici stretti. Interfaccia e documentazione in italiano.

## Riferimento Apple (sola lettura)

`~/Documents/_PROJECTS/_AI/MultiPlayer/Lumo` è la versione Swift. Serve per capire API, modelli dati e comportamento. **Non modificare mai nulla in quella cartella.**
`Sources/Core/XtreamClient.swift` (API, URL, catch-up), `Models.swift` (decodifica tollerante), `Recommendations.swift`, `DESIGN.md` (identità petrolio/avorio).

## Stack

Kotlin, Jetpack Compose for TV, Media3 ExoPlayer. minSdk 25, solo Fire OS (niente Vega OS). Package `it.michele.lumo`.
Solo Media3, alla 1.9.x (stessa minore del decoder FFmpeg di Jellyfin per l'audio MPEG Layer II dei canali Rai; GPL-3.0: chi riceve l'APK ha diritto al sorgente).

## Regole

### Telecomando
- Solo D-pad, OK, Indietro, Menu, tasti media. Niente gesti touch.
- Il focus deve essere **sempre visibile**, in ogni schermata e stato (caricamento, errore, lista vuota, dialoghi).
- Ogni schermata ha un focus iniziale esplicito e lo ripristina al ritorno. Indietro fa sempre qualcosa di prevedibile.

### Credenziali e sicurezza
- **Nessuna credenziale, server o chiave API** nel codice, nei test, nelle risorse, nei commit.
- Credenziali salvate solo sul dispositivo, cifrate (chiave nell'Android Keystore). Escluse dai backup.
- Gli URL Xtream contengono utente e password: **mai** in log, messaggi di errore o report.
- I server HTTP (non cifrati) devono funzionare. Nei test solo dati inventati.

### Una sola connessione simultanea
- Un'unica istanza di player in tutta l'app. Prima di aprire un nuovo stream, il precedente va fermato e rilasciato.
- Anteprima video solo dopo un OK, con lo stesso player dello schermo intero. Niente precaricamento né verifiche di stream in parallelo.
- Rilasciare lo stream quando l'app va in background (Home, standby).
- Riconnessioni sequenziali, limitate e con attesa.

### Errori
Messaggi in italiano, chiari, che dicono cosa fare. Distinguere: rete assente, server irraggiungibile, credenziali errate, abbonamento scaduto, risposta non valida.

## Funzioni

Live con guida TV, Film, Serie, ricerca, Preferiti, Da vedere (separati), Suggeriti per te. **Niente Download.**

## Come si lavora

- Si procede a tappe; ogni tappa si prova sulla Fire TV prima della successiva. Prima di iniziare una tappa si chiede conferma e si fanno le domande necessarie.
- Prima di cambiare la grafica si preparano mockup da approvare (risparmia tempo e token).
- Prima di inviare tasti alla Fire TV si guarda lo schermo, anche dopo un'attesa: può essere in uso.
- Build (si usa il Java di Android Studio): `JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" ./gradlew assembleDebug`
- Ogni modifica a funzioni o comportamento va annotata in `docs/modifiche-fire-tv.md` e, con lo stesso codice, in `docs/modifiche-apple.md` (stato della versione Apple, letto dal suo codice).
- A ogni release si aggiorna `CHANGELOG.md` (una sezione per versione) insieme alla riga in `docs/distribuzione.md`.
- Test e controlli: `./gradlew testDebugUnitTest lintDebug`. APK: `app/build/outputs/apk/debug/app-debug.apk`
- Per risparmiare token: Gradle con `--quiet` e `2>&1 | tail -40`; logcat con `adb logcat -d -s Lumo | tail -50`. Non leggere file interi se basta un intervallo di righe.
- Installato solo l'SDK `android-37.0`: le versioni di Compose/AndroidX che richiedono 37.1 non compilano (Compose BOM fermo a 2026.09.00).

## Dettagli per area (leggere solo quello che serve)

| Se lavori su… | Leggi |
|---|---|
| Home, grafica, pannelli, caricamenti, contrasto | `docs/home.md` |
| TV in diretta, anteprima, player Live, Guida TV, Replay | `docs/live.md` |
| Film, Serie, Trailer, Altissima qualità | `docs/film-serie.md` |
| Preferiti, Da vedere, Continua a guardare, Suggeriti, Ricerca, Impostazioni | `docs/libreria-ricerca-impostazioni.md` |
| Fire TV di prova, ADB, trucchi | `docs/fire-tv-e-prove.md` |
| Tappa 9 (APK firmato, aggiornamento guidato), 9b (approvazione dispositivi) | `docs/distribuzione.md` |
| Tappa 8b (QR, backlog), 8c (sync), 7b e 7c rimandate | `docs/sync-e-rimandate.md` |

## Struttura (`app/src/main/java/it/michele/lumo`)

- `data/xtream/` client, indirizzo server, lettura account, errori, `CatalogCache` (cataloghi su disco) · `data/secure/` credenziali cifrate
- `ui/AppViewModel.kt` stato dell'app (avvio, login, home)
- `ui/components/` `TvTextField`, `LumoButton` (usare questi per il focus coerente), `OptionsMenu` menu contestuale, `CategoryRow`, `IconAction`
- `data/catalog/` catalogo Live, filtro adulti, `TitleCatalog` (film e serie), `CatalogSearch` (funzioni pure), `GuideGrid`
- `player/` `LivePlayer` (diretta e Replay) e `VideoPlayer` (film ed episodi), mai insieme; `PlayerFactory` crea ExoPlayer
- `ui/login/`, `ui/home/` (`HomeRows`, `HomeScreen`, `Schedule`, `HomeCards`), `ui/live/` (lista, player, Replay, `LiveArea`), `ui/guide/`, `ui/settings/`
- `ui/posters/` griglia, locandine e schede comuni a Film e Serie; `ui/video/` player di film ed episodi; `ui/movies/`, `ui/series/`
- `data/library/` punto raggiunto per account, `Resume`, `Library` (Preferiti, Da vedere, recenti, Continua a guardare; funzioni pure); `ui/library/` `LibraryViewModel`, `SavedActions`
- `ui/search/` Ricerca · `data/recommend/Recommendations` Suggeriti (funzioni pure)

## Tappe

0 basi ✅ · 1 login ✅ · 2 Live e player ✅ · 3 Guida TV e Replay ✅ · 3b-3d rifiniture, anteprima, navigazione ✅ · 4 Film ✅ · 5 Serie ✅ · 6 Preferiti/Da vedere/Continua ✅ · 6b Home a righe ✅ · 7 Ricerca ✅ · 8 Suggeriti ✅ · 8b Login con QR (backlog, dettagli in `docs/sync-e-rimandate.md`) · 8c Sync Fire TV/Apple · 9 APK firmato + aggiornamento guidato ✅ (release v1.0 pubblicata il 17/12/2026, dettagli in `docs/distribuzione.md`) · 9b controllo installazioni con approvazione (dopo la 9, non iniziare finché l'utente non lo chiede) · dopo: promemoria dalla guida per i programmi futuri.
Tutte le prove sono considerate fatte (16/12/2026): gli errori li segnala l'utente. Rimandate 7b e 7c: non fare finché l'utente non lo chiede.

## Fire TV di prova (essenziale)

AFTKRT, Fire OS 8 (API 30), ADB via Wi-Fi. Il logcat (tag `Lumo`) ha solo id canale, codec e codici d'errore: è il primo posto dove guardare. Un'app installata a mano ha sempre icona quadrata tra bande grigie: non riprovare dal manifest. Se cambia l'icona va disinstallata e reinstallata (solo con l'ok dell'utente). I log di Media3 e i suoi tentativi automatici sono spenti in `LivePlayer`: non riattivarli.
