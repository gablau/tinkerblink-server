# Passaggio in produzione

Come sostituire la 0.41.17 di `iot.gablau.it` (Debian x86_64, dietro nginx, senza Postgres) con
questo fork, senza perdere dati e con la possibilità di tornare indietro. Per Docker vedi
[docker/README.md](../docker/README.md); i passi 1, 3, 5, 7 e 8 valgono anche lì.

I percorsi negli esempi (`/opt/blynk`, `/var/lib/blynk`) sono indicativi: usa quelli del server
attuale.

## 1. Cosa cambia rispetto alla 0.41.17

- **Serve Java 21.** Il jar nuovo non parte con Java 11.
- **Formato dei dati invariato**: i file `.user` restano leggibili dalla 0.41.17, quindi si può
  tornare indietro (passo 8).
- **Registrazione chiusa** (`allow.registration=false`): l'app non può più creare account.
- **Pannello admin solo da loopback e reti private**, cookie e sessioni più restrittivi.
- **Login sbagliati limitati**: dopo 5 errori in 10 minuti l'indirizzo viene bloccato per 10 minuti.
- **Notifiche push via ntfy** al posto di GCM (`ntfy.*`, facoltativo).
- Tolti: Twitter, SMS, login Facebook, acquisti di energy, app esportate, MQTT, Let's Encrypt
  automatico, multi-server. I comandi che l'app originale manda comunque continuano a rispondere.

Dettagli: [SICUREZZA.md](SICUREZZA.md) e [PIANO.md](PIANO.md).

## 2. Java 21 accanto a Java 11

Non serve togliere Java 11 né cambiare il `java` di default: il servizio usa il percorso completo.
Da Debian 13 in poi basta `apt install openjdk-21-jre-headless`; su Debian 11 e 12 si usa il
repository Adoptium (Temurin):

```bash
apt install -y wget apt-transport-https gpg
wget -qO - https://packages.adoptium.net/artifactory/api/gpg/key/public \
    | gpg --dearmor > /etc/apt/trusted.gpg.d/adoptium.gpg
echo "deb https://packages.adoptium.net/artifactory/deb $(. /etc/os-release; echo $VERSION_CODENAME) main" \
    > /etc/apt/sources.list.d/adoptium.list
apt update && apt install -y temurin-21-jre
/usr/lib/jvm/temurin-21-jre-amd64/bin/java -version
```

Il TLS verso i device usa BoringSSL incluso nel jar, che funziona solo su una JVM a 64 bit: con
x86_64 nessun problema.

## 3. Backup

Con il server vecchio fermo per un attimo, o almeno subito dopo un salvataggio dei profili
(`profile.save.worker.period`, di default ogni minuto):

```bash
tar czf blynk-backup-$(date +%F).tgz \
    /var/lib/blynk          `# cartella dati: .user, data/, *.bin` \
    /opt/blynk              `# jar 0.41.17, server.properties, mail.properties, certificati`
```

I `.user` contengono l'hash della password, che basta per entrare: il backup va tenuto al sicuro
come una password.

## 4. Configurazione

Il server legge `server.properties` dalla cartella del jar (o da `-serverConfig`). Le proprietà
che non conosce più (`hardware.mqtt.port`, `contact.email`, `force.port.80.for.redirect`, chiavi
di Twitter e GCM) vengono ignorate: si possono lasciare o togliere.

Da controllare nel file di produzione:

| Proprietà | Cosa fare |
|---|---|
| `restore.host` | sostituire con `reset.password.url=https://iot.gablau.it` (link delle mail di reset; serve `mail.properties`) |
| `allowed.administrator.ips` | se il file attuale ha `0.0.0.0/0,::/0`, toglierla o mettere solo la LAN, per esempio `127.0.0.1,192.168.1.0/24` |
| `trusted.proxies` | lasciare vuota se nginx gira sulla stessa macchina (loopback è sempre fidato), altrimenti l'indirizzo di nginx |
| `http.listen.address` | indirizzo LAN del server, per tenere la 8080 (token in chiaro) fuori da Internet |
| `allow.registration` | lasciare `false`; per creare un account mettere `true`, registrarsi dall'app, rimettere `false` |
| `server.ssl.cert`, `server.ssl.key` | certificato vero della 9443 (per esempio quello di Let's Encrypt usato da nginx) |
| `ntfy.url`, `ntfy.token` (o `ntfy.user` + `ntfy.password`) | facoltative: notifiche push sul server ntfy privato |
| `tls.log.handshakes` | `true` per i primi giorni (vedi passo 7) |
| `share.qr.host`, `share.qr.port` | indirizzo e porta con cui le app raggiungono il server da fuori, scritti nei QR dei link condivisi del pannello: `iot.gablau.it` e `9443` |

Le altre nuove proprietà hanno default adatti: `login.attempts.max`, `login.block.minutes`,
`admin.session.hours`, `webhooks.allowed.hosts`, `http.cors.origins`, `tls.legacy.ciphers`,
`notification.offline.body`, `ntfy.topic`, `ntfy.title`. Sono descritte nel `server.properties`
dentro il jar (`server/core/src/main/resources/server.properties`).

Se nella cartella di lavoro ci sono `fullchain.crt` e `privkey.pem` del vecchio client Let's
Encrypt, hanno ancora la precedenza su `server.ssl.*` (con un avviso nel log), ma nessuno li rinnova
più: meglio puntare `server.ssl.cert` e `server.ssl.key` ai file rinnovati da certbot.

## 5. nginx

nginx deve passare l'indirizzo vero del client (per il limite ai login e per il filtro del
pannello) e **non deve inoltrare `/admin`**: se lo facesse senza `X-Real-IP`, il server vedrebbe
ogni richiesta arrivare da 127.0.0.1 e la considererebbe locale.

```nginx
location /admin { return 404; }

location / {
    proxy_pass https://127.0.0.1:9443;
    proxy_ssl_verify off;                     # certificato della 9443 verso localhost
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;   # WebSocket (/dashws per Node-RED e nuova app)
    proxy_set_header Connection "upgrade";
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_read_timeout 1h;
}
```

Adattalo alla configurazione attuale: conta che ci siano `X-Real-IP` e il blocco di `/admin`.

Firewall: la 9443 resta aperta (app originale e device in TLS), la 8080 solo dalla LAN.

## 6. Servizio systemd

Utente dedicato, nessun privilegio, scrittura solo nelle cartelle che servono. Il jar è
`server/launcher/target/server-<versione>.jar`, copiato come `/opt/blynk/server.jar`. La cartella del jar
deve essere scrivibile: a ogni avvio il server vi estrae `static/` (pannello, favicon, pagine di
reset) e cancella i file statici di versioni precedenti, compreso il vecchio pannello della 0.41.17;
i firmware caricati per l'OTA (`static/ota/`) restano.

```ini
# /etc/systemd/system/blynk.service
[Unit]
Description=Blynk server
After=network-online.target
Wants=network-online.target

[Service]
User=blynk
Group=blynk
WorkingDirectory=/opt/blynk
ExecStart=/usr/lib/jvm/temurin-21-jre-amd64/bin/java -Xmx256m \
    -jar /opt/blynk/server.jar -dataFolder /var/lib/blynk
Restart=on-failure
RestartSec=10
SuccessExitStatus=143
NoNewPrivileges=true
ProtectSystem=strict
ProtectHome=true
PrivateTmp=true
ReadWritePaths=/opt/blynk /var/lib/blynk

[Install]
WantedBy=multi-user.target
```

Con `Restart=on-failure` un avvio fallito (certificato non valido, porta occupata) viene ritentato:
il server ora esce con codice 1 invece di restare acceso senza porte.

`logs.folder` di default è `./logs`, cioè `/opt/blynk/logs`; i CSV esportati vanno nella cartella
temporanea, privata grazie a `PrivateTmp`.

## 7. Cambio e controlli

1. **Prova generale** sulla stessa macchina, prima del cambio: copia della cartella dati, porte
   diverse (per esempio `http.port=18080`, `https.port=19443`, `listen.address=127.0.0.1`), poi
   le prove del passo successivo puntando l'app a quelle porte tramite un tunnel SSH.
2. **Cambio**: fermare il servizio vecchio, avviare il nuovo, guardare il log:
   ```bash
   systemctl stop <servizio vecchio> && systemctl start blynk
   grep -E "openSSL|listening at|ERROR" /opt/blynk/logs/blynk.log
   ```
   Devono comparire `Using native openSSL provider.` e le due righe `listening at` con gli indirizzi
   attesi, nessun `ERROR`.
3. **Prove**:
   - app originale 2.27.34: login, tutti i progetti, un comando a un device, sharing in sola lettura;
   - nuova app: login, progetti, notifiche ntfy se configurate;
   - un ESP8266 in chiaro sulla 8080 e uno in TLS sulla 9443 si collegano e mandano dati;
   - Node-RED (`wss` tramite nginx): i nodi passano a "connected";
   - pannello admin dalla LAN sì, da fuori (rete mobile) no;
   - HTTP API da fuori tramite nginx: `https://iot.gablau.it/<token>/isHardwareConnected`.
4. **Primi giorni**: con `tls.log.handshakes=true` il log scrive versione e suite TLS di ogni
   client (`TLS handshake from ...`): così si sa quali device usano ancora `AES128-SHA`. Poi
   rimetterla a `false`.

### fail2ban (facoltativo)

Il server blocca da solo un indirizzo dopo troppi login sbagliati, per `login.block.minutes`.
fail2ban può bloccarlo più a lungo sul firewall. Le righe di `blynk.log` hanno solo l'ora:

```ini
# /etc/fail2ban/filter.d/blynk.conf
[Definition]
datepattern = ^%%H:%%M:%%S
failregex = WARN\s*- Login blocked for <HOST> for

# /etc/fail2ban/jail.d/blynk.conf
[blynk]
enabled = true
filter = blynk
logpath = /opt/blynk/logs/blynk.log
port = 9443,443
maxretry = 1
bantime = 1d
```

## 8. Tornare indietro

```bash
systemctl stop blynk && systemctl start <servizio vecchio>
```

La 0.41.17 legge i `.user` scritti dal nuovo server, comprese le modifiche fatte nel frattempo
(il formato non è cambiato). Si ritrovano però le notifiche via GCM al posto di ntfy, la
registrazione aperta e gli altri problemi di [SICUREZZA.md](SICUREZZA.md). In caso di dubbi sui
dati, ripartire dal backup del passo 3.
