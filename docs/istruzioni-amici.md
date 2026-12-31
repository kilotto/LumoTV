# Installare Lumo sulla Fire TV

Lumo è un player per la TV in diretta, film e serie. Non contiene canali: per usarlo servono le **tue credenziali Xtream** (indirizzo del server, utente e password del tuo abbonamento). Restano solo sulla tua Fire TV, cifrate.

Funziona su Fire TV Stick e Fire TV con Fire OS 7 o successivo (anche 5/6). Ti serve solo il telecomando.

## Metodo consigliato: con l'app Downloader (5 minuti)

### 1. Installa Downloader
1. Dalla Home della Fire TV apri la **ricerca** (la lente).
2. Scrivi **Downloader** (l'icona arancione, di AFTVnews).
3. Scegli **Scarica** / **Ottieni** e aspetta l'installazione. Non aprirla ancora.

### 2. Consenti l'installazione da Downloader
1. **Impostazioni** (ingranaggio) → **Il mio Fire TV** → **Opzioni sviluppatore**.
   - Se non vedi "Opzioni sviluppatore": **Il mio Fire TV** → **Informazioni** → premi **OK** 7 volte sul nome del dispositivo, poi torna indietro.
2. Apri **Installa app sconosciute** e metti **Downloader** su **Attivo**.
   - Su Fire OS più vecchi la voce si chiama **App da origini sconosciute**: attivala.

### 3. Scarica Lumo
1. Apri **Downloader**. Se chiede permessi per i file, premi **Consenti**.
2. Nella casella dell'indirizzo scrivi solo questo numero:

   **4380580**

   Premi **Vai**. Il download parte da solo.
   (In alternativa puoi scrivere `aftv.news/4380580`.)
3. Quando finisce, premi **Installa**, poi di nuovo **Installa**.
4. Alla fine premi **Fatto** (non **Apri**: serve prima il passo successivo).
5. Downloader chiede se cancellare il file APK: scegli **Elimina**, non serve più.

### 4. Apri Lumo
1. Tieni premuto **Home** → **App** → trova **Lumo** (in fondo all'elenco). Per averlo a portata di mano: premi **Menu** (≡) su Lumo e scegli **Sposta**.
2. Al primo avvio inserisci indirizzo del server, utente e password.

L'indirizzo può essere `http://` oppure `https://`.

## Aggiornamenti
Quando esce una nuova versione, Lumo te lo dice all'avvio (**Aggiorna ora**). Basta premere OK e confermare. Non serve disinstallare: login e preferiti restano.
Se non succede, ripeti il punto 3 (il numero scarica sempre la prima versione, che poi si aggiorna da sola).

## Se qualcosa non va
- **"Installa app sconosciute" non c'è**: controlla di aver aperto Opzioni sviluppatore (punto 2) e che Downloader sia già installato.
- **Installazione bloccata**: torna al punto 2 e verifica che Downloader sia su **Attivo**.
- **"Impossibile installare" o aggiornamento rifiutato**: raro; scrivimi prima di disinstallare, così non perdi i dati.
- **Login non riesce**: controlla di scrivere indirizzo, utente e password esattamente come te li ha dati il fornitore. L'app dice se la rete è assente, il server non risponde, le credenziali sono sbagliate o l'abbonamento è scaduto.
- **Un canale non parte**: è una sola connessione per volta; se la stai usando su un altro dispositivo con lo stesso account, chiudila lì.

## Cosa sapere
- Lumo non include né fornisce contenuti, solo il tuo accesso.
- Nessuna credenziale viene inviata a me: l'app controlla solo la presenza di nuove versioni da un file pubblico.
- È un progetto personale in prova: se trovi un errore, dimmi cosa stavi facendo e cosa vedevi.
- L'app è software libero (GPL-3.0): il sorgente è su https://github.com/kilotto/LumoTV
