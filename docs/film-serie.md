# Film e Serie

## Film

- Categorie a sinistra e griglia di locandine (5 colonne), con il voto sulla locandina. Tornando alle categorie la griglia ricomincia dal primo film; solo chiudendo la scheda si ritrova il film aperto. Prime categorie: «Aggiunti di recente» (300, una versione per titolo) e «Tutti i film»; ordine sempre dal più recente
- Scheda: informazioni in basso a sinistra sopra lo sfondo, Riproduci oppure Riprendi/Dall'inizio, «Altre versioni» e «Potrebbe piacerti anche» (senza TMDB, come nella versione Apple)
- Etichetta di qualità in alto a sinistra sulle locandine: dal titolo o dalla categoria, oppure dalla risoluzione quando si legge la scheda (molti film del fornitore non la indicano). Sotto le versioni c'è solo il titolo
- Pulsante «Trailer» nelle schede di film e serie solo se il fornitore manda il codice YouTube (senza TMDB), anche per un'altra versione dello stesso titolo (chieste una alla volta, al massimo 6): a tutto schermo dentro Lumo (player incorporato di YouTube in una WebView): OK pausa, ◀▶ 10 secondi, Indietro torna alla scheda. L'app YouTube non va bene: con Indietro non si torna a Lumo
- Punto raggiunto salvato sul dispositivo: si riprende oltre i 30 secondi, oltre il 95% il film è «Visto»
- Player: primo OK informazioni, secondo pausa; ◀▶ 10 secondi, riavvolgi/avanti 1 minuto; Menu sceglie audio e sottotitoli; Indietro torna alla scheda. Audio italiano se c'è
- I sottotitoli di testo li disegna l'app (`Subtitles`), con margine attorno alle parole; quelli a immagine la `PlayerView`
- Nei film ci si sposta dentro il file (`seekTo`), a differenza del Replay

## Serie

- Griglia, versioni, simili e player come nei Film; prime categorie «Aggiunte di recente» (per ultimo aggiornamento) e «Tutte le serie»
- Scheda: un solo pulsante che cambia scritta (Guarda, Riprendi, Prossimo, Rivedi), stagioni a schede sottolineate, sotto una linea (il focus le seleziona, entrando si va su quella a schermo). Accanto al pulsante principale le altre azioni (Dall'inizio, Trailer, Preferiti, Da vedere) sono tondi con la sola icona, il nome compare con il focus (`ui/components/IconAction`), episodi a riquadri in una riga con sotto titolo intero e trama di quello a fuoco
- Menu su un episodio: Riproduci dall'inizio, visto/non visto, visti fino a qui
- A fine episodio avviso di 10 secondi e poi parte il successivo, anche della stagione dopo; OK parte subito, Indietro torna alla scheda. Nei film si torna subito alla scheda
- Da fare se serve: etichette «Completata» e «Nuovi episodi» (non richieste)

## Altissima qualità

- Impostazioni → Catalogo: nasconde canali, film e serie 4K, UHD, RAW e REMUX (dal nome o dalla categoria, anche in apice), come nella versione Apple. Di default **nascosti**, per dispositivo (`data/DeviceSettings`)
- Spariscono da categorie, «Tutto», Ricerca, novità, Canali recenti, versioni, simili e suggeriti
- Restano Preferiti, Da vedere, Visti e Continua a guardare
- Un film 4K che non lo dichiara né nel nome né nella categoria resta visibile

- Cerca (19/12/2026): prima voce della colonna categorie in Film e Serie, con la lente. OK apre la tastiera di Lumo (`ui/posters/PosterSearch`) e i risultati sono solo film (o solo serie), sempre su tutto il catalogo, senza duplicati dello stesso titolo, al massimo 300. Il testo resta quando si apre una scheda e si torna; Indietro dai risultati torna alla tastiera, dalla tastiera alla lista
