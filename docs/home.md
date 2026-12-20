# Home, direzione grafica e interfaccia

## Home

- Sezioni nella barra a sinistra; righe: Adesso in TV, Continua a guardare, Nuovi film, Serie aggiornate, Suggeriti per te, Film e Serie da vedere (i Film e le Serie preferiti non stanno in Home, tolti il 19/12/2026: sono nelle sezioni e alimentano i Suggeriti). Le righe vuote non compaiono
- L'app si apre sulla Home (TV, Film, Serie, poi le icone di Ricerca e Impostazioni a destra)
- La Home scarica i tre cataloghi, uno alla volta
- Nella barra, sotto Cerca, «Guida TV» (poi Aggiorna): apre la griglia sulla categoria e sul canale visti per ultimi; Indietro torna alla Home, anche dalla diretta scelta lì
- Sotto Cerca, «Aggiorna» riscarica canali, film, serie e guida, uno alla volta
- Da Continua a guardare il video parte subito e alla chiusura si torna alla Home; anche un canale scelto in Home va a schermo intero e Indietro torna alla Home
- Indietro dalle righe torna alla barra delle sezioni

## Direzione grafica

- Home **«Palinsesto»** (bozza B) scelta sulla TV; «Eclissi» è stata tolta, non riproporla
- Home (`ui/home/Schedule.kt`): barra a sinistra stretta (84 dp, icone con scritta, l'ora in fondo; riquadro del focus 52 dp al centro, con 16 dp per parte: i margini devono restare uguali), «Adesso in TV» in alto (solo i canali preferiti, nell'ordine salvato; la riga «Canali recenti» è tolta dalla Home dal 20/12/2026, i recenti restano nella categoria della TV), loghi dei canali su riquadro **avorio** staccato dal bordo (i loghi rossi sul grigio si perdevano)
- Entrando nella barra con ◀ (o con Indietro dalle righe) si parte sempre da TV; tornando da una sezione il focus resta sulla sezione
- Il resto della grafica si fa con conferma dell'utente a ogni passo. Mockup approvati (tutte le varianti A): https://claude.ai/artifact/CtQGbaroY8VWrd4wiQrrHL
- Griglia: in testa il titolo a fuoco (anno, voto, qualità, punto raggiunto; niente trama, per non interrogare il server a ogni spostamento), 5 colonne. Il titolo c'è solo con il focus sulle locandine: sulle categorie la testata resta vuota
- Scheda film «prima serata»: sfondo a tutto schermo senza locandina, pulsanti in riga, altre versioni e simili sotto. Scheda serie: stagioni a schede, episodi a riquadri orizzontali. Senza immagine di sfondo la scheda mette la locandina a destra, sfumata
- Scheda serie: in verticale si scorre solo per ciò che non si vede (`OnlyIfHidden`), perché lo scorrimento automatico della TV toglieva il titolo; non rimetterlo
- Carattere Sora incluso nell'app (`res/font`, licenza in `assets/licenses`)
- `focusRestorer` da solo non ritrova il riquadro lasciato nelle righe: serve il `FocusRequester`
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
- I riquadri di caricamento sono opachi al 75% (solo lo sfondo): al 25% la scritta si confondeva con le locandine

- Uscita: Indietro dalla Home (con il focus sulle tessere) apre «Vuoi davvero uscire dall'app?» con No (focus iniziale) e «Sì, esci»; Indietro chiude il dialogo
- Segno «nuovo»: pallino ambra tenue (E0A458) davanti al titolo, sotto la locandina (niente tag sull'immagine, che resta libera per qualità e voto). Vale per i film aggiunti dopo l'ultima visita a Film > «Aggiunti di recente», al massimo 14 giorni (prima volta: 3 giorni). L'ultima visita si salva uscendo da Film (dispositivo e account, `NewnessStore`); i segni restano finché non arriva un film aggiunto dopo la visita, allora restano solo i nuovi arrivi. Non sulle serie: la loro data è l'ultimo aggiornamento. Misure del 19/12/2026: circa 5-9 film al giorno (9 in 24 ore, 16 in 3 giorni, 33 in 7), tutti con data

## Avvio e cataloghi su disco (19/12/2026)
- `data/xtream/CatalogCache`: Live, Film e Serie già decodificati (formato binario compatto con numero di versione, in `noBackupFilesDir/catalogs`, nome = impronta di server e utente). Validi 6 ore; se il server non risponde si usa la copia anche vecchia; «Aggiorna» forza il riscaricamento; il logout li cancella. **Se cambia un campo di `Channel`, `Movie`, `Series` o `Category`, alzare `VERSION` in `CatalogCache`.**
- Le tre copie si leggono insieme (`LoadCatalogs`); le richieste al server restano una alla volta (`XtreamClient.networkLock`).
- Costruzione dei cataloghi sempre fuori dal thread dell'interfaccia. `MovieTitles.clean` e `SuperHighQuality` sono scritti a mano (niente regex per titolo): i test `FastTextTest` li confrontano con le versioni a regex.
- Misure sulla Fire TV (release): avvio completo da circa 17 s a circa 4 s, 0 MB scaricati dal secondo avvio. Prima di ottimizzare si misura: log temporanei nel tag `Lumo` (R8 toglie `Log.d`: usare `Log.w`), poi si tolgono.
- Idee non fatte: salvare il catalogo già costruito, ridimensionare le locandine (memoria 170-240 MB, 46-82 MB di bitmap).

