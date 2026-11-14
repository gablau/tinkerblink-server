# StartBlynkServer.cmd

This batch file allows you to run local server in simpler way. Placing it alongside the server file allows you to:

- Display Server IP address
- Display application and hardware ports (the defaults, 9443 and 8080)
- Running the server without the burden of writing the full path of it
- The script is now able to detect the latest version on your local server folder and run it

Before using it:

- install Java 21 and make sure `java` in the `PATH` is that version (`java -version`);
- edit the last `java -jar` line and replace `/path` with your data folder, for instance
  `-dataFolder C:\blynk\data`. With `/path` left in place the server falls back to a temporary
  folder and the data may be lost.
