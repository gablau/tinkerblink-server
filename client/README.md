# Command line client

A small client used by the integration tests and, interactively, to emulate a device. It is
built with the server (`mvn package`) as `client/target/client-0.51.0.jar` and needs Java 21.

## Hardware Client (emulates Hardware)

+ Get the Auth Token of a device: from the app, or from the admin panel (a user's projects and
  devices, where tokens are shown on request).

+ Start the client and log in with the token

    	java -jar client-0.51.0.jar -mode hardware -host localhost -port 8080
    	login 33bcbe756b994a6768494d55d1543c74
   

The connection is closed after `hard.socket.idle.timeout` seconds without traffic (10 by default),
so log in quickly and send `ping` to keep it open.

You can run as many clients as you want. Devices with the same Auth Token are grouped into one
Session together with the apps of the same user, and receive each other's messages.
All client's commands are human-friendly, so you don't have to remember the codes.

## App mode

`-mode app` connects to the TLS port (9443 by default) with the app protocol and checks the
certificate of the server (trusted chain and host name): add `-insecure` for a test server with a
self-signed certificate. Log in with the plain password: the client sends its hash, as the app does.

    	java -jar client-0.51.0.jar -mode app -host localhost -port 9443
    	login user@example.com mypassword Android 2.27.34 Blynk
    	loadprofilegzipped

Server answers are printed as they arrive (`responseCode=OK`, `USER_NOT_AUTHENTICATED`…).
`register email password Blynk` gets `NOT_ALLOWED`: accounts are created from the admin panel.
The integration tests use `TestAppClient` in `integration-tests`.

## Hardware Commands

List of hardware commands:

+ Digital write:

    	hardware dw 9 1
    	hardware dw 9 0


+ Digital read:

    	hardware dr 9
    	You should receive response: dw 9 <val>


+ Analog write:

    	hardware aw 14 123


+ Analog read:

    	hardware ar 14
        You should receive response: aw 14 <val>


+ Virtual write:

    	hardware vw 9 1234
        hardware vw 9 string
        hardware vw 9 item1 item2 item3
        hardware vw 9 key1 val1 key2 val2

 
+ Virtual read:

    	hardware vr 9
    	You should receive response: vw 9 <values>
