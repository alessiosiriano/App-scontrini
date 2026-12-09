# App scontrini

App Android per uso personale che, dalla foto di uno scontrino del supermercato, riconosce i prodotti
acquistati, li divide in categorie e mostra statistiche di spesa.

**Funziona completamente offline**: l'app non ha il permesso di usare internet e nessun dato esce dal telefono.
La compilazione automatica lo verifica sull'APK finale a ogni modifica.

Il codice è pubblico, i dati no: gli scontrini veri usati per i test stanno in un repository privato a parte, e
nei test di questo repository ci sono solo scontrini inventati
([core/src/test/resources/corpus](core/src/test/resources/corpus/README.md)).

Stato attuale e prossimi passi: [ROADMAP.md](ROADMAP.md). Scelte tecniche: [DECISIONI.md](DECISIONI.md).
Novità di ogni versione: [CHANGELOG.md](CHANGELOG.md).

## Installare l'app sul telefono

1. Apri la pagina **Releases** del repository (colonna a destra nella pagina principale su GitHub).
2. Scegli la versione più recente e scarica il file `app-scontrini-vX.Y.Z.apk`.
3. Apri il file sul telefono e conferma l'installazione. La prima volta Android chiede di permettere
   l'installazione di app da questa fonte (il browser o l'app File).

Serve **Android 16 o successivo**. Per tornare a una versione precedente, disinstalla l'app e installa l'APK
di quella versione. Attenzione: disinstallando si perdono i dati. Prima fai un backup ("Backup e ripristino" nella
schermata iniziale, dalla v0.4.0) e salvalo fuori dall'app; dopo la reinstallazione lo ripristini dalla stessa
schermata. Un backup si può ripristinare solo su una versione uguale o più nuova di quella che l'ha fatto, e le
versioni prima della 0.4.0 non hanno il ripristino.

## Come si compila

Non serve Android Studio: compila tutto GitHub Actions.

- **Ogni modifica** (push o pull request) avvia il workflow `CI`: controllo dello stile (ktlint), analisi statica
  (detekt), test, Android lint, compilazione e verifica che l'APK non abbia permessi di rete.
- **Ogni versione** si pubblica dalla scheda Actions › `Release` › **Run workflow** sul ramo `main`
  (oppure creando un tag `vX.Y.Z`): il workflow crea il tag `v` + `appVersionName` di `gradle.properties`,
  compila l'APK firmato e crea la GitHub Release con il testo del CHANGELOG.
- La **chiave di firma** sta nei secret di GitHub. Come inserirla e conservarla: [docs/CHIAVE-DI-FIRMA.md](docs/CHIAVE-DI-FIRMA.md).

Per chi sviluppa in locale (JDK 17 e Android SDK):

```bash
./gradlew ktlintCheck detekt test lintDebug assembleDebug
```

## Struttura del progetto

| Cartella | Contenuto |
| --- | --- |
| `app/` | App Android: schermate (`ui`), regole e modelli (`domain`), database, foto e lettura del testo (`data`), risorse e testi in italiano. |
| `app/schemas/` | Schema del database per ogni versione, usato per scrivere e testare le migrazioni. |
| `core/` | Logica pura in Kotlin, senza Android (importi, lettura delle righe, unione dei pezzi di uno scontrino lungo, categorie, statistiche). Testata in isolamento. |
| `tools/productdb/` | Programma che, su GitHub Actions (workflow "Tabella prodotti"), crea dai database aperti Open Food Facts, Open Beauty Facts, Open Pet Food Facts e Open Products Facts la tabella di parole e marche con la loro categoria (`core/src/main/resources/scontrini-product-words.txt`), più un rapporto (`ultimo-rapporto.md`). Non gira sul telefono. |
| `config/detekt/` | Regole dell'analisi statica. |
| `scripts/` | Script usati dalla CI (es. controllo dei permessi dell'APK). |
| `docs/` | Guide (chiave di firma). |
| `.github/workflows/` | Compilazione, rilascio, app di prova del modello linguistico e "Tabella prodotti" (rigenera la tabella dai database aperti; avviata a mano su main crea un branch `chore/tabella-prodotti-…` da unire con una pull request). |
| `gradle/libs.versions.toml` | Elenco unico delle librerie con le versioni fissate. |

## Dati di terzi

La tabella `core/src/main/resources/scontrini-product-words.txt` contiene informazioni da
[Open Food Facts](https://world.openfoodfacts.org), Open Beauty Facts, Open Pet Food Facts e Open Products Facts,
rese disponibili con la [Open Database License (ODbL) 1.0](https://opendatacommons.org/licenses/odbl/1-0/).
La tabella è un database derivato ed è distribuita con la stessa licenza.
