# Protocol messages

Every message consists of 2 parts.

+ Header :
    + Protocol command (1 byte);
    + MessageId (2 bytes);
    + Body message length (2 bytes);

+ Body : string (could be up to 2^15 bytes).

Blynk transfers binary messages with the following structure:

| Command       | Message Id    | Length/Status   | Body     |
|:-------------:|:-------------:|:---------------:|:--------:|
| 1 byte        | 2 bytes       | 2 bytes         | Variable |

So, message is always "1 byte + 2 bytes + 2 bytes + messageBody.length".

This is the device (hardware) framing. App connections use the same layout with a **4-byte**
Length/Status field: "1 byte + 2 bytes + 4 bytes + messageBody.length". Parts of the body are
separated by `\0`.

### Command field
Unsigned byte.
This is 1 byte field responsible for storing command code from client, like login, ping, etc. Codes:

    RESPONSE = 0;  
    REGISTER = 1;              
    LOGIN = 2;                  
    PING = 6;      
    ACTIVATE_DASHBOARD = 7;
    DEACTIVATE_DASHBOARD = 8;
    REFRESH_TOKEN = 9;
    HARDWARE = 20;
    
    CREATE_DASH = 21;
    UPDATE_DASH = 22;
    DELETE_DASH = 23;
    
    LOAD_PROFILE_GZIPPED = 24;

    CREATE_WIDGET = 33;
    UPDATE_WIDGET = 34;
    DELETE_WIDGET = 35;

    GET_DEVICES = 45;

[Full list](../server/core/src/main/java/cc/blynk/server/core/protocol/enums/Command.java)

Device tokens are read with `GET_DEVICES` (the old `GET_TOKEN` command no longer exists).

### Commands of removed features

This server removed some features of the original one, but the commands stay in the protocol and
still get an answer:

| Command | Answer |
|---|---|
| `REGISTER` while registration is closed (`allow.registration=false`, the default) | `NOT_ALLOWED` |
| `LOGIN` with app name `facebook` | `NOT_ALLOWED` |
| `GET_ENERGY` | always `1000000` (energy is no longer checked or spent) |
| `ADD_ENERGY`, `REDEEM` | `NOT_ALLOWED` |
| `CREATE_APP`, `UPDATE_APP`, `DELETE_APP`, `UPDATE_FACE`, `EMAIL_QR`, `GET_PROJECT_BY_TOKEN`, `ASSIGN_TOKEN` | `NOT_ALLOWED` |
| `ADD_PUSH_TOKEN` | OK (stored, but push goes through ntfy) |
| `GET_SERVER` | this server's host |
| `TWEET`, `SMS` (from devices) | `NOT_ALLOWED` |

Details, and the rules for shared access, assigned projects and share links, are in
[APP-CLIENT.md](APP-CLIENT.md).

### Message Id field
Unsigned short.
Message Id field is a 2 bytes field for defining unique message identifier. It’s used in order to distinguish 
how to manage responses from hardware on mobile client. Message ID field should be generated on client’s side.

### Length field
Unsigned short.
Length field is a 2 bytes field for defining body length. Could be 0 if body is empty.

## Response Codes

    OK = 200;
    QUOTA_LIMIT = 1;
    ILLEGAL_COMMAND = 2;
    USER_NOT_REGISTERED = 3;
    USER_ALREADY_REGISTERED = 4;
    USER_NOT_AUTHENTICATED = 5;
    NOT_ALLOWED = 6;
    DEVICE_NOT_IN_NETWORK = 7;
    NO_ACTIVE_DASHBOARD = 8;
    INVALID_TOKEN = 9;
    ILLEGAL_COMMAND_BODY = 11;

    NOTIFICATION_INVALID_BODY = 13;
    NOTIFICATION_NOT_AUTHORIZED = 14;
    NOTIFICATION_ERROR = 15;

    NO_DATA = 17;
    SERVER_ERROR = 19;
    ENERGY_LIMIT = 21;
    FACEBOOK_USER_LOGIN_WITH_PASS = 22;

Client sends commands to the server and gets response for every command sent.
For commands (register, login, updateDash, hardware) that doesn't request any data back - 'response' (command field 0x00) message is returned.
For commands (loadProfile, getDevices) that request data back - message will be returned with same command code. In case you sent 'loadProfile' you will receive 'loadProfile' command back with filled body.

[Here is the class with all of the codes](../server/core/src/main/java/cc/blynk/server/core/protocol/enums/Response.java).
Response message structure (the response code takes 4 bytes on app connections):

| Command       | Message Id    | Response code   |
|:-------------:|:-------------:|:---------------:|
| 1 byte        | 2 bytes       | 2 bytes         |


## Widget types

Values of the `type` field of a widget:

    //controls
    BUTTON, STYLED_BUTTON, LINK_BUTTON, SWITCH, SEGMENTED_CONTROL,
    SLIDER, VERTICAL_SLIDER, STEP, VERTICAL_STEP, RGB, TWO_AXIS_JOYSTICK,
    TIMER, TEXT_INPUT, NUMBER_INPUT, TIME_INPUT, TERMINAL, QR,

    //displays
    LED, DIGIT4_DISPLAY, LABELED_VALUE_DISPLAY, GAUGE, LCD,
    LEVEL_DISPLAY, VERTICAL_LEVEL_DISPLAY, ENHANCED_GRAPH, VIDEO,
    TABLE, IMAGE, MAP, TEXT,

    //sensors
    GPS_TRIGGER, GPS_STREAMING, LIGHT, PROXIMITY, TEMPERATURE,
    ACCELEROMETER, GRAVITY, BAROMETER, HUMIDITY,

    //notifications
    NOTIFICATION, EMAIL,
    TWITTER, SMS,    //kept in projects, but they do nothing on this server

    //other
    RTC, BRIDGE, BLUETOOTH, BLUETOOTH_SERIAL, EVENTOR, WEBHOOK, REPORT,
    PLAYER, DEVICE_SELECTOR, DEVICE_TILES,

    //UI
    MENU, TABS

[List is here](../server/core/src/main/java/cc/blynk/server/core/model/widgets/Widget.java)
(the `@JsonSubTypes` annotation).

## JSON structure

    {
        "dashBoards" :
            [
                {
                 "id":1,
                 "name":"My Dashboard",
                 "isActive" : true,
                 "isShared" : true,
                 "widgets"  : [
                    {"id":1, "x":1, "y":1, "label":"Some Text", "type":"BUTTON",         "pinType":"DIGITAL", "pin":1, "value":"1"},
                    {"id":2, "x":1, "y":1, "label":"Some Text", "type":"SLIDER",  "pinType":"DIGITAL", "pin":2, "value":"1", "state":"ON"},
                    {"id":3, "x":1, "y":1, "label":"Some Text", "type":"SLIDER",  "pinType":"ANALOG", "pin":3, "value":"0", "state":"OFF"},
                    {"id":4, "x":1, "y":1, "label":"Some Text", "type":"SLIDER",         "pinType":"VIRTUAL", "pin":4, "value":"244" },
                    {"id":5, "x":1, "y":1, "label":"Some Text", "type":"TIMER",          "pinType":"DIGITAL", "pin":5, "value":"1", "startTime":0},
                    {"id":6, "x":1, "y":1, "label":"Some Text", "type":"LED",            "pinType":"ANALOG", "pin":6, "frequency" : 100},
                    {"id":7, "x":1, "y":1, "label":"Some Text", "type":"DIGIT4_DISPLAY", "pinType":"ANALOG", "pin":7, "frequency" : 1000},
                    {"id":9, "x":1, "y":1, "type":"NOTIFICATION", "notifyWhenOffline":true, "androidTokens":{"uid":"token"}},
                    {"id":10, "x":1, "y":1, "token":"token", "secret":"secret", "type":"TWITTER"},
                    {"id":11, "x":1, "y":1, "type":"RTC", "pinType":"VIRTUAL", "pin":9},
                    {"id":12, "x":0, "y":0, "color":-1, "width":8, "height":2,
                        "type":"LCD",
                        "pins": [
                                    {
                                        "pin":0,
                                        "pwmMode":false,
                                        "rangeMappingOn":false,
                                        "pinType":"VIRTUAL",
                                        "value":"89.888037459418",
                                        "min":-100,
                                        "max":100
                                    },
                                    {   "pin":1,
                                        "pwmMode":false,
                                        "rangeMappingOn":false,
                                        "pinType":"VIRTUAL",
                                        "value":"-58.74774244674501",
                                        "min":-100,
                                        "max":100
                                    }
                                ],
                        "advancedMode":false,
                        "textFormatLine1":"pin1 : /pin0/",
                        "textFormatLine2":"pin2 : /pin1/",
                        "textLight":false,
                        "frequency":1000
                    }
                 ],
                 "devices" : [
                    {"id":0, "name":"My Device", "boardType":"Arduino UNO", "connectionType":"WI_FI"}
                 ]
                }
            ]
    }

`androidTokens` (push tokens sent by the app) and the Twitter widget fields are still read and
written, but not used: push notifications go through ntfy. An unknown `boardType` is stored as
`Generic Board`.

## Hardware command description

The body of `HARDWARE` and `BRIDGE` is a list of `\0`-separated strings: an operation and its
arguments, for example `vw\0` `1\0` `1234` (shown below with spaces instead of `\0`):

    dw 9 1        digital write
    dr 9          digital read (the device answers dw 9 <val>)
    aw 14 123     analog write
    ar 14         analog read (the device answers aw 14 <val>)
    vw 9 1234     virtual write (more values may follow)
    vr 9          virtual read (the device answers vw 9 <values>)

From the app, the body of `HARDWARE` starts with the target `<project id>-<target id>` (a device,
tag or device selector id; `<project id>` alone means device 0), for example `1-0 vw 9 1234`.

## Command workflow

For better understanding of how commands should be processed, please have a look in integration test 
it is easy understand what is going on there. You may start from [this](../integration-tests/src/test/java/cc/blynk/integration/tcp/MainWorkflowTest.java) test.
