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
- Anteprima video solo dopo un OK, con lo stesso player dello schermo intero. Niente precaricamento del canale successivo né verifiche di stream in parallelo.
- Rilasciare lo stream quando l'app va in background (tasto Home, standby).
- I tentativi di riconnessione sono sequenziali, limitati e con attesa.

### Errori
- Messaggi in italiano, chiari, che dicono cosa fare. Distinguere: rete assente, server irraggiungibile, credenziali errate, abbonamento scaduto, risposta non valida.

## Funzioni

Obiettivo: Live con guida TV, Film, Serie, ricerca, Preferiti, Da vedere (separati), Suggeriti per te.
**Niente Download.**

## Come si lavora

- Si procede a tappe; ogni tappa si prova sulla Fire TV prima della successiva.
- Prima di cambiare la grafica si preparano dei mockup da approvare: fa risparmiare tempo e token (importante).
- Prima di inviare tasti alla Fire TV si guarda lo schermo, anche dopo un'attesa: può essere in uso.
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
- `player/` `LivePlayer` (diretta e Replay) e `VideoPlayer` (film ed episodi), mai insieme; `PlayerFactory` crea ExoPlayer
- `ui/login/`, `ui/home/`, `ui/live/` (lista canali, player, Replay), `ui/guide/` (guida TV a griglia), `ui/settings/` (Impostazioni a colonne)
- `ui/posters/` griglia con categorie, locandine e pezzi delle schede, comuni a Film e Serie; `ui/video/` player di film ed episodi
- `ui/movies/`, `ui/series/` stato e scheda di film e serie; `data/catalog/TitleCatalog` catalogo di entrambi
- `data/library/` punto raggiunto in film ed episodi (per account), `Resume` sceglie da dove riprendere una serie; `Library` è l'insieme di Preferiti, Da vedere, canali recenti e Continua a guardare (regole in funzioni pure)
- `ui/library/` `LibraryViewModel` e `SavedActions` (voci dei menu); `ui/components/OptionsMenu` è il menu contestuale
- `ui/home/HomeRows` costruisce righe e riquadri (`HomeCards`, usati anche dalla Ricerca); `HomeScreen` e `Schedule` li disegnano nella Home, `CardRow` nella Ricerca
- `data/catalog/CatalogSearch` la ricerca (funzioni pure); `ui/search/` schermata, tastiera e `SearchViewModel`
- `data/recommend/Recommendations` i film di «Suggeriti per te» (funzioni pure)

## Tappe

0 basi ✅ · 1 login ✅ · 2 Live e player ✅ (da provare con canali veri) · 3 Guida TV e Replay ✅ · 3b Rifiniture ✅ · 3c Anteprima nella lista canali ✅ · 3d Navigazione ✅ · 4 Film ✅ · 5 Serie ✅ (da provare con serie vere) · 6 Preferiti, Da vedere, Continua a guardare (Replay compresi) ✅ · 6b Nuova Home a righe (come su iPad) ✅ (6 e 6b da provare con contenuti veri) · 7 Ricerca ✅ (da provare aprendo un canale) · 8 Suggeriti per te ✅ · 8b Login con QR · 8c Sync tra Fire TV e Apple · 9 APK firmato · dopo: promemoria dalla guida per i programmi futuri (le notifiche sulla Fire TV potrebbero essere limitate: verificare)

### 8c Sync tra Fire TV e Apple

- Server dell'utente: un Cloudflare Worker con database D1, lo stesso previsto per TMDB (7c). Indirizzo in `local.properties`, mai nel codice né in git; senza indirizzo, o se il server non risponde, l'app si comporta come oggi
- Si sincronizzano preferiti (con l'ordine dei canali), Da vedere, visti, punto raggiunto, Continua a guardare, canali recenti, «Non mi interessa» e impostazioni. Le credenziali mai
- Codice dell'account e chiave di cifratura si ricavano sul dispositivo da server, utente e password, con la stessa regola nelle due app. Il server riceve solo il codice e un blocco cifrato. La `syncKey` dell'app Apple (senza password) non va bene per il server
- Formato unico: ogni voce ha la data di modifica e le cancellazioni restano segnate; si unisce voce per voce sul dispositivo (come `LibrarySnapshot.merge` in `Stores.swift`). Il server rifiuta un salvataggio basato su una versione vecchia: l'app rilegge, unisce e riprova
- I dati che un'app non usa (liste personalizzate, canali modificati, attori seguiti) vanno conservati, non cancellati
- Si aggiorna all'apertura dell'app e dopo le modifiche, niente tempo reale. Se cambiano utente o password dall'app, i dati si spostano sul nuovo codice
- Prima la Fire TV (salvataggio e ripristino), con il formato già quello definitivo; le modifiche all'app Apple si fanno nel suo progetto, non da qui

Rimandata (non fare finché non lo chiede l'utente):

- 7b Sottotitoli: impostazioni (dimensione, sfondo…) nelle Impostazioni, e sottotitoli online per i film che non ne hanno (SubDL e OpenSubtitles.com, chiavi inserite nelle Impostazioni, mai nel codice)

- 7c Trailer e cast con TMDB senza chiave nell'APK: un Cloudflare Worker dell'utente tiene la chiave come segreto (`TMDB_TOKEN`), l'app gli chiede solo trailer mancanti, cast e filmografia. Indirizzo del Worker in `local.properties` (fuori da git, eccezione da confermare a «nessun server nel codice»); senza indirizzo l'app si comporta come oggi. Il Worker non registra i titoli; in Informazioni va la dicitura richiesta da TMDB. Ordine: prima il trailer, poi cast con foto e titoli dell'attore presenti nel catalogo. Il cast di 7b passa qui

Prima di iniziare ogni tappa si chiede conferma all'utente.

## Anteprima nella lista canali

- Primo OK su un canale: spariscono le categorie, lista a sinistra e anteprima a destra con le informazioni sotto. OK su un altro canale cambia l'anteprima; secondo OK sullo stesso: schermo intero senza riaprire lo stream (se l'anteprima è in errore, riprova)
- Indietro: dallo schermo intero torna all'anteprima, poi ferma il video e rimostra le categorie. ◀ nell'anteprima fa come Indietro
- ▶ va un passo avanti: categorie → canali → anteprima → guida. ▶ su un canale diverso da quello in anteprima cambia anteprima
- Dopo 5 secondi senza tasti il focus torna sul canale in anteprima
- `ui/live/LiveArea.kt` possiede player e video: passando tra anteprima e schermo intero cambia solo la dimensione del video. Non ricreare la `PlayerView` né spostarla in un altro punto della composizione

## Decisioni

- Solo Media3. Per l'audio MPEG Layer II (canali Rai) c'è il decoder FFmpeg di Jellyfin (GPL-3.0: chi riceve l'APK ha diritto al sorgente)
- Media3 resta alla 1.9.x, la stessa minore del decoder FFmpeg
- Nel player giù va al canale sotto nella lista (numero successivo), su a quello sopra
- Un account per dispositivo; dati inseriti con la tastiera a schermo
- Suggeriti senza TMDB; eventuale chiave inseribile nelle impostazioni
- Filtro contenuti per adulti attivo di default
- L'app si apre sulla Home (TV, Film, Serie, poi le icone di Ricerca e Impostazioni a destra). Il video non parte mai da solo: dopo il tasto Home o lo standby si torna alla lista canali
- Nel player: su/giù cambiano canale, sinistra apre la lista, OK le informazioni, Indietro torna all'anteprima
- Sulle categorie ◀ non faceva nulla: ora premuto due volte porta alla prima categoria (avviso dopo la prima)
- Nelle barre informazioni il titolo del programma si mostra sempre per intero; codec, audio e Replay sono etichette sulla riga del canale
- Ogni riga della lista mostra «Ora: …»; la guida si chiede solo per le righe a schermo, una alla volta
- Icona e banner sono quelli dell'app Apple, in PNG; la scritta LUMO resta solo dentro l'app (`logo_lumo.xml`)
- Sulla Fire TV un'app installata a mano ha sempre l'icona quadrata tra due bande grigie: provati banner, `android:logo`, icona larga e sfondo che sborda, tutti ignorati. La tessera piena (come Netflix) viene dalle immagini dell'Appstore. Non riprovare dal manifest

## Interfaccia (vale anche per le Serie)

- Niente righe di aiuto sui tasti, né sopra le liste né nei player: sono ridondanti
- Colonne e righe sono **pannelli pieni**, non linee: `SidePanel` per categorie e menu, `ContentHeader` sopra griglia e canali, fasce `RowPanel` nella Ricerca (la Home è «Palinsesto»). Nei pannelli laterali la voce scelta usa `SelectedOnPanel`
- Contrasto: sulle superfici avorio (focus) il testo è scuro. Dentro una riga a fuoco non usare colori fissi chiari (`onSurfaceVariant`, bianco semitrasparente): lasciare il colore della riga
- Sulle locandine: voto in basso a sinistra, qualità in alto a sinistra, come nella versione Apple; sotto solo il titolo
- Nelle righe della scheda il titolo è più grande e staccato dalla copertina
- Tornando alle categorie la griglia ricomincia dal primo elemento

- Caricamenti: l'eclissi `LumoLoader` come nella versione Apple. Aprendo TV, Film o Serie prima che il catalogo ci sia si resta sulla Home con il riquadro «Carico…» sopra (vale solo Indietro, che annulla). Nella Home il riquadro è al centro finché non ci sono righe, poi diventa una capsula in basso. All'avvio «Connessione in corso…» ha lo stesso riquadro con «Modifica dati»; se la verifica non riesce si va all'account con l'errore

## Preferiti, Da vedere, Continua a guardare

- Menu su una locandina apre le voci; nelle schede ci sono i pulsanti. Sui canali si tiene premuto OK (Menu resta la guida TV)
- Segno sulla locandina in alto a destra (cuore preferiti, segnalibro da vedere), spunta in basso a destra se visto; nella riga Home dei preferiti niente cuore
- Categorie "Visti" (Film) e "Completate" (Serie) come nella versione Apple; i film si segnano anche a mano dal menu, le serie episodio per episodio. Rivedere una serie non la toglie da Completate
- Canali preferiti riordinabili: OK tenuto premuto, Sposta, su/giù, OK conferma, Indietro annulla
- I numeri dei canali non si mostrano (il telecomando Fire TV non li digita)
- I canali vanno solo nei Preferiti. Mettere un titolo nei Preferiti lo toglie da Da vedere; lo toglie anche finire il film o tutta la serie
- Preferiti (e Da vedere per film e serie) sono le prime categorie di ogni sezione, anche se vuote
- Continua a guardare: film e Replay a metà, per le serie l'episodio a metà o il prossimo. «Togli da Continua a guardare» toglie la voce e azzera il punto raggiunto (i visti restano)
- Un Replay esce dall'elenco quando finisce o quando esce dall'archivio; si riprende dal minuto
- Un canale entra nei recenti dopo 10 secondi di visione (così lo zapping non li riempie)
- Quando una voce di menu toglie l'elemento da sotto il focus, il focus va **prima** sul vicino

## Home

- Sezioni nella barra a sinistra; righe: Adesso in TV, Continua a guardare, Nuovi film, Serie aggiornate, Film e Serie da vedere, Film e Serie preferite. Le righe vuote non compaiono
- La Home scarica i tre cataloghi, uno alla volta
- Nella barra, sotto Cerca, «Guida TV» (poi Aggiorna): apre la griglia sulla categoria e sul canale visti per ultimi; Indietro torna alla Home, anche dalla diretta scelta lì
- Da Continua a guardare il video parte subito e alla chiusura si torna alla Home; anche un canale scelto in Home va a schermo intero e Indietro torna alla Home
- Indietro dalle righe torna alla barra delle sezioni

## Direzione grafica

- Il 14/12/2026 provate sulla TV la Home «Eclissi» e la «Palinsesto»: scelta **Palinsesto** (bozza B); Eclissi è stata tolta, non riproporla
- Home (`ui/home/Schedule.kt`): barra a sinistra stretta (84 dp, icone con scritta, l'ora in fondo; riquadro del focus 52 dp al centro, con 16 dp per parte: i margini devono restare uguali), «Adesso in TV» in alto (canali recenti, poi i preferiti che mancano; senza recenti solo i preferiti), loghi dei canali su riquadro **avorio** staccato dal bordo (i loghi rossi sul grigio si perdevano)
- Entrando nella barra con ◀ (o con Indietro dalle righe) si parte sempre da TV; tornando da una sezione il focus resta sulla sezione
- TV in diretta (`ui/live/`, bozza A «righe»): categorie (senza la barra delle sezioni: provata e tolta, resta il doppio ◀; non riproporla), canali a riquadri con il programma in primo piano, canale e orario sotto, barra di avanzamento; focus con bordo avorio. In anteprima le categorie spariscono. Colonna categorie compatta (scelta A): titolo piccolo, righe da 40 dp su una riga sola, numero di canali, cuore e griglia su Preferiti e Tutti, linea dopo «Tutti i canali»; è `ui/components/CategoryRow`, usata da TV, Film e Serie (in Film e Serie icone anche per Da vedere, recenti e Visti). Impostazioni invariate. Loghi su avorio ovunque (anche guida e player)
- Guida TV a griglia fatta (vedi «Guida TV e Replay»). Il resto della grafica si fa con conferma dell'utente a ogni passo
- Schermate rimanenti: il 14/12/2026 approvate tutte le varianti A dei mockup (https://claude.ai/artifact/CtQGbaroY8VWrd4wiQrrHL), da realizzare a tappe: prima griglia e schede di Film e Serie, poi le barre dei player, poi Ricerca, Impostazioni, Accesso, menu ed errori
  - Griglia: in testa il titolo a fuoco (anno, voto, qualità, punto raggiunto; niente trama, per non interrogare il server a ogni spostamento), 5 colonne. Il titolo c'è solo con il focus sulle locandine: sulle categorie la testata resta vuota
  - Scheda film «prima serata»: sfondo a tutto schermo senza locandina, pulsanti in riga, altre versioni e simili sotto. Scheda serie: stagioni a schede, episodi a riquadri orizzontali
  - Barre del player a fascia in basso, per diretta, Replay, film ed episodi
  - Griglia e schede fatte il 15/12/2026. Senza immagine di sfondo la scheda mette la locandina a destra, sfumata
  - Scheda serie: in verticale si scorre solo per ciò che non si vede (`OnlyIfHidden`), perché lo scorrimento automatico della TV toglieva il titolo; non rimetterlo
- Sotto Cerca, «Aggiorna» riscarica canali, film, serie e guida, uno alla volta
- I riquadri di caricamento sono opachi al 75% (solo lo sfondo): al 25% la scritta si confondeva con le locandine
- La guida dei riquadri si chiede appena c'è il catalogo Live, senza aspettare film e serie, e solo per quelli a schermo
- Carattere Sora incluso nell'app (`res/font`, licenza in `assets/licenses`)
- `focusRestorer` da solo non ritrova il riquadro lasciato nelle righe: serve il `FocusRequester`

## Suggeriti per te

- Riga della Home dopo «Serie aggiornate», solo film, come nella versione Apple
- I gusti sono i 10 film preferiti più recenti: fino a 8 simili ciascuno, alternati, al massimo 20. Senza preferiti la riga non c'è
- Mai proposti, in nessuna versione: preferiti, da vedere, visti e scartati
- Menu: le voci dei film più «Non mi interessa» (salvato per account, non si annulla)
- Si ricalcola fuori dalla Home o entrandoci (in Home solo se la riga è vuota); mentre è a schermo i titoli escono soltanto, così la riga non cambia sotto il focus

## Altissima qualità

- Impostazioni → Catalogo: nasconde canali, film e serie 4K, UHD, RAW e REMUX (dal nome o dalla categoria, anche in apice), come nella versione Apple. Di default **nascosti**, per dispositivo (`data/DeviceSettings`)
- Spariscono da categorie, «Tutto», Ricerca, novità, Canali recenti, versioni, simili e suggeriti
- Restano Preferiti, Da vedere, Visti e Continua a guardare
- Un film 4K che non lo dichiara né nel nome né nella categoria resta visibile

## Impostazioni

- Due colonne come nella versione Apple: menu (Account, Catalogo, Informazioni) e contenuto. La voce si apre con il focus; destra o OK entra, sinistra o Indietro tornano al menu, Indietro dal menu va alla Home
- Le impostazioni future vanno in queste voci o in una nuova voce del menu

## Ricerca

- Si apre solo dalla Home (icona con la lente, a destra). Tastiera nell'app in ordine alfabetico, non quella Fire TV; risultati in tre righe: Canali, Film, Serie TV
- Solo i nomi (niente guida TV), da 2 lettere, senza badare ad accenti, maiuscole e punteggiatura; servono tutte le parole; prima i nomi che iniziano così. Al massimo 60 per riga
- Film e serie: una sola versione per titolo e anno (le altre nella scheda)
- Ciò che si apre da un risultato, chiuso, riporta alla Ricerca sullo stesso risultato; un canale va a schermo intero
- Indietro: dai risultati alla tastiera, dalla tastiera alla Home. Il testo scritto resta finché l'app è aperta

## Film

- Pulsante «Trailer» nelle schede di film e serie solo se il fornitore manda il codice YouTube (senza TMDB), anche per un'altra versione dello stesso titolo (chieste una alla volta, al massimo 6): a tutto schermo dentro Lumo (player incorporato di YouTube in una WebView): OK pausa, ◀▶ 10 secondi, Indietro torna alla scheda. L'app YouTube non va bene: con Indietro non si torna a Lumo
- Categorie a sinistra e griglia di locandine (5 colonne), con il voto sulla locandina. Niente righe di aiuto sui tasti sopra le categorie. Tornando alle categorie la griglia ricomincia dal primo film; solo chiudendo la scheda si ritrova il film aperto. Prime categorie: «Aggiunti di recente» (300, una versione per titolo) e «Tutti i film»; ordine sempre dal più recente
- Scheda: informazioni in basso a sinistra sopra lo sfondo, Riproduci oppure Riprendi/Dall'inizio, «Altre versioni» e «Potrebbe piacerti anche» (senza TMDB, come nella versione Apple)
- Etichetta di qualità in alto a sinistra sulle locandine: dal titolo o dalla categoria, oppure dalla risoluzione quando si legge la scheda (molti film del fornitore non la indicano). Sotto le versioni c’è solo il titolo
- Punto raggiunto salvato sul dispositivo: si riprende oltre i 30 secondi, oltre il 95% il film è «Visto»
- Player: primo OK informazioni, secondo pausa; ◀▶ 10 secondi, riavvolgi/avanti 1 minuto; Menu sceglie audio e sottotitoli; Indietro torna alla scheda. Audio italiano se c'è
- I sottotitoli di testo li disegna l'app (`Subtitles`), con margine attorno alle parole; quelli a immagine la `PlayerView`
- Nei film ci si sposta dentro il file (`seekTo`), a differenza del Replay

## Serie

- Griglia, versioni, simili e player come nei Film; prime categorie «Aggiunte di recente» (per ultimo aggiornamento) e «Tutte le serie»
- Scheda: un solo pulsante che cambia scritta (Guarda, Riprendi, Prossimo, Rivedi), stagioni a schede sottolineate, sotto una linea (il focus le seleziona, entrando si va su quella a schermo). Accanto al pulsante principale le altre azioni (Dall'inizio, Trailer, Preferiti, Da vedere) sono tondi con la sola icona, il nome compare con il focus (`ui/components/IconAction`; scelta la variante D dei mockup), episodi a riquadri in una riga con sotto titolo intero e trama di quello a fuoco
- Menu su un episodio: Riproduci dall'inizio, visto/non visto, visti fino a qui
- A fine episodio avviso di 10 secondi e poi parte il successivo, anche della stagione dopo; OK parte subito, Indietro torna alla scheda. Nei film si torna subito alla scheda
- Da fare in Tappa 6 se serve: etichette «Completata» e «Nuovi episodi» (non richieste)

## Guida TV e Replay

- Menu su un canale apre la guida; freccia destra la apre dal player e dal canale già in anteprima
- Guida a griglia (bozza C): in alto il programma a fuoco, sotto 6 canali della categoria con 2 ore e mezza in orizzontale e la linea dell'ora. ▲▼ canale, ◀▶ programma (anche oltre mezzanotte), riavvolgi/avanti un giorno, Indietro o Menu chiudono. Se si sta guardando un canale il video continua in piccolo in alto a destra, con lo stesso player
- Il focus della griglia è disegnato dall'app (riga e ora in `GuideState`, regole in `data/catalog/GuideGrid`): i tasti arrivano tutti a `GuideScreen`. Le guide complete si chiedono solo per le righe a schermo, una alla volta
- OK su un programma passato (in archivio) lo rivede; su quello in onda chiede diretta o dall'inizio; su quelli futuri non fa nulla
- Nel Replay: il primo OK mostra le informazioni, il secondo mette in pausa; play/pausa mette in pausa subito. Sinistra/destra saltano di 1 minuto, Indietro o la fine del programma tornano alla guida
- Formati provati uno alla volta: HLS, TS, `timeshift.php`; l'ora è nel fuso del server
- I salti riaprono l'archivio da un altro minuto. **Non** spostarsi dentro lo stream (`seekTo`): in HLS resta in attesa per sempre, in TS il server chiude la connessione
- In HLS non usare `DefaultHlsExtractorFactory` con `FLAG_DETECT_ACCESS_UNITS`/`NON_IDR`: il video va a scatti
- La guida del fornitore contiene doppioni sfalsati di pochi minuti: il parser li unisce

## Ancora da provare

- Griglia e schede nuove: provate sulla Fire TV via ADB; da provare il menu su un episodio, il ritorno dal player sull'episodio, una scheda senza sfondo, una serie con una stagione sola e i messaggi di errore
- Guida a griglia: provata sulla Fire TV con e senza video, dallo schermo intero, ritorno dal Replay e giorno precedente; da provare dall'anteprima, il passaggio oltre mezzanotte con ◀▶ e «Guarda in diretta / Dall'inizio»
- TV in diretta nuova: lista canali dentro il player e barre del player con i loghi su avorio
- Trailer: ricerca nelle altre versioni per le serie (per i film provata con il server finto) e messaggio di errore senza rete
- Altissima qualità: serie, Ricerca e suggeriti sulla Fire TV (provati film, lista canali e l'interruttore)
- Suggeriti per te: se con il catalogo vero i titoli proposti sono pertinenti (dipende dalle categorie del fornitore)
- Ricerca: aprire un canale dai risultati e tornare indietro (anche passando da guida e Replay); errore di caricamento con «Riprova»
- Film: salti ripetuti, scelta tra più tracce audio, schermate di errore, formati `.mkv` e `.avi`, margine dei sottotitoli
- Con il telecomando vero (finora tasti inviati via ADB), compresi play/pausa, riavvolgi e avanti
- Pausa lunga nel Replay
- Replay su canali diversi da Rai 1 HD
- "Dall'inizio" di un programma in onda, lasciato scorrere a lungo
- Schermate di errore del Replay e della guida, e guida vuota

## Fire TV di prova

- Modello AFTKRT, Fire OS 8 (Android 11, API 30). Debug ADB via Wi-Fi
- La home della Fire TV tiene in memoria l'icona della prima installazione: se l'icona cambia, riavvio e `versionCode` non bastano, va disinstallata e reinstallata l'app (solo con l'ok dell'utente: si perde l'accesso)
- Sulla tastiera Fire TV via ADB «Avanti» è play/pausa (`keyevent 85`), non Invio; la tastiera offre già un QR per scrivere dal telefono
- Quando una schermata sostituisce quella a fuoco, Android assegna il focus al primo elemento prima che sappia disegnarlo: il focus c'è ma non si vede. Vedi il segnaposto in `MovieDetailScreen`
- La tastiera Fire TV manda un'azione IME anche quando si chiude con Indietro: avanzare di campo solo su `onNext`/`onDone`, mai con `onAny`
- Se `adb connect` dà "No route to host" ma la porta 5555 risponde, usare un server a parte: `adb -P 5038 connect <ip>:5555`, poi `adb -P 5038 kill-server`
- Prove senza usare l'abbonamento: `assembleDebug -PprovaSuffix` crea una copia `it.michele.lumo.prova`, da collegare a un server Xtream finto e disinstallare a fine prova
- L'app scrive nel logcat (tag `Lumo`) solo id canale, codec e codici di errore: è il primo posto dove guardare per un canale che non va
- Alcuni canali sono difettosi sul server (404, solo audio, solo video): l'app lo segnala, non è un bug del player
- I log di Media3 sono spenti e i suoi tentativi automatici disattivati (in `LivePlayer`): non riattivarli
