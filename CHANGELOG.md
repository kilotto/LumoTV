# Changelog

Una sezione per release, la più recente in alto. Date e commit di codice sono quelli di `git log`.
Si aggiorna a ogni release, insieme alla riga in `docs/distribuzione.md`.

## 1.2.11 (codice 15), 01/01/2027
Commit `3690347`
- Guida TV: come nella versione Apple, il cast è separato dalla trama («Con …»), spariscono la firma «EPG by …» e le date di disponibilità, e le righe sono limitate
- Continua a guardare: nel menu «Riproduci dall'ultimo punto», seguito da «Riproduci dall'inizio»

## 1.2.10 (codice 14), 01/01/2027
Commit `b8a4a84`
- Film e Serie: categoria «Suggeriti per te», con «Non mi interessa»; per le serie si parte dalle serie preferite
- Scheda film: si può segnare come visto; solo «Riproduci» ha il testo, le altre azioni sono icone col nome a fuoco
- Continua a guardare: dal menu «Riproduci dall'inizio» e, per le serie, «Vai alla scheda della serie»

## 1.2.9 (codice 13), 01/01/2027
Commit `01afbf7`
- Film ed episodi: la trama compare nella fascia informazioni del player
- Film, serie e Replay: velocità di riproduzione (0,75×, Normale, 1,25×, 1,5×, 2×) dal tasto Menu; ogni video riparte da Normale
- Film ed episodi: la scelta dei sottotitoli è ricordata

## 1.2.8 (codice 12), 26/12/2026
Commit `5ec34b3`
- Fire TV con Fire OS 7 o precedenti (provato su Stick Lite): corretto il video che si fermava subito dopo l'avvio di un canale, con l'audio che continuava

## 1.2.7 (codice 11), 21/12/2026
Commit `f6861d8`
- TV in anteprima: sopra i canali c'è il nome della categoria; ▲ dal primo canale e OK aprono il menu per cambiarla senza fermare il video

## 1.2.6 (codice 10), 21/12/2026
Commit `53d8e15`
- Player live: un secondo OK con le informazioni a schermo apre il menu del canale: «Dall'inizio» (con Replay), «Qualità» (cambia versione HD/FHD/HEVC senza uscire), «Guida TV», «Informazioni»
- TV: «Nascondi canale» e «Nascondi categoria» (tieni premuto OK); si rimostrano da Impostazioni → Nascosti. I Preferiti restano
- Impostazioni come nella versione Apple: Riproduzione (attesa all'avvio di un canale), Catalogo (Altissima qualità, Contenuti per adulti, Aggiorna catalogo, conteggi), Nascosti, Libreria (sposta i preferiti non visti in Da vedere, cancella cronologia e progressi)

## 1.2.5 (codice 9), 20/12/2026
Commit `c2f7503`
- Player: la lista canali (sinistra) è semitrasparente e lascia vedere il video
- Home: «Adesso in TV» mostra solo i canali preferiti, nell'ordine salvato; la riga «Canali recenti» è tolta dalla Home

## 1.2.4 (codice 8), 19/12/2026
Commit `db3e418`
- Aggiornamento obbligatorio: se la versione nuova è stata pubblicata da più di 7 giorni, la schermata di aggiornamento non si può rimandare («Aggiorna ora» oppure «Esci da Lumo»). `versione.json` ora contiene la data di pubblicazione (`published`), quindi vale dalla prima release che la include
- Film e Serie: nel menu e nei pulsanti delle schede «Da vedere» viene prima di «Preferiti»

## 1.2.3 (codice 7), 19/12/2026
Commit `55f9f3b`
- Home: «Adesso in TV» più basso (riquadro 280×92, logo quadrato a sinistra, titolo in alto, barra di avanzamento in basso)
- Home: senza canali preferiti né recenti, «Adesso in TV» mostra l'invito «Aggiungi canali ai preferiti per vederli qui»
- Home: «Continua a guardare» più basso e allineato a «Adesso in TV»
- Menu: «Togli» diventa «Rimuovi»
- I più votati: esclusi i titoli con prefisso «DE |»
- Locandine: il titolo segnaposto compare solo se l'immagine manca, non si vede più sotto i titoli visti

## 1.2.2 (codice 6), 19/12/2026
Commit `e799aa3`
- Film costruiti più in fretta: titoli puliti solo quando servono, raggruppamenti e «I più votati» preparati in background dopo la Home
- Controllo adulti e qualità altissima con una sola scansione dei titoli
- Home: tolte le righe «Film preferiti» e «Serie preferite» (restano nelle sezioni e alimentano i Suggeriti)

## 1.2.1 (codice 5), 19/12/2026
Commit `fdd82dd`
- Avvio molto più veloce: cataloghi Live, Film e Serie salvati su disco (validi 6 ore, usati anche se il server non risponde; «Aggiorna» li riscarica)
- Avvio completo sulla Fire TV di prova da circa 17 s a circa 4 s, nessun dato scaricato dal secondo avvio

## 1.2 (codice 4), 19/12/2026
Commit `37512d0`
- Categoria «I più votati» in Film e Serie: voto da 7 in su, ignorando i riempitivi 10 e 0, con la versione migliore di ogni titolo
- Nuovo ordine delle categorie

## 1.1 (codice 3), 19/12/2026
Commit `133e092`
- Replay: caricamento, salto e prossimo programma
- Uscita dall'app con conferma
- Cerca dentro Film e Serie
- Guida TV: chip delle categorie e intestazione con il titolo in alto
- Pallino ambra «nuovo» sui film aggiunti dopo l'ultima visita
- Build debug separata (Lumo Dev) che convive con la release

## 1.0 (codice 2), 17/12/2026
Commit `731f7ba`
Prima versione distribuita, firmata, con aggiornamento guidato da GitHub.
- Login Xtream con credenziali cifrate; una sola connessione simultanea
- TV in diretta con anteprima, Guida TV a griglia e Replay
- Film e Serie con schede, stagioni ed episodi, Riprendi, Prossimo episodio e sottotitoli
- Preferiti, Da vedere, Continua a guardare e Home a righe «Palinsesto» con barra laterale
- Ricerca di canali, film e serie; Suggeriti per te con «Non mi interessa»; Trailer
- Impostazioni e filtro adulti e qualità altissima (4K, UHD, RAW, REMUX)
- Aggiornamento guidato: controllo all'avvio, download con verifica SHA-256 e installazione
