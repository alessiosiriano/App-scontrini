# Changelog

Tutte le versioni installabili, dalla più recente. Ogni voce dice se la versione modifica il database.

## Prossima versione (non ancora pubblicata)

⚠ Modifica il database: aggiunge una tabella vuota e non tocca i dati salvati. Fai comunque un backup prima di
aggiornare.

- **Categoria del negozio**: in "Correggi negozio, data o totale" puoi dare una categoria a tutto il negozio, per
  esempio Frutta e verdura a una frutteria. L'app la usa per i prodotti che non riconosce, in tutti gli scontrini di
  quel negozio. Per i supermercati si lascia "Nessuna" e le categorie restano come prima.
- **Negozi senza partita IVA**: scritto una volta il nome, l'app lo ritrova dalla prima riga degli altri scontrini.
- **Scontrini a peso stampati male**: se il peso non si legge, la riga resta con il suo prezzo e un "?" al posto di
  quello che manca. Prima spariva o diventava un prodotto senza categoria.
- **Il totale non è più un prodotto** quando la parola "Totale" è illeggibile ma l'importo è la somma delle righe.
- Vale anche per gli scontrini già salvati, tranne quelli con le righe corrette a mano.

## v0.13.3 — 2026-12-29

Non modifica il database.

- **Scontrini stampati male**: se la stampante rovina sempre la stessa lettera di ogni riga, l'app riconosce lo stesso
  totale e subtotale e aggiusta i nomi, quando trova la parola giusta ("SCAN SRZA" diventa "SCAMORZA").
- **Scontrini lunghi senza prodotti doppi**: le foto si uniscono bene anche se hanno molte righe in comune o se il
  totale non si legge. Se l'app non è sicura, lo dice e c'è il pulsante "Togli le righe ripetute".
- **Importi al posto giusto** quando prezzo e sconto di un prodotto sono stati letti una riga più sotto.
- **"PET" è una bottiglia**: un vino in bottiglia di plastica non finisce più in Animali.
- Vale anche per gli scontrini già salvati, tranne quelli con le righe corrette a mano.

## v0.13.2 — 2026-12-22

Non modifica il database.

- **Si installa anche su Android 15**: prima serviva Android 16. Per il resto è uguale alla v0.13.1.

## v0.13.1 — 2026-12-22

Non modifica il database.

- **Il negozio si impara**: se il nome non si legge, l'app riconosce il negozio dalla partita IVA stampata sullo
  scontrino. Basta che il nome sia stato letto bene, o scritto da te, su un altro scontrino dello stesso negozio. Vale
  anche per gli scontrini già salvati. I nomi letti sullo scontrino o scritti da te non vengono mai cambiati.
- **Nome del negozio cercato meglio**: anche se è più in basso o spezzato, o se
  la riga dei titoli ("Descrizione, IVA, Prezzo") non si legge.
- **Home più netta**: fondo grigio con ogni scontrino in un riquadro chiaro con bordo; mese e totale in una fascia a
  contrasto, più grandi.
- **Aggiungi foto** (prima "Aggiungi un pezzo") è un pulsante sotto la foto dello scontrino, non più nel menù.

## v0.13.0 — 2026-12-22

**Modifica il database**: aggiunge a ogni categoria l'emoji e il colore. Scontrini, prodotti, correzioni e categorie
restano come sono. Prima di installarla fai un backup con le foto. I backup vecchi si ripristinano in questa versione;
quelli fatti con questa versione non si aprono con le versioni precedenti.

- **Colori nuovi**: sfondo neutro, chiaro o scuro come il telefono; i colori sono quelli delle categorie. Ambra vuol
  dire "Da controllare", rosso solo eliminare. L'app non prende più i colori dallo sfondo del telefono.
- **Menù laterale**: il pulsante in alto a sinistra apre Statistiche, Categorie, Gestione correzioni, Gestione scontrini,
  Backup e ripristino e Guida. In Home restano solo gli scontrini e il pulsante Aggiungi.
- **Home più leggibile**: ogni scontrino ha il suo riquadro, con negozio e importo grandi; gli scontrini sono divisi per
  mese, con il totale del mese.
- **Aggiungi apre subito la fotocamera**; accanto allo scatto c'è Galleria.
- **Emoji e colore per ogni categoria**: quelle iniziali li hanno già. In Categorie, toccandone una, cambi nome, emoji
  (da un elenco o dalla tastiera) e colore (12 pronti o uno qualsiasi). Se un colore si legge male, l'app lo aggiusta.
  Emoji e colori si vedono negli scontrini, nelle Statistiche e quando scegli una categoria.
- **Scontrino più ordinato**: le azioni che servono di rado (correggere negozio, data o totale, aggiungere un pezzo,
  rileggere, vedere il testo letto, eliminare) sono nel menù in alto a destra. Anche toccare il negozio apre la
  correzione. La foto si apre dall'icona in alto o toccandola in fondo.
- **Spazio delle foto**: l'avviso ora compare nel menù, con un segnalino sul pulsante, e si apre da Backup e ripristino.
  La soglia iniziale è 100 MB invece di 300; se l'avevi già scelta tu, resta la tua. Il promemoria in Home sulle foto
  vecchie da rimpicciolire non c'è più: il pulsante per farlo è sempre in Backup e ripristino.

## v0.12.0 — 2026-12-22

Non modifica il database.

- **Avviso sullo spazio**: quando le foto superano 300 MB compare un avviso in Home con "Riduci foto", che rimpicciolisce
  quelle degli scontrini in ordine, anche recenti. Quelle "Da controllare" restano intere. La soglia si cambia in Backup
  e ripristino (da 100 a 1000 MB). La riduzione non si può annullare: l'avviso propone prima un backup.
- **Elimina foto in blocco**: in Gestione scontrini puoi eliminare le foto di più scontrini tenendo prodotti, prezzi e
  statistiche. Se il testo di uno scontrino non è stato letto tutto, la sua foto non viene toccata.
- **Scelta rapida**: in Gestione scontrini scegli in un colpo gli scontrini più vecchi di 3, 6 o 12 mesi, di un negozio,
  o solo quelli a posto; i criteri si possono combinare.
- **Salva in galleria**: aprendo la foto di uno scontrino puoi copiarla nella galleria (album Scontrini), ruotata e
  ritagliata come la vedi. Le app che leggono la galleria potranno vederla.
- **Guida**: cinque pagine alla prima apertura (anche dopo questo aggiornamento), che si possono saltare e riaprire dal
  pulsante "Guida" in Home.

## v0.11.0 — 2026-12-20

Non modifica il database.

- **Nomi comodi nelle Statistiche**: prodotti e "Prezzo nel tempo" usano il nome che vedi nello scontrino, non più il
  testo stampato. Lo stesso prodotto comprato in negozi diversi finisce in un'unica riga. Dopo un aggiornamento
  qualche nome proposto può cambiare e il prodotto spostarsi di riga; i totali restano sempre gli stessi, e un nome
  dato da te non cambia mai.
- **Correggere un prodotto dalle Statistiche**: nella pagina di un prodotto c'è "Correggi nome e categoria". La
  modifica vale per tutti gli scontrini dove compare (anche dove l'avevi scelta a mano) e per quelli futuri, come una
  correzione fatta nello scontrino.
- **Scontrini in ordine di data**: in Home e in Gestione scontrini il più recente sta in alto secondo la data stampata
  (o quella che hai scritto). Il titolo di ogni scontrino è quella data (con l'ora, se letta); se la data non è stata letta restano giorno e
  ora in cui hai salvato la foto, che decidono anche la posizione.

## v0.10.0 — 2026-12-17

Non modifica il database.

- **Nomi e categorie dai prodotti veri**: per le righe che non hai mai corretto l'app cerca il prodotto tra circa
  96.000 prodotti venduti in Italia (Open Food Facts) e chiede al classificatore addestrato, gli stessi del
  laboratorio 9. Se lo trova, mostra il nome per esteso ("Consilia tonno al naturale" invece di "R CONSILIA TONNO NAT.
  2") anche quando non è sicuro; altrimenti scioglie le abbreviazioni parola per parola. La categoria arriva da qui
  solo quando dizionario, tue abitudini e parole dei database non bastano. Nei dettagli della riga resta il testo
  stampato. Le tue correzioni vincono sempre. Tutto sul telefono, niente internet.
- **Vale anche per gli scontrini già salvati**: nomi e categorie proposti si calcolano quando apri l'app; nel database
  non cambia niente e le righe sistemate da te restano come sono.
- Il catalogo si prepara da solo all'avvio (qualche secondo, di più la prima volta dopo l'installazione): nel
  frattempo gli scontrini si vedono come prima e si aggiornano appena è pronto.

## v0.9.0 — 2026-12-09

Non modifica il database.

- **Meno prodotti "Da assegnare"**: per i prodotti mai corretti l'app propone la categoria anche usando parole e marche
  di circa 130.000 prodotti venduti in Italia, presi dai database aperti Open Food Facts, Open Beauty Facts, Open Pet
  Food Facts e Open Products Facts. Capisce anche molte abbreviazioni ("LENT." per lenticchie). Sui tuoi scontrini di
  prova le righe da assegnare scendono da 73 a 44, senza proposte sbagliate. I dati sono dentro l'app (circa 200 KB):
  niente viene scaricato. Le tue correzioni restano sempre più importanti delle proposte.

## v0.8.8 — 2026-12-09

Non modifica il database.

- **Dettagli della lettura nel backup**: per ogni foto letta (o riletta) da questa versione, il backup contiene anche
  dove stanno le scritte nella foto (cartella `letture`), così una lettura sbagliata si può ricontrollare senza la
  foto. Non vengono ripristinati e si cancellano insieme alla foto.

## v0.8.7 — 2026-12-09

Non modifica il database.

- **Scontrini lunghi con i bordi delle foto rovinati** (carta arrotolata o foto storta): le due foto si uniscono
  anche quando le ultime righe della prima e le prime della seconda sono illeggibili, se il totale lo conferma.
- **Totale**: se sulla riga del totale finisce anche l'importo dell'IVA, vale quello uguale al subtotale.

## v0.8.6 — 2026-12-09

Non modifica il database.

- **Scontrini piegati, arrotolati o fotografati storti**: le righe seguono la curva della carta, così ogni prezzo
  resta accanto al suo prodotto. Le scritte di traverso (il bordo di un altro scontrino nella foto) non incollano
  più due righe in una.

## v0.8.5 — 2026-12-08

Non modifica il database.

- **Scontrini a peso senza nomi** (frutteria, scelta di Alessio): le righe "peso, prezzo al kg, importo" diventano
  prodotti chiamati "1,130 kg × 1,00 €/kg" (o "1 × 1,50 €" per i pezzi), in Frutta e verdura; il totale viene da
  "Tot". Si possono rinominare; il nome dato a una riga non si applica alle altre.
- **Date con uno spazio** ("30. 11.2026") lette.

## v0.8.4 — 2026-12-08

Non modifica il database.

- **Negozio Pewex riconosciuto.**
- **Righe di reparto per più prodotti** (prove di Alessio): "GASTRONOMIA- 6,69" sopra due prodotti da 3,70 e 2,99
  non è più contata come sconto. Lo scontrino Pewex del 3 dicembre con tre buoni punti premio ora torna.

## v0.8.3 — 2026-12-07

Non modifica il database.

- **Scontrini lunghi, giunzione da tutte e due le foto** (prove di Alessio sulla v0.8.2): le righe in comune tra
  due foto si provano prese sia dalla foto sopra sia da quella sotto, e il totale sceglie. Prima venivano sempre da
  quella sotto, ma a volte è l'inizio della foto sotto a essere sfalsato. Lo scontrino Pewex da 53,60 € e quello del
  7 dicembre da 67,06 € ora tornano.
- **Prezzi con un punto in più:** un prezzo letto come "4,99." viene letto 4,99.

## v0.8.2 — 2026-12-01

Non modifica il database.

- **Scontrini lunghi, nuova giunzione** (scelta A di Alessio): dove due foto si sovrappongono l'app cerca le righe
  in comune anche dalla sequenza dei prezzi, che la lettura sbaglia molto meno dei nomi. Tra le giunzioni possibili
  sceglie quella che fa tornare la somma con il totale stampato. Le righe in comune si prendono dalla foto sotto,
  dove nomi e prezzi non sono sfalsati dal bordo della foto. Vale anche per gli scontrini già salvati con "Rileggi".

## v0.8.1 — 2026-11-30

Non modifica il database. Correzioni raccolte dalle prove di Alessio sulla v0.8.0.

- **Gestione scontrini** (richiesta di Alessio): nuovo pulsante nella schermata iniziale. Scegli più scontrini
  insieme (anche "Seleziona tutti") e li elimini, oppure riduci subito le loro foto senza aspettare i mesi scelti.
  Le correzioni imparate e le categorie restano.
- **Categoria ricreata:** se elimini una categoria iniziale (per esempio "Pane, pasta e riso") e poi ne crei una con
  lo stesso nome, il dizionario torna a usarla. Vale anche per chi l'ha già fatto: l'app lo sistema all'avvio, così
  il pane non finisce più in "Frutta e verdura".
- **Buono sconto dopo il subtotale:** un "BUONO SCONTO" stampato tra SUBTOTALE e TOTALE ora conta come sconto sullo
  scontrino, anche se la riga è letta sporca.
- **Righe di reparto:** righe come "MACELLERIA 15,93-" o "GASTRONOMIA - 1,39" (Pewex), che ripetono l'importo dei
  prodotti sotto, non vengono più prese per prodotti o sconti.
- **Foto di lato o storte:** prima di ricostruire le righe il testo viene raddrizzato, così una foto scattata di
  lato non mette più tutti i nomi su una riga e tutti i prezzi su un'altra. Serve "Rileggi il testo dalla foto" sugli
  scontrini già letti male.

## v0.8.0 — 2026-11-29

Non modifica il database.

- **Prodotti già corretti riconosciuti anche se letti male** (scelta di Alessio del 2026-11-29): una tua correzione
  vale anche quando lo scontrino nuovo legge il prodotto con qualche errore tipico del lettore: lettere confuse (E e
  F, I e L, O e D…) o uno spazio in più o in meno. Una sola differenza vera è tollerata, così varianti come COTTO e
  CRUDO restano prodotti diversi. Vince la correzione più simile, poi quella dello stesso negozio.
- **Categoria imparata dalle parole**: se una parola (per esempio "LAVAZZA") è sempre finita nella stessa
  categoria, un prodotto nuovo con quella parola riceve quella categoria. Le parole di prodotto del dizionario
  ("BISCOTTI") vincono sempre; se è successo almeno due volte vince su una marca del dizionario, se una volta sola
  serve solo dove il dizionario non sa cosa dire. Il nome del negozio e le parole usate in categorie diverse non
  contano.

## v0.7.1 — 2026-11-28

Non modifica il database.

- **Gestione correzioni** (scelta C1 di Alessio): nuovo pulsante nella schermata iniziale con l'elenco delle
  correzioni che l'app ha imparato (scritta dello scontrino, nome, categoria, negozio), con una ricerca. Ognuna si
  può modificare o dimenticare, e il cambio vale subito anche sugli scontrini già salvati. Come categoria si può
  scegliere "Nessuna: decide l'app", per tornare alla scelta automatica.

## v0.7.0 — 2026-11-28

Non modifica il database.

- **Prezzo nel tempo** (scelta B1 di Alessio): in Statistiche tocca un prodotto e vedi il suo prezzo in tutti gli
  scontrini salvati, con data e negozio: ultimo, più basso, più alto e medio, un grafico con una barra per acquisto
  e l'elenco degli acquisti. I prodotti a peso si confrontano al kg, gli altri al pezzo, già al netto degli sconti.
  Un tocco su un acquisto apre lo scontrino.

## v0.6.1 — 2026-11-27

Non modifica il database.

- **Elimina foto su uno scontrino lungo** (richiesta di Alessio): i pezzi spariscono e lo scontrino diventa come uno
  di una foto sola, con lo stesso messaggio "La foto di questo scontrino è stata eliminata: resta il testo". Il testo
  unito, le righe e il totale restano. Anche gli scontrini lunghi a cui hai già eliminato le foto con la v0.6.0 ora
  si vedono così.

## v0.6.0 — 2026-11-27

**⚠ Modifica il database** (aggiunge un elenco dei pezzi di ogni scontrino). Prima della conversione l'app tiene da
parte una copia del database com'era. Scontrini, correzioni e foto restano tutti: ogni scontrino salvato diventa uno
scontrino di un solo pezzo.

- **Scontrini lunghi in più foto** (scelte di Alessio): nella schermata dello scontrino c'è "Aggiungi un pezzo". Si
  fotografa la parte che segue con la fotocamera dell'app o la si sceglie dalla galleria, anche giorni dopo. Ogni
  pezzo viene letto da solo e i testi vengono uniti dall'alto in basso.
- **Righe ripetute tolte da sole:** se due pezzi hanno in comune alcune righe dove si toccano, nel testo unito
  compaiono una volta sola.
- **Ordine dei pezzi:** quello in cui li aggiungi; con "Su" e "Giù" sposti un pezzo, con "Togli" lo togli (con la sua
  foto) per rifarlo.
- "Rileggi" rilegge tutti i pezzi; "Elimina foto" cancella le foto di tutti i pezzi e tiene il testo. Ogni pezzo si
  apre a tutto schermo e si può ruotare e ritagliare.

## v0.5.1 — 2026-11-26

Non modifica il database.

- **Lettura solo dentro la cornice** (scelta di Alessio): per le foto fatte con la fotocamera dell'app, il ritaglio
  viene impostato da solo sulla cornice, con un piccolo margine. Il testo di quello che sta fuori (il tavolo, un altro
  scontrino) non viene più letto. La foto resta intera: con "Ritaglia" puoi allargare o togliere il ritaglio.
- Le foto scelte dalla galleria restano come prima, intere.

## v0.5.0 — 2026-11-26

Non modifica il database: non serve un backup prima di aggiornare.

- **Statistiche** (M5, scelte di Alessio): nuovo pulsante "Statistiche" nella schermata iniziale. Mostra la spesa
  totale del periodo, la spesa per mese, per categoria, per supermercato e i prodotti su cui spendi di più o che
  compri più spesso.
- **Periodo:** scelte rapide (questo mese, mese scorso, ultimi 3 mesi, quest'anno, ultimi 12 mesi, tutto), frecce per
  andare indietro o avanti, e "Scegli date…" per un periodo qualsiasi da un giorno a un altro (richiesta di Alessio).
- **Dettaglio:** toccando una barra vedi cosa c'è dentro (i prodotti di una categoria, gli scontrini di un negozio o
  di un prodotto) e da lì apri lo scontrino. Toccando un mese vedi solo quel mese.
- Gli scontrini "Da controllare" o senza testo letto contano, e un avviso in cima dice quanti sono nel periodo.

## v0.4.2 — 2026-11-26

Non modifica il database.

- **Elimina scontrino** (richiesta di Alessio): in fondo alla schermata dello scontrino. L'app chiede conferma, poi
  cancella lo scontrino, le sue righe e la sua foto.
- **Foto nuove più leggere:** l'app salva una copia JPEG della foto con il lato lungo di al massimo 4000 pixel. Il
  testo si legge come prima, ma ogni foto pesa circa la metà.
- **Spazio delle foto** (richiesta di Alessio), in "Backup e ripristino": quanto occupano le foto e dopo quanti mesi
  (3, 6 o 12; all'inizio 12) le foto degli scontrini in ordine si possono rimpicciolire. Il pulsante "Rimpicciolisci"
  le riduce a circa 200 KB l'una, sempre leggibili. Gli scontrini "Da controllare" non vengono mai toccati. La
  schermata iniziale avvisa quando ci sono foto da rimpicciolire e consiglia di fare prima un backup.

## v0.4.1 — 2026-11-26

**⚠ Modifica il database** (aggiunge solo due informazioni per ogni foto). Prima della conversione l'app tiene da
parte una copia del database com'era. Scontrini, correzioni e foto restano tutti.

- **La foto si apre a tutto schermo** (richiesta di Alessio): dalla schermata dello scontrino tocca la foto o "Apri
  la foto". Con due dita la ingrandisci e ti sposti; due tocchi la riportano alla misura intera.
- **Ruota:** gira la foto di 90 gradi.
- **Ritaglia:** trascina gli angoli sulla parte da tenere. "Rileggi" legge solo quella parte, utile quando nella
  foto ci sono il tavolo o un altro scontrino accanto. "Tutta la foto" toglie il ritaglio.
- La foto originale non viene mai modificata (scelta di Alessio): rotazione e ritaglio si possono cambiare o togliere
  quando vuoi.

## v0.4.0 — 2026-11-26

**⚠ Modifica il database.** Prima della conversione l'app tiene da parte una copia del database com'era
(`files/database-copies/` nella memoria privata dell'app). Gli scontrini salvati restano tutti.

- **Categorie:** ogni prodotto ha una categoria, tra le 15 scelte da Alessio. All'inizio la propone l'app con un
  dizionario di parole tipiche (scritta "(proposta)"); i prodotti che non riconosce sono "Da assegnare".
- **Categorie modificabili:** dalla schermata iniziale, "Categorie": aggiungi, rinomina, sposta su e giù, elimina.
  Eliminando una categoria l'app chiede dove spostare i suoi prodotti.
- **Correzioni:** tocca un prodotto per correggere nome, categoria, prezzo, sconto e pezzi, o per eliminarlo; puoi
  aggiungere un prodotto mancante e correggere negozio, data e totale. Se la somma non torna ma hai controllato tu,
  c'è il pulsante "Controllato".
- **L'app impara:** nome e categoria corretti valgono anche per lo stesso prodotto sugli altri scontrini, anche
  quelli già salvati e anche con un carattere letto diverso; la correzione fatta nello stesso negozio vince. Le righe
  corrette a mano una per una restano come le hai lasciate.
- **"Rileggi"** su uno scontrino corretto chiede conferma, perché toglie le correzioni di prezzi e righe di quello
  scontrino; nomi e categorie imparati restano.
- **Backup e ripristino:** dalla schermata iniziale, "Backup e ripristino". Il backup è un file che salvi dove
  vuoi (con o senza foto). Il ripristino sostituisce tutti i dati con quelli del backup e riavvia l'app; i dati di
  prima restano in una copia sul telefono.

## v0.3.2 — 2026-11-25

- Il totale si trova anche quando nella foto c'è un altro scontrino accanto e il testo dei due si mescola sulla
  stessa riga (segnalato da Alessio): "TOTALE", "Importo pagato" e "Pagamento elettronico" sono cercati in tutta la
  riga e non solo all'inizio.

Nessuna modifica al database.

## v0.3.1 — 2026-11-25

- Corretta la lettura degli scontrini Conad segnalata da Alessio: il nome del prodotto stampato sotto la riga
  "6 x 1,59 9,54" ora è riconosciuto, l'IVA scritta con i decimali ("4,00%") non finisce più nel nome e la riga
  "TOT. ALTRI SCONTI" non toglie lo sconto una seconda volta.
- Il prezzo pieno e lo sconto tra parentesi, come "(13,74 - sc. 4,20)", sono mostrati sul prodotto.
- Se il totale è letto male ma l'importo pagato coincide con il subtotale o con il pagamento elettronico, l'app
  usa l'importo pagato.

Nessuna modifica al database.

## v0.3.0 — 2026-11-24

- Lo scontrino ora mostra negozio, data e ora d'acquisto, totale e l'elenco dei prodotti con quantità, prezzi e
  sconti. Lo sconto stampato sotto un prodotto è attaccato a quel prodotto; i buoni valgono per tutto lo scontrino.
- L'app controlla che la somma delle righe corrisponda al totale. Se non torna, o se manca il totale, lo
  scontrino è segnato "Da controllare" anche nell'elenco; nella schermata dello scontrino c'è la differenza in
  euro. Un prezzo letto male resta "prezzo non letto": l'app non inventa mai un numero.
- Gli scontrini salvati con le versioni precedenti vengono riletti dal testo già salvato, senza fare niente.
- Il testo letto resta disponibile con "Mostra il testo letto", insieme a "Condividi testo".

Nessuna modifica al database.

## v0.2.2 — 2026-11-24

- Fotocamera più affidabile: su alcuni telefoni (per esempio Samsung) lo scatto falliva spesso con "errore 3",
  perché la fotocamera si chiudeva per un attimo mentre si riorganizzava. Ora l'app riprova da sola un paio di
  volte prima di mostrare l'errore.
- Il pulsante Scatta si attiva solo quando la fotocamera è pronta, e non cambia più dimensione durante il
  salvataggio, perché quel cambio di dimensione poteva far ripartire la fotocamera a metà scatto.

Nessuna modifica al database.

## v0.2.1 — 2026-11-24

- Corretta la lettura del testo, che nella v0.2.0 non funzionava mai sul telefono: l'ottimizzazione dell'app
  toglieva un pezzo necessario al motore di lettura.
- Se la fotocamera non riesce a scattare, il messaggio mostra un codice di errore che aiuta a capire il motivo.
- Se premi Scatta prima che la fotocamera sia pronta, l'app te lo dice invece di mostrare un errore.

Nessuna modifica al database.

## v0.2.0 — 2026-11-23

- Si sceglie la foto di uno scontrino dalla galleria e l'app ne legge il testo, senza internet. Il testo
  si può selezionare o condividere.
- Si può fotografare lo scontrino dall'app, con una cornice che aiuta a inquadrarlo. Alla prima foto Android
  chiede il permesso di usare la fotocamera.
- Gli scontrini restano salvati sul telefono, con foto e testo, in un elenco nella schermata iniziale.
  Ogni scontrino ha "Elimina foto" (il testo resta) e "Rileggi il testo dalla foto".
- Unico permesso dell'app: la fotocamera. Ancora nessun accesso a internet.

⚠ Crea il database dell'app (prima versione): non ci sono dati da perdere, nessun backup necessario.

## v0.1.0 — 2026-11-23

- Prima versione di prova: una schermata con nome e versione dell'app. Serve a verificare che l'installazione
  e i futuri aggiornamenti funzionino.
- L'app non ha accesso a internet e Android non copia i suoi dati sul cloud.

Nessuna modifica al database (non c'è ancora un database).
