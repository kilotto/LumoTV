# Modifiche: Fire TV

Registro per allineare le due versioni. Gemello di [modifiche-apple.md](modifiche-apple.md): stessi codici, stesso ordine,
stesse colonne, così si confrontano riga per riga:

    diff docs/modifiche-fire-tv.md docs/modifiche-apple.md

Stato: ✅ c'è · ⚠️ c'è ma diversa · ❌ manca · — non serve su questa piattaforma.
Ogni modifica, su una delle due versioni, aggiunge una riga con lo stesso codice in entrambi i file.
Le modifiche precedenti al 01/01/2027 sono in [CHANGELOG.md](../CHANGELOG.md).

| Codice | Data | Funzione | Stato | Come si comporta |
|---|---|---|---|---|
| M01 | 01/01/2027 | Continua a guardare: ricominciare film ed episodi | ✅ | Menu: «Riproduci dall'inizio», se c'è un punto da cui riprendere. OK riprende |
| M02 | 01/01/2027 | Continua a guardare: Replay a metà | ✅ | Il Replay sta in Continua a guardare; dal menu «Riproduci dall'inizio» |
| M03 | 01/01/2027 | Continua a guardare: andare alla serie | ✅ | Menu: «Vai alla scheda della serie», focus sull'episodio (anche sul «Prossimo») |
| M04 | 01/01/2027 | Film: categoria «Suggeriti per te» | ✅ | Seconda categoria. Stessi titoli della riga Home (fino a 20, dai 10 preferiti più recenti) |
| M05 | 01/01/2027 | Serie: categoria «Suggeriti per te» | ✅ | Come M04, dalle serie preferite. Escluse preferite, da vedere, completate, cominciate, scartate |
| M06 | 01/01/2027 | Suggeriti: «Non mi interessa» | ✅ | Menu nella riga Home e nelle categorie, pulsante nella scheda; salvato per account, non si annulla |
| M07 | 01/01/2027 | Scheda film: segnare «Visto» | ✅ | Icona a occhio (con la spunta se visto), oltre alla voce del menu. Non chiede se è piaciuto |
| M08 | 01/01/2027 | Suggeriti: esclusi i visti | ✅ | Mai proposti i film visti e le serie completate o cominciate, in nessuna versione |
| M09 | 01/01/2027 | Scheda film: gerarchia dei pulsanti | ✅ | Riga unica: «Riproduci»/«Riprendi» con testo, il resto a icone col nome a fuoco; «Non mi interessa» staccato in fondo |
| M10 | 01/01/2027 | Continua a guardare: riprendere dal menu | ✅ | Prima voce «Riproduci dall'ultimo punto», poi «Riproduci dall'inizio» |
| M11 | 01/01/2027 | Guida TV: trama su più righe | ✅ | Come Apple: cast separato («Con …»), tolte la firma «EPG by …» e le righe di disponibilità. Righe limitate: anteprima 6 + 2, Guida 8 + 3, fasce del player una |
