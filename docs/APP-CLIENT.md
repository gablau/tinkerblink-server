# Il server visto dalle app

Cosa deve sapere chi sviluppa un'app per questo server (la nuova app in `blynkLegacyApp` o un
altro client): le differenze rispetto al server Blynk 0.41.17 originale e le funzioni nuove.
Il protocollo binario non cambia: comandi, formato dei messaggi e hash di login sono quelli di
sempre, e l'app originale 2.27.34 funziona senza modifiche. Codici di risposta citati sotto:
`5` USER_NOT_AUTHENTICATED, `6` NOT_ALLOWED, `9` INVALID_TOKEN, `200` OK.

## Connessione

| Porta | Uso |
|---|---|
| 9443 | app (TLS sul protocollo binario), HTTPS, WebSocket `/dashws`, pannello admin `/admin` |
| 8080 | device in chiaro, HTTP API, WebSocket: solo LAN, l'app non la usa |

- TLS 1.2 e 1.3; il server preferisce ECDHE con AES-GCM. Accetta anche suite vecchie, che servono
  agli ESP8266.
- In produzione davanti c'è nginx con un certificato vero (Let's Encrypt), sulla 443.
- Il server di prova usa un certificato firmato da una CA locale (vedi "Server di prova").

## Account e login

- **Registrazione chiusa** di default: `REGISTER` risponde `6` NOT_ALLOWED. Gli account li crea
  l'amministratore dal pannello admin. L'app deve mostrare un messaggio chiaro invece di un errore
  generico.
- **Password sbagliata**: `5` USER_NOT_AUTHENTICATED, come sempre.
- **Troppi login sbagliati**: dopo `login.attempts.max` errori (default 5) in `login.block.minutes`
  minuti (default 10) l'indirizzo IP viene bloccato per lo stesso tempo. Durante il blocco ogni
  login da quell'IP, anche con la password giusta, risponde `6` NOT_ALLOWED. Vale anche per
  `SHARE_LOGIN`. L'app non deve ritentare in automatico dopo un errore di password: si
  bloccherebbe da sola.
- **Login Facebook**: non esiste più, risponde `6` NOT_ALLOWED.
- **Cambio password dal pannello admin**: il server chiude le connessioni delle app di quell'utente
  (non quelle degli accessi condivisi). Al ricollegamento la vecchia password dà `5`: l'app deve
  chiedere la nuova password invece di riprovare in silenzio.
- **Utente cancellato**: le connessioni vengono chiuse e il login successivo risponde
  USER_NOT_REGISTERED (`3`).

## Notifiche push

- GCM/Firebase non c'è più. Le notifiche (widget Notification, Eventor, timer, HTTP API `/notify`,
  device offline) vanno a un server **ntfy** privato, un topic per progetto: di default
  `blynk_<id progetto>`, con titolo il nome del progetto. URL del server ntfy, credenziali e
  formato del topic sono decisi dall'amministratore in `server.properties` (`ntfy.*`).
- `ADD_PUSH_TOKEN` è ancora accettato (l'app originale lo manda), ma il token non viene usato.

## Funzioni tolte e risposte

| Comandi | Risposta |
|---|---|
| `GET_ENERGY` | sempre `1000000`: l'energy non viene più controllata né consumata |
| `REDEEM`, `ADD_ENERGY` (acquisti) | `6` NOT_ALLOWED |
| app esportate: `CREATE_APP`, `UPDATE_APP`, `DELETE_APP`, `UPDATE_FACE`, `EMAIL_QR`, `GET_PROJECT_BY_TOKEN`, `ASSIGN_TOKEN` | `6` NOT_ALLOWED |
| `LOAD_PROFILE_GZIPPED` con anteprima di un'app pubblicata | `6` NOT_ALLOWED |
| `GET_SERVER` | risponde con questo stesso server (niente più multi-server) |

Twitter, SMS e MQTT sono stati tolti dal lato device.

## Accesso condiviso (QR e `SHARE_LOGIN`)

Funziona come prima, con due restrizioni di sicurezza:

- `GET_DEVICES` restituisce i device **senza token**: con un token si comanda il device dall'HTTP
  API senza login;
- `DELETE_DEVICE_DATA` (cancellazione dello storico) risponde `6` NOT_ALLOWED.

Oltre al token classico del progetto (quello di `GET_SHARE_TOKEN`), `SHARE_LOGIN` accetta i
**link condivisi per persona** creati dal pannello admin. Il loro QR ha il formato dell'app
originale:

```
blynk://token/projpriv/<token>?username=<email proprietario>&server=<host>&port=<porta>&dashId=<id>&dashTitle=<nome>
```

(valori codificati come `android.net.Uri`, spazi `%20`). L'app fa `SHARE_LOGIN` con
`username` e il token, poi si collega come per qualsiasi accesso condiviso. Differenze:

- un link può essere in **solo visualizzazione**: `HARDWARE` risponde `6` NOT_ALLOWED;
- funziona anche con lo sharing del progetto spento;
- quando l'amministratore lo revoca il server chiude la connessione, e il `SHARE_LOGIN`
  successivo risponde `6` NOT_ALLOWED: l'app deve dire che l'accesso non è più valido invece di
  ritentare.

## Progetti assegnati

L'amministratore può assegnare a un utente (lo spettatore) uno o più progetti di altri utenti.
Lo spettatore li vede nella sua app, con il suo login, insieme ai suoi progetti. Dettagli lato
pannello in [ADMIN-API.md](ADMIN-API.md).

### Come riconoscerli

Nel profilo (`LOAD_PROFILE_GZIPPED`, sia senza corpo sia con l'id del progetto) un progetto
assegnato ha in più:

```json
"assigned": { "owner": "mario@example.com", "control": true }
```

ed è scritto come per l'accesso condiviso: device senza `token`, senza stato, IP, orari di
connessione e informazioni hardware; niente `sharedToken`. L'app originale ignora `assigned`.
Lo stato dei device si legge con `GET_DEVICES` (anche lì senza token) e con gli eventi
`HARDWARE_CONNECTED` e `DEVICE_OFFLINE`.

### Cosa fa il server

| Comando sul progetto assegnato | `control: true` | `control: false` |
|---|---|---|
| `ACTIVATE_DASHBOARD` | attiva il progetto del proprietario, poi invia i valori (`APP_SYNC`) | OK, poi invia i valori; il progetto del proprietario non cambia |
| `DEACTIVATE_DASHBOARD` | OK, nessun effetto per il proprietario | come a sinistra |
| `APP_SYNC`, `GET_ENHANCED_GRAPH_DATA`, `GET_WIDGET`, `GET_DEVICES` (senza token), `LOAD_PROFILE_GZIPPED <id>` | come per un progetto proprio | come a sinistra |
| `HARDWARE` (comandi dei widget) | arriva ai device, agli altri spettatori e alle app del proprietario | `6` NOT_ALLOWED |
| `ADD_PUSH_TOKEN` | OK, nulla salvato | come a sinistra |
| ogni altro comando sul progetto: modifica o cancellazione di progetto, widget, device, tag, report, impostazioni; token e sharing; `DELETE_DEVICE_DATA`, `DELETE_ENHANCED_GRAPH_DATA`, `EXPORT_GRAPH_DATA`, `EMAIL` | `6` NOT_ALLOWED | `6` NOT_ALLOWED |

- Lo spettatore riceve in tempo reale gli aggiornamenti dei device (`HARDWARE` con
  `<id progetto>-<id device>`), i comandi delle altre app (`APP_SYNC`) e gli eventi
  `HARDWARE_CONNECTED` e `DEVICE_OFFLINE`, solo per i progetti assegnati a lui.
- I comandi ai device funzionano solo se il progetto del proprietario è attivo: con `control` lo
  attiva `ACTIVATE_DASHBOARD` dello spettatore.
- `CREATE_DASH` con l'id di un progetto assegnato risponde `6`. Gli id sono numeri casuali, ma
  l'app deve evitare di generarne uno già presente nel profilo, compresi gli assegnati.
- Quando l'amministratore assegna, cambia permesso o revoca un progetto, o il proprietario lo
  cancella, il server **chiude la connessione** dell'app dello spettatore. L'app deve
  ricollegarsi e ricaricare il profilo, come dopo una caduta di rete.

### Cosa dovrebbe fare la nuova app

- Mostrare i progetti con `assigned` come non modificabili: niente modifica né cancellazione del
  progetto, dei widget e dei device, niente token, sharing o cancellazione dello storico;
  eventualmente indicare il proprietario.
- Con `control: false` mostrare i widget di comando disabilitati (o in sola lettura) e non mandare
  `HARDWARE`.
- Gestire `6` NOT_ALLOWED sui comandi rifiutati senza lasciare l'interfaccia in uno stato diverso
  dal server (per esempio ripristinando il valore precedente del widget).

L'app originale non sa nulla di questo: mostra il pulsante di modifica, e le modifiche vengono
rifiutate dal server e restano solo sul telefono fino al prossimo caricamento del profilo.

## Server di prova locale

Avvio e configurazione in [DEPLOY.md](DEPLOY.md) e in `CLAUDE.md`. Per collegare un emulatore:

- indirizzo del PC visto dall'emulatore: `10.0.2.2` (Android Studio), `10.0.3.2` (Genymotion);
  da un telefono vero l'IP del PC in LAN, con il server in ascolto su quell'indirizzo
  (`listen.address`) e la porta aperta nel firewall;
- certificato: il certificato autofirmato generato dal server non ha i nomi giusti, quindi per le
  prove si usa un certificato con SAN `localhost`, `10.0.2.2` e l'IP del PC, firmato da una CA
  locale (`server.ssl.cert` / `server.ssl.key`). Sull'emulatore si installa il certificato della
  CA (Impostazioni → Sicurezza → Installa un certificato → Certificato CA);
- Android, di default, non fa fidare le app dei certificati installati dall'utente: per la nuova
  app serve una `network_security_config` che li accetti, almeno nelle build di debug. L'app
  originale accetta qualsiasi certificato.
