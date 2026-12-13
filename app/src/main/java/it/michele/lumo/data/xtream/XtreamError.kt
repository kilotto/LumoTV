package it.michele.lumo.data.xtream

/** Errori mostrati all'utente. I messaggi non contengono mai URL o credenziali. */
sealed class XtreamError(val title: String, val hint: String) : Exception(title) {
    object InvalidAddress : XtreamError(
        "Indirizzo del server non valido",
        "Scrivilo come te l'ha dato il fornitore, per esempio nome.dominio:8080.",
    )
    object NoNetwork : XtreamError(
        "Nessuna connessione a Internet",
        "Controlla il Wi-Fi nelle impostazioni della Fire TV, poi riprova.",
    )
    object HostNotFound : XtreamError(
        "Server non trovato",
        "Controlla che l'indirizzo sia scritto bene.",
    )
    object Unreachable : XtreamError(
        "Il server non risponde",
        "Controlla indirizzo e porta. Se sono giusti, il server potrebbe essere spento.",
    )
    object Timeout : XtreamError(
        "Il server ci sta mettendo troppo",
        "Riprova tra qualche minuto.",
    )
    object Secure : XtreamError(
        "Connessione sicura (HTTPS) non riuscita",
        "Prova a scrivere l'indirizzo con http:// al posto di https://.",
    )
    object BadCredentials : XtreamError(
        "Accesso rifiutato",
        "Controlla nome utente e password: maiuscole e minuscole contano.",
    )
    class Expired(val expiresAt: Long?) : XtreamError(
        "Abbonamento scaduto",
        "Rinnovalo con il tuo fornitore, poi riprova.",
    )
    object Blocked : XtreamError(
        "Account disattivato",
        "Il fornitore ha bloccato questo account: contattalo.",
    )
    object NotXtream : XtreamError(
        "Questo non sembra un server Xtream",
        "Controlla indirizzo e porta.",
    )
    class Server(code: Int) : XtreamError(
        "Il server ha risposto con un errore ($code)",
        "Riprova tra qualche minuto.",
    )
    object InvalidResponse : XtreamError(
        "Risposta del server non riconosciuta",
        "Controlla indirizzo, nome utente e password.",
    )
}
