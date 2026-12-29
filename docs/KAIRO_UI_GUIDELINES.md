# Linee guida KAIRO OS

Partire dal [JPEG](design/KAIRO_REFERENCE.jpg) e dai [token](KAIRO_DESIGN_SYSTEM.md).
Il telefono con controller laterale è il caso principale; verificare anche la
modalità verticale, il foro della fotocamera e la tastiera aperta.

## Contratto di navigazione

- Home, Importa, Trofei, Browser, Impostazioni in quest'ordine. La ricerca apre
  la libreria. L1/R1 cambia sezione quando non si sta scrivendo e non c'è una scheda.
- Il dock contiene **App, Controller, Gallery**. Non aggiungere un quarto comando,
  neppure per i suggerimenti. Le icone prive di etichetta visibile devono avere
  una descrizione accessibile. Lo stato attivo non sostituisce il bordo di focus.
- Focus o stick cambiano titolo e atmosfera. A o tocco su una cover apre i dettagli.
  B/Indietro chiude prima il livello corrente. Non collegare conferma, Trofei,
  menu contestuale o cambio di selezione direttamente a `GameInteractor`.
- X apre la scheda, START il menu, Y i trofei. Riprendi e Riavvia preparano una
  modalità per il prossimo **Gioca**; chiudere annulla tale modalità. Verificare
  l'ID anche al momento della conferma. Una nuova pagina o una rimozione non deve
  autorizzare il gioco successivo.
- Mostrare solo dati presenti: SaveRAM non equivale a uno snapshot. Senza sessioni
  mostrare la raccolta reale. Browser è un portale al browser Android; Gallery
  legge anteprime locali, non richiede accesso indiscriminato alle foto.

## Implementazione e revisione

Preferire chiavi stabili, caricamento su richiesta, richieste cancellabili e
componenti Compose condivisi. Non memorizzare password, elenchi di app o URI
personali nei report. Gli overlay di gioco devono restare leggeri: nessun blur
in tempo reale, nessun listener per frame, nessuna modifica al controller di gioco.
Mantenere gli identificativi storici del package, della firma e delle preferenze.

Verificare manualmente dimensioni ridotte, font ingranditi, effetti ridotti,
assenza di rete, artwork mancante e cambio rapido di input. Registrare risultati
e lacune in [Validazione](KAIRO_UI_VALIDATION.md).
