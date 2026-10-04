# blynk-server: fork personale del server Blynk Legacy

Fork `gablau/blynk-server` del server Blynk Legacy (l'upstream `blynkkk/blynk-server` non esiste
più, ultimo commit di giugno 2022). Regge la domotica di casa: in produzione gira la 0.41.17 su
`iot.gablau.it` (Debian x86_64, dietro nginx, senza Postgres). È in corso l'aggiornamento di
sicurezza, Java e pulizia del codice: piano, decisioni e stato in [docs/PIANO.md](docs/PIANO.md),
da leggere prima di lavorare.

Progetto collegato: `C:\gitprivate\blynkLegacyApp` (nuova app Expo per questo server). I suoi
`docs/protocollo.md` e `docs/PIANO.md` descrivono il protocollo visto dal client e le decisioni
comuni (per esempio le notifiche via ntfy).

Lingua di lavoro: italiano. Codice, commenti nel codice e messaggi di commit in inglese.

## Vincoli da non rompere

- **Protocollo, formato dei file `.user` e hash di login non cambiano.** Devono continuare a
  funzionare l'app originale Blynk Legacy 2.27.34, la nuova app, i device ESP8266 (libreria
  0.6.1) e Node-RED (`node-red-contrib-blynk-ws`).
- Quando si toglie una funzione, i comandi che l'app originale invia comunque (per esempio
  `ADD_PUSH` al login, `GET_ENERGY`) restano e rispondono OK.
- I campi del profilo non più usati restano leggibili: dopo ogni modifica al modello va
  eseguito il test di round-trip sui file reali (vedi "Test").
- Token dei device, hash delle password e URL con credenziali non vanno mai stampati né
  committati. I file `.user` reali stanno fuori dal repo
  (`C:\gitprivate\blynkLegacyApp\server-data\`): si lavora sempre su una copia.

## Regole di lavoro

- **Chiedere sempre prima di ogni commit**, mostrando file e messaggio proposto.
- **Nessun push sul remote** finché l'utente non dice il contrario.
- Messaggi di commit in inglese, senza riga `Co-Authored-By`.
- Lavoro sul branch `modernization`; `master` resta com'era a monte.
- Un commit per ogni passo, con build e test verdi.

## Struttura

```
pom.xml                    parent Maven (versioni delle dipendenze), 0.50.0
server/
  utils/                   proprietà (*.properties), hash, token, validatori, strutture dati
  notifications/           email, push (ntfy: NtfyWrapper, configurato con ntfy.* in
                           server.properties, un topic per progetto)
  core/                    modello (User, Profile, DashBoard, widget), DAO, protocollo, Holder,
                           DB opzionale (Postgres), reporting, worker
  http-core/               mini framework HTTP su Netty (@Path, @GET…), file statici, upload
  http-admin/              pannello admin: interfaccia React in admin-ui/, API /admin/api
                           (AdminApiLogic), upload OTA
  http-api/                HTTP API dei device (/{token}/get, update, notify…), reset password,
                           WebSocket
  tcp-app-server/          comandi dell'app (handlers/main/logic/**) e dello sharing
  tcp-hardware-server/     comandi dei device (tweet e sms rispondono NOT_ALLOWED)
  tcp-web-server/          vuoto
  launcher/                ServerLauncher (main), i tre server Netty, worker periodici;
                           produce il fat jar server-<versione>.jar
client/                    client da riga di comando, usato dai test d'integrazione
integration-tests/         test d'integrazione: avviano server veri su porte di test
docs/PIANO.md              piano dell'aggiornamento, decisioni, stato delle fasi
docs/SICUREZZA.md          analisi di sicurezza: punti S1–S14 con correzioni proposte
docs/DEPLOY.md             passaggio in produzione dalla 0.41.17 e ritorno indietro
docs/ADMIN-API.md          API JSON del nuovo pannello admin (/admin/api)
docs/APP-CLIENT.md         il server visto dalle app: differenze, progetti assegnati, server di prova
Dockerfile, docker-compose*.yml, docker/   immagine e compose (con o senza PostgreSQL),
                           istruzioni in docker/README.md
buildtools/                JDK 21 (Temurin 21.0.12), Maven 3.9.16, Postgres 14.5 di test;
                           restano JDK 11 e Maven 3.8.6 del 2022, non più usati
                           (esclusa da git)
```

Porte di default (`server/core/src/main/resources/server.properties`): **9443** app, HTTPS,
WebSocket e pannello admin; **8080** HTTP API e hardware in chiaro (MQTT tolto). Indirizzi di
ascolto separati: `listen.address` per la 9443, `http.listen.address` per la 8080 (solo LAN o
localhost: i token dei device passano in chiaro).

Punti d'ingresso utili:
- `server/core/.../server/Holder.java`: crea e collega tutti i servizi.
- `server/launcher/.../servers/application/MobileAndHttpsServer.java` e
  `servers/hardware/HardwareAndHttpAPIServer.java`: pipeline Netty delle porte 9443 e 8080.
- `server/core/.../core/protocol/enums/Command.java`: codici dei comandi.
- `server/core/.../core/model/serialization/JsonParser.java`: lettura e scrittura dei `.user`.

## Build

Si usano JDK e Maven di `buildtools/` (Maven non è nel PATH). Da Git Bash, nella radice:

```bash
source setenv.sh                  # JDK 21 e Maven di buildtools/ nel PATH della shell
mvn clean package -DskipTests     # ~45 s; jar in server/launcher/target/server-<versione>.jar
```

- Il `pom.xml` compila con `release 21`: serve il JDK 21 sia per la build sia per far girare
  il jar (il JDK 11 di `buildtools/` non basta più). `maven-enforcer` ferma la build con un JDK
  più vecchio o con Maven prima della 3.9.
- Vulnerabilità note delle librerie del jar: `scripts/check-vulnerabilities.sh` (database OSV,
  serve Internet; codice di uscita 1 se ne trova).
- Log: log4j2 con logger asincroni (disruptor 4); le librerie che usano SLF4J 2 (HikariCP,
  async-http-client) passano da `log4j-slf4j2-impl`.
- Checkstyle gira a ogni build (`checkstyle.xml`) e la fa fallire: righe fino a 120 caratteri,
  file che finiscono con un a capo LF.
- Avvio: `java -jar server-<versione>.jar -dataFolder <cartella>`.
- **Pannello admin** (`server/http-admin/admin-ui/`, React + TypeScript + Vite, testi in
  italiano): lo costruisce `mvn package`/`mvn test` con `frontend-maven-plugin` (Node 24 scaricato
  in `server/http-admin/target/node`, archivio in `~/.m2`; prima volta serve Internet) dentro
  `target/classes/static/panel`, servito come `/static/panel/` e aperto da `/admin`.
  - `-DskipUi` salta la build del pannello nei cicli sul solo Java (il jar resta senza pannello);
  - sviluppo dell'interfaccia: `cd server/http-admin/admin-ui && npm install && npm run dev`, con
    un server locale sulla 9443 (o `BLYNK_SERVER=https://host:porta`); `npm run build` controlla
    anche i tipi;
  - niente script o stili inline: le pagine admin hanno una Content-Security-Policy rigida
    (`AdminSecurityHeadersHandler`); API documentate in `docs/ADMIN-API.md`.

## Docker

```bash
docker compose up -d --build                                              # senza database
docker compose -f docker-compose.yml -f docker-compose.db.yml up -d --build  # con PostgreSQL (.env con le password)
```

- Immagine multi-stage: build Maven 3.9 + JDK 21, runtime JRE 21, utente non root, dati in `/data`,
  log in `/logs`. Configurazione: `docker/config/server.properties` + `config/override.d/*.properties`;
  con `BLYNK_DB_HOST` l'entrypoint genera `db.properties` e attiva il database.
- Per provarlo senza toccare i volumi veri: `-p <progetto di prova>`, porte con `BLYNK_HTTP_PORT` /
  `BLYNK_HTTPS_PORT`, e un override che monta una copia dei `.user` su `/data`; alla fine `down -v`.

## Test

```bash
dbstart.cmd                       # Postgres di test sulla 55432 (serve ai test con il DB)
mvn test                          # ~5,5 min: 811 test, 0 falliti, 35 saltati (JDK 21, 2026-10-03)
mvn test -pl server/core -am -Dtest=NomeTest -DfailIfNoTests=false     # un solo test
dbstop.cmd
```

- Cicli rapidi durante il lavoro (la suite completa resta obbligatoria prima di ogni commit).
  Tempi misurati il 2026-10-03 con Maven 3.9.16 e JDK 21:
  - `mvn -o test -pl '!integration-tests'`: tutto tranne i test d'integrazione, ~50 s
    (~2 min la prima volta dopo una build completa);
  - `mvn -o test -pl <modulo> -am`: solo il modulo toccato e quelli da cui dipende, ~30–40 s
    per `server/core`;
  - `mvn -o -T 1C package -DskipTests`: build in parallelo, ~36 s invece di ~46 s;
  - `-o` evita i controlli sui repository remoti. Togliere `clean` non fa guadagnare tempo
    (il fat jar viene comunque rigenerato), ma resta utile per non rifare tutto.
- **Non lanciare `integration-tests` da solo con `-pl integration-tests`**: i moduli del
  server vengono presi come jar da `~/.m2` invece che da `target/classes`, la cartella
  `static/ota` cambia e `OTATest` fallisce con 404. Va eseguito dentro il reactor completo.
- La configurazione dei test (`integration-tests/src/test/resources/server.properties`) apre la
  registrazione e alza `login.attempts.max`: i test registrano utenti e provano password sbagliate
  di continuo. I test che verificano registrazione chiusa e blocco dei login cambiano le proprietà
  di `holder.props` al volo e le ripristinano in un `finally`.
- Le asserzioni su timestamp in millisecondi vanno scritte in `double`
  (`assertEquals((double) atteso, attuale, delta)`): con `long` e delta intero JUnit sceglie la
  versione `float`, che a 1,8·10¹² ha una risoluzione di 131 s e fa fallire i test a caso.
- Il Postgres di test (`buildtools/pgsql_data`, utente e password `test`) è distinto dal
  Postgres di sistema sulla 5432: quello non va toccato.
- **Round-trip dei file reali**: `RealUserFileRoundTripTest` carica e risalva ogni `.user`
  della cartella indicata e riporta i percorsi JSON diversi, mai i valori. Senza la proprietà
  viene saltato.
  ```bash
  mvn test -pl server/core -am -Dtest=RealUserFileRoundTripTest -DfailIfNoTests=false \
      -Dblynk.real.data.dir=<cartella con una COPIA dei .user>
  ```
- I test d'integrazione scrivono log nella cartella del modulo (`blynk.log*`): non vanno
  committati.

## Insidie di questo ambiente (Windows + Git Bash)

- Non modificare i sorgenti con script Python via heredoc: in passato hanno scritto byte NUL,
  rovinato i caratteri non ASCII e convertito file LF in CRLF. Usare gli strumenti di modifica
  dei file o `sed -i`, poi controllare con `git diff --stat` (i file del repo sono LF).
- `pg_ctl start` lanciato dalla shell non restituisce il controllo finché il server è acceso:
  avviarlo in background o con `dbstart.cmd`.
- I log di Maven contengono caratteri non UTF-8: con `grep` serve `-a`.
- Windows riserva intervalli di porte che cambiano nel tempo (Hyper-V/WinNAT): un test che fallisce
  con `BindException: Address already in use` su una porta libera va controllato con
  `netsh interface ipv4 show excludedportrange protocol=tcp`. Il 2026-10-03 l'intervallo
  19026–19125 ha costretto a spostare il secondo server di test da 19080 a 17080.
