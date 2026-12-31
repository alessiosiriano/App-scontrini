# Roadmap

Stato aggiornato al 2026-12-22.

| Tappa | Contenuto | Stato |
| --- | --- | --- |
| M0 | Repository, compilazione automatica, firma: un APK di prova si installa | ✅ Completata (v0.1.0) |
| M1 | Foto dello scontrino (fotocamera e galleria) e testo letto a schermo | ✅ Completata (v0.2.2) |
| M2 | Righe, prezzi, quantità, sconti, totale, data, negozio, con controllo che la somma corrisponda al totale | ✅ Completata (v0.3.2) |
| M3 | Categorie, schermata di correzione, apprendimento dalle correzioni, backup e ripristino | ✅ Chiusa (v0.4.2) |
| M4 | Esportazione dei dati in altri formati (il backup è anticipato nella M3, scelta F2) | ⏸ Rimandata da Alessio (2026-11-26) |
| M5 | Statistiche e grafici | ✅ Completata (v0.5.0) |
| M6 | Miglioramenti opzionali: confronto prezzi, gestione correzioni, prova di un modello linguistico sul telefono | 🚧 In corso |

## M0: completata

- [x] Scheletro dell'app con schermata di prova
- [x] CI con stile, analisi statica, test, lint, build e controllo permessi di rete
- [x] Workflow di rilascio firmato e di generazione della chiave
- [x] Chiave di firma generata e salvata nei secret (Alessio), impronta salvata in `signing/`
- [x] Rilascio v0.1.0 e prove sul telefono, approvato da Alessio il 2026-11-23

## M1: completata

- [x] Piano e scelte di Alessio (fotocamera con cornice, foto conservate, una foto per scontrino, ML Kit)
- [x] Lettura del testo sul telefono con righe ricostruite (nome e prezzo sulla stessa riga)
- [x] Scontrini salvati con foto e testo, elenco, "Elimina foto", "Rileggi"
- [x] Fotocamera dentro l'app con cornice
- [x] Prove sul telefono (v0.2.0, v0.2.1, v0.2.2): approvata da Alessio con la v0.2.2 il 2026-11-24

## M2: completata

- [x] Piano e scelte di Alessio (2026-11-24): avviso "Da controllare", schermata in sola lettura, sconti sul prodotto,
  scontrini vecchi riletti in automatico
- [x] Primi testi di scontrini veri nella raccolta di test (`core/src/test/resources/corpus/`), senza dati di pagamento
- [x] Lettura di negozio, data, totale e righe (quantità, prezzi, sconti) con controllo della somma
- [x] Risultato mostrato nella schermata dello scontrino e nell'elenco (dati ricavati dal testo, nessuna modifica
  al database: vedi DECISIONI.md)
- [x] Rilascio v0.3.0; Alessio ha segnalato un errore su uno scontrino Conad (2026-11-25)
- [x] Rilascio v0.3.1, prove di Alessio superate (2026-11-25)
- [x] Rilascio v0.3.2 (scontrini affiancati nella foto), approvato da Alessio il 2026-11-26

## M3: chiusa

- [x] Piano e scelte di Alessio (2026-11-26): elenco di 15 categorie modificabile, dizionario, correzioni riusate
  in ogni negozio e sugli scontrini vecchi, pannello per riga, backup insieme alla modifica del database
- [x] Dizionario delle categorie con test sugli scontrini veri
- [x] Database versione 2 (righe, categorie, correzioni) con migrazione testata e copia prima della conversione
- [x] Correzione di prodotti e intestazione, "Controllato", apprendimento dalle correzioni
- [x] Schermata delle categorie
- [x] Backup e ripristino
- [x] Rilascio v0.4.0
- [x] Foto a tutto schermo con zoom, rotazione e ritaglio (richiesta di Alessio), v0.4.1
- [x] Prove della v0.4.0 e della v0.4.1 superate (2026-11-26)
- [x] Elimina scontrino, foto più leggere, riduzione delle foto vecchie dopo 3, 6 o 12 mesi (richieste di Alessio), v0.4.2
- [x] Prove sul telefono della v0.4.2, approvata da Alessio il 2026-11-26

## M5: completata

- [x] Piano e scelte di Alessio (2026-11-26): pulsante "Statistiche" in Home; spesa per mese, categoria, supermercato e
  prodotto; scelte rapide del periodo più date libere da-a; barre con dettaglio; scontrini da controllare contati con
  avviso
- [x] Calcolo delle statistiche nel modulo `core`, con test
- [x] Schermata Statistiche, rilascio v0.5.0
- [x] Prove sul telefono della v0.5.0, approvata da Alessio il 2026-11-26

## M6: in corso

- [x] Piano e scelte di Alessio (2026-11-27): prezzi nel tempo e poi gestione delle correzioni (A1); "Prezzo nel
  tempo" dal prodotto in Statistiche (B1); schermata "Gestione correzioni" (C1); prova di un modello linguistico in
  un APK separato (D2), dopo aver deciso con Alessio a cosa serve e come renderlo leggero
- [x] v0.7.0: Prezzo nel tempo, pubblicata il 2026-11-28; in prova
- [x] v0.7.1: Gestione correzioni, approvata da Alessio il 2026-11-28
- [x] Prova del modello linguistico, Laboratorio 1 (2026-11-29): Gemma 3 1B e Qwen 2.5 0,5B non utili così (testo
  mandato senza il formato di chat del modello). Scelte di Alessio (2026-11-28): serve solo a sistemare nomi e
  categorie letti male prima di mostrare lo scontrino, senza segni sulle righe cambiate; le sue correzioni vincono
  sul modello; telefono di riferimento con 4 GB di RAM
- [x] v0.8.0: correzioni riconosciute anche con più lettere diverse e categoria imparata dalle parole (scelta di
  Alessio del 2026-11-29: "prima la base, poi la prova del modello")
- [x] v0.8.1: correzioni raccolte dalle prove (Gestione scontrini con selezione multipla, categoria ricreata,
  buono sconto, righe di reparto, foto di lato); in prova
- [x] v0.8.2: scontrini lunghi, giunzione tra le foto trovata anche dai prezzi e decisa dal totale (scelta A).
- [x] v0.8.3: scontrini lunghi, righe in comune prese dalla foto sopra o da quella sotto, decide il totale.
- [x] v0.8.4: righe di reparto su più prodotti, Pewex riconosciuto.
- [x] v0.8.5: scontrini a peso senza nomi (frutteria), date con uno spazio.
- [x] v0.8.6: griglia di lettura per scontrini piegati e foto storte.
- [x] v0.8.7: giunzione oltre le righe rovinate ai bordi, totale con due importi.
- [x] v0.8.8: dettagli della lettura (posizione delle scritte) nel backup.
- [x] v0.9.0: categorie proposte anche dai database aperti di prodotti (Open Food Facts e simili), prima del
  modello linguistico.
- [ ] Laboratorio 2 (scelta A di Alessio, 2026-12-09): il modello sceglie la categoria tra le sue e il nome tra i
  prodotti simili già salvati, e solo se nessuno va scrive un nome controllato; prova sui dati del suo backup con
  punteggio automatico, motore LiteRT-LM, Gemma 3 1B contro Gemma 4 E2B

## Verso la 1.0 (scelte di Alessio del 2026-12-20)

- [x] v0.11.0: nomi comodi nelle Statistiche, correggere nome e categoria dalle Statistiche, scontrini in ordine di
  data.
- [x] v0.12.0: spazio occupato dalle foto con avviso sopra 300 MB, "Elimina foto" in blocco con scelte rapide, "Salva
  in galleria" dal visore, guida al primo avvio.
- [x] v0.13.0 (in prova): colori neutri con un colore e un'emoji per categoria, menù laterale, Home con solo elenco e
  Aggiungi, avviso sullo spazio nel menù da 100 MB
- [x] v0.13.1 (in prova): negozio imparato dalla partita IVA, Home più netta, "Aggiungi foto" sotto la foto
- [x] v0.13.2 (in prova): si installa anche su Android 15
- [x] v0.13.3 (in prova): scontrini stampati male, righe doppie negli scontrini lunghi senza totale
- [x] Prossima versione (da pubblicare): categoria del negozio, scontrini a peso stampati male, con modifica del database
- [ ] 2-3 settimane d'uso, poi una versione di sola sistemazione = 1.0. Esportazione Excel dopo la 1.0.

## Prossimi passi (scelte di Alessio del 2026-11-26)

- Esportazione per Excel (M4): rimandata da Alessio il 2026-11-26 ("per ora non serve").
- [x] v0.5.1: ritaglio impostato da solo sulla cornice per le foto della fotocamera dell'app (scelta G1); in prova.
- [x] v0.6.0: più foto per uno scontrino lungo (scelte L1, M1, N2), con modifica del database; in prova.
