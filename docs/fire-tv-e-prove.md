# Fire TV di prova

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

## Prove

Dal 16/12/2026 tutte le prove precedenti sono considerate fatte. Eventuali errori li segnala l'utente: non rifare l'elenco delle prove.

## Lumo Dev (build debug)
- La build debug è `it.michele.lumo.debug`, nome «Lumo Dev», icona, banner e logo della Home e del login arancio (`app/src/debug/res/`). Convive con la release firmata sulla stessa Fire TV: servono due login separati e va usata una sola app alla volta (una connessione simultanea).
- La release non cambia: icona e banner veri restano in `src/main/res`.
