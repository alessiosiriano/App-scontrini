# Registro delle decisioni

Ogni voce: data, cosa si è deciso, perché, alternative scartate. Le decisioni di prodotto sono di Alessio,
quelle tecniche del coordinatore.

## 2026-11-23 — Versione minima: Android 16 (API 36) *(prodotto, Alessio)*

*Sostituita il 2026-12-22: ora Android 15, vedi in fondo.*

- **Cosa:** `minSdk = 36` (Android 16), `targetSdk = 37` e `compileSdk` = 37.1 (Android 17, aggiornamento trimestrale richiesto da Compose 1.13).
- **Perché:** Alessio ha chiesto "la versione precedente all'ultima disponibile". Oggi l'ultima stabile è
  Android 17 (uscita il 16 giugno 2026, API 37), quindi il minimo è Android 16.
- **Conseguenza:** l'app non si installa su Android 15 o precedenti. In cambio il codice è più semplice
  (colori dinamici, fotocamera e permessi moderni sempre disponibili).
- **Alternative scartate:** Android 8.0 (proposta iniziale, più compatibile ma più codice da mantenere).

## 2026-11-23 — Linguaggio e interfaccia: Kotlin + Jetpack Compose + Material 3 *(tecnica)*

- **Perché:** standard attuale di Android, richiesto dalle regole del progetto; tema scuro e colori dinamici
  inclusi; meno codice rispetto alle View XML.
- **Alternative scartate:** View XML (più verboso, in dismissione), Flutter/React Native (aggiungono runtime
  e dipendenze, peggiore integrazione con ML Kit e CameraX).

## 2026-11-23 — Build: Gradle 9.6.1, Android Gradle Plugin 9.5.1, Kotlin 2.4.21 *(tecnica)*

- **Perché:** ultime versioni stabili compatibili tra loro; AGP 9.5 supporta API 37. AGP 9 compila Kotlin
  direttamente ("built-in Kotlin"), quindi il plugin `org.jetbrains.kotlin.android` non si applica ai moduli.
  Versioni fissate in `gradle/libs.versions.toml`; il wrapper Gradle ha il checksum SHA-256 della distribuzione.
- **Alternative scartate:** AGP 8.x (non supporta API 37).

## 2026-11-23 — Moduli: `app` (Android) e `core` (Kotlin puro) *(tecnica)*

- **Perché:** la lettura degli scontrini e le categorie devono essere testabili senza Android, come chiedono
  le regole. `core` non dipende da Android ed è eseguito come semplice JVM nei test. Primo contenuto:
  `EuroAmount`, importi in centesimi esatti (mai numeri decimali, che sbagliano gli arrotondamenti).
- **Alternative scartate:** un unico modulo (logica mescolata all'interfaccia, test più lenti);
  più moduli già ora (complessità senza contenuto). Altri moduli si aggiungeranno quando servono (es. `data`).

## 2026-11-23 — Dependency injection rimandata a M1 *(tecnica)*

- **Cosa:** Hilt verrà introdotto in M1, quando ci saranno le prime classi da collegare (database, OCR).
- **Perché:** in M0 non c'è niente da iniettare; aggiungerlo ora significherebbe dipendenze e tempo di build
  senza beneficio.

## 2026-11-23 — Qualità: ktlint + detekt + Android lint, tutti bloccanti *(tecnica)*

- **Cosa:** ktlint 1.8.0 (stile `ktlint_official`, plugin `org.jlleitschuh.gradle.ktlint`), detekt 1.23.8
  (code smell, `warningsAsErrors`), Android lint con `warningsAsErrors`, compilatore Kotlin con
  `allWarningsAsErrors`. Unica eccezione: gli avvisi "è uscita una versione nuova di una libreria" sono solo
  informativi, perché gli aggiornamenti si fanno di proposito e non devono rompere la CI da un giorno all'altro.
- **Nota:** detekt 1.23.8 include il compilatore Kotlin 2.0; la build forza solo per detekt quella versione.
  Il plugin di formattazione di detekt è scartato (usa un ktlint vecchio): lo stile lo controlla ktlint.
- **Alternative scartate:** detekt 2.0 (ancora alpha).

## 2026-11-23 — Offline garantito *(tecnica)*

1. Il manifest non chiede nessun permesso di rete.
2. La CI legge i permessi dell'APK finale (`scripts/check-no-network-permission.sh`, con `aapt2`) e fallisce
   se ne trova uno di rete. Lo stesso controllo blocca la Release. Scelta voluta: non si "toglie in silenzio"
   il permesso con `tools:node="remove"`; se una libreria lo chiede,
   la CI si ferma e la libreria va sostituita o valutata esplicitamente. Unica eccezione valutata finora:
   ML Kit (voce "M1 — Lettura del testo con ML Kit" qui sotto).
3. Backup automatico di Android su cloud e trasferimento dati tra telefoni disattivati (`allowBackup=false`,
   `data_extraction_rules.xml`): i dati escono dal telefono solo con l'esportazione dell'app (M4).
   **Effetto visibile:** cambiando telefono i dati non si copiano da soli; servirà il backup dell'app.

## 2026-11-23 — Firma: chiave generata da un workflow GitHub, scelta di Alessio *(prodotto + tecnica)*

> Superata in parte dalla voce del 2026-12-01 (codice pubblico): la chiave è la stessa, ma il workflow che la
> genera non c'è più nel repository pubblico.

- **Cosa:** il workflow manuale "Genera chiave di firma" crea una chiave RSA 4096 (PKCS12, validità 30 anni,
  alias `app-scontrini`) con password casuale; Alessio la scarica (il file su GitHub scade dopo 1 giorno),
  ne tiene il backup e crea i secret `SIGNING_KEYSTORE_BASE64` e `SIGNING_KEYSTORE_PASSWORD`.
- **Perché:** la chiave non passa mai dal coordinatore né dai file del progetto. Il workflow rifiuta di creare
  una seconda chiave se il secret esiste già.
- **Protezione:** l'impronta pubblica del certificato è salvata in `signing/certificate-sha256.txt` prima del
  primo rilascio; la Release non parte senza quel file e fallisce se l'APK è firmato con un'altra chiave.
  Il workflow non permette due generazioni contemporanee.
- **Release in due fasi:** la compilazione firmata gira con accesso in sola lettura al repository; solo la
  pubblicazione della Release, che non esegue codice di build, ha il permesso di scrittura. La Release parte
  solo da un tag su un commit di `main`.
- **Alternative scartate:** chiave generata dal coordinatore e inviata nel progetto (una copia sarebbe rimasta
  nei file del progetto); generazione sul PC di Alessio (richiede Java e terminale).

## 2026-11-23 — Versioni e rilasci *(tecnica)*

- `appVersionName` in `gradle.properties` è l'unica fonte; `versionCode = MAJOR*10000 + MINOR*100 + PATCH`
  (sempre crescente, necessario perché Android accetti l'aggiornamento).
- La Release parte da un tag `vX.Y.Z` uguale alla versione oppure a mano ("Run workflow") da `main`, che crea
  il tag; serve una sezione nel CHANGELOG, che diventa il testo della Release. L'avvio manuale esiste perché
  l'ambiente cloud del coordinatore non può creare tag: così basta un clic, senza strumenti sul computer.
- Le GitHub Actions sono fissate per commit (non per etichetta) per evitare modifiche a sorpresa.
- La versione di debug ha un nome pacchetto diverso (`.debug`), così può convivere con quella installata.

## 2026-11-23 — M1: scelte di prodotto *(prodotto, Alessio)*

- Fotocamera dentro l'app con una cornice che guida l'inquadratura, più la scelta dalla galleria.
- Le foto si conservano nella memoria privata dell'app; ogni scontrino avrà "Elimina foto", che tiene il testo.
- Una foto per scontrino. Gli scontrini lunghi (più foto unite) si rivalutano dopo la M2.
- Motore di lettura: ML Kit con il modello incluso nell'APK.

## 2026-11-23 — M1: lettura del testo con ML Kit *(tecnica, motore scelto da Alessio)*

- **Cosa:** `com.google.mlkit:text-recognition` (modello latino incluso nell'APK, circa 4-5 MB in più).
  Funziona senza rete e senza scaricare nulla. Il motore sta dietro l'interfaccia `ReceiptTextRecognizer`,
  quindi si può sostituire senza toccare le schermate.
- **Permessi di rete:** ML Kit include il componente di statistiche d'uso di Google
  (`com.google.android.datatransport`), che dichiara `INTERNET` e `ACCESS_NETWORK_STATE`; la CI li ha
  rilevati sull'APK finale. Sono rimossi nel manifest con `tools:node="remove"`: senza `INTERNET` Android
  nega all'app ogni connessione, quindi il componente non può inviare nulla (fallisce in silenzio). La CI
  continua a controllare l'APK finale e fallisce se un'altra libreria chiede la rete.
- **Alternative scartate:** ML Kit tramite Google Play Services (scarica il modello dalla rete, non accettabile);
  Tesseract (meno preciso su carta termica, più lento, APK più grande); escludere a mano le librerie di
  statistiche dalle dipendenze (ML Kit le usa internamente: rischio di blocchi a runtime).
- **Da verificare sul telefono:** da Android 14 un'app senza `ACCESS_NETWORK_STATE` non può programmare
  lavori in attesa di rete; il componente di statistiche dovrebbe gestire l'errore da solo. È nella lista
  di prove della v0.2.0, ora nel repository privato (usare l'app, chiuderla e riaprirla: nessuna chiusura
  improvvisa).

## 2026-11-23 — M1: righe ricostruite dalla posizione del testo *(tecnica)*

- **Cosa:** `core/.../ocr/ReceiptLineAssembler` rimette ogni pezzo di testo sulla riga stampata usando la sua
  posizione verticale, poi lo ordina da sinistra a destra.
- **Perché:** ML Kit raggruppa il testo in blocchi; sugli scontrini nomi e prezzi escono in colonne separate.
  Ricostruire le righe ("LATTE 1,29") rende il testo leggibile e prepara il riconoscimento della M2.
  È Kotlin puro, testato senza Android.

## 2026-11-23 — Architettura dell'app *(tecnica)*

- **Livelli:** `ui` (schermate Compose e ViewModel), `domain` (interfacce e modelli, es. `ReceiptTextRecognizer`),
  `data` (implementazioni: ML Kit, in seguito database e file), `core` (logica pura Kotlin).
- **Dependency injection manuale** (`di/AppContainer`), senza framework: con poche dipendenze è più semplice,
  non aggiunge generazione di codice alla build ed è facile da testare passando oggetti finti ai ViewModel.
  Si passerà a Hilt se il grafo delle dipendenze diventa grande.
- **Navigazione:** Navigation Compose con percorsi testuali; coroutine e `StateFlow` per lo stato delle schermate.
- **Galleria:** il selettore di foto di sistema, che non richiede permessi sulla memoria del telefono.

## 2026-11-23 — M1: database e foto salvate *(tecnica, conservazione delle foto scelta da Alessio)*

- **Database:** Room (SQLite sul telefono), versione 1 con la tabella `receipt`: data, nome del file della foto,
  stato della lettura, testo letto, motivo dell'errore. Gli stati sono salvati per nome (non per posizione),
  e un valore sconosciuto non blocca l'app: lo scontrino torna "da leggere".
- **Schema nel repository:** ogni versione dello schema è salvata in `app/schemas/` (la CI fallisce se manca).
  Le migrazioni si scrivono e si testano contro questi file a partire dalla versione 2; non esiste
  `fallbackToDestructiveMigration`, quindi una migrazione mancante blocca l'aggiornamento invece di cancellare
  i dati.
- **Foto:** copiate nella memoria privata dell'app (`files/receipt_photos/`), nel loro formato originale. La copia
  si scrive prima con un nome provvisorio e prende quello definitivo solo quando è completa; lo scontrino si
  crea dopo la copia. "Elimina foto" toglie prima il riferimento nel database e poi il file, così il testo
  resta sempre coerente.
- **Lettura ripresa:** uno scontrino resta "da leggere" finché il testo non è salvato; se l'app si chiude durante
  la lettura, questa riparte alla riapertura dello scontrino. "Rileggi" non cancella il testo già salvato: se la
  nuova lettura non trova testo, resta quello di prima. Durante una lettura la foto non si può eliminare.
- **Copie interrotte:** la foto è scritta fisicamente su disco prima che il database la usi; all'avvio l'app
  elimina solo i file provvisori più vecchi di un'ora (resti di una copia interrotta). Una foto completa non viene
  mai cancellata in automatico, nemmeno se nessuno scontrino la usa: se il database si rovinasse, le foto
  sarebbero l'unica copia rimasta.
- **Errori di memoria piena:** ogni scrittura è protetta; l'utente vede un messaggio, l'app non si chiude.
- **Test:** ViewModel e conversione tra database e modello sono testati sulla JVM con un archivio finto; le query
  Room si verificano in compilazione (KSP). I test del livello dati su un database vero (Robolectric con database
  in memoria) arrivano con la versione 2 dello schema, insieme ai test di migrazione (`MigrationTestHelper`).
- **Alternative scartate:** salvare solo il riferimento alla foto della galleria (l'accesso scade e la foto può
  essere cancellata dalla galleria); DataStore o file JSON (meno adatti a statistiche e query della M5).

## 2026-11-23 — M1: fotocamera dentro l'app *(tecnica, fotocamera con cornice scelta da Alessio)*

- **Cosa:** CameraX (`camera-view`, `LifecycleCameraController` mostrato con `PreviewView`) in modalità
  "massima qualità", perché la stampa degli scontrini è piccola. La cornice è solo una guida disegnata sopra
  l'anteprima: si salva tutta la foto.
- **Permesso:** `CAMERA`, chiesto la prima volta che si apre la fotocamera; se negato, l'app spiega a cosa serve
  e porta alle impostazioni. La galleria continua a funzionare senza permessi. `uses-feature` non obbligatorio.
- **Salvataggio:** lo scatto va in un file temporaneo nella cache privata, poi segue la stessa strada della
  galleria (copia sincronizzata su disco, scontrino creato dopo la copia); il file temporaneo si cancella sempre.
- **Alternative scartate:** app fotocamera del telefono (niente cornice, un passaggio in più); `camera-compose`
  (più recente, ma `PreviewView` è più collaudato).

## 2026-11-24 — Ottimizzazione dell'APK: R8 in modalità compatibile *(tecnica, bug della v0.2.0)*

- **Problema:** nella v0.2.0 la lettura del testo falliva sempre sul telefono, ma non nei test. L'ottimizzatore R8,
  in "full mode" (predefinito in AGP 9), toglieva il costruttore delle classi che ML Kit crea per riflessione
  partendo dal manifest (`ComponentRegistrar`), quindi ML Kit non poteva avviarsi.
- **Test:** `scripts/check-reflection-constructors.sh` controlla nell'APK finale, in CI e prima di ogni Release, che
  queste classi abbiano ancora il costruttore. Ha fallito sulla build della v0.2.0 prima della correzione.
- **Correzione:** regola `-keep` esplicita in `app/proguard-rules.pro` e R8 in modalità compatibile
  (`android.enableR8.fullMode=false`), più prudente con librerie Google che usano la riflessione (anche CameraX,
  sospettata per lo scatto fallito). Costo: APK appena più grande.
- **Diagnosi sul telefono:** se lo scatto fallisce, il messaggio mostra il codice di errore della fotocamera,
  così il problema si capisce senza che nessun dato esca dal telefono.
- **Alternative scartate:** disattivare del tutto l'ottimizzazione (APK molto più grande, nessun vantaggio);
  solo la regola per ML Kit (non copre altri casi simili non ancora scoperti).

## 2026-11-24 — M2: lettura delle righe e del totale *(tecnica; scelte A1, B1, C1, D1 di Alessio)*

- **Cosa:** `ReceiptParser` nel modulo `core` (Kotlin puro, senza Android) ricava negozio, data e ora, totale e
  righe (descrizione, prezzo, quantità o peso, sconti) dal testo letto. Lo scontrino è diviso in intestazione
  (fino ai titoli delle colonne, "DESCRIZIONE" o "EURO"), righe e piede (dal primo TOTALE/SUBTOTALE o dalla
  legenda IVA). Il controllo della somma confronta il totale con la somma di quanto pagato per ogni riga.
- **Errori di lettura:** le parole chiave del totale e del negozio tollerano un carattere sbagliato ("SUETOTAL",
  "ESSELUNCA", "1TALMARK"); quelle che scartano righe (punti, tessera) o le trasformano in sconti si confrontano
  esatte, perché parole simili sono prodotti veri ("PUNTE DI ASPARAGI", "CONTO"). La lettera IVA dopo il prezzo
  ("3,05 8") viene ignorata. In un prezzo una lettera simile a una cifra (O, D, I) è accettata solo se accanto c'è
  almeno una cifra vera ("1.D0"); altrimenti il prezzo resta sconosciuto ("e,99", ",85", "O,99"): il parser non
  indovina mai un valore, e il controllo della somma conta i prezzi e gli sconti illeggibili.
- **Sconti (scelta C1):** una riga negativa o con "SCONTO" si attacca al prodotto sopra; "pagato" è prezzo meno
  sconti. Uno sconto prima di qualunque prodotto, o più grande del prodotto sopra (un buono), vale per tutto lo
  scontrino. "TOTALE SCONTI" e "TOTALE IVA" non sono il totale; la data si cerca prima in fondo e in testa.
- **Test:** testi reali in `core/src/test/resources/corpus/`, senza dati di pagamento, più test sui singoli casi.
- **Alternative scartate:** espressioni regolari diverse per ogni catena (non scalano e rompono con un errore di
  lettura); un modello linguistico sul telefono (rimandato alla M6, pesante e meno prevedibile).

## 2026-11-24 — M2: dati dello scontrino ricavati dal testo, non salvati *(tecnica; scelta D1 di Alessio)*

- **Cosa:** negozio, data, totale e righe si ricavano dal testo salvato ogni volta che lo scontrino viene caricato
  (fuori dal thread principale, il calcolo richiede meno di un millisecondo), invece di salvarli in nuove tabelle.
- **Perché:** nessuna modifica al database e nessun rischio per i dati in questa versione; gli scontrini vecchi
  (scelta D1) e ogni miglioramento futuro della lettura valgono subito anche per gli scontrini già salvati.
- **Quando cambia:** con la M3 le correzioni di Alessio vanno salvate: allora righe e correzioni entreranno nel
  database con una migrazione testata, partendo da quanto ricavato qui.
- **Alternative scartate:** tabella delle righe già ora (migrazione da fare e poi da rifare con la M3, e righe vecchie
  da rigenerare a ogni miglioramento del parser).

## 2026-11-25 — Totale letto male: decide la maggioranza *(tecnica, bug segnalato da Alessio sulla v0.3.0)*

- **Problema:** su uno scontrino Conad l'OCR ha letto "TOTALE COMPLESSIVO 19,60" invece di 19,68, mentre subtotale,
  pagamento elettronico e importo pagato dicevano 19,68.
- **Regola:** il totale stampato vale se coincide con uno dei testimoni (importo pagato, subtotale, pagamento
  elettronico, ognuno contato una volta). Altrimenti vale l'importo pagato, ma solo se coincide con il subtotale o con
  il pagamento elettronico. Contanti, buoni e buoni pasto non votano mai: possono includere il resto o coprire solo
  una parte del totale.
- **Alternative scartate:** fidarsi sempre del subtotale (sbaglia quando ci sono sconti dopo il subtotale);
  segnalare soltanto (il controllo della somma avrebbe dato un falso "Da controllare").

## 2026-11-25 — Parole del piede cercate in tutta la riga *(tecnica, segnalazione di Alessio sulla v0.3.1)*

- **Problema:** con un secondo scontrino accanto nella foto, l'OCR unisce le righe dei due ("Gi Italia S.r.l. ...
  TOTALE COMPLESSIVO 19,60") e la parola TOTALE non è più all'inizio della riga.
- **Regola:** nel piede si preferisce la riga che comincia con TOTALE; se non c'è, si accetta TOTALE in qualunque
  punto della riga solo se il suo importo è confermato da importo pagato, subtotale o pagamento elettronico (a metà
  riga potrebbe essere "RISPARMIO TOTALE" o il totale dell'altro scontrino). Vale per il testo incollato a sinistra. "Importo pagato" e "Pagamento elettronico" si cercano come coppia di parole in tutta la riga.
- **Rimandato (scelta di Alessio):** leggere solo dentro la cornice della fotocamera si decide dopo la M2, insieme
  agli scontrini lunghi.

## 2026-11-26 — M3: scelte di Alessio *(prodotto)*

- **A3 + modifica nell'app:** si parte dall'elenco di 15 categorie scritto da Alessio (Frutta e verdura, Carne,
  Pesce, Affettati, Latticini e uova, Pane pasta e riso, Dispensa, Colazione e dolci, Surgelati, Acqua e bibite,
  Vino birra e alcolici, Casa e pulizia, Igiene e cura persona, Animali, Altro). Dall'app si possono aggiungere,
  rinominare ed eliminare; eliminando una categoria con prodotti, l'app chiede dove spostarli.
- **B1:** prima ipotesi da un dizionario di parole tipiche; le correzioni contano sempre di più; prodotto
  sconosciuto in "Da assegnare".
- **C1:** una correzione si riusa sulla stessa scritta in qualunque negozio, anche con un carattere letto diverso;
  quella fatta nello stesso negozio vince.
- **D1:** le correzioni valgono anche per gli scontrini già salvati, tranne le righe corrette a mano una per una.
- **E1:** correzione riga per riga in un pannello; pulsante "Controllato"; "Rileggi" chiede conferma se lo scontrino
  è stato corretto.
- **F2:** backup e ripristino alla fine della M3. Per non correre rischi, la versione che modifica il database esce
  solo insieme a backup e ripristino, e prima della conversione l'app tiene una copia del database com'era.
- **G1 (non indicata, si procede con la consigliata):** cornice e scontrini lunghi restano come sono fino a dopo la M3.

## 2026-11-26 — M3: categoria proposta dal dizionario e dalle correzioni *(tecnica; scelte B1, C1 di Alessio)*

- **Cosa:** nel modulo `core` (Kotlin puro), `ProductKey` riduce la scritta del prodotto a parole maiuscole senza
  punteggiatura né accenti, con le cifre lette come lettere ("0LIO" diventa "OLIO"). `Categorizer` cerca prima le
  correzioni di Alessio (`ProductRule`: stessa chiave, poi chiave con un carattere diverso per scritte di almeno 6
  lettere; stesso negozio prima, poi la più recente), separatamente per nome e categoria; altrimenti
  `CategoryDictionary`.
- **Dizionario:** radici di parole in un file di testo (`core/src/main/resources/scontrini-category-dictionary.txt`),
  facile da rivedere e ampliare senza toccare il codice. Decide la prima parola riconosciuta, perché i nomi italiani
  cominciano dal prodotto ("PASSATA DI POMODORO" è dispensa); sulla stessa parola vince la radice più lunga
  ("PANETTONE" su "PANE"); poche parole decisive valgono ovunque nel nome ("SURG.", "GATTO", "INTIMO", e le marche
  che vendono un solo tipo di prodotto, come "SVELTO" o "FINDUS"). Le marche alimentari che vendono di tutto
  ("BARILLA", "MUTTI") contano solo se nessuna parola dice il prodotto ("BARILLA PESTO" è dispensa). Scelte da far
  vedere ad Alessio con le prime prove: tonno in scatola in Dispensa (conserve) ma sgombro e sardine in Pesce;
  patatine in Colazione e dolci. Il file è letto con un percorso assoluto, che non cambia quando l'ottimizzatore
  dell'APK rinomina le classi; la CI controlla che il file sia nell'APK.
- **Categorie con chiave:** le 15 categorie iniziali hanno una chiave fissa (`DefaultCategory`) che collega il
  dizionario alla categoria nel database; nome e posizione sono modificabili da Alessio.
- **Test:** le righe degli scontrini veri della raccolta hanno la categoria attesa (`CategoryCorpusTest`); un
  prodotto illeggibile resta "Da assegnare" invece di ricevere una categoria a caso.
- **Alternative scartate:** espressioni regolari per catena (non scalano); modello linguistico sul telefono
  (rimandato alla M6); somiglianza "fuzzy" anche nel dizionario (troppi falsi positivi su radici corte).

## 2026-11-26 — M3: database versione 2 e copia prima della conversione *(tecnica; scelta F2 di Alessio)*

- **Cosa:** la versione 2 aggiunge allo scontrino le correzioni dell'intestazione (negozio, data, totale), lo stato
  "Controllato" e un segno "prodotti corretti"; nuove tabelle per i prodotti di uno scontrino corretto
  (`receipt_item`), le categorie (`category`), il legame tra le 15 categorie iniziali e il dizionario
  (`category_default`) e le correzioni da riusare (`product_rule`). La conversione aggiunge colonne e tabelle senza
  toccare i dati esistenti ed è provata da test su un database scritto come la versione 1.
- **Prodotti ricavati o salvati:** uno scontrino mai corretto continua a ricavare i prodotti dal testo a ogni
  apertura (così ogni miglioramento della lettura vale subito); alla prima correzione i prodotti vengono salvati in
  `receipt_item` e da lì in poi restano come li ha lasciati Alessio.
- **Copia di sicurezza:** prima che Room converta un database più vecchio, l'app copia byte per byte il file e il
  suo giornale (`-wal`) in `files/database-copies/`, senza aprirli con SQLite (che potrebbe cancellare un file che
  considera danneggiato). Se la copia non riesce (per esempio spazio pieno) la conversione va avanti comunque: è
  in una transazione e testata.
- **Alternative scartate:** `fallbackToDestructiveMigration` (vietato dalle regole del progetto); salvare subito i
  prodotti di tutti gli scontrini (i vecchi non beneficerebbero più dei miglioramenti della lettura).

## 2026-11-26 — M3: correzioni e apprendimento *(tecnica; scelte C1, D1, E1 di Alessio)*

- **Cosa:** correggendo nome o categoria di un prodotto, l'app salva una regola per la scritta del prodotto
  (chiave di `ProductKey`) e per il negozio. Le regole si applicano quando uno scontrino viene caricato, quindi
  valgono subito anche per quelli già salvati (D1). Una riga con nome o categoria scelti a mano tiene i suoi: una
  correzione fatta altrove non la cambia.
- **Categorie eliminate:** prodotti, regole e collegamenti del dizionario passano alla categoria scelta da
  Alessio; senza una destinazione valida la categoria non viene eliminata.
- **Alternative scartate:** riscrivere le righe salvate a ogni nuova correzione (lento e rischia di cancellare
  le correzioni fatte a mano).

## 2026-11-26 — M3: backup e ripristino *(tecnica; scelta F2 di Alessio)*

- **Formato:** un file zip con `backup.properties` (formato, versione del database, data), il database copiato con
  `VACUUM INTO` (una copia coerente anche mentre l'app è aperta) e, se richiesto, le foto. Il file si salva e si
  sceglie con il selettore di file di Android: nessun permesso e nessun invio in rete.
- **Ripristino:** il file viene aperto in una cartella privata e controllato (solo nomi previsti, mai fuori dalla
  cartella, al massimo 8 GB, database riconoscibile e non più nuovo dell'app). Dopo la conferma l'app si riavvia e,
  prima di aprire il database, sposta i dati attuali in `files/database-copies/before-restore` e mette al loro posto
  quelli del backup; se qualcosa va storto rimette i dati di prima. Un backup fatto con una versione più vecchia
  viene convertito come un aggiornamento normale.
- **Alternative scartate:** sostituire i file con il database aperto (rischio di file mescolati); backup automatico
  di Android (copia sui server di Google, contro la regola dell'app offline).

## 2026-11-26 — Foto a tutto schermo, rotazione e ritaglio *(prodotto, Alessio; tecnica)*

- **Richiesta di Alessio (dopo la v0.4.0):** aprire la foto nell'app, ingrandirla, ruotarla e ritagliarla, anche per
  far leggere all'app solo lo scontrino.
- **Scelta di Alessio:** la foto originale resta intera. L'app salva solo come è ruotata (`photo_quarter_turns`, 0-3
  quarti di giro in senso orario) e la parte tenuta (`photo_crop`, "sinistra,alto,destra,basso" in frazioni della
  foto già ruotata). Database versione 3: due colonne aggiunte, nient'altro cambia.
- **Lettura:** "Rileggi" applica rotazione e ritaglio prima di passare la foto al riconoscimento del testo. Se la
  memoria non basta per ruotare una foto enorme, legge la foto intera invece di fallire.
- **Backup:** un backup fatto con la v0.4.0 (database versione 2) si può ancora ripristinare e viene convertito.
- **Alternative scartate:** salvare la foto ritagliata al posto dell'originale (scelta di Alessio: un ritaglio
  sbagliato non si potrebbe più correggere); dare l'estensione `.jpg` alle foto nel backup (Alessio ha preferito
  poterle aprire nell'app).

## 2026-11-26 — Spazio delle foto ed eliminazione degli scontrini *(prodotto, Alessio; tecnica)*

- **Domanda di Alessio:** un backup con 13 foto pesava 90 MB; l'app non deve arrivare a occupare vari GB.
- **Foto nuove:** salvate come JPEG di qualità 90 con il lato lungo al massimo 4000 pixel (prima era copiato il file
  originale, fino a 7 MB). Se la conversione non riesce si copia l'originale, come prima.
- **Archivio a lungo termine (idea approvata da Alessio):** dopo 3, 6 o 12 mesi (scelta nell'app, all'inizio 12)
  la foto di uno scontrino in ordine si può ridurre a 1600 pixel, JPEG qualità 75 (circa 150-250 KB). Si conta dalla
  data dello scontrino, ma mai da un giorno dopo quello del salvataggio (un anno letto male non fa sembrare vecchia una
  foto di oggi); se la data manca, dal giorno del salvataggio. Gli scontrini "Da controllare" o
  non letti restano intatti. La riduzione parte solo quando Alessio conferma, e la schermata iniziale consiglia prima
  un backup con le foto. Il file ridotto prende il posto dell'originale con lo stesso nome (scritto a parte e poi
  rinominato), così rotazione e ritaglio restano validi e il database non cambia.
  Mentre le foto si riducono backup e ripristino sono bloccati, e viceversa. Le immagini con sfondo trasparente
  (screenshot PNG) si salvano come sono.
- **Eliminazione:** cancellare uno scontrino toglie anche righe e foto. Le correzioni imparate restano, perché valgono
  per gli altri scontrini.
- **Alternative scartate:** ridurre in automatico senza chiedere (una foto ridotta non torna originale); cancellare le
  foto vecchie (lo scontrino resterebbe senza prova).

## 2026-11-26 — M5: statistiche *(prodotto, Alessio; tecnica)*

- **Scelte di Alessio:** pulsante "Statistiche" nella schermata iniziale (A1); spesa per mese, categoria, supermercato
  e prodotto (B1); periodo con scelte rapide e frecce (C1) e in più date libere da-a (sua richiesta); barre, con il
  dettaglio a un tocco (D1); scontrini "Da controllare" contati, con un avviso (E1).
- **Calcolo:** in `core/statistics`, Kotlin puro e testato. L'app trasforma ogni scontrino (con le correzioni) in
  `SpendingReceipt` e le statistiche si ricalcolano fuori dal thread principale a ogni modifica. Nessuna tabella nuova:
  i dati sono quelli già salvati, quindi il database non cambia.
- **Cosa si conta:** per lo scontrino il totale (o la somma delle righe se il totale manca); per categorie e prodotti
  quanto pagato per la riga, già al netto dei suoi sconti. I buoni sul totale non sono di nessuna categoria e
  compaiono come riga a parte. Le volte di un prodotto sono i pezzi comprati (1 per i prodotti a peso). Un prodotto è
  l'insieme delle righe con lo stesso nome, senza badare a maiuscole, accenti e punteggiatura (`ProductKey`).
- **Data:** quella dello scontrino, ma mai dopo il giorno del salvataggio (stessa regola della riduzione delle foto);
  senza data, il giorno del salvataggio.
- **Grafici:** disegnati con i componenti di Compose (righe e rettangoli), senza librerie in più: l'app non cresce e
  ogni barra è un pulsante leggibile dai lettori di schermo.
- **Alternative scartate:** una libreria di grafici (più peso e dipendenze per barre semplici); salvare i totali in
  una tabella (andrebbero tenuti allineati a ogni correzione, con rischio di cifre sbagliate).

## 2026-11-26 — Lettura solo dentro la cornice *(prodotto, Alessio; tecnica)*

- **Scelta di Alessio (G1):** per le foto fatte con la fotocamera dell'app il ritaglio viene impostato da solo sulla
  cornice; la foto resta intera e il ritaglio si cambia o si toglie con "Ritaglia". Le foto della galleria non cambiano.
- **Come:** la cornice e il ritaglio vengono dalla stessa geometria (`ReceiptFrameGeometry`), misurata sull'anteprima,
  più un margine del 3% per lato. La fotocamera salva quello che mostra l'anteprima; se un telefono salvasse di più
  (l'anteprima taglia i lati dell'immagine), le stesse frazioni prendono una parte più larga della foto, che contiene
  comunque tutta la cornice. Se la foto è girata di un quarto rispetto all'anteprima (rotazione automatica bloccata,
  telefono tenuto piatto), il ritaglio scambia i suoi assi, perché la cornice è centrata; se l'anteprima o la foto
  sono quasi quadrate, o la misura della foto non si legge, non si mette nessun ritaglio. Il ritaglio è salvato prima
  di aprire lo scontrino, così la prima lettura lo usa già; se non si riesce a salvarlo, la foto si legge intera come
  prima.
- **Alternative scartate:** salvare solo la parte dentro la cornice (un ritaglio sbagliato non si potrebbe più
  correggere, contro la scelta di tenere l'originale).

## 2026-11-27 — Scontrini lunghi in più foto *(prodotto, Alessio; tecnica)*

- **Scelte di Alessio:** "Aggiungi un pezzo" nella schermata dello scontrino, da fotocamera o galleria, anche in un
  secondo momento (L1); righe ripetute alla giunzione tolte in automatico (M1); ordine di aggiunta, con frecce per
  spostare un pezzo e "Togli" per rifarlo (N2).
- **Database (versione 4):** nuova tabella `receipt_piece` con i pezzi dal secondo in poi (foto, rotazione e
  ritaglio, testo letto, posizione da 1). Il primo pezzo resta nella riga dello scontrino, così gli scontrini già
  salvati non cambiano e la conversione aggiunge solo la tabella vuota (test di migrazione dalla versione 3).
  Spostare o togliere un pezzo riscrive scontrino e pezzi in una sola transazione.
- **Unione dei testi:** `PieceMerger` nel modulo `core` (Kotlin puro, testato). Tra due pezzi cerca la sovrapposizione
  più lunga (fino a 20 righe) tra la fine del primo e l'inizio del secondo; due righe sono uguali se coincidono senza
  spazi e maiuscole, o differiscono di un solo carattere se lunghe almeno 6 (la lettura sbaglia spesso una lettera).
  Accetta anche una riga tagliata a metà sul bordo della foto, ma solo con almeno due righe in comune, perché una
  riga qualunque (es. "SUBTOTALE") non venga presa per la giunzione. Limite noto: se la foto finisce esattamente tra
  due righe identiche (stesso prodotto comprato due volte di seguito) e il pezzo dopo non ripete nulla, una delle due
  viene tolta; il consiglio di lasciare 2 o 3 righe in comune lo evita.
- **Lettura:** la schermata legge da sola ogni pezzo in attesa, anche quello aggiunto dopo. "Rileggi" rilegge tutti i
  pezzi e, per ognuno, tiene il testo di prima se la nuova lettura non trova niente. Righe, totale e categorie si
  ricavano dal testo unito, come per uno scontrino di una foto sola. Se le righe sono già state corrette a mano, un
  pezzo nuovo non le cambia (la schermata lo dice sotto "Aggiungi un pezzo"): "Rileggi" chiede di azzerare le
  correzioni e rifà le righe da tutto il testo. La prima correzione copia le righe dal testo di tutti i pezzi, non
  solo dal primo.
- **Alternative scartate:** un'immagine unica cucita dalle foto (lenta, e un errore di cucitura rovinerebbe la
  lettura); una tabella con tutti i pezzi compreso il primo (conversione più rischiosa di tutti gli scontrini salvati).

## 2026-11-27 — Foto eliminate di uno scontrino lungo *(prodotto, Alessio)*

- **Cosa:** "Elimina foto" su uno scontrino lungo toglie anche i pezzi: lo scontrino tiene il testo unito come testo
  della sua unica foto e si mostra come uno scontrino corto senza foto.
- **Perché:** Alessio ha provato la v0.6.0 e trovava controintuitivi i pezzi vuoti rimasti, che non si potevano
  togliere. Senza foto i pezzi non servono più: non si possono rileggere né ritagliare.
- **Scontrini già così:** la schermata mostra come corto ogni scontrino senza più foto, anche quelli a cui le foto
  sono state eliminate con la v0.6.0; nessuna conversione del database.

## 2026-11-28 — M6: Prezzo nel tempo *(prodotto, Alessio; tecnica)*

- **Scelta di Alessio (B1):** un tocco su un prodotto in Statistiche apre "Prezzo nel tempo" al posto dell'elenco
  degli scontrini del periodo: prezzo ultimo, più basso, più alto e medio, una barra per acquisto, elenco degli
  acquisti che apre lo scontrino.
- **Su quali scontrini:** tutti quelli salvati, non solo il periodo scelto, perché un confronto di prezzi su un mese
  solo direbbe poco. La schermata lo scrive.
- **Come si calcola:** in `core/statistics` (`priceHistoryOf`, Kotlin puro e testato). Per ogni scontrino le righe
  dello stesso prodotto (stesso `productKeyOf`) contano insieme: pagato (già al netto degli sconti di riga) diviso
  per i pezzi, o per il peso e moltiplicato per 1000 per il prezzo al kg, arrotondato al centesimo. Il modo di
  confronto (al pezzo o al kg) è quello della maggior parte degli acquisti, così una riga del peso non letta non
  decide per tutti; a parità decide il più recente. Le righe vendute nell'altro modo, o con prezzo o sconto non
  letti, restano fuori; gli scontrini rimasti senza righe confrontabili sono contati in un avviso. Il medio conta
  ogni acquisto una volta. Le statistiche ricevono per ogni riga anche il peso e se aveva uno sconto; il database non cambia.
- **Grafico:** barre disegnate con Compose come quelle dei mesi, partono da zero (niente scala ingannevole) con il
  prezzo scritto sopra; la più economica ha un altro colore. Ogni barra è un pulsante leggibile dai lettori di
  schermo.
- **Alternative scartate:** prezzo al pezzo anche per i prodotti a peso (confronterebbe sacchetti di peso diverso);
  grafico a linee con una libreria (più dipendenze per poche barre); asse che parte dal prezzo minimo (esagera
  differenze di pochi centesimi).

## 2026-11-28 — M6: Gestione correzioni *(prodotto, Alessio; tecnica)*

- **Scelta di Alessio (C1):** una schermata "Gestione correzioni" (nome scelto da lui), aperta dalla schermata
  iniziale, con l'elenco delle correzioni imparate, una ricerca, "Modifica" e "Dimentica".
- **Come:** legge e scrive la tabella `product_rule` già esistente (`RoomCorrectionRuleRepository`), quindi il
  database non cambia. Le correzioni si applicano quando uno scontrino viene caricato, perciò un cambio vale subito
  anche sugli scontrini salvati. Le righe con nome o categoria scelti a mano in uno scontrino tengono i loro, come
  già oggi (scelta D1 della M3): anche lo scontrino in cui la correzione è nata non cambia, e la schermata lo dice.
- **"Da assegnare":** una regola senza categoria significa "decide l'app" (dizionario), non "Da assegnare" forzato:
  per forzare una riga a restare senza categoria servirebbe un nuovo valore nel database, non giustificato ora. La
  scelta si chiama quindi "Nessuna: decide l'app". Una regola lasciata senza nome e senza categoria viene cancellata,
  perché non insegnerebbe nulla.
- **Una voce per scritta:** le correzioni sono salvate per scritta e negozio, ma ognuna vale anche negli altri negozi
  (prima quella dello stesso negozio). Perciò la schermata mostra una voce per scritta, con i negozi elencati, e
  "Modifica" e "Dimentica" valgono per tutti i negozi insieme: altrimenti, dimenticata la correzione di Lidl,
  quella di Coop continuerebbe a cambiare il prodotto anche da Lidl. Nome e categoria mostrati sono quelli della
  correzione più recente che li ha. Resta un limite, scritto nella conferma di "Dimentica": una correzione di una
  scritta quasi uguale (una lettera diversa) continua a valere. Salvare senza cambiare nulla non tocca la data della
  correzione, che decide quale vince a parità.
- **Ricerca:** su scritta, nome, categoria e negozi, senza badare a maiuscole e accenti.
- **Alternative scartate:** solo "Dimentica" dal pannello della riga (C2, scartata da Alessio); una nuova colonna
  per forzare "Da assegnare" (modifica del database per un caso raro).

## 2026-11-28 — M6: app di prova per il modello linguistico *(tecnica; scelta D2 di Alessio)*

- **Cosa:** un modulo `lab`, app separata "Scontrini laboratorio" con un altro identificativo: non tocca l'app né i
  dati. Carica un file di modello dal telefono, prova le righe della raccolta di test (`core/src/test/resources/
  corpus`, incluse come asset; vere fino al 2026-12-01, inventate nel repository pubblico) e mostra per ogni riga
  la proposta del modello, il tempo, la memoria e la batteria.
- **Motore:** MediaPipe LLM Inference (`com.google.mediapipe:tasks-genai`; sostituito il 2026-12-09, vedi Laboratorio 2), solo nel modulo `lab`: esegue sul
  telefono modelli piccoli in formato `.task` (per esempio Gemma 3 1B o Qwen 2.5 0,5B compressi, 0,5-0,7 GB), senza
  rete. Il modello non è nell'APK: Alessio lo scarica sul computer e lo sceglie dall'app. La CI controlla che anche
  l'APK di prova non abbia permessi di rete.
- **Risposta:** una riga "NOME | CATEGORIA"; una categoria fuori dall'elenco viene scartata (`LabPrompt`, testato).
  Temperatura 0 e una sessione nuova per riga, perché le righe non si influenzino.
- **Pubblicazione:** il workflow manuale "Laboratorio" crea una pre-release `lab-N` con l'APK firmato con una chiave
  di debug temporanea (per aggiornarla va disinstallata), separata dai rilasci dell'app.
- **Alternative scartate:** llama.cpp compilato nell'app (più controllo, ma molto più lavoro di build per una
  prova); modelli scaricati dall'app (vietato: niente rete).

## 2026-11-29 — M6: correzioni dai dati dell'app prima del modello linguistico *(scelta di Alessio)*

- **Perché:** nel Laboratorio 1 i due modelli piccoli non hanno aiutato (Qwen ricopiava l'esempio, Gemma la riga, a
  volte con risposte infinite), anche perché il testo non era nel formato di chat del modello. Alessio ha chiesto un
  modo più diretto che usi i dati dell'app, e ha scelto di fare prima questa base e poi una seconda prova in cui il
  modello sceglie tra i prodotti simili trovati qui, invece di scrivere da zero.
- **Riconoscimento tollerante (`SimilarText`):** errori tipici del lettore (lettere che confonde, uno spazio in più o
  in meno) costano poco, e se ne ammettono fino a 3; ogni altra differenza costa molto e ne è ammessa al massimo
  una, perché è così che differiscono le varianti di un prodotto (COTTO e CRUDO, PESCA e PERA). Solo per scritte di
  almeno 8 lettere (le più corte restano a una lettera di differenza). Vince la più simile, poi lo stesso negozio,
  poi la più recente. Il risultato è ricordato per scritta e negozio, perché gli scontrini ripetono gli stessi
  prodotti.
- **Categoria dalle parole (`WordHistory`):** dalle correzioni con categoria, ogni parola di almeno 4 lettere della
  scritta e del nome conta per quella categoria (una volta per prodotto, il nome del negozio escluso); valgono solo
  le parole finite sempre nella stessa. Una parola di prodotto del dizionario ("BISCOTTI") vince sempre; due volte o
  più la storia vince su una marca del dizionario; una volta sola vale solo dove il dizionario non sa. Mostrata come
  un suggerimento del dizionario.
- **Nessuna modifica al database:** tutto è calcolato dalle correzioni già salvate.
- **Alternative scartate:** un vocabolario di parole da scontrino per sistemare le parole storpiate (rimandato: le
  correzioni di Alessio coprono già i suoi prodotti); usare subito il modello linguistico (prima la base, che gli
  fornirà i candidati).

## 2026-11-30 — v0.8.1: correzioni raccolte *(scelte di Alessio e tecniche)*

- **Rilasci raggruppati** (Alessio, 2026-11-29): le segnalazioni si raccolgono e si correggono in una versione sola.
- **Gestione scontrini** (A1 di Alessio): selezione multipla per eliminare o ridurre subito le foto. Nessun
  "elimina tutto" né azzeramento: le correzioni imparate e le categorie non dipendono dagli scontrini e restano.
  La riduzione scelta a mano vale per qualunque scontrino, anche "Da controllare" (la scelta è dell'utente).
- **Categoria iniziale ricreata:** le correzioni imparate venivano già spostate con la categoria eliminata, ma il
  legame del dizionario restava sulla categoria di destinazione. Ora una categoria con il nome di una iniziale
  (senza badare a maiuscole) riprende il legame quando viene creata o rinominata, e all'avvio (riparazione dei dati
  già esistenti), solo se il legame attuale punta a una categoria con un altro nome che raccoglie più legami (segno
  di un'eliminazione con unione). Un'eliminazione verso una categoria creata dall'utente non si distingue da una
  rinomina voluta, quindi in quel caso il legame resta dov'è.
- **Buoni dopo SUBTOTALE:** cercati nel piede prima della riga TOTALE (o, se manca, prima del pagato o della
  carta; senza nessuna di queste righe non si cercano), su righe con "BUONO" (una lettera di
  tolleranza) e un importo con il meno; vale l'ultimo importo negativo della riga.
- **Righe di reparto:** senza aliquota IVA e senza parola di sconto, con il trattino dopo l'importo, oppure con il
  trattino prima e lo stesso importo del prodotto sotto. Testate sui due scontrini Pewex di Alessio, aggiunti al
  corpus.
- **Foto di lato:** ML Kit dà gli angoli di ogni riga nel verso del testo; se l'inclinazione tipica supera 10°
  (media delle direzioni come riferimento, poi mediana degli scarti, così poche righe storte non contano),
  tutte le righe vengono ruotate prima di ricostruire le righe dello scontrino (`TiltedFragment`). Sotto i 10° nulla
  cambia, per non peggiorare le foto dritte.


## 2026-12-01 — Scontrini lunghi: giunzione con prezzi e totale *(scelta A di Alessio, tecnica)*

- La giunzione sui soli nomi non reggeva: lo stesso rigo letto un po' diverso nelle due foto, e in fondo alla prima
  foto i prezzi spostati sul nome sbagliato (carta curva sul bordo), davano righe doppie o mancanti.
- **Scelta A** (Alessio, tra A prezzi e totale, B foto senza sovrapposizione, C video): si provano più giunzioni
  (`PieceSeams`): righe uguali come prima, poi sequenze di almeno due prezzi uguali (una sola differenza ammessa da
  quattro prezzi in su), poi nessuna sovrapposizione. Il totale stampato decide: vince la prima giunzione la cui
  somma torna, altrimenti quella più vicina.
- Nella sovrapposizione trovata dai prezzi si tengono le righe della foto sotto. Al massimo 64 combinazioni (fino a
  quattro pezzi), le più probabili per prime. Senza totale si usano solo le righe uguali, come prima: due prezzi
  uguali da soli non bastano. Il testo unito è calcolato una volta sola per scontrino mostrato.

## 2026-12-01 — Codice pubblico, scontrini veri privati *(prodotto, Alessio + tecnica)*

- **Perché:** i minuti gratuiti di GitHub Actions per i repository privati (2000 al mese) erano finiti, e con loro
  CI e rilasci. Per i repository pubblici Actions è gratuito. Alessio ha scelto di pubblicare il codice tenendo
  privati i suoi dati.
- **Cosa:** un repository nuovo e pubblico (`App-scontrini`) con una storia nuova, che parte dal codice della
  v0.8.2. Il repository di prima resta privato come archivio (`App-scontrini-privato`): tutta la storia, i rami, le
  Release fino alla v0.8.2, le liste di prove sul telefono e la raccolta degli scontrini veri.
- **Cosa non è pubblico:** i testi degli scontrini veri (prodotti, negozi, indirizzi, date e ore, numeri di
  documento e di cassa, nomi di cassieri, sconti legati a tessere) e i test che li usano, le liste di prove con i
  dettagli dei suoi acquisti. La storia vecchia non viene copiata: dentro c'erano versioni di quei file.
- **Test:** nel pubblico la raccolta contiene solo scontrini inventati, uno per formato (Lidl, Conad, Conad
  fotografato accanto a un altro scontrino, Coop, Pewex lungo in due foto), con gli stessi errori di lettura dei
  veri; i test `ReceiptCorpusTest` e `CategoryCorpusTest` li usano. I test sugli scontrini veri
  (`RealReceiptCorpusTest`, `RealCategoryCorpusTest`, file in `corpus-reale/`) stanno nel repository privato e il
  coordinatore li esegue **prima di unire** ogni modifica a parser, categorie o giunzione dei pezzi: il modulo
  `core` è Kotlin puro e si compila con un progetto Gradle minimo (solo Maven Central), anche dove la CI Android
  non gira.
- **Alternative scartate:** test sugli scontrini veri nella CI pubblica con un token per leggere il repository
  privato (i log di Actions di un repository pubblico sono pubblici: un test fallito stamperebbe righe vere);
  CI dal repository privato (consuma i minuti che erano finiti); scontrini veri resi anonimi a mano (prodotti e
  combinazioni restano riconoscibili); rendere pubblico il repository di prima (le pull request vecchie
  conservano i commit con i dati, e non si possono cancellare).
- **Firma:** stessa chiave di prima, reinserita da Alessio nei secret del pubblico dal suo backup. Il workflow
  "Genera chiave di firma" è tolto dal pubblico: in un repository pubblico i suoi artifact li scarica chiunque.
  L'impronta in `signing/certificate-sha256.txt` resta il controllo che impedisce una Release con un'altra chiave.
- **App di prova (laboratorio):** compilata dal pubblico contiene solo le righe inventate.

## 2026-12-07 — Scontrini lunghi: righe in comune da tutte e due le foto *(tecnica)*

- Con la v0.8.2 due scontrini Pewex di Alessio non tornavano: le righe in comune venivano sempre dalla foto sotto,
  ma lì era l'inizio della foto sotto a essere sfalsato (nomi e prezzi spostati, righe di reparto fuse). Ora ogni
  sequenza di prezzi uguali dà due giunzioni, con le righe in comune prese dalla foto sotto o da quella sopra, e il
  totale sceglie come prima.
- Un prezzo seguito da un punto ("4,99.") si legge. Due lettere sparse dopo un prezzo ("6,49 RD") contano solo per
  trovare la giunzione, non per leggere lo scontrino: "0,75 LT" è una misura, non un prezzo.
- I testi veri sono nell'archivio privato (`privato/corpus-reale`), con i loro test; nel pubblico solo esempi
  inventati.

## 2026-12-08 — Righe di reparto per più prodotti, Pewex tra i negozi *(tecnica)*

- Una riga di reparto con il trattino solo prima dell'importo ("GASTRONOMIA- 6,69") si riconosce quando gli importi
  delle righe sotto (al massimo otto, sconti compresi), presi dall'inizio, arrivano esattamente a quell'importo.
  Prima doveva coincidere con il solo prodotto sotto. Righe con BUONO, RESO, VUOTO, PATTO, PROMO, CAUZIONE o
  COUPON non sono mai reparti (sconti stampati senza aliquota).
- Pewex aggiunto ai negozi riconosciuti.

## 2026-12-08 — Scontrini a peso senza nomi *(scelta di Alessio e tecnica)*

- Scontrino di una frutteria con sole righe "kg, €/kg, €" e "Tot": Alessio ha scelto righe chiamate
  "1,130 kg × 1,00 €/kg" in Frutta e verdura (scartate: nome generico numerato, una riga sola).
- `WeighedRows` legge lo scontrino così solo se almeno due righe hanno importo uguale a peso per prezzo al kg (al
  centesimo) o pezzi per prezzo, e non c'è la riga DESCRIZIONE: gli scontrini normali non cambiano.
- Questi nomi non hanno una chiave prodotto: una correzione su una riga resta su quella riga e non viene imparata
  per le altre righe a peso. Righe con un nome tra le righe a peso ("SHOPPER 0,10") restano prodotti; il totale
  viene da "Tot" o "TOTALE".

## 2026-12-09 — Griglia di lettura per scontrini piegati e foto storte *(idea di Alessio e tecnica)*

- Sugli scontrini arrotolati la parte curva fa scivolare i prezzi di una riga (il prezzo a destra sta più in basso
  dell'inizio del suo nome di più di una riga); le scritte stampate di traverso sul bordo di un altro scontrino
  nella foto incollano due righe in una.
- Alessio ha proposto una "griglia di lettura invisibile" basata sulle scritte. `TiltedFragment.upright` ora:
  scarta le righe lette a più di 30° dalla direzione dello scontrino; porta ogni frammento all'altezza dell'inizio
  della sua riga seguendo la riga lunga (il nome) che prolungata passa più vicina e quelle accanto con la stessa
  inclinazione (non quelle oltre una piega); senza righe lunghe vicine vale l'inclinazione di tutto lo scontrino. Non un solo
  angolo per tutta la foto; usa l'altezza vera del testo, non quella del riquadro inclinato.
- Scartato un "migliora immagine" (contrasto, nitidezza): il lettore di testo lo fa già; il problema è dove
  finiscono le righe, non leggere le lettere.

## 2026-12-09 — Giunzione oltre le righe rovinate ai bordi, totale con due importi *(scelta di Alessio e tecnica)*

- Dopo la griglia, sugli scontrini arrotolati restavano rovinate le righe ai bordi delle foto (fino a 3 in fondo
  alla prima e 7 in cima alla seconda): la giunzione ne saltava al massimo una per bordo, quindi le foto venivano
  attaccate intere e le righe in comune contate due volte. Alessio ha scelto, tra più righe saltate, più
  sovrapposizione chiesta allo scatto o entrambe, la prima.
- `PieceSeams` cerca ora anche almeno 3 righe uguali saltando fino a 10 righe rovinate per bordo; le 3 migliori
  vengono proposte e valgono solo se il totale le conferma.
- Se sulla riga del TOTALE finiscono due importi (l'IVA della riga sotto), vale quello uguale all'ultimo
  SUBTOTALE o al pagato.

## 2026-12-09 — Dettagli della lettura nel backup *(scelta di Alessio e tecnica)*

- Il backup conteneva solo il testo letto, non dove stanno le scritte nella foto: non si poteva capire perché la
  griglia sbagliava su un certo scontrino. Alessio ha approvato di salvare questi dettagli.
- A ogni lettura l'app salva, accanto alla foto, le righe trovate dal lettore con i quattro angoli
  (`ReadingDetails`, file in `reading_details/` con il nome della foto); il backup li aggiunge sempre in `letture/`,
  anche senza foto, solo quelli delle foto ancora presenti (gli altri vengono cancellati). Al ripristino vengono
  ignorati. Si cancellano con la foto. Le coordinate sono quelle della foto ritagliata e girata che viene letta. Nessuna modifica al database.
- Invece di un pulsante nascosto separato: il backup senza foto, che Alessio già manda, basta.

## 2026-12-09 — Categorie dai database aperti di prodotti *(scelta di Alessio e tecnica)*

- Alessio vuole ridurre al minimo le categorie da assegnare a mano prima di tornare al modello linguistico. Opzioni
  presentate: A tabella di parole e marche dai database aperti (circa +1 MB, consigliata), B catalogo completo dei
  prodotti con ricerca del più simile (+10-20 MB, più lento, più abbinamenti sbagliati con le abbreviazioni), C solo il
  dizionario scritto a mano. Alessio ha scelto A, con anche i database non alimentari.
- Fonti: le esportazioni notturne di Open Food Facts, Open Beauty Facts (tutto "Igiene e cura persona"), Open Pet Food
  Facts (tutto "Animali") e Open Products Facts. Solo i prodotti venduti in Italia (`countries_tags`): provato a leggere
  tutti i paesi per i database non alimentari, ma i nomi stranieri condividono parole con gli scontrini italiani con
  altro significato (es. "COOP" diventava cibo per animali). Scartati: GS1 GPC (solo categorie, nessun prodotto),
  dataset prezzi Zenodo (solo carne, frutta e verdura).
- `tools/productdb` (modulo JVM, usa `ProductKey` di `core` così le parole sono normalizzate come le righe dello
  scontrino) traduce le categorie delle fonti nelle 15 dell'app con `open-facts-categories.txt` (prima regola che
  corrisponde vince, coerente col dizionario: tonno e pesce in scatola in Dispensa, patatine in Colazione e dolci),
  conta per le prime due parole del nome (senza numeri e senza parole generiche come EXTRA o FRESCO: le parole dopo
  descrivono altro, "Gnocchi di patate") e per ogni marca quanti prodotti ha in ogni categoria e tiene quelle con almeno
  5 prodotti, anche se divise tra più categorie (l'app deve conoscerle per fermarsi lì). Le categorie di casa e pulizia
  vengono anche da Open Food Facts, che ne contiene molte con etichette in francese (regole `[nonfood]` con `*`). Gira
  solo su GitHub Actions (workflow "Tabella prodotti", a mano o quando cambia lo strumento) e committa tabella e
  rapporto: il telefono non scarica nulla.
- Nell'app (`ProductWordTable`) la tabella è l'ultima ipotesi: prima correzioni, dizionario, abitudini. Decide prima una
  marca che ha almeno il 75% dei prodotti in una categoria (sugli scontrini spesso viene prima del prodotto), purché il
  suo nome, letto come parola, non sia usato soprattutto per un'altra categoria ("PASQUA" è un vino, "CIOCC.PASQUA" un
  uovo; la marca di affettati LENTI, che sembrerebbe l'inizio di LENTICCHIE, è quindi nel dizionario); poi la prima
  parola che la tabella conosce (almeno 5 prodotti): se i suoi prodotti sono per il 75% in una categoria decide,
  altrimenti non si propone niente, perché le parole dopo descrivono il prodotto ("TORT.INI-PROS/CRUDO" non è un
  affettato). Una parola dello scontrino che non è nella tabella vale come abbreviazione delle parole che iniziano così
  ("LENT" → LENTICCHIE...), sommando i loro prodotti. Il risultato è una proposta come quelle del dizionario. Nessuna
  modifica al database.
- Misura sugli scontrini veri dell'archivio privato (247 righe): righe "Da assegnare" da 73 (v0.8.8) a 44, nessuna delle
  nuove proposte sbagliata. Scartata la regola "la prima parola che decide, saltando quelle ambigue" (73 → 35, ma LENTI
  e TORT.INI-PROS/CRUDO sbagliati) e le marche senza controllo sulla parola ("SPAZZ. DENTI" in Dispensa, trovato dalla
  revisione): meglio "Da assegnare" che una categoria sbagliata.
- Licenza ODbL: la tabella è un database derivato, distribuito con la stessa licenza (intestazione del file e README);
  la fonte è citata nella schermata Categorie.
- Il modello linguistico locale resta per dopo, eventualmente usando anche questi dati per le abbreviazioni.

## 2026-12-09 — M6: Laboratorio 2, il modello sceglie tra candidati *(tecnica; scelta A di Alessio)*

- **Perché:** dopo v0.8.0 e v0.9.0 l'app sistema da sola gran parte delle righe; il modello serve solo per quelle
  che restano "Da assegnare" o con il nome abbreviato. Alessio ha scelto la prova completa: categoria scelta, nome
  scelto tra i suoi o scritto con controllo.
- **Motore:** LiteRT-LM (`com.google.ai.edge.litertlm:litertlm-android`, solo nel modulo `lab`) al posto di
  MediaPipe LLM Inference, che Google ha sostituito con questo. Applica da solo il formato di conversazione del
  modello (la causa principale del fallimento del Laboratorio 1), usa anche la scheda grafica (interruttore
  nell'app, perché non tutti i telefoni la supportano) e **vincola la risposta** a un'espressione regolare: un
  numero per le scelte, una riga corta per il nome. Se il motore rifiuta il vincolo, la prova continua senza e lo
  dice. Modelli in formato `.litertlm` (Gemma 3 1B, Gemma 4 E2B), sempre fuori dall'APK.
- **Dati veri senza GitHub:** il laboratorio legge un file di backup dell'app (solo `scontrini.db`, foto saltate),
  copiato nella cache, letto in sola lettura e cancellato subito; i dati restano solo in memoria. Nessun scontrino
  vero entra nel repository pubblico.
- **Prova "lascia fuori":** per ogni riga che Alessio ha sistemato, l'app viene simulata senza le sue correzioni di
  quella scritta; se la riga risulta dubbia il modello risponde e la risposta è confrontata con la scelta di
  Alessio (giusta, diversa, nessuna). Così il punteggio è automatico. Le righe mai sistemate sono provate a parte e
  le giudica lui.
- **Domande (`Prompts`, `Planner`, testati):** categoria come numero dall'elenco delle sue categorie con "0 = non
  so", ed esempi presi dai suoi prodotti simili (stesse prime tre lettere di una parola); nome prima scelto tra i
  nomi che ha dato a prodotti simili, poi, se nessuno va, scritto con esempi dei suoi nomi. Una conversazione
  nuova per domanda, temperatura 0.
- **Controllo dei nomi scritti (`NameCheck`):** ogni parola della riga deve essere l'inizio di parole del nome
  ("LENT" → "Lenticchie", "FDL" → "fior di latte", una lettera letta male tollerata nelle parole lunghe), i numeri
  devono restare e ogni parola lunga del nome deve venire da una parola della riga. Altrimenti il nome è scartato.
- **Alternative scartate:** restare su MediaPipe con il formato di chat scritto a mano (motore sostituito, niente
  risposta vincolata); scontrini veri inclusi nell'APK (finirebbero nella pre-release pubblica).
- **Correzione dopo la prova di Gemma 3 1B (2026-12-10):** il modello ricopiava gli esempi di nomi non simili alla
  riga e sceglieva nomi di prodotti diversi. Ora gli esempi di nomi sono solo di prodotti simili che sciolgono
  davvero la propria scritta, e i nomi da scegliere sono solo quelli che passano `NameCheck` per la riga.

## 2026-12-10 — Classificatore delle categorie addestrato apposta *(tecnica; scelta di Alessio)*

- **Perché:** nel Laboratorio 2 Gemma 3 1B ha indovinato 2 categorie su 14 e Gemma 4 E2B 5 su 14: i modelli
  generici non conoscono i prodotti e le marche dei supermercati italiani. Alessio ha chiesto un modello addestrato
  apposta e ha scelto "prima categorie, poi nomi".
- **Modello (`CategoryModel` in `core`):** regressione logistica a più classi sulle 15 categorie predefinite. Legge
  pezzi della riga (parole intere, prime 3-6 lettere, consonanti, gruppi di tre lettere, coppie di parole), ognuno
  mappato in una tabella di 2^17 caselle (hash FNV-1a). Pesi a 8 bit compressi: 1 MB, risposta in meno di un
  millisecondo, nessuna libreria in più. La categoria predefinita si collega a quella dell'utente come per il
  dizionario (`category_default`), quindi le categorie aggiunte da Alessio non sono proposte dal modello ma restano
  imparabili con le correzioni.
- **Addestramento (`tools/productdb`, workflow "Tabella prodotti"):** nessun database pubblico ha testi di
  scontrini, quindi `ReceiptAbbreviator` scrive i nomi dei prodotti venduti in Italia (Open Food/Beauty/Pet/Products
  Facts) come li stampa una cassa: maiuscolo, marca prima o dopo, parole troncate o senza vocali, larghezza 18-30
  caratteri, qualche lettera letta male. 4 varianti più il nome semplice per prodotto, AdaGrad, 3 passate, pesi
  maggiori alle categorie con pochi prodotti. Seme fisso: stesso risultato a ogni esecuzione. Circa 2 minuti.
- **Misure (2026-12-10):** su prodotti tenuti fuori dall'addestramento (divisi per nome, così lo stesso prodotto
  con più codici non sta da entrambe le parti), alla soglia 0.8 risponde al 69% delle righe e ne indovina il 92%.
  Sugli scontrini veri dell'archivio privato (117 righe) indovina come l'app l'81% delle righe già classificate,
  contando pesce e surgelati come equivalenti (87% quando è sicuro almeno all'80%); delle 24 "Da assegnare" ne
  sistemerebbe circa 10, ~8 bene. Punto debole: prodotti non alimentari e reparti (guanti, "MACELLERIA").
- **Revisione:** ogni pezzo della riga conta una volta sola, nell'addestramento come nell'app (`CategoryModel.slots`).
- **Prova nel laboratorio:** interruttore "Usa il classificatore" (predefinito acceso, nessun file da scaricare):
  stesse righe e stessa prova "lascia fuori" del modello linguistico, solo le righe senza categoria oggi; sotto
  0.8 l'ipotesi è mostrata ma conta come "non so". Nell'app vera entrerà, se Alessio lo approva, solo come ultima
  ipotesi dopo dizionario, correzioni, storia e tabella.
- **Alternative scartate:** LLM generici con domande migliori (errori di conoscenza, non di domanda); Gemini online
  (dati fuori dal telefono, regola offline); reti neurali più grandi (servirebbe TensorFlow Lite nell'app, guadagno
  incerto con dati sintetici).
- **Prodotti non alimentari (2026-12-10, dopo la prova di Alessio in lab-3):** nei database aperti venduti in Italia
  ci sono solo 110 prodotti per la casa (35 mila dolci), quindi "PUL.GUANTI RIUTIL." finiva negli affettati. Ora
  `NonFoodCatalog` inventa circa 5 mila nomi di casa, igiene e "altro" (tipo, dettaglio, marca) dagli elenchi in
  `tools/productdb/src/main/resources/non-food-products.txt`. Sugli scontrini veri: 89% d'accordo con l'app (era
  81%), 93% sopra la soglia 0.8; guanti, Cuki, salvaslip, sacchetti, Pril e Scottex ora giusti. I nomi inventati
  servono solo all'addestramento, non alla prova; un test controlla che non contraddicano il dizionario, salvo
  dove è il dizionario a sbagliare (sale per lavastoviglie, sacchetti gelo, deodorante per ambienti, burrocacao).

## 2026-12-10 — Nomi leggibili con un espansore di parole *(tecnica; richiesta di Alessio)*

- **Perché:** Alessio vuole che il modello addestrato sistemi anche i nomi. Un classificatore sceglie tra classi fisse
  e non scrive nomi; prima di addestrare un modello linguistico piccolo (Gemma 3 270M, da addestrare su Colab) si
  prova una soluzione senza rete neurale.
- **Come (`NameExpander` in `core`):** dai nomi dei prodotti venduti in Italia si contano parole e coppie di parole
  vicine (viste almeno 3 volte; 91 KB). Ogni parola della riga diventa la parola più comune che inizia così
  ("LENT." -> "lenticchie") o di cui è le consonanti ("PRSCTT" -> "prosciutto"); tra le possibilità vince la sequenza
  con parole più comuni e coppie note ("prosciutto crudo"). Una parola intera nota resta se stessa; una sconosciuta
  resta com'è (spesso una marca), salvo l'ultima, che lo scontrino può aver tagliato. Pesi, "R", "OFF." e "NS"
  saltati. Se una parola abbreviata non corrisponde a nulla, nessun nome: non può inventare.
- **Misure:** su righe abbreviate di prodotti tenuti fuori (uno per nome) propone un nome per il 93% e per il 42% di
  quelli le parole sono quelle vere (misura severa: il resto sono spesso nomi giusti ma diversi, parole come "di" saltate dallo
  scontrino, o prodotti stranieri). Sugli scontrini veri
  dell'archivio: "Lenticchie giganti", "Frosta filetti di platessa", "Valfrutta polpa cubetti"; sbaglia per esempio
  "PESTO UHT GE" (gelato invece di genovese).
- **Nel laboratorio:** insieme al classificatore, per le righe senza nome; confronto con i nomi scritti da Alessio.

## 2026-12-10 — Modello dei nomi: Gemma 3 270M addestrato su Colab *(tecnica; scelta di Alessio)*

- **Perché:** l'espansore di parole sbaglia dove serve il contesto ("P.COTTO" è prosciutto cotto, "S/COP." senza
  coperchio). Alessio ha scelto di provare un modello linguistico piccolo addestrato apposta.
- **Esempi:** il workflow "Tabella prodotti" scrive coppie riga abbreviata / nome leggibile (`ReceiptAbbreviator.pair`,
  `NamePairs`) dai prodotti con nome italiano (colonna italiana o lingua "it"; altrimenti nomi senza parole o lettere
  di altre lingue) più quelli non alimentari, copiando i nomi come sono scritti (apostrofi, maiuscole delle marche), e
  solo da `main` le pubblica nella pre-release `dati-nomi` (dati aperti Open Facts, ODbL; nessun dato di Alessio).
  Circa 300 mila righe da 118 mila prodotti.
- **Addestramento:** `tools/colab/addestra-nomi.ipynb`, aperto da Alessio su Google Colab con scheda grafica T4
  gratuita: addestramento completo di Gemma 3 270M (copia senza registrazione `unsloth/gemma-3-270m-it`, in
  alternativa quella di Google con un token) su 120 mila esempi, una passata; domanda = la riga sola, risposta = il
  nome solo. Conversione con `litert-torch export_hf` e prova con `litert-lm` prima di scaricare il file.
  GitHub Actions non ha schede grafiche, per questo Colab.
- **Nel laboratorio:** con "Usa i modelli addestrati" e un file di modello scelto, il nome lo scrive il modello; se
  non corrisponde alle lettere della riga (`NameCheck`) è scartato e risponde l'espansore. La categoria resta al
  classificatore.

## 2026-12-13 Catalogo dei prodotti per i nomi (laboratorio)

- **Perché:** due addestramenti di Gemma 3 270M hanno dato nomi al livello dell'espansore (circa 7 su 11) a un costo
  mille volte più alto, e con nomi inventati: il modello non sa quali prodotti esistono. Alessio ha scelto di provare
  prima la ricerca della riga tra i prodotti veri.
- **Come:** `ProductCatalog` (core) tiene i ~96 mila prodotti con nome italiano di Open Food Facts e famiglia, più i
  tipi della lista dei non alimentari (`scontrini-product-names.bin`, circa 1 MB, generato da "Tabella prodotti").
  Cerca il prodotto le cui parole corrispondono a tutte le parole della riga insieme e in ordine (inizio della parola,
  consonanti, una lettera letta male), con la marca in qualunque punto; solo la prima parola può non corrispondere
  (marca sconosciuta al database). "Sicuro" quando il punteggio è alto, nessuna parola stampabile manca e nessun altro
  prodotto si avvicina. `ProductScorer` contiene il punteggio.
- **Nel laboratorio:** il nome lo dà il catalogo quando trova un prodotto; altrimenti il modello dei nomi (se scelto),
  poi l'espansore. Se il classificatore non è sicuro, la categoria di un prodotto sicuro del catalogo.
- Il file è già nelle risorse di core ma l'app non lo usa ancora: l'APK cresce di circa 1 MB. Caricato occupa circa
  60 MB di memoria e un secondo: prima di usarlo nell'app va reso più leggero (o caricato solo quando serve).

## 2026-12-13 Riconoscimento solo con i dati, misurato su un metro fisso (laboratorio 9)

- **Perché:** Alessio vuole sapere fin dove arrivano le soluzioni basate sui dati, riducendo al minimo l'IA, prima di
  portare il catalogo nell'app (scelta B del piano `piani/piano-dati-al-massimo.md`).
- **Metro:** nell'archivio privato (`MetroTest`, `metro/righe-attese.tsv`) 120 righe vere con le parole che il nome
  giusto deve contenere, un nome d'esempio, la categoria e l'IVA stampata. Ogni modifica si misura lì; il test fallisce
  solo se un nome segnato "sicuro" è sbagliato.
- **Catalogo più tollerante:** una parola della riga che il nome del prodotto non ha è ammessa (costa molto, toglie il
  "sicuro") se è una parola piccola di unione, una parola intera rara nei nomi ("MARCA", "UHT") o una parola che il
  catalogo non conosce; mai l'inizio di una parola nota ("SUPERFI" distingue due risi). Lettere che il lettore confonde
  (le coppie di `SimilarText`, al massimo due per parola) e cifre al posto di lettere ("0L10") vengono corrette quando la
  parola così com'è non esiste. Le maiuscole strane delle marche ("FRoSTA") e le parole dei database scritte male (rare,
  a una lettera da una molto più comune: "grigliatp") vengono sistemate nel nome mostrato.
- **Sicuro:** punteggio di almeno 0,75, nessuna parola saltata, nessuna parola lasciata fuori o corretta, e nessun altro
  prodotto vicino che si legga diversamente (prodotti che aggiungono solo parole in fondo dicono la stessa cosa). La
  categoria è sicura solo se anche nessun prodotto vicino ha un'altra categoria. Due lettere corrette solo in parole di
  almeno 6 lettere.
- **`LineRecognizer` (core):** unico punto che mette insieme catalogo, classificatore ed espansore, usato dal metro e
  dal laboratorio (poi dall'app). Categoria: prodotto sicuro del catalogo, poi prodotto del catalogo con cui il
  classificatore concorda, poi classificatore da solo sopra 0,8. Il nome dell'espansore perde l'ultimo pezzo di una o
  due lettere (o di tre, se raro nei nomi): è quanto resta di una parola tagliata ("Divella ditalini pat").
- **Misura (metro, 120 righe):** catalogo da 56 a 74 righe trovate (4 sbagliate), sicure da 21 a 33 (0 sbagliate);
  nomi con le parole giuste da 98 a 104, puliti da 70 a 79; categorie da 79 giuste / 9 sbagliate / 32 "non so" a
  84 / 13 / 23 (gli sbagli in più sono quasi tutti pesce/surgelati, da confermare con Alessio).
- **Scartato: aliquota IVA della riga.** Misurata con pesi "morbidi" (22% poco probabile per alimenti freschi, 4% per
  non alimentari): sulle righe vere non migliora (gli errori rimasti sono tra categorie con la stessa IVA) e i dati sono
  rumorosi (albume al 22%, guanti al 5%). Non aggiunta al parser.

## 2026-12-17 Riconoscimento con i dati nell'app (v0.10.0)

- `Categorizer` riceve il `LineRecognizer` (catalogo, classificatore, espansore) tramite `ShippedRecognizer`, con una
  cache per testo condivisa tra le ricostruzioni degli scontrini. Ordine della categoria: correzioni > dizionario e
  abitudini > parole dei database (`ProductWordTable`) > catalogo/classificatore. Sul metro privato (120 righe) con
  la catena completa: categorie giuste da 84 a 94, sbagliate da 13 a 17 (95 e 18 con i dati Open Food Facts rigenerati il 2026-12-17; le nuove sbagliate sono quasi tutte righe
  di reparto o dubbie: MACELLERIA, GASTRONOMIA, GRANDE IMPERO, piselli surgelati). Mettere il catalogo prima della
  tabella parole peggiorava (91/20): la tabella resta prima.
- Nomi: scelta di Alessio (2026-12-17) "tutti i nomi proposti": nome dal catalogo anche non sicuro, altrimenti
  dall'espansore; mai al posto di un nome dato dall'utente.
- Il catalogo si carica in sottofondo all'avvio (`ProductRecognition`); finché non è pronto gli scontrini si
  costruiscono senza, poi si ricostruiscono. Non blocca l'elenco al primo avvio (nel laboratorio 9 il primo
  caricamento sul telefono sembrava un blocco). Parole del catalogo condivise (`intern`): memoria da 58 a 39 MB.

- Revisione (altro agente): le statistiche raggruppano per nome dato dall'utente o testo stampato (`stableName`), mai
  per il nome proposto, che può cambiare con il catalogo; riscrivere il testo stampato sopra un nome proposto lo
  rifiuta (diventa il nome della riga e viene imparato); la cache del `Categorizer` include il testo stampato quando
  c'è il riconoscimento; senza memoria a sufficienza (`OutOfMemoryError`) l'app continua senza catalogo.

## 2026-12-20 Migliorie verso la 1.0: elenco e statistiche (v0.11.0)

Scelte di Alessio del 2026-12-20 (piano con opzioni, tutte le consigliate).

- **A1, statistiche con il nome mostrato.** `SpendingItem.name` è ora `ReceiptLine.name` (nome dell'utente, imparato,
  proposto dal catalogo o testo stampato); `stableName` è stato tolto. Accettato il rischio, spiegato ad Alessio, che
  un aggiornamento del catalogo sposti un prodotto di gruppo (i totali non cambiano). Finché il catalogo non è pronto
  all'avvio le statistiche usano i nomi senza catalogo e si ricalcolano appena è pronto.
- **B1, correzione dalle Statistiche.** `CorrectionRepository.saveProduct` riceve le righe del prodotto
  (`ProductLine`: scontrino, posizione, testo stampato) come le conta la statistica (chiave `productKeyOf` del nome
  mostrato) e, in una transazione: impara nome/categoria per ogni testo stampato e negozio (come una correzione dallo
  scontrino) e sostituisce nome/categoria scelti a mano su quelle righe, altrimenti la correzione non si vedrebbe.
  Una riga la cui posizione non corrisponde più al testo stampato è lasciata stare. Un `ProductCorrectionViewModel`
  separato dalle statistiche; dopo un cambio di nome la pagina aperta segue il prodotto con il nome nuovo.
  Scartato: aprire il modulo completo della riga (prezzo, sconto e pezzi non hanno senso per tutte le righe insieme).
- **C1, ordine per data.** `observeReceipts` ordina per data d'acquisto (`purchaseDate`: data dello scontrino, mai dopo
  il giorno di salvataggio, altrimenti il giorno di salvataggio, la stessa delle statistiche), poi per salvataggio.
  Ordinamento in memoria (pochi scontrini, la data letta non è una colonna del database): niente migrazione. Il
  titolo della riga in Home e Gestione scontrini mostra la data d'acquisto, perché l'ordine si capisca.
- Revisione (altro agente): righe senza lettere (bilancia) non si possono imparare, quindi da Statistiche ricevono nome
  e categoria come scelta propria della riga (lo scontrino viene "congelato" come alla prima correzione); scegliere
  di nuovo la categoria dell'ultimo acquisto sposta anche le righe vecchie in altre categorie; il titolo della riga
  mostra anche l'ora stampata, se letta.

## 2026-12-22 Migliorie verso la 1.0: foto, spazio e guida (v0.12.0)

Scelte di Alessio del 2026-12-20 (D1, E1, F1).

- **D1, avviso sullo spazio.** Soglia in MB decimali (come li mostra Android) nelle preferenze di `PhotoSpaceRepository`,
  non nel database. Dall'avviso si riducono le foto di tutti gli scontrini in ordine, senza guardare l'età
  (`reduceInOrder`): con il solo limite dei mesi l'avviso potrebbe restare senza rimedio. Se non resta niente da
  ridurre, l'avviso rimanda a Gestione scontrini. In Home compare un solo avviso alla volta. `reducing` sta nel
  repository, così il backup aspetta anche una riduzione partita da un'altra schermata; un `Mutex` condiviso fa
  aspettare anche una riduzione chiesta mentre un backup è in scrittura (revisione).
- **E1, foto in blocco.** Si riusa `deletePhoto`. Uno scontrino con una foto non letta viene saltato e contato: è
  l'unica copia dei suoi dati. Vale anche se le righe sono state
  corrette a mano: possono venire solo dai pezzi letti prima (trovato in revisione). Per gli scontrini "Da
  controllare" la conferma avverte. "Scelta rapida" sostituisce la selezione; i criteri valgono insieme.
- **E1, galleria.** `MediaStore` in Pictures/Scontrini, senza permessi (un'app può aggiungere le proprie immagini). Foto
  non ruotata né ritagliata: copia identica del file; altrimenti JPEG qualità 95 di quello che si vede. L'immagine resta
  nascosta finché non è completa e viene tolta se qualcosa va storto. Scartato il menu "Condividi": manderebbe la foto
  ad altre app, non richiesto.
- **F1, guida.** Schermata a pagine con disegni vettoriali propri, nessuna libreria nuova. "Già vista" è una preferenza
  fuori dal backup. È la schermata iniziale finché non viene finita o saltata. Scartati i suggerimenti sopra le
  schermate vere (F2): fragili a ogni cambio di schermata.

## 2026-12-22 Nuovo look prima della 1.0 (v0.13.0, database versione 5)

Scelte di Alessio del 2026-12-22 su bozze (B2 e B3): colori neutri, colore = categoria, menù laterale, Home con solo
elenco e Aggiungi, avviso sullo spazio nel menù con soglia iniziale 100 MB, emoji e colore per ogni categoria.

- **Tema.** Schemi chiaro e scuro fissi al posto dei colori dinamici. I colori con un significato che Material non ha
  (ambra, verde) stanno in `LocalStateColors`. Il rosso (`error`) resta per eliminare e per gli errori.
- **Database 4 -> 5.** Due colonne nulle in `category` (`emoji`, `color`), solo `ALTER TABLE ADD COLUMN`. Le categorie
  iniziali ricevono emoji e colore nella migrazione, trovate dalla chiave del dizionario (quindi anche rinominate o
  ricreate); se una fusione ha lasciato più chiavi sulla stessa categoria vince la sua. Una categoria di Alessio resta
  nulla e l'app le dà sempre lo stesso aspetto (`CategoryStyle.fallback`), senza scriverlo.
- **Emoji del telefono**, non quelle di WhatsApp (disegni suoi, non utilizzabili). L'elenco è scritto a mano, adatto alla
  spesa; per le altre c'è la tastiera. `lastEmoji` riconosce un'emoji dai blocchi Unicode, senza librerie.
- **Colori leggibili.** L'utente può scegliere qualsiasi colore: `categoryColors` lo scurisce o schiarisce solo quanto
  serve (contrasto 4,5 per i testi, 3 per le barre, regole WCAG), provato su 216 colori nei due temi. Nel database resta
  il colore scelto.
- **Selettore di colore** scritto con Canvas (riquadro intensità/luminosità e barra delle tinte), niente librerie.
- **Menù laterale** aperto solo dal pulsante: il gesto dal bordo è l'"indietro" di Android.
- **Galleria nella fotocamera**, disponibile anche senza permesso o senza fotocamera. La foto scelta non viene
  ritagliata: nessuna cornice le è stata disegnata sopra.
- **Test delle schermate** con Compose e Robolectric (solo variante debug): disegnano davvero Home, scontrino e
  categorie. `ui-test-manifest` è `debugImplementation`, non entra nell'app pubblicata.

## 2026-12-22 Negozio imparato dalla partita IVA e Home più netta (v0.13.1)

Richieste di Alessio dopo aver provato la v0.13.0: Pewex a volte non riconosciuto, scontrini e mesi più evidenti in
Home (scelta 1, mese in fascia scura), "Aggiungi foto" sotto la foto.

- **Negozio dalla partita IVA.** `StoreDirectory` collega partita IVA e nome guardando gli scontrini salvati: prima i
  nomi scritti dall'utente, poi quelli letti; tra nomi diversi vince il più frequente, poi il più recente. Si calcola
  ogni volta e non si salva, come le categorie proposte: niente modifica del database, e correggere un nome aggiorna
  subito gli altri.
- **Solo dove il nome manca.** Un nome letto non viene mai sostituito: la stessa società può avere più insegne.
- **Errori di lettura.** Il numero vale se torna la cifra di controllo e il codice dell'ufficio. Con una cifra sbagliata
  si accetta solo se assomiglia a un unico negozio noto, e non insegna niente.
- **Nome mostrato non è nome scritto.** Correggendo data o totale, il negozio trovato da solo resta automatico.
- **Intestazione senza titoli delle colonne.** Prima risultava vuota e il negozio si perdeva; ora finisce al primo
  prezzo. Oltre la quarta riga si accettano solo nomi esatti ("TODI" non è Todis) e "SOC. COOP." non è la Coop.
  Due errori si accettano solo per Italmark, Esselunga e Carrefour: con Eurospar anche "VIALE EUROPA" lo diventava.

## 2026-12-22 Versione minima: Android 15 (API 35) *(prodotto, Alessio)*

Sostituisce la scelta del 2026-11-23 (Android 16): anche il padre di Alessio userà l'app, su un telefono con Android 15.

- `minSdk = 35` solo nell'app; il laboratorio resta ad Android 16. `targetSdk` e `compileSdk` non cambiano.
- Il codice non usa funzioni nate con Android 16: lo controlla Android lint a ogni modifica (regola `NewApi`, che blocca
  la CI).
- I test con Robolectric (database, migrazioni, correzioni, schermate) girano su Android 15 e 16.
- Un solo APK per tutti: stesso file, stessa chiave, stessi backup.

## 2026-12-29 Scontrini stampati male e righe doppie (v0.13.3) *(avviso: prodotto, Alessio)*

Segnalazione di Alessio: scontrino lungo di una cassa con una colonna di stampa rotta. Totale non trovato, righe in
comune tra le due foto contate due volte, nomi spezzati sempre nello stesso punto.

- **Parole del piè di pagina.** Se nessuna parola si riconosce, `LineKind` confronta la riga intera senza spazi con
  "TOTALE COMPLESSIVO", "SUBTOTALE", "IMPORTO PAGATO" e "PAGAMENTO ELETTRONICO", con una lettera sbagliata su quattro.
- **Giunzione senza totale.** Una sequenza di prezzi uguali con almeno 6 importi diversi non può essere un caso: vale
  anche senza totale. Le righe in comune possono essere 60 (prima 20).
- **Nel dubbio decide l'utente** (scelta di Alessio). Con pochi prezzi uguali e nessun totale le righe restano tutte e
  la scheda "Da controllare" propone "Togli le righe ripetute". Toglierle equivale a una correzione a mano: niente campo
  nuovo nel database, e "Rileggi" riporta le righe del testo.
- **Importi slittati.** `SlippedAmounts` tocca solo la forma impossibile: sconto senza importo, prodotto con importo
  negativo, sconto con importo positivo.
- **Nomi.** `BrokenColumn` interviene solo se almeno il 70% dei nomi (e almeno 5) ha un vuoto nella stessa posizione e
  almeno 3 diventano parole note dei prodotti veri; lo stesso prodotto ripetuto conta una volta. Il nome aggiustato è quello del prodotto letto: è ciò che c'è
  stampato, e così le correzioni si ritrovano anche se la lettera rotta viene letta ogni volta in modo diverso. Il testo
  letto resta com'era. Limite: una correzione imparata sul nome rovinato può non valere più per il nome aggiustato.
- **PET** tolto dalle parole di Animali: sugli scontrini è la bottiglia. Restano "PET FOOD", "PET SNACK", "PET CARE".
- **Alternativa scartata:** riconoscere la colonna rotta dalle posizioni nella foto; il testo basta e vale anche per
  gli scontrini già letti.

## 2026-12-31 Categoria del negozio e scontrini a peso illeggibili *(prodotto, Alessio; lettura: tecnica)*

Segnalazione di Alessio: scontrino di una frutteria stampato con poco inchiostro. Pesi illeggibili, prezzi leggibili,
totale contato come prodotto, nessuna riga in Frutta e verdura. Alessio ha scelto una categoria impostata da lui per
negozio (scartate: dedotta dalla storia, perché servono più scontrini; solo lettura, perché non vale per altri negozi).

- **Database versione 6.** Tabella `store_category` (nome del negozio in minuscolo, categoria). Eliminando una
  categoria, i negozi passano a quella scelta per i suoi prodotti.
- **Precedenza.** Correzioni, dizionario, abitudini, tabella dei prodotti e catalogo vincono sulla categoria del
  negozio; questa vince sul classificatore, che propone qualcosa anche per lettere a caso. Le righe a peso senza nome
  prendono la categoria del negozio; senza, restano in Frutta e verdura.
- **Nome dalla prima riga.** Senza partita IVA, `StoreDirectory` ritrova un negozio dal nome scritto dall'utente o dalla
  prima riga dello scontrino dove l'ha scritto, con una lettera sbagliata da 7 lettere in su (due da 9). Uno scontrino
  con partita IVA non insegna e non usa la prima riga. Indirizzi, frasi di rito, righe con molte cifre e parole come
  "ORTOFRUTTA" da sole non contano. Come per la partita IVA, non si salva niente: eliminando l'unico scontrino con il
  nome scritto a mano, il nome va riscritto.
- **Nome cambiato.** Se il nome nuovo contiene il vecchio, o viceversa, il negozio tiene la sua categoria.
- **Righe a peso.** `WeighedRows` riconosce lo scontrino anche dai titoli "kg €/kg" o da almeno tre righe di soli numeri
  prima del totale, se non c'è nessun prodotto con un nome (la tabella IVA in fondo ha righe uguali). Quello che non si legge diventa "?" e non viene calcolato, anche quando si potrebbe.
- **Totale senza parola.** È l'ultimo importo, se è la somma degli altri e il testo non sembra il nome di un prodotto.
  Non vale se "TOTALE" si legge più in basso o se risulta pagato un altro importo. Negli scontrini a peso basta che sia più
  grande di ogni riga e senza prezzo al kg: così una riga letta male fa segnalare la differenza e non raddoppia la spesa.
