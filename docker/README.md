# Blynk server con Docker

L'immagine si costruisce dai sorgenti del repository (Maven 3.9 + JDK 21) e gira sul JRE 21 come
utente non root. Due varianti:

| Variante | Comando | Dove stanno i dati |
|---|---|---|
| Senza database | `docker compose up -d --build` | file `.user` nel volume `blynk-data` |
| Con PostgreSQL | `docker compose -f docker-compose.yml -f docker-compose.db.yml up -d --build` | file `.user` **e** database (utenti, statistiche, storico) |

I comandi vanno lanciati dalla radice del repository.

## Porte

| Porta | Uso |
|---|---|
| 8080 | Device (protocollo hardware in chiaro), HTTP API, WebSocket. **Solo LAN**: non esporla su Internet (vedi `docs/SICUREZZA.md`, S7) |
| 9443 | App (TLS), HTTPS, WebSocket `/dashws`, pannello admin `/admin` |

Si cambiano le porte pubblicate con `BLYNK_HTTP_PORT` e `BLYNK_HTTPS_PORT` nel file `.env`.

Il token dei device viaggia in chiaro sulla 8080: metti in `.env` `BLYNK_HTTP_BIND` con l'indirizzo
LAN dell'host (per esempio `BLYNK_HTTP_BIND=192.168.1.20`), o `127.0.0.1` se la usa solo nginx, e
non inoltrarla dal router. Senza Docker si fa lo stesso con `http.listen.address` in
`server.properties` (separata da `listen.address`, che resta per la 9443).

## Primo avvio

Senza un super admin nei dati, il server ne crea uno con password casuale e la stampa una sola volta:

```bash
docker compose logs blynk | grep -A2 "Admin url"
```

## Configurazione

Il container parte da `server.properties` di default, poi applica
`docker/config/server.properties` (log in `/logs`, pannello admin solo da reti private) e infine i
tuoi file in `config/override.d/` (in ordine di nome, l'ultimo valore vince).

1. Crea `docker/override.d/50-local.properties`, per esempio:
   ```properties
   server.host=iot.example.com
   reset.password.url=https://iot.example.com
   ntfy.url=https://ntfy.example.com
   ntfy.token=tk_xxxxxxxx
   #certificati montati in /opt/blynk/certs
   server.ssl.cert=/opt/blynk/certs/fullchain.pem
   server.ssl.key=/opt/blynk/certs/privkey.pem
   server.ssl.key.pass=
   ```
2. Togli il commento alle righe `./docker/override.d` (ed eventualmente `./docker/certs`) in
   `docker-compose.yml`.
3. `docker compose up -d` per applicare.

Il server parte con la registrazione chiusa (`allow.registration=false`): per creare il tuo account
dall'app su un server nuovo metti `allow.registration=true` in un file di `override.d`, registrati,
poi toglilo. Il pannello admin risponde solo da loopback e reti private.

Se davanti al container c'è nginx (per la 443 e `/dashws`), aggiungi
`trusted.proxies=172.16.0.0/12` (la rete Docker da cui arriva nginx) e fai mandare a nginx
`proxy_set_header X-Real-IP $remote_addr;`: così il limite ai login sbagliati e i log vedono
l'indirizzo vero del client. Non inoltrare `/admin`.

Gli ESP8266 che si collegano in TLS alla 9443 usano suite vecchie (`AES128-SHA`), disponibili solo
con l'OpenSSL incluso nel jar per i sistemi a 64 bit (x86_64 o ARM 64): l'immagine non va eseguita
su un sistema a 32 bit (vedi `docs/SICUREZZA.md`, S6).

Senza certificati il server usa un certificato autofirmato: l'app originale lo accetta, la nuova
app e i browser no (usa nginx con Let's Encrypt davanti alla 9443, o monta i certificati).

`docker/override.d/`, `docker/certs/` e `.env` sono esclusi da git e dall'immagine.

## Variante con PostgreSQL

Crea un file `.env` nella radice del repository:

```properties
POSTGRES_PASSWORD=una-password-lunga
BLYNK_DB_USER=blynk
BLYNK_DB_PASSWORD=un-altra-password-lunga
```

Al primo avvio `docker/postgres/init-blynk.sh` crea i database `blynk` e `blynk_reporting` dagli
stessi script SQL del repository (`server/core/src/main/resources/*.sql`), con l'utente
`BLYNK_DB_USER` al posto dell'utente `test` scritto negli script. Il server riceve
`BLYNK_DB_HOST=postgres`, genera il suo `db.properties` (permessi 600) e attiva `enable.db` e
`reporting.enable.db`.

Gli script girano solo con il volume vuoto: per ricrearli da zero `docker compose ... down -v`
(**cancella tutti i dati del database**).

## Dati esistenti

Per usare i `.user` del server attuale, copiali nel volume prima del primo avvio:

```bash
docker compose create blynk
docker compose cp /percorso/dei/file/. blynk:/data/
docker compose up -d
```

oppure sostituisci il volume `blynk-data` con una cartella montata (`./data:/data`).

## Variabili

| Variabile | Default | Uso |
|---|---|---|
| `BLYNK_HTTP_PORT`, `BLYNK_HTTPS_PORT` | 8080, 9443 | porte pubblicate |
| `BLYNK_HTTP_BIND` | `0.0.0.0` | indirizzo dell'host su cui pubblicare la 8080 |
| `BLYNK_JAVA_OPTS` | `-Xmx256m` | opzioni della JVM |
| `TZ` | `Europe/Rome` | fuso orario (log, report, timer) |
| `POSTGRES_PASSWORD` | — (obbligatoria) | superutente PostgreSQL |
| `BLYNK_DB_USER`, `BLYNK_DB_PASSWORD` | `blynk`, — (obbligatoria) | utente del server nel database |
