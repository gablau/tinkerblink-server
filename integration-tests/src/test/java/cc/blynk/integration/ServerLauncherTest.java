package cc.blynk.integration;

import cc.blynk.server.launcher.ServerLauncher;
import cc.blynk.utils.SHA256Util;
import cc.blynk.utils.properties.ServerProperties;
import io.netty.handler.ssl.util.SelfSignedCertificate;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import javax.net.ssl.SSLSocket;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.cert.X509Certificate;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The server started as systemd or Docker start it, in a JVM of its own: it exits with code 1 when it
 * cannot start, and on the first start creates the admin user, printing the password only when it
 * generated it. The certificate is the one of server.ssl.cert, or the one the removed Let's Encrypt client
 * left in the working folder.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class ServerLauncherTest {

    //ports of their own: the other tests of the JVM use the usual ones
    private static final int OWN_PORT_SHIFT = 70;
    private static final long START_TIMEOUT_SECONDS = 60;

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private int httpsPort;
    private int httpPort;
    private Process server;
    private final StringBuffer output = new StringBuffer();

    @Before
    public void ports() {
        ServerProperties test = TestUtil.testProperties();
        httpsPort = test.getHttpsPort() + OWN_PORT_SHIFT;
        httpPort = test.getHttpPort() + OWN_PORT_SHIFT;
    }

    @After
    public void stop() throws Exception {
        if (server != null && server.isAlive()) {
            server.descendants().forEach(ProcessHandle::destroyForcibly);
            server.destroyForcibly().waitFor(10, TimeUnit.SECONDS);
        }
    }

    //the defaults of the server jar, as on a real server, with the ports and folders of this test. Read
    //after the server.properties of the tests (first in the class path), they replace all its values:
    //no database (the one of the tests points to localhost:5432), and a self-signed certificate
    private Path config(String... lines) throws Exception {
        Path file = folder.getRoot().toPath().resolve("server.properties");
        String logs = folder.newFolder("logs").getAbsolutePath().replace('\\', '/');
        String test = "https.port=" + httpsPort + "\nhttp.port=" + httpPort + "\nlogs.folder=" + logs
                + "\nenable.db=false\nreporting.enable.db=false\nserver.ssl.cert=\nserver.ssl.key=\n";
        Files.writeString(file, TestUtil.serverJarProperties() + "\n" + test + String.join("\n", lines) + "\n");
        return file;
    }

    private void launch(Path config) throws Exception {
        launch(config, new File("."));
    }

    //workDir: the working folder of the server process
    private void launch(Path config, File workDir) throws Exception {
        String data = folder.newFolder("data").getAbsolutePath();
        String java = Paths.get(System.getProperty("java.home"), "bin", "java").toString();
        server = new ProcessBuilder(List.of(java, "-Xms32m", "-Xmx256m",
                "-cp", System.getProperty("java.class.path"), ServerLauncher.class.getName(),
                "-dataFolder", data, "-serverConfig", config.toString()))
                .directory(workDir)
                .redirectErrorStream(true)
                .start();
        Thread reader = new Thread(() -> {
            try (BufferedReader in = new BufferedReader(
                    new InputStreamReader(server.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = in.readLine()) != null) {
                    output.append(line).append('\n');
                }
            } catch (Exception e) {
                //the process was stopped
            }
        });
        reader.setDaemon(true);
        reader.start();
    }

    private void waitForOutput(String text) throws Exception {
        long end = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(START_TIMEOUT_SECONDS);
        while (!output.toString().contains(text) && System.currentTimeMillis() < end) {
            if (!server.isAlive() && !output.toString().contains(text)) {
                Thread.sleep(200);
                break;
            }
            Thread.sleep(100);
        }
        assertTrue("'" + text + "' not printed:\n" + output, output.toString().contains(text));
    }

    @Test
    public void busyPortStopsTheServerWithExitCode1() throws Exception {
        try (ServerSocket busy = new ServerSocket()) {
            busy.bind(new InetSocketAddress(httpPort));
            launch(config());
            assertTrue("the server did not exit:\n" + output, server.waitFor(START_TIMEOUT_SECONDS, TimeUnit.SECONDS));
            assertEquals(output.toString(), 1, server.exitValue());
            waitForOutput("Server ports are busy.");
        }
    }

    @Test
    public void firstStartCreatesTheAdminWithThePasswordOfTheConfig() throws Exception {
        launch(config("admin.email=first-admin@example.com", "admin.pass=configured-pass-123"));
        waitForOutput("successfully started.");
        waitForOutput("Your Admin password is the one in admin.pass.");
        assertTrue(output.toString().contains("Your Admin login email is first-admin@example.com"));
        assertFalse(output.toString().contains("configured-pass-123"));
        assertTrue(adminLogin("first-admin@example.com", "configured-pass-123"));
        assertFalse(adminLogin("first-admin@example.com", "wrong-pass-123"));
    }

    @Test
    public void firstStartWithoutPasswordPrintsTheGeneratedOne() throws Exception {
        launch(config("admin.email=generated-admin@example.com"));
        waitForOutput("successfully started.");
        waitForOutput("Your Admin password is ");
        Matcher printed = Pattern.compile("Your Admin password is (\\S+)\\n").matcher(output);
        assertTrue(output.toString(), printed.find());
        assertEquals(24, printed.group(1).length());
        assertTrue(adminLogin("generated-admin@example.com", printed.group(1)));
    }

    //fullchain.crt and privkey.pem left in the working folder by the Let's Encrypt client of 0.41.17 are
    //still used, before server.ssl.cert, with a warning that they are no longer renewed
    @Test
    public void certificateOfTheOldLetsEncryptClientIsUsed() throws Exception {
        File workDir = folder.newFolder("work");
        SelfSignedCertificate letsEncrypt = new SelfSignedCertificate("letsencrypt.example.com");
        Files.copy(letsEncrypt.certificate().toPath(), workDir.toPath().resolve("fullchain.crt"));
        Files.copy(letsEncrypt.privateKey().toPath(), workDir.toPath().resolve("privkey.pem"));
        SelfSignedCertificate configured = new SelfSignedCertificate("configured.example.com");
        String cert = configured.certificate().getAbsolutePath().replace('\\', '/');
        String key = configured.privateKey().getAbsolutePath().replace('\\', '/');

        launch(config("server.ssl.cert=" + cert, "server.ssl.key=" + key), workDir);
        waitForOutput("successfully started.");
        assertTrue(output.toString(), output.toString().contains("generated by the old Let's Encrypt client"));
        assertEquals("CN=letsencrypt.example.com", presentedCertificate().getSubjectX500Principal().getName());
    }

    @Test
    public void configuredCertificateIsUsed() throws Exception {
        SelfSignedCertificate configured = new SelfSignedCertificate("configured.example.com");
        String cert = configured.certificate().getAbsolutePath().replace('\\', '/');
        String key = configured.privateKey().getAbsolutePath().replace('\\', '/');

        launch(config("server.ssl.cert=" + cert, "server.ssl.key=" + key), folder.newFolder("work"));
        waitForOutput("successfully started.");
        assertFalse(output.toString().contains("Let's Encrypt"));
        assertEquals("CN=configured.example.com", presentedCertificate().getSubjectX500Principal().getName());
    }

    private X509Certificate presentedCertificate() throws Exception {
        try (SSLSocket socket = (SSLSocket) TestUtil.initUnsecuredSSLContext().getSocketFactory()
                .createSocket("localhost", httpsPort)) {
            socket.startHandshake();
            return (X509Certificate) socket.getSession().getPeerCertificates()[0];
        }
    }

    //true when the admin panel gives a session to this email and password
    private boolean adminLogin(String email, String password) throws Exception {
        HttpPost post = new HttpPost(String.format("https://localhost:%s/admin/login", httpsPort));
        post.setEntity(new UrlEncodedFormEntity(List.<NameValuePair>of(
                new BasicNameValuePair("email", email),
                new BasicNameValuePair("password", SHA256Util.makeHash(password, email)))));
        try (CloseableHttpClient browser = HttpClients.custom()
                .setSSLSocketFactory(new SSLConnectionSocketFactory(TestUtil.initUnsecuredSSLContext(),
                        new MyHostVerifier()))
                .build();
             CloseableHttpResponse response = browser.execute(post)) {
            return response.getFirstHeader("set-cookie") != null;
        }
    }

}
