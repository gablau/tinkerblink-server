# API del pannello admin

API JSON usata dal nuovo pannello admin (fase 5, vedi [PIANO.md](PIANO.md)). Codice in
`server/http-admin/src/main/java/cc/blynk/server/admin/http/api/` (`AdminApiLogic.java` per gli
endpoint, `AdminDto.java` per i corpi JSON); test in `AdminApiTest` (integrazione) e
`AdminApiLogicTest`.

Il vecchio pannello ng-admin e le sue API (`/admin/users`, `/admin/stats`, `/admin/config`,
`/admin/hardwareInfo`) sono stati tolti con la versione 0.50.0. Restano, fuori da questa API,
il login e il logout del pannello e gli endpoint OTA (`/admin/ota/...`).

## Dove risponde

Sulla porta HTTPS (`https.port`, default 9443), con prefisso `admin.rootPath` (default `/admin`):

```
https://<host>:9443/admin/api/...
```

Valgono le stesse protezioni del pannello: risponde solo agli indirizzi in
`allowed.administrator.ips` (default loopback e reti private; dietro nginx conta l'indirizzo
vero, vedi `trusted.proxies`). Le altre connessioni vengono chiuse senza risposta.

## Autenticazione

1. **Login**: `POST /admin/login`, form `application/x-www-form-urlencoded` con:
   - `email`: email di un utente con `isSuperAdmin=true`;
   - `password`: non la password in chiaro, ma lo stesso hash che manda l'app:
     `Base64( SHA-256( password + SHA-256( lowercase(email) ) ) )`, dove gli SHA-256 sono byte
     (non esadecimali) e la password è in UTF-8.

   La risposta è sempre un redirect `301` verso `/admin`, sia con credenziali giuste sia
   sbagliate: il login è riuscito se c'è l'intestazione `Set-Cookie: session=...`. Il cookie è
   `Secure; HttpOnly; SameSite=Strict` e dura `admin.session.hours` ore (default 12), anche
   sul server.
2. **Richieste API**: il browser rimanda il cookie `session` da solo. Senza sessione valida ogni
   endpoint risponde `401`.
3. **Logout**: `POST /admin/logout` invalida la sessione anche sul server.

I login sbagliati contano per il limite comune (`login.attempts.max` errori in
`login.block.minutes` minuti bloccano l'indirizzo).

Esempio di calcolo dell'hash in JavaScript (browser, Web Crypto):

```js
async function loginHash(email, password) {
  const enc = new TextEncoder();
  const emailHash = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(email.toLowerCase())));
  const pass = enc.encode(password);
  const data = new Uint8Array(pass.length + emailHash.length);
  data.set(pass);
  data.set(emailHash, pass.length);
  const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', data));
  return btoa(String.fromCharCode(...hash));
}
```

## Protezione CSRF

Tutte le richieste che modificano qualcosa (`POST`, `PUT`, `DELETE`) devono avere
l'intestazione:

```
X-Requested-With: blynk-admin
```

Senza, la risposta è `403`. Un altro sito non può aggiungere un'intestazione personalizzata senza
una richiesta preflight CORS, che il pannello non accetta; in più il cookie è `SameSite=Strict`.

## Formato

- Corpi in JSON UTF-8: richieste con `Content-Type: application/json`, risposte con
  `application/json;charset=utf-8`.
- Tutti i campi delle risposte sono sempre presenti (anche `false`, `0` e `null`), a
  differenza dei file `.user`.
- Date e durate in millisecondi (epoch Unix per le date); `0` vuol dire "mai".
- Le email nel percorso vanno codificate con `encodeURIComponent` (`@` → `%40`, `+` → `%2B`); il
  server le converte in minuscolo. Un `+` non codificato viene comunque letto come `+`.
- L'API lavora sugli utenti dell'app Blynk (`appName` = `Blynk`), gli unici che esistono dopo la
  rimozione delle app esportate.

### Errori

| Codice | Quando | Corpo |
|---|---|---|
| 400 | dati non validi o operazione non permessa | testo in italiano da mostrare all'utente (`text/plain`) |
| 401 | non autenticato | `Not logged in.` |
| 403 | manca `X-Requested-With` | `Missing X-Requested-With header.` |
| 404 | utente, progetto o device inesistente; percorso sconosciuto | vuoto |
| 500 | errore inatteso | testo |

## Registro delle azioni

Ogni modifica, e anche la sola visualizzazione di un token, scrive una riga in `blynk.log` con
l'email dell'amministratore, mai con password o token:

```
Admin admin@example.com: created user luca@example.com.
Admin admin@example.com: changed the password of luca@example.com.
Admin admin@example.com: luca@example.com is now super admin.
Admin admin@example.com: deleted user luca@example.com.
Admin admin@example.com: shown the token of device 0 in project 1 of luca@example.com.
Admin admin@example.com: new token for device 0 in project 1 of luca@example.com.
```

## Endpoint

Percorsi relativi a `/admin/api`.

| Metodo | Percorso | Descrizione |
|---|---|---|
| GET | `/session` | amministratore collegato |
| GET | `/users` | elenco utenti |
| POST | `/users` | crea un utente |
| PUT | `/users/{email}/password` | cambia la password |
| PUT | `/users/{email}/superadmin` | dà o toglie i permessi di amministratore |
| DELETE | `/users/{email}` | cancella un utente |
| GET | `/users/{email}/projects` | progetti e device di un utente |
| GET | `/users/{email}/projects/{dashId}/devices/{deviceId}/token` | mostra il token di un device |
| POST | `/users/{email}/projects/{dashId}/devices/{deviceId}/token` | rigenera il token di un device |
| PUT | `/users/{email}/projects/{dashId}/devices/{deviceId}/token` | dà al device un token scelto |
| GET | `/assignments` | progetti assegnati ad altri utenti |
| POST | `/assignments` | assegna un progetto (o cambia il permesso) |
| DELETE | `/assignments/{viewer}/{owner}/{dashId}` | revoca un'assegnazione |
| GET | `/sharelinks` | link condivisi per persona |
| POST | `/sharelinks` | crea un link condiviso |
| DELETE | `/sharelinks/{token}` | revoca un link condiviso |
| GET | `/sharelinks/{token}/qr` | immagine PNG del QR del link |
| GET | `/devices` | tutti i device di tutti gli utenti |
| GET | `/status` | stato del server |
| GET | `/config` | configurazione, con i segreti mascherati |

### GET /session

```json
{ "email": "admin@example.com" }
```

Serve all'interfaccia per sapere chi è collegato (e per capire se la sessione è ancora valida).

### GET /users

Elenco ordinato per email.

```json
[
  {
    "email": "luca@example.com",
    "appName": "Blynk",
    "name": "Luca",
    "isSuperAdmin": false,
    "projects": 2,
    "devices": 3,
    "devicesOnline": 1,
    "lastLoggedAt": 1791100000000,
    "lastLoggedIP": "192.168.1.30",
    "lastModifiedTs": 1791100500000,
    "appsConnected": 1
  }
]
```

| Campo | Significato |
|---|---|
| `name` | nome facoltativo, `null` se non impostato |
| `projects`, `devices`, `devicesOnline` | numero di progetti, di device e di device collegati ora |
| `lastLoggedAt`, `lastLoggedIP` | ultimo login dall'app (`0` e `null` se mai) |
| `lastModifiedTs` | ultima modifica del profilo |
| `appsConnected` | app del proprietario collegate ora (esclusi gli accessi condivisi) |

### POST /users

```json
{ "email": "luca@example.com", "password": "una-password", "name": "Luca", "isSuperAdmin": false }
```

- `email` obbligatoria: spazi tolti, convertita in minuscolo, validata come nella registrazione
  dall'app (serve un dominio vero: `utente@prova.local` viene rifiutato).
- `password` obbligatoria, almeno 8 caratteri. Viaggia in chiaro dentro TLS; il server salva
  lo stesso hash che calcola l'app, quindi l'utente entra subito dall'app con questa password.
- `name` e `isSuperAdmin` facoltativi (default `null` e `false`).

Risposta: l'utente creato, nel formato di `GET /users`.

Errori `400`: email non valida, password troppo corta, utente già esistente.

Funziona anche con la registrazione chiusa (`allow.registration=false`): è il modo previsto per
creare gli account.

### PUT /users/{email}/password

```json
{ "password": "nuova-password" }
```

Imposta la nuova password (almeno 8 caratteri). Le app del proprietario collegate vengono
scollegate e devono rifare il login con la nuova password; gli accessi condivisi (link di
sharing) restano collegati. Risposta: l'utente, nel formato di `GET /users`.

Errori: `400` password troppo corta, `404` utente inesistente.

### PUT /users/{email}/superadmin

```json
{ "isSuperAdmin": true }
```

Un super admin può entrare nel pannello. Risposta: l'utente, nel formato di `GET /users`.

Errori: `400` se l'amministratore prova a togliere i permessi a se stesso (non resterebbe nessuno
per rimetterli), `404` utente inesistente.

### DELETE /users/{email}

Cancella l'utente:

- chiude tutte le sue connessioni (app, accessi condivisi, device);
- invalida subito i token dei device e di sharing dei suoi progetti;
- sposta il file `.user` nella cartella `deleted/` della cartella dati (recuperabile a mano);
- cancella lo storico dei dati su disco e, con il database attivo, le sue righe;
- revoca i link condivisi dei suoi progetti;
- toglie le assegnazioni dei suoi progetti ad altri utenti (le loro app si ricollegano) e quelle
  dei progetti assegnati a lui.

Risposta:

```json
{ "email": "luca@example.com" }
```

Errori: `400` se l'amministratore prova a cancellare se stesso, `404` utente inesistente.

### GET /users/{email}/projects

```json
[
  {
    "id": 1,
    "name": "Irrigazione",
    "createdAt": 1600000000000,
    "updatedAt": 1791000000000,
    "widgets": 24,
    "isShared": true,
    "devices": [
      {
        "owner": "luca@example.com",
        "projectId": 1,
        "projectName": "Irrigazione",
        "id": 0,
        "name": "ESP8266 giardino",
        "boardType": "ESP8266",
        "connectionType": "WI_FI",
        "online": true,
        "connectTime": 1791100000000,
        "disconnectTime": 1791090000000,
        "dataReceivedAt": 1791100400000,
        "lastLoggedIP": "192.168.1.40",
        "libraryVersion": "0.6.1",
        "firmwareVersion": "1.0.3",
        "hasToken": true
      }
    ]
  }
]
```

| Campo del progetto | Significato |
|---|---|
| `widgets` | numero di widget |
| `isShared` | sharing attivo dall'app (token classico del progetto) |

| Campo del device | Significato |
|---|---|
| `boardType` | nome della scheda come nell'app (`null` se non impostata) |
| `connectionType` | `WI_FI`, `ETHERNET`, `USB`, `BLUETOOTH`, `BLE`, `GSM` o `null` |
| `online` | collegato ora |
| `connectTime`, `disconnectTime` | ultima connessione e ultima disconnessione |
| `dataReceivedAt` | ultimo dato ricevuto |
| `libraryVersion`, `firmwareVersion` | dal messaggio di info che il device manda al login (`null` se non l'ha mandato) |
| `hasToken` | il device ha un token; il token si legge solo con l'endpoint apposito |

### GET /users/{email}/projects/{dashId}/devices/{deviceId}/token

```json
{ "token": "0123456789abcdef0123456789abcdef" }
```

Mostra il token del device (`null` se non ne ha uno). L'azione viene registrata nel log.
L'interfaccia deve chiamarlo solo quando l'utente chiede esplicitamente di vedere o copiare il
token.

Errore `404`: utente, progetto o device inesistente.

### POST /users/{email}/projects/{dashId}/devices/{deviceId}/token

Nessun corpo. Genera un token nuovo, come "Refresh token" nell'app: il vecchio smette subito di
funzionare e il device collegato viene scollegato (si ricollegherà solo con il firmware
aggiornato al nuovo token).

```json
{ "token": "fedcba9876543210fedcba9876543210" }
```

Errore `404`: utente, progetto o device inesistente.

### Progetti assegnati ad altri utenti

Un progetto di un utente (il proprietario) può essere assegnato a un altro utente (lo spettatore):
lo spettatore lo vede nella sua app, con il suo login, insieme ai suoi progetti. Funziona con l'app
originale senza modifiche. Le assegnazioni stanno in `project_assignments.json` nella cartella
dati; i file `.user` non cambiano (la 0.41.17 le ignora).

Cosa può fare lo spettatore nell'app:

| | Solo visualizzazione | Controllo |
|---|---|---|
| vedere valori, grafici, storico, stato dei device | sì | sì |
| ricevere gli aggiornamenti in tempo reale | sì | sì |
| usare pulsanti, slider e gli altri comandi verso i device | no (`NOT_ALLOWED`) | sì |
| modificare il progetto, i widget, i device, i report | no | no |
| cancellare il progetto o lo storico, vedere o rigenerare i token | no | no |

Note per l'app:

- l'app originale non sa che il progetto non è suo: mostra comunque il pulsante di modifica; se lo
  spettatore modifica qualcosa, il server risponde `NOT_ALLOWED` e la modifica resta solo sul
  telefono fino al prossimo caricamento del profilo;
- nel profilo (`LOAD_PROFILE_GZIPPED`) i progetti assegnati sono scritti come per l'accesso
  condiviso (niente token, stato e IP dei device) e hanno in più
  `"assigned": {"owner": "<email>", "control": true|false}`: l'app originale lo ignora, una nuova
  app può usarlo per nascondere la modifica;
- l'attivazione di un progetto assegnato con controllo attiva il progetto del proprietario (serve
  perché i comandi arrivino ai device); la disattivazione non cambia nulla per il proprietario;
- ogni assegnazione, cambio di permesso o revoca scollega le app dello spettatore, che si
  ricollegano e ricaricano il profilo;
- se il proprietario cancella il progetto o il suo account, le assegnazioni spariscono e le app
  degli spettatori vengono scollegate allo stesso modo.

### GET /assignments

```json
[
  {
    "viewer": "luca@example.com",
    "owner": "mario@example.com",
    "dashId": 873636177,
    "projectName": "Irrigazione",
    "control": false,
    "active": true
  }
]
```

`active` è `false` quando l'assegnazione non ha effetto: proprietario o progetto cancellati, oppure
lo spettatore ha un suo progetto (o un altro progetto assegnato) con lo stesso id. L'app identifica
i progetti solo per id, quindi in caso di conflitto vince il progetto dello spettatore.

### POST /assignments

```json
{ "viewer": "luca@example.com", "owner": "mario@example.com", "dashId": 873636177, "control": false }
```

Crea l'assegnazione o, se esiste già, ne cambia il permesso. Risposta: l'assegnazione nel formato
di `GET /assignments`.

Errori `400`: utente inesistente, spettatore uguale al proprietario, progetto inesistente, id già
usato da un progetto dello spettatore o da un altro progetto assegnato a lui.

### DELETE /assignments/{viewer}/{owner}/{dashId}

Revoca l'assegnazione. Risposta `{ "email": "<viewer>" }`; `404` se non esiste.

### Link condivisi per persona

Un link dà a una persona senza account l'accesso a un progetto, con il QR che l'app originale
legge da "accesso con QR" (nella schermata di login). È l'accesso condiviso di sempre
(`SHARE_LOGIN email-proprietario token`), ma ogni link ha il suo token e si revoca da solo:

- ha un nome (per chi è) e un permesso: `control` true (comandi ai device, come lo sharing
  dell'app) o false (solo visualizzazione: i comandi rispondono `NOT_ALLOWED`);
- funziona anche se lo sharing del progetto è spento nell'app: il token classico del progetto e i
  link sono indipendenti;
- la revoca chiude subito le app collegate con quel link; i link spariscono con il progetto o con
  il proprietario;
- come ogni accesso condiviso: niente token dei device, niente cancellazione dello storico, niente
  modifiche al progetto;
- salvati in `share_links.json` nella cartella dati; la 0.41.17 li ignora.

Il QR contiene `blynk://token/projpriv/<token>?username=<proprietario>&server=<host>&port=<porta>`
`&dashId=<id>&dashTitle=<nome progetto>`, con host e porta presi da `share.qr.host` e
`share.qr.port` (vuoti: `server.host` e `https.port`): devono essere l'indirizzo con cui le app
raggiungono il server da fuori.

### GET /sharelinks

```json
[
  {
    "token": "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6",
    "owner": "mario@example.com",
    "dashId": 873636177,
    "projectName": "Irrigazione",
    "name": "Mamma",
    "control": true,
    "createdAt": 1791100000000,
    "connected": 1,
    "url": "blynk://token/projpriv/a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6?username=mario%40example.com&server=iot.example.com&port=9443&dashId=873636177&dashTitle=Irrigazione"
  }
]
```

`connected` è il numero di app collegate ora con il link; `url` è il testo del QR.

### POST /sharelinks

```json
{ "owner": "mario@example.com", "dashId": 873636177, "name": "Mamma", "control": true }
```

Crea il link con un token nuovo e risponde nel formato di `GET /sharelinks`. Errori `400`: utente o
progetto inesistente, nome vuoto o più lungo di 60 caratteri.

### DELETE /sharelinks/{token}

Revoca il link e scollega le app che lo usano. Risposta `{ "email": "<proprietario>" }`; `404` se
non esiste.

### GET /sharelinks/{token}/qr

Immagine PNG 300×300 del QR del link (`image/png`); `404` se non esiste.

### PUT /users/{email}/projects/{dashId}/devices/{deviceId}/token

```json
{ "token": "il-token-gia-nel-firmware" }
```

Dà al device un token scelto: per esempio il token già programmato nel firmware di un device,
dopo aver ricreato il progetto, senza riprogrammarlo. Il vecchio token smette di funzionare e il
device collegato viene scollegato. Da 8 a 64 caratteri tra lettere, cifre, `-` e `_`. Risposta come
`POST` (il token). Errori: `400` token non valido o già usato da un altro device, `404` utente,
progetto o device inesistente. Sostituisce `/admin/users/token/assign` e `/token/force` del
vecchio pannello.

### GET /devices

Tutti i device di tutti gli utenti, nel formato dei device di `GET /users/{email}/projects`,
ordinati per proprietario, progetto e id. Serve alla pagina "Device online".

### GET /status

```json
{
  "version": "0.50.0",
  "javaVersion": "21.0.12.1+1-LTS",
  "startedAt": 1791103225249,
  "uptimeMillis": 15067,
  "memoryUsedBytes": 72424128,
  "memoryMaxBytes": 268435456,
  "users": 2,
  "appsConnected": 1,
  "devicesConnected": 4,
  "nativeTls": true,
  "nativeTransport": true,
  "registrationAllowed": false,
  "pushConfigured": true,
  "databaseEnabled": false
}
```

| Campo | Significato |
|---|---|
| `memoryUsedBytes`, `memoryMaxBytes` | memoria usata dalla JVM e massimo (`-Xmx`) |
| `appsConnected` | connessioni app aperte, compresi gli accessi condivisi |
| `devicesConnected` | connessioni dei device aperte |
| `nativeTls` | TLS con OpenSSL (BoringSSL): necessario per gli ESP8266 in TLS |
| `nativeTransport` | trasporto epoll di Linux (su Windows e macOS `false`) |
| `registrationAllowed` | valore di `allow.registration` |
| `pushConfigured` | `ntfy.url` impostato |
| `databaseEnabled` | valore di `enable.db` |

### GET /config

Proprietà effettive del server (`server.properties` del jar più i file e le opzioni di avvio),
ordinate per nome. Sola lettura: il pannello non modifica più la configurazione.

```json
[
  { "name": "admin.pass", "value": "********", "masked": true },
  { "name": "allow.registration", "value": "false", "masked": false },
  { "name": "ntfy.token", "value": "", "masked": true }
]
```

Sono segrete, e mostrate come `********`, le proprietà il cui nome finisce con `pass`,
`password`, `secret`, `token` o `apikey` (per esempio `admin.pass`, `server.ssl.key.pass`,
`ntfy.password`, `ntfy.token`). Un segreto vuoto resta vuoto, così si vede che non è impostato.
`mail.properties` e `db.properties` non vengono mostrati.

## Esempio con curl

```bash
A=https://127.0.0.1:9443/admin
HASH=...   # hash di login calcolato come sopra
curl -sk -c cookies.txt --data-urlencode email=admin@example.com --data-urlencode "password=$HASH" $A/login
curl -sk -b cookies.txt $A/api/users
curl -sk -b cookies.txt -X POST $A/api/users \
     -H 'X-Requested-With: blynk-admin' -H 'Content-Type: application/json' \
     -d '{"email":"luca@example.com","password":"una-password","name":"Luca"}'
```
