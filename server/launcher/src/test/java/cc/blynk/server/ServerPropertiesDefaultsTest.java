package cc.blynk.server;

import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The server.properties of the jar is the documentation of the configuration: every key the server
 * reads is there, active or commented out, and the defaults that matter for security stay as the
 * docs describe them.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class ServerPropertiesDefaultsTest {

    //sources of all the server modules, from server/launcher
    private static final Path SERVER = Paths.get("..");
    private static final Path SERVER_PROPERTIES = SERVER.resolve("core/src/main/resources/server.properties");
    private static final Path DB_PROPERTIES = SERVER.resolve("core/src/main/resources/db.properties");

    //getProperty("key", getIntProperty("key", getCommaSeparatedValueAsArray("key"...
    private static final Pattern READ_KEY = Pattern.compile(
            "(?:get\\w*Property|getCommaSeparatedValueAsArray)\\(\\s*\"([a-z0-9._]+)\"");

    //read from mail.properties (documented in the README), or properties of the JVM
    private static final Set<String> OTHER_FILES = Set.of("java.io.tmpdir", "user.dir");

    @Test
    public void everyKeyReadByTheServerIsListed() throws IOException {
        String listed = Files.readString(SERVER_PROPERTIES);
        Properties db = load(DB_PROPERTIES);
        Set<String> missing = new TreeSet<>();
        for (String key : keysReadByTheSources()) {
            boolean inServerProperties = Pattern.compile("(?m)^#?\\s*" + Pattern.quote(key) + "\\s*=")
                    .matcher(listed).find();
            if (!inServerProperties && !db.containsKey(key) && !key.startsWith("mail.")
                    && !OTHER_FILES.contains(key)) {
                missing.add(key);
            }
        }
        assertTrue("keys read by the server but not in server.properties: " + missing, missing.isEmpty());
    }

    private static Set<String> keysReadByTheSources() throws IOException {
        Set<String> keys = new TreeSet<>();
        try (Stream<Path> files = Files.walk(SERVER)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                String path = file.toString().replace('\\', '/');
                if (!path.endsWith(".java") || !path.contains("/src/main/java/")) {
                    continue;
                }
                Matcher read = READ_KEY.matcher(Files.readString(file));
                while (read.find()) {
                    keys.add(read.group(1));
                }
            }
        }
        //the scan must see the sources, or the test would pass on nothing
        assertTrue(keys.toString(), keys.contains("login.attempts.max") && keys.size() > 50);
        return keys;
    }

    @Test
    public void securityDefaults() throws IOException {
        Properties defaults = load(SERVER_PROPERTIES);
        Map<String, String> expected = Map.ofEntries(
                //the admin panel only from loopback and private networks
                Map.entry("allowed.administrator.ips", "127.0.0.1,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16"),
                //no proxy trusted besides loopback: X-Real-IP of other clients is ignored
                Map.entry("trusted.proxies", ""),
                //webhooks never reach the local network unless allowed
                Map.entry("webhooks.allowed.hosts", ""),
                Map.entry("login.attempts.max", "5"),
                Map.entry("login.block.minutes", "10"),
                Map.entry("admin.session.hours", "12"),
                //a random admin password is generated when empty
                Map.entry("admin.pass", ""),
                Map.entry("enable.db", "false"),
                Map.entry("allow.reading.widget.without.active.app", "false"),
                Map.entry("https.port", "9443"),
                Map.entry("http.port", "8080")
        );
        for (Map.Entry<String, String> entry : expected.entrySet()) {
            assertEquals(entry.getKey(), entry.getValue(), defaults.getProperty(entry.getKey()));
        }
    }

    private static Properties load(Path file) throws IOException {
        Properties props = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            props.load(in);
        }
        return props;
    }

}
