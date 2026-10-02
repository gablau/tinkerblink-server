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
pom.xml                    parent Maven (versioni delle dipendenze), 0.41.18-SNAPSHOT
server/
  utils/                   proprietà (*.properties), hash, token, validatori, strutture dati
  notifications/           email, push (GCM/FCM, da sostituire con ntfy), sms, twitter
  acme/                    certificati Let's Encrypt interni (in produzione li gestisce nginx)
  core/                    modello (User, Profile, DashBoard, widget), DAO, protocollo, Holder,
                           DB opzionale (Postgres), reporting, worker
  http-core/               mini framework HTTP su Netty (@Path, @GET…), file statici, upload
  http-admin/              pannello admin (ng-admin/AngularJS in resources/static) e API /admin
  http-api/                HTTP API dei device (/{token}/get, update, notify…), reset password,
                           WebSocket
  tcp-app-server/          comandi dell'app (handlers/main/logic/**) e dello sharing
  tcp-hardware-server/     comandi dei device, anche MQTT
  tcp-web-server/          vuoto
  launcher/                ServerLauncher (main), i tre server Netty, worker periodici;
                           produce il fat jar server-<versione>.jar
  tools/                   utilità da riga di comando
client/                    client da riga di comando, usato dai test d'integrazione
integration-tests/         test d'integrazione: avviano server veri su porte di test
docs/PIANO.md              piano dell'aggiornamento, decisioni, stato delle fasi
buildtools/                JDK 11, JDK 21 (Temurin), Maven 3.8.6, Postgres 14.5 di test
                           (esclusa da git)
```

Porte di default (`server/core/src/main/resources/server.properties`): **9443** app, HTTPS,
WebSocket e pannello admin; **8080** HTTP API e hardware in chiaro; **8440** hardware MQTT.

Punti d'ingresso utili:
- `server/core/.../server/Holder.java`: crea e collega tutti i servizi.
- `server/launcher/.../servers/application/MobileAndHttpsServer.java` e
  `servers/hardware/HardwareAndHttpAPIServer.java`: pipeline Netty delle porte 9443 e 8080.
- `server/core/.../core/protocol/enums/Command.java`: codici dei comandi.
- `server/core/.../core/model/serialization/JsonParser.java`: lettura e scrittura dei `.user`.

## Build

Si usano JDK e Maven di `buildtools/` (Maven non è nel PATH). Da Git Bash, nella radice:

```bash
export JAVA_HOME="$PWD/buildtools/jdk-11.0.15.1"      # oppure jdk-21.0.12.1+1
export PATH="$JAVA_HOME/bin:$PWD/buildtools/apache-maven-3.8.6/bin:$PATH"
mvn clean package -DskipTests     # ~45 s; jar in server/launcher/target/server-<versione>.jar
```

- Il `pom.xml` compila ancora con `release 11`, ma build e test passano anche con il JDK 21.
- Checkstyle gira a ogni build (`checkstyle.xml`) e la fa fallire: righe fino a 120 caratteri,
  file che finiscono con un a capo LF.
- Avvio: `java -jar server-<versione>.jar -dataFolder <cartella>`.

## Test

```bash
dbstart.cmd                       # Postgres di test sulla 55432 (serve ai test con il DB)
mvn test                          # ~5 min: 811 test, 0 falliti, 35 saltati (JDK 21, 2026-10-03)
mvn test -pl server/core -am -Dtest=NomeTest -DfailIfNoTests=false     # un solo test
dbstop.cmd
```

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

- Non modificare i sorgenti con script Python via heredoc: in passato hanno scritto byte NUL e
  rovinato i caratteri non ASCII. Usare gli strumenti di modifica dei file.
- `pg_ctl start` lanciato dalla shell non restituisce il controllo finché il server è acceso:
  avviarlo in background o con `dbstart.cmd`.
- I log di Maven contengono caratteri non UTF-8: con `grep` serve `-a`.
