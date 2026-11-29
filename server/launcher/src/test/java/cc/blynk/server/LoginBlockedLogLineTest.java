package cc.blynk.server;

import cc.blynk.server.core.LoginAttemptLimiter;
import cc.blynk.utils.properties.ServerProperties;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.WriterAppender;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.junit.Test;
import org.w3c.dom.Document;

import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.xpath.XPathFactory;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * The fail2ban filter of docs/DEPLOY.md must match the line the server writes in server.log when it
 * blocks an address: the message of LoginAttemptLimiter with the layout of the production log4j2.xml.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class LoginBlockedLogLineTest {

    private static final Path LOG4J2 = Paths.get("src/main/resources/log4j2.xml");
    private static final Path DEPLOY = Paths.get("../../docs/DEPLOY.md");

    @Test
    public void fail2banFilterOfTheDocsMatchesTheLogLine() throws Exception {
        for (String address : List.of("203.0.113.7", "2001:db8:1:2::5")) {
            String line = blockedLine(address);
            //fail2ban takes the time with datepattern, then looks for failregex in the rest of the line
            Matcher time = datePattern().matcher(line);
            assertTrue(line, time.lookingAt());
            Matcher match = failRegex().matcher(line.substring(time.end()));
            assertTrue(line, match.find());
            assertEquals(address, match.group("host"));
        }
    }

    //the line written in server.log when an address is blocked
    private static String blockedLine(String address) throws Exception {
        PatternLayout layout = PatternLayout.newBuilder().withPattern(serverLogPattern()).build();
        StringWriter out = new StringWriter();
        WriterAppender appender = WriterAppender.newBuilder().setName("fail2ban-test").setLayout(layout)
                .setTarget(out).build();
        appender.start();

        LoggerContext context = (LoggerContext) LogManager.getContext(false);
        Configuration config = context.getConfiguration();
        String loggerName = LoginAttemptLimiter.class.getName();
        LoggerConfig loggerConfig = new LoggerConfig(loggerName, Level.WARN, false);
        loggerConfig.addAppender(appender, Level.WARN, null);
        config.addLogger(loggerName, loggerConfig);
        context.updateLoggers();
        try {
            ServerProperties props = new ServerProperties(Map.of("login.attempts.max", "2"));
            LoginAttemptLimiter limiter = new LoginAttemptLimiter(props);
            limiter.failed(address, "app login");
            limiter.failed(address, "app login");
        } finally {
            config.removeLogger(loggerName);
            context.updateLoggers();
            appender.stop();
        }
        String line = out.toString().trim();
        assertTrue("no line logged", line.contains("Login blocked"));
        return line;
    }

    //pattern of the userLog appender (server.log) in the log4j2.xml of the jar
    private static String serverLogPattern() throws Exception {
        Document xml = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(LOG4J2.toFile());
        String pattern = XPathFactory.newInstance().newXPath()
                .evaluate("//RollingFile[@name='userLog']/PatternLayout/pattern", xml).trim();
        assertTrue("no pattern for server.log", !pattern.isEmpty());
        return pattern;
    }

    //^%%H:%%M:%%S of the filter, as a Java regex
    private static Pattern datePattern() throws Exception {
        String value = filterValue("datepattern");
        assertEquals("^%%H:%%M:%%S", value);
        return Pattern.compile("\\d{2}:\\d{2}:\\d{2}");
    }

    //failregex of the filter with <HOST> as a named group
    private static Pattern failRegex() throws Exception {
        return Pattern.compile(filterValue("failregex").replace("<HOST>", "(?<host>\\S+)"));
    }

    private static String filterValue(String key) throws Exception {
        for (String line : Files.readAllLines(DEPLOY)) {
            if (line.startsWith(key + " = ")) {
                return line.substring(key.length() + 3).trim();
            }
        }
        throw new AssertionError(key + " not found in " + DEPLOY);
    }

    @Test
    public void filesFound() {
        assertTrue(LOG4J2.toAbsolutePath().toString(), Files.exists(LOG4J2));
        assertTrue(DEPLOY.toAbsolutePath().toString(), Files.exists(DEPLOY));
    }

}
