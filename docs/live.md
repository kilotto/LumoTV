# TV in diretta, anteprima, Guida TV e Replay

## Anteprima nella lista canali

- Primo OK su un canale: spariscono le categorie, lista a sinistra e anteprima a destra con le informazioni sotto. OK su un altro canale cambia l'anteprima; secondo OK sullo stesso: schermo intero senza riaprire lo stream (se l'anteprima è in errore, riprova)
- Indietro: dallo schermo intero torna all'anteprima, poi ferma il video e rimostra le categorie. ◀ nell'anteprima fa come Indietro
- ▶ va un passo avanti: categorie → canali → anteprima → guida. ▶ su un canale diverso da quello in anteprima cambia anteprima
- Dopo 5 secondi senza tasti il focus torna sul canale in anteprima
- `ui/live/LiveArea.kt` possiede player e video: passando tra anteprima e schermo intero cambia solo la dimensione del video. Non ricreare la `PlayerView` né spostarla in un altro punto della composizione

## Decisioni sul player Live

- Nel player giù va al canale sotto nella lista (numero successivo), su a quello sopra
- Nel player: su/giù cambiano canale, sinistra apre la lista, OK le informazioni, Indietro torna all'anteprima
- Sulle categorie ◀ non faceva nulla: ora premuto due volte porta alla prima categoria (avviso dopo la prima)
- Nelle barre informazioni il titolo del programma si mostra sempre per intero; codec, audio e Replay sono etichette sulla riga del canale
- Ogni riga della lista mostra «Ora: …»; la guida si chiede solo per le righe a schermo, una alla volta
- Il video non parte mai da solo: dopo il tasto Home o lo standby si torna alla lista canali
- Un canale entra nei recenti dopo 10 secondi di visione (così lo zapping non li riempie)
- La lista canali aperta dal player (sinistra) è semitrasparente: pannello con sfumatura da sinistra e righe al 55% (`ChannelList(translucent = true)`), così il video resta visibile (20/12/2026)
- Player, menu del canale (20/12/2026): il primo OK mostra le informazioni (con «OK · Opzioni»), un secondo OK con le informazioni a schermo apre il menu: «Dall'inizio» (solo con Replay e programma già iniziato, avvia `LiveViewModel.startReplay(channel, programme)`), «Qualità», «Guida TV», «Informazioni»
- Qualità: le versioni dello stesso canale (HD, FHD, HEVC…) sono canali separati del catalogo; si riconoscono dal nome pulito (`data/catalog/ChannelLabel`, porting di `ChannelLabel.swift`), niente canali «+1/+2 h», ordine da SD a 4K, doppioni distinti dal nome intero. Il cambio ferma e riapre lo stream (una sola connessione); se la versione non è nella categoria a schermo si passa a Tutti i canali. La ricerca delle versioni parte solo all'apertura del menu (prefiltro sulla parola più lunga)
- Nascondere un canale: tenere premuto OK → «Nascondi canale» (non dai Preferiti). Esce da elenchi, guida e ricerca ma resta nei Preferiti; si rimostra da Impostazioni → Canali nascosti. Salvato per dispositivo in `DeviceSettings.hiddenChannels`
- Cambiare categoria in anteprima (21/12/2026, da provare sulla Fire TV): sopra i canali c'è un chip con nome e conteggio (lo stesso della guida); ▲ dal primo canale lo raggiunge, OK apre il menu «Categoria», ▼ o Indietro tornano ai canali. Il video resta acceso: `LiveState.watching` tiene il canale in visione e `playing` vale `NOT_LISTED` (-1) se non è nella categoria sfogliata (`LiveViewModel.selectCategoryWhilePlaying`). Il ritorno automatico del focus sul canale (5 s) è sospeso con chip o menu aperti
- Nascondere una categoria (21/12/2026): tenere premuto OK su una categoria del fornitore (non Preferiti né Tutti i canali) → «Nascondi categoria». Esce dagli elenchi con i suoi canali, che restano nei Preferiti; il focus passa alla categoria vicina prima che la riga sparisca. Si rimostra da Impostazioni → Nascosti. Salvata per dispositivo in `DeviceSettings.hiddenCategories`. `LiveViewModel.load` deve copiare `hiddenCategories` quando ricrea lo stato (era il bug trovato in prova)
- I numeri dei canali non si mostrano (il telecomando Fire TV non li digita)

## Grafica della TV in diretta (bozza A «righe»)

Categorie (senza la barra delle sezioni: provata e tolta, resta il doppio ◀; non riproporla), canali a riquadri con il programma in primo piano, canale e orario sotto, barra di avanzamento; focus con bordo avorio. In anteprima le categorie spariscono. Colonna categorie compatta: titolo piccolo, righe da 40 dp su una riga sola, numero di canali, cuore e griglia su Preferiti e Tutti, linea dopo «Tutti i canali»; è `ui/components/CategoryRow`, usata da TV, Film e Serie (in Film e Serie icone anche per Da vedere, recenti e Visti). Loghi su avorio ovunque (anche guida e player). Barre del player a fascia in basso, per diretta, Replay, film ed episodi.

## Guida TV e Replay

- Menu su un canale apre la guida; freccia destra la apre dal player e dal canale già in anteprima
- Guida a griglia (bozza C): in alto il programma a fuoco, sotto 6 canali della categoria con 2 ore e mezza in orizzontale e la linea dell'ora. ▲▼ canale, ◀▶ programma (anche oltre mezzanotte), riavvolgi/avanti un giorno, Indietro o Menu chiudono. Se si sta guardando un canale il video continua in piccolo in alto a destra, con lo stesso player
- Intestazione della guida: titolo del programma in cima (grande), sotto canale, orario e minuti restanti, poi barra e trama; spaziatura 6 dp (19/12/2026)
- Categoria nella guida: a sinistra, appena sopra «Oggi» (spostato dall'alto a destra il 19/12/2026: rischiava di non vedersi), un chip con nome e conteggio (solo quando la guida si apre senza video in piccolo; con il video il canale in onda è un indice della categoria). ▲ dalla prima riga porta il focus sul chip, OK apre il menu «Categoria» (`OptionsMenu`, scorre), ▼ o Indietro tornano alla griglia. Bozze in `docs/mockup/` (scelta la B; la colonna a sinistra è stata provata e tolta)
- Il focus della griglia è disegnato dall'app (riga e ora in `GuideState`, regole in `data/catalog/GuideGrid`): i tasti arrivano tutti a `GuideScreen`. Le guide complete si chiedono solo per le righe a schermo, una alla volta
- OK su un programma passato (in archivio) lo rivede; su quello in onda chiede diretta o dall'inizio; su quelli futuri non fa nulla
- Nel Replay: il primo OK mostra le informazioni, il secondo mette in pausa; play/pausa mette in pausa subito. Sinistra/destra saltano di 1 minuto, Indietro o la fine del programma tornano alla guida
- Replay, aggiunte (19/12/2026): durante il caricamento una barra che scorre con i secondi trascorsi (il server non dà una percentuale vera; la barra di posizione sottile fu provata e tolta, serviva il caricamento); premendo sinistra/destra compare al centro l'icona ◀◀/▶▶ con «1 min» (circa 1 s). A fine programma, se il successivo sulla guida è la stessa trasmissione (titolo uguale prima di «:» o « - », senza buchi, in archivio: `Guide.nextOfSameShow`), compare «Prossimo programma» con conto alla rovescia di 8 s, «Avvia ora» e «Torna alla guida». Ogni programma nuovo ricrea la schermata (`key` in `MainActivity`), così il player precedente viene rilasciato prima
- Formati provati uno alla volta: HLS, TS, `timeshift.php`; l'ora è nel fuso del server
- I salti riaprono l'archivio da un altro minuto. **Non** spostarsi dentro lo stream (`seekTo`): in HLS resta in attesa per sempre, in TS il server chiude la connessione
- In TS `FLAG_DETECT_ACCESS_UNITS` si usa solo da Android 10 in su (26/12/2026). Sulla Fire TV Stick Lite (AFTSS, Fire OS 7) piantava il decoder video dopo circa 20 fotogrammi: immagine ferma, audio che continua, nessun errore. Lumo Dev scrive ogni 5 s i contatori del decoder nel logcat (`fotogrammi entrati=… mostrati=…`)
- In HLS non usare `DefaultHlsExtractorFactory` con `FLAG_DETECT_ACCESS_UNITS`/`NON_IDR`: il video va a scatti
- La guida del fornitore contiene doppioni sfalsati di pochi minuti: il parser li unisce
- La guida dei riquadri si chiede appena c'è il catalogo Live, senza aspettare film e serie, e solo per quelli a schermo
- Nel Replay il tasto Menu apre la velocità (0,75×–2×, 01/01/2027), la stessa dei film; torna Normale a ogni programma. La diretta non ce l'ha
