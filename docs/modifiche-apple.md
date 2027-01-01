# Modifiche: Apple

Registro per allineare le due versioni. Gemello di [modifiche-fire-tv.md](modifiche-fire-tv.md): stessi codici, stesso ordine,
stesse colonne, così si confrontano riga per riga:

    diff docs/modifiche-fire-tv.md docs/modifiche-apple.md

Stato: ✅ c'è · ⚠️ c'è ma diversa · ❌ manca · — non serve su questa piattaforma.
Sta qui perché la cartella Apple si legge soltanto. Stato letto nel codice (non provato sui dispositivi) il
01/01/2027: commit `fc5ae74` più modifiche non ancora salvate in `LumoApp`, `Components`, `HomeView`,
`PosterMenus` e `SeriesViews`.

| Codice | Data | Funzione | Stato | Come si comporta |
|---|---|---|---|---|
| M01 | 01/01/2027 | Continua a guardare: ricominciare film ed episodi | ✅ | Menu: «Riprendi da…» e «Riproduci dall'inizio» (`ContinueMenu`) |
| M02 | 01/01/2027 | Continua a guardare: Replay a metà | ❌ | Il punto del Replay non viene salvato, quindi non compare |
| M03 | 01/01/2027 | Continua a guardare: andare alla serie | ✅ | Menu: «Vai alla pagina della serie», sull'episodio (`ContinueMenu`, in modifica non salvata) |
| M04 | 01/01/2027 | Film: categoria «Suggeriti per te» | ❌ | I suggeriti sono solo nella Home |
| M05 | 01/01/2027 | Serie: categoria «Suggeriti per te» | ❌ | Nessun suggerimento per le serie |
| M06 | 01/01/2027 | Suggeriti: «Non mi interessa» | ❌ | Non c'è |
| M07 | 01/01/2027 | Scheda film: segnare «Visto» | ⚠️ | Pulsante «Visto»; segnandolo chiede se è piaciuto (per aggiungerlo ai preferiti) |
| M08 | 01/01/2027 | Suggeriti: esclusi i visti | ✅ | Esclusi i film finiti o segnati visti, in tutte le versioni (solo film: non ci sono suggeriti per le serie) |
| M09 | 01/01/2027 | Scheda film: gerarchia dei pulsanti | ✅ | Riproduci in evidenza con testo, le azioni secondarie a riquadri con la sola icona (`TileLabelStyle`) |
| M10 | 01/01/2027 | Continua a guardare: riprendere dal menu | ⚠️ | Stesso ordine, ma la voce è «Riprendi da…» con il minuto |
| M11 | 01/01/2027 | Guida TV: trama su più righe | ✅ | `ProgramSummary` separa il cast dalla trama («Con …»), toglie la firma «EPG by …» e le righe di disponibilità; limiti di righe nel pannello Live, cast di seguito nella guida. Fire TV ora fa lo stesso |
