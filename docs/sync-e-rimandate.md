# Tappa 8c (Sync) e tappe rimandate

## 8c Sync tra Fire TV e Apple

- Server dell'utente: un Cloudflare Worker con database D1, lo stesso previsto per TMDB (7c). Indirizzo in `local.properties`, mai nel codice né in git; senza indirizzo, o se il server non risponde, l'app si comporta come oggi
- Si sincronizzano preferiti (con l'ordine dei canali), Da vedere, visti, punto raggiunto, Continua a guardare, canali recenti, «Non mi interessa» e impostazioni. Le credenziali mai
- Codice dell'account e chiave di cifratura si ricavano sul dispositivo da server, utente e password, con la stessa regola nelle due app. Il server riceve solo il codice e un blocco cifrato. La `syncKey` dell'app Apple (senza password) non va bene per il server
- Formato unico: ogni voce ha la data di modifica e le cancellazioni restano segnate; si unisce voce per voce sul dispositivo (come `LibrarySnapshot.merge` in `Stores.swift`). Il server rifiuta un salvataggio basato su una versione vecchia: l'app rilegge, unisce e riprova
- I dati che un'app non usa (liste personalizzate, canali modificati, attori seguiti) vanno conservati, non cancellati
- Si aggiorna all'apertura dell'app e dopo le modifiche, niente tempo reale. Se cambiano utente o password dall'app, i dati si spostano sul nuovo codice
- Prima la Fire TV (salvataggio e ripristino), con il formato già quello definitivo; le modifiche all'app Apple si fanno nel suo progetto, non da qui

## Rimandate (non fare finché non lo chiede l'utente)

- 7b Sottotitoli: impostazioni (dimensione, sfondo…) nelle Impostazioni, e sottotitoli online per i film che non ne hanno (SubDL e OpenSubtitles.com, chiavi inserite nelle Impostazioni, mai nel codice)
- 7c Trailer e cast con TMDB senza chiave nell'APK: un Cloudflare Worker dell'utente tiene la chiave come segreto (`TMDB_TOKEN`), l'app gli chiede solo trailer mancanti, cast e filmografia. Indirizzo del Worker in `local.properties` (fuori da git, eccezione da confermare a «nessun server nel codice»); senza indirizzo l'app si comporta come oggi. Il Worker non registra i titoli; in Informazioni va la dicitura richiesta da TMDB. Ordine: prima il trailer, poi cast con foto e titoli dell'attore presenti nel catalogo. Il cast di 7b passa qui

Dopo la tappa 9: promemoria dalla guida per i programmi futuri (le notifiche sulla Fire TV potrebbero essere limitate: verificare).
