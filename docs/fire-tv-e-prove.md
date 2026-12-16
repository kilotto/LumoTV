# Fire TV di prova e cose ancora da provare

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

## Ancora da provare

- Griglia e schede nuove: provate sulla Fire TV via ADB; da provare il menu su un episodio, il ritorno dal player sull'episodio, una scheda senza sfondo, una serie con una stagione sola e i messaggi di errore
- Guida a griglia: provata con e senza video, dallo schermo intero, ritorno dal Replay e giorno precedente; da provare dall'anteprima, il passaggio oltre mezzanotte con ◀▶ e «Guarda in diretta / Dall'inizio»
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
- Tappe 2, 5, 6 e 6b: da provare con canali, serie e contenuti veri
