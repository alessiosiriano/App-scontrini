# Chiave di firma: secret e backup

## Cos'è e perché è importante

Ogni APK è "firmato" con una chiave, come un sigillo. Android installa un aggiornamento **solo se ha lo stesso
sigillo** della versione già installata. Se la chiave si perde o cambia, gli aggiornamenti non si installano più:
bisognerebbe disinstallare l'app (perdendo i dati non salvati con il backup) e reinstallarla.

La chiave esiste già: è stata creata il 2026-11-23, nel repository privato da cui è nato questo, ed è sempre la
stessa. Vive in due posti: nei **secret** di questo repository, che la usano per firmare ogni Release, e nel
**backup** che Alessio conserva fuori da GitHub (lo zip con `app-scontrini-release.p12`,
`SIGNING_KEYSTORE_BASE64.txt`, `SIGNING_KEYSTORE_PASSWORD.txt`, `impronta-sha256.txt`).

**Questo repository è pubblico: qui non si genera mai una chiave.** Il workflow che la genera mette il file tra
gli "artifact" di Actions, che in un repository pubblico può scaricare chiunque. Per questo il workflow non c'è
più. I secret invece restano privati anche in un repository pubblico: solo chi ha accesso in scrittura li usa, e
GitHub non li mostra a nessuno, nemmeno al proprietario.

## Inserire i due secret (circa 2 minuti)

Serve un computer con il browser, collegato al tuo account GitHub, e il backup della chiave.

1. Apri il repository su GitHub e clicca la scheda **Settings** (l'ultima in alto a destra).
2. Nella colonna di sinistra apri **Secrets and variables** e clicca **Actions**.
3. Clicca il pulsante verde **New repository secret**.
4. In **Name** scrivi `SIGNING_KEYSTORE_BASE64`. In **Secret** incolla **tutto** il contenuto del file
   `SIGNING_KEYSTORE_BASE64.txt` del backup (aprilo con Blocco note o TextEdit, seleziona tutto con Ctrl+A o
   Cmd+A, copia e incolla). Clicca **Add secret**.
5. Clicca di nuovo **New repository secret**. In **Name** scrivi `SIGNING_KEYSTORE_PASSWORD`, in **Secret**
   incolla il contenuto di `SIGNING_KEYSTORE_PASSWORD.txt`. Clicca **Add secret**.

Alla fine nella pagina devono comparire i due nomi `SIGNING_KEYSTORE_BASE64` e `SIGNING_KEYSTORE_PASSWORD`.

Se hai solo il file `.p12` e non più `SIGNING_KEYSTORE_BASE64.txt`, chiedi al coordinatore: il testo si rigenera
dal file, sul tuo computer, senza mandarlo a nessuno.

## Il controllo che protegge gli aggiornamenti

L'impronta pubblica della chiave è salvata in `signing/certificate-sha256.txt` (non è un segreto: non permette di
firmare nulla). Ogni Release controlla che l'APK sia firmato proprio con quella chiave e si ferma se non lo è. Se
per errore inserisci una chiave diversa, quindi, non esce nessun APK che non si installerebbe sopra l'app che hai.

## Conservare il backup

Conserva la **cartella intera** del backup in **almeno due posti diversi**, per esempio:

- **un gestore di password** (Bitwarden, 1Password, Proton Pass, il portachiavi di Apple...): una voce
  "Chiave firma App scontrini" con il file `.p12` allegato e la password nel campo password;
- **una chiavetta USB** tenuta a casa, in un posto diverso dal computer.

Da non fare: mandarla per email o chat, metterla in un repository, condividerla con altri.
