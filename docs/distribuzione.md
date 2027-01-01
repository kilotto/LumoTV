# Tappa 9 (APK firmato + aggiornamento guidato) e 9b (approvazione dispositivi)

## Perché
L'APK passato agli amici non si può richiamare. Si può però far sì che resti aggiornabile e, in seguito, che funzioni solo con l'ok dell'utente.

## Tappa 9
- **Firma stabile**: stessa chiave per sempre (senza, Android rifiuta gli aggiornamenti e serve disinstallare perdendo i dati). Chiave fuori dal repo, con backup. Nessuna password nel codice o nei commit.
- **Aggiornamento guidato** (va nella prima versione distribuita):
  - All'avvio (e da Impostazioni) l'app legge un piccolo file pubblico con ultima versione e link all'APK. Nessun dato dell'utente inviato, nessuna credenziale.
  - Se c'è una versione più nuova, propone "Aggiorna ora": scarica l'APK, lo verifica (hash SHA-256 nel file) e apre l'installazione di Android.
  - Serve il permesso "installa app sconosciute" (guidare l'utente nelle Impostazioni) e un OK di conferma di Android: non si può evitare.
  - Tutto con il telecomando: focus visibile, Indietro prevedibile. Messaggi in italiano per rete assente, file non valido, spazio insufficiente.
  - Il download non deve tenere aperto uno stream: fermare il player prima. Supporto server HTTP non necessario qui, ma il link dell'APK in HTTPS.
- Prima di iniziare: mockup della schermata e conferma dell'hosting del file (GitHub o Cloudflare).

## Tappa 9b (rimandata, non iniziare finché l'utente non lo chiede)
Controllo installazioni con approvazione, aggiunto con un aggiornamento normale:
- Primo avvio: ID dispositivo + codice breve a schermo, "In attesa di approvazione".
- Server minimo (idea: Cloudflare Worker + KV): `register`, `status`, `approve`, `revoke`. Notifica all'utente (Telegram o ntfy) con Approva/Rifiuta.
- Token firmato (Ed25519, chiave pubblica nell'app), valido 30 giorni e rinnovato; la revoca vale al rinnovo.
- Variante: codici invito per amico con limite di dispositivi; approvazione manuale solo per i dispositivi in più.
- Il server riceve solo ID dispositivo, modello e versione: mai credenziali o URL Xtream. Dirlo agli amici.
- Limite noto: chi smonta l'APK può togliere il controllo. Accettato per uso tra amici.

## Stato tappa 9 (16/12/2026): scritta, da provare sulla Fire TV
- **Firma**: `~/.lumo-signing/lumo-release.jks` + `keystore.properties` (password casuale, fuori dal repo). `app/build.gradle.kts` firma la release se il file esiste. **Backup della cartella a carico dell'utente**: senza, nessun aggiornamento possibile.
- **Hosting**: repo pubblico (storia controllata, nessun segreto). File `versione.json` e APK come allegati della release GitHub; indirizzo stabile `.../releases/latest/download/versione.json` (`UpdateClient.MANIFEST_URL`).
- **Codice**: `data/update/` (`UpdateInfo` + `UpdateError`, `UpdateClient` con SHA-256), `ui/update/` (`UpdateViewModel`, `UpdateScreen`). Controllo all'avvio (la proposta compare solo se arriva entro 20 s), riga in Impostazioni → Informazioni. Durante la schermata gli stream vengono chiusi. FileProvider `${applicationId}.update` su `cache/update/`.
- **Android 7.1 (API 25)**: niente permesso per app; si usa l'interruttore generale "origini sconosciute".
- **Pubblicare**: `scripts/pubblica-release.sh "novità" ...` prepara i file in `build/release/`; con `--pubblica` crea la release su GitHub. Prima alzare `versionCode` e `versionName` in `app/build.gradle.kts`.
- **Prova senza pubblicare** (fatta il 17/12/2026, riuscita su AFTKRT): build release con `-PprovaSuffix=1 -PprovaManifest=http://<ip-mac>:8000/versione.json` (installata e offerta, con `versionCode` diverso), `versione.json` + APK serviti da `python3 -m http.server 8000`, finto Xtream (risposta `user_info` con `auth:1`) su :8080 per entrare. `provaManifest` vuoto in ogni build vera. Sulla Fire TV la pagina permessi è "Installa app sconosciute" e Android conferma "i tuoi dati non andranno persi".
- **R8**: con `kotlin.**` in `packageScope` la release crashava all'avvio (`IllegalAccessError kotlin.text`): tolto. Le release non erano mai state provate sul dispositivo prima di questa tappa.
- **Fatto 17/12/2026**: release v1.0 (codice 2) pubblicata; sulla Fire TV di prova la versione debug è stata disinstallata e sostituita dalla release firmata (serve rifare il login). Backup della chiave su Google Drive (`lumo-signing-backup.tgz`); la password va nel password manager dell'utente. Prossima versione: alzare `versionCode`/`versionName` e rilanciare lo script.
- **Fatto 19/12/2026**: release v1.1 (codice 3) pubblicata con `scripts/pubblica-release.sh --pubblica` (Replay, uscita con conferma, Cerca in Film e Serie, Guida, pallino «nuovo»). Il commit di codice è `133e092`.
- **Fatto 19/12/2026**: release v1.2 (codice 4) pubblicata (categoria «I più votati» in Film e Serie, nuovo ordine delle categorie). Il commit di codice è `37512d0`.
- **Fatto 19/12/2026**: release v1.2.1 (codice 5) pubblicata (avvio molto più veloce: cataloghi salvati su disco, vedi `docs/home.md`). Il commit di codice è `fdd82dd`. Regola: più release nello stesso giorno incrementano il terzo livello (1.2.1, 1.2.2…).
- **Fatto 19/12/2026**: release v1.2.2 (codice 6) pubblicata (Film più veloci da costruire, Home senza Film e Serie preferiti). Il commit di codice è `e799aa3`.
- **Fatto 19/12/2026**: release v1.2.3 (codice 7) pubblicata (Home più compatta, invito in «Adesso in TV», «Rimuovi», più votati senza «DE», locandine pulite). Il commit di codice è `55f9f3b`.

- **Aggiornamento obbligatorio (19/12/2026, in arrivo con la prossima release)**: `versione.json` ha il campo `published` (secondi Unix, scritto da `scripts/pubblica-release.sh`). Se la versione trovata è stata pubblicata da più di 7 giorni (`UpdateInfo.isMandatory`), `UpdateScreen` non offre «Più tardi» ma «Esci da Lumo»; Indietro dalla proposta esce dall'app, e da «Annulla»/«Chiudi» negli altri stati si torna alla proposta. Senza `published` (release fino alla 1.2.3) o con l'orologio del dispositivo indietro non scatta mai; vale solo per chi ha già installata una versione col codice nuovo. Senza rete l'app si apre comunque. Non provato sulla Fire TV (per provarlo: `-PprovaManifest` con `published` vecchio e `versionCode` più alto).
- **Fatto 19/12/2026**: release v1.2.4 (codice 8) pubblicata (aggiornamento obbligatorio dopo 7 giorni, «Da vedere» prima di «Preferiti»). Primo `versione.json` con `published`. Il commit di codice è `db3e418`.
- **Fatto 21/12/2026**: release v1.2.6 (codice 10) pubblicata (menu del player con «Dall'inizio» e «Qualità», «Nascondi canale» e «Nascondi categoria», Impostazioni allargate come nella versione Apple). Il commit di codice è `53d8e15`.
- **Fatto 20/12/2026**: release v1.2.5 (codice 9) pubblicata (lista canali del player semitrasparente, «Adesso in TV» solo preferiti, tolta la riga «Canali recenti» dalla Home). Il commit di codice è `c2f7503`.
- **Fatto 21/12/2026**: release v1.2.7 (codice 11) pubblicata (cambio categoria dall'anteprima Live senza fermare il video). Il commit di codice è `f6861d8`.
- **Fatto 26/12/2026**: release v1.2.8 (codice 12) pubblicata (video che si fermava con l’audio che continuava su Fire OS 7, vedi `docs/live.md`; provata su Fire TV Stick Lite). Il commit di codice è `5ec34b3`.
- **Fatto 01/01/2027**: release v1.2.9 (codice 13) pubblicata (trama nel player, velocità di riproduzione in film, serie e Replay, sottotitoli ricordati). Il commit di codice è `01afbf7`.
- **Fatto 01/01/2027**: release v1.2.10 (codice 14) pubblicata (Suggeriti in Film e Serie, «Visto» e gerarchia dei pulsanti nelle schede, nuove voci di Continua a guardare). Il commit di codice è `b8a4a84`.
- **Fatto 01/01/2027**: release v1.2.11 (codice 15) pubblicata (trama della guida come su Apple, «Riproduci dall'ultimo punto» in Continua a guardare). Il commit di codice è `3690347`.
