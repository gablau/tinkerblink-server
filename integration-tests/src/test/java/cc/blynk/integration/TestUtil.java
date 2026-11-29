package cc.blynk.integration;

import cc.blynk.integration.model.SimpleClientHandler;
import cc.blynk.integration.model.tcp.ClientPair;
import cc.blynk.integration.model.tcp.TestAppClient;
import cc.blynk.integration.model.tcp.TestHardClient;
import cc.blynk.server.Holder;
import cc.blynk.server.core.BlockingIOProcessor;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.DataStream;
import cc.blynk.server.core.model.Profile;
import cc.blynk.server.core.model.device.Device;
import cc.blynk.server.core.model.device.Tag;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.server.core.model.widgets.MobileSyncWidget;
import cc.blynk.server.core.model.widgets.MultiPinWidget;
import cc.blynk.server.core.model.widgets.OnePinWidget;
import cc.blynk.server.core.model.widgets.Widget;
import cc.blynk.server.core.protocol.model.messages.MessageBase;
import cc.blynk.server.core.protocol.model.messages.ResponseMessage;
import cc.blynk.server.core.protocol.model.messages.StringMessage;
import cc.blynk.server.core.protocol.model.messages.appllication.GetServerMessage;
import cc.blynk.server.core.protocol.model.messages.common.HardwareMessage;
import cc.blynk.server.notifications.mail.MailWrapper;
import cc.blynk.server.notifications.push.NtfyWrapper;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.FileUtils;
import cc.blynk.utils.SHA256Util;
import cc.blynk.utils.StringUtils;
import cc.blynk.utils.properties.ServerProperties;
import com.fasterxml.jackson.databind.ObjectReader;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.util.EntityUtils;
import org.mockito.ArgumentCaptor;

import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.attribute.FileAttribute;
import java.security.KeyManagementException;
import java.security.NoSuchAlgorithmException;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static cc.blynk.server.core.protocol.enums.Command.APP_SYNC;
import static cc.blynk.server.core.protocol.enums.Command.BLYNK_INTERNAL;
import static cc.blynk.server.core.protocol.enums.Command.BRIDGE;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_DEVICE;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_TAG;
import static cc.blynk.server.core.protocol.enums.Command.DEVICE_OFFLINE;
import static cc.blynk.server.core.protocol.enums.Command.GET_PROJECT_BY_CLONE_CODE;
import static cc.blynk.server.core.protocol.enums.Command.GET_PROJECT_BY_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.GET_PROVISION_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.HARDWARE_CONNECTED;
import static cc.blynk.server.core.protocol.enums.Command.LOAD_PROFILE_GZIPPED;
import static cc.blynk.server.core.protocol.enums.Command.OUTDATED_APP_NOTIFICATION;
import static cc.blynk.server.core.protocol.enums.Command.SET_WIDGET_PROPERTY;
import static cc.blynk.server.core.protocol.enums.Response.ILLEGAL_COMMAND;
import static cc.blynk.server.core.protocol.enums.Response.ILLEGAL_COMMAND_BODY;
import static cc.blynk.server.core.protocol.enums.Response.INVALID_TOKEN;
import static cc.blynk.server.core.protocol.enums.Response.NOT_ALLOWED;
import static cc.blynk.server.core.protocol.enums.Response.OK;
import static cc.blynk.server.core.protocol.enums.Response.SERVER_ERROR;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Modified by Gabriele Lauricella, 2026.
 */
public final class TestUtil {

    private static final int PORT_OFFSET_PER_FORK = 100;
    private static final String[] TEST_PORTS = {"https.port", "http.port"};
    private static final ObjectReader profileReader = JsonParser.init().readerFor(Profile.class);

    private TestUtil() {
    }

    public static String getBody(SimpleClientHandler responseMock) throws Exception {
        return getBody(responseMock, 1);
    }

    public static String getBody(SimpleClientHandler responseMock, int expectedMessageOrder) throws Exception {
        ArgumentCaptor<MessageBase> objectArgumentCaptor = ArgumentCaptor.forClass(MessageBase.class);
        verify(responseMock, timeout(1000).times(expectedMessageOrder)).channelRead(any(), objectArgumentCaptor.capture());
        List<MessageBase> arguments = objectArgumentCaptor.getAllValues();
        MessageBase messageBase = arguments.get(expectedMessageOrder - 1);
        if (messageBase instanceof StringMessage) {
            return ((StringMessage) messageBase).body;
        } else if (messageBase.command == LOAD_PROFILE_GZIPPED
                || messageBase.command == GET_PROJECT_BY_TOKEN
                || messageBase.command == GET_PROVISION_TOKEN
                || messageBase.command == GET_PROJECT_BY_CLONE_CODE) {
            return new String(BaseTest.decompress(messageBase.getBytes()));
        }

        throw new RuntimeException("Unexpected message");
    }

    public static Profile parseProfile(InputStream reader) throws Exception {
        return profileReader.readValue(reader);
    }

    public static Profile parseProfile(String reader) throws Exception {
        return profileReader.readValue(reader);
    }


    public static String readTestUserProfile(String fileName) throws Exception{
        InputStream is = TestUtil.class.getResourceAsStream("/json_test/" + fileName);
        Profile profile = parseProfile(is);
        return profile.toString();
    }

    public static String readTestUserProfile() throws Exception {
        return readTestUserProfile("user_profile_json.txt");
    }

    public static void saveProfile(TestAppClient appClient, DashBoard... dashBoards) {
        for (DashBoard dash : dashBoards) {
            appClient.createDash(dash);
        }
    }

    public static String b(String body) {
        return body.replaceAll(" ", StringUtils.BODY_SEPARATOR_STRING);
    }

    public static ResponseMessage illegalCommand(int msgId) {
        return new ResponseMessage(msgId, ILLEGAL_COMMAND);
    }

    public static ResponseMessage illegalCommandBody(int msgId) {
        return new ResponseMessage(msgId, ILLEGAL_COMMAND_BODY);
    }

    public static ResponseMessage ok(int msgId) {
        return new ResponseMessage(msgId, OK);
    }

    public static StringMessage bridge(int msgId, String body) {
        return new StringMessage(msgId, BRIDGE, b(body));
    }

    public static StringMessage internal(int msgId, String body) {
        return new StringMessage(msgId, BLYNK_INTERNAL, b(body));
    }

    public static StringMessage hardwareConnected(int msgId, String body) {
        return new StringMessage(msgId, HARDWARE_CONNECTED, body);
    }

    public static GetServerMessage getServer(int msgId, String body) {
        return new GetServerMessage(msgId, body);
    }

    public static StringMessage deviceOffline(int msgId, String body) {
        return new StringMessage(msgId, DEVICE_OFFLINE, body);
    }

    public static StringMessage createTag(int msgId, Tag tag) {
        return createTag(msgId, tag.toString());
    }

    public static StringMessage createTag(int msgId, String body) {
        return new StringMessage(msgId, CREATE_TAG, body);
    }

    public static StringMessage appIsOutdated(int msgId, String body) {
        return new StringMessage(msgId, OUTDATED_APP_NOTIFICATION, body);
    }

    public static StringMessage appSync(int msgId, String body) {
        return new StringMessage(msgId, APP_SYNC, b(body));
    }

    public static StringMessage hardware(int msgId, String body) {
        return new HardwareMessage(msgId, b(body));
    }

    public static StringMessage appSync(String body) {
        return appSync(MobileSyncWidget.SYNC_DEFAULT_MESSAGE_ID, body);
    }

    public static StringMessage setProperty(int msgId, String body) {
        return new StringMessage(msgId, SET_WIDGET_PROPERTY, b(body));
    }

    public static StringMessage createDevice(int msgId, String body) {
        return new StringMessage(msgId, CREATE_DEVICE, body);
    }

    public static StringMessage createDevice(int msgId, Device device) {
        return createDevice(msgId, device.toString());
    }

    public static ResponseMessage serverError(int msgId) {
        return new ResponseMessage(msgId, SERVER_ERROR);
    }

    public static ResponseMessage notAllowed(int msgId) {
        return new ResponseMessage(msgId, NOT_ALLOWED);
    }

    public static ResponseMessage invalidToken(int msgId) {
        return new ResponseMessage(msgId, INVALID_TOKEN);
    }

    public static ClientPair initAppAndHardPair(Holder holder, String host, int appPort, int hardPort,
                                                String user, String pass,
                                                String jsonProfile,
                                                ServerProperties properties, int energy) throws Exception {

        TestAppClient appClient = new TestAppClient(host, appPort, properties);
        TestHardClient hardClient = new TestHardClient(host, hardPort);

        return initAppAndHardPair(holder, appClient, hardClient, user, pass, jsonProfile, energy);
    }

    public static ClientPair initAppAndHardPair(Holder holder, TestAppClient appClient, TestHardClient hardClient,
                                                String user, String pass,
                                                String jsonProfile, int energy) throws Exception {

        appClient.start();
        hardClient.start();

        String userProfileString = readTestUserProfile(jsonProfile);
        Profile profile = parseProfile(userProfileString);

        int expectedSyncCommandsCount = 0;
        for (Widget widget : profile.dashBoards[0].widgets) {
            if (widget instanceof OnePinWidget) {
                if (((OnePinWidget) widget).makeHardwareBody() != null) {
                    expectedSyncCommandsCount++;
                }
            } else if (widget instanceof MultiPinWidget) {
                MultiPinWidget multiPinWidget = (MultiPinWidget) widget;
                if (multiPinWidget.dataStreams != null) {
                    if (multiPinWidget.isSplitMode()) {
                        for (DataStream dataStream : multiPinWidget.dataStreams) {
                            if (dataStream.notEmptyAndIsValid()) {
                                expectedSyncCommandsCount++;
                            }
                        }
                    } else {
                        if (multiPinWidget.dataStreams[0].notEmptyAndIsValid()) {
                            expectedSyncCommandsCount++;
                        }
                    }
                }
            }
        }

        int dashId = profile.dashBoards[0].id;

        //no registration from the app: the user is created on the server, as from the admin panel
        if (!holder.userDao.isUserExists(user, AppNameUtil.BLYNK)) {
            holder.userDao.add(user, SHA256Util.makeHash(pass, user), AppNameUtil.BLYNK);
        }
        appClient.login(user, pass, "Android", "1.10.4");
        //we should wait until login finished. Only after that we can send commands
        verify(appClient.responseMock, timeout(1000)).channelRead(any(), eq(ok(1)));

        saveProfile(appClient, profile.dashBoards);

        appClient.activate(dashId);

        ArgumentCaptor<Object> objectArgumentCaptor = ArgumentCaptor.forClass(Object.class);
        verify(appClient.responseMock, timeout(2000).times(2 + profile.dashBoards.length + expectedSyncCommandsCount)).channelRead(any(), objectArgumentCaptor.capture());

        appClient.getDevice(dashId, 0);
        Device device = appClient.parseDevice(3 + profile.dashBoards.length + expectedSyncCommandsCount);
        String token = device.token;

        hardClient.login(token);
        verify(hardClient.responseMock, timeout(2000)).channelRead(any(), eq(ok(1)));
        verify(appClient.responseMock, timeout(2000)).channelRead(any(), eq(hardwareConnected(1, "" + dashId + "-0")));

        appClient.reset();
        hardClient.reset();

        return new ClientPair(appClient, hardClient, token);
    }

    /**
     * Report zips and CSV exports end with "_" and 10 random characters, so that nobody can guess
     * their name: the pattern of a file name (or of its download link) with that part.
     */
    public static String withRandomPart(String nameOrUrl, String extension) {
        return Pattern.quote(nameOrUrl) + "_[A-Za-z0-9_-]{10}" + Pattern.quote(extension);
    }

    //the report zip whose name starts with the given one (without the random part): the newest, as the
    //zips of earlier tests of the same fork (same user, report id and day) stay in the folder
    public static Path reportZip(String name) throws IOException {
        String pattern = withRandomPart(name, ".zip");
        try (Stream<Path> files = Files.list(Paths.get(FileUtils.CSV_DIR))) {
            return files.filter(file -> file.getFileName().toString().matches(pattern))
                    .max(Comparator.comparingLong(file -> file.toFile().lastModified()))
                    .orElseThrow(() -> new AssertionError("No report file " + name + "_*.zip"));
        }
    }

    /**
     * Server properties of the tests (src/test/resources/server.properties). The test classes run in
     * parallel JVMs (surefire forks): each fork shifts the ports by 100, so that their servers don't
     * collide. The fork number comes from -Dblynk.test.fork (1 when run from the IDE).
     */
    public static ServerProperties testProperties() {
        return testProperties(Collections.emptyMap());
    }

    //the same, with some values replaced before the properties are read (region, for instance, is
    //read once by the constructor)
    public static ServerProperties testProperties(Map<String, String> values) {
        ServerProperties props = new ServerProperties(values);
        int offset = (Integer.getInteger("blynk.test.fork", 1) - 1) * PORT_OFFSET_PER_FORK;
        for (String port : TEST_PORTS) {
            props.setProperty(port, String.valueOf(Integer.parseInt(props.getProperty(port)) + offset));
        }
        return props;
    }

    //text of the server.properties in the server jar (its defaults), not of the one of the tests, which
    //comes first in the class path
    public static String serverJarProperties() throws IOException {
        for (URL url : Collections.list(TestUtil.class.getClassLoader().getResources("server.properties"))) {
            if (!url.getPath().contains("integration-tests")) {
                try (InputStream in = url.openStream()) {
                    return new String(in.readAllBytes(), StandardCharsets.UTF_8);
                }
            }
        }
        throw new AssertionError("server.properties of the server not found");
    }

    public static String getDataFolder() {
        try {
            return Files.createTempDirectory("blynk_test_", new FileAttribute[0]).toString();
        } catch (IOException e) {
            throw new RuntimeException("Unable create temp dir.", e);
        }
    }

    public static void sleep(int ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            //we can ignore it
        }
    }

    @SuppressWarnings("unchecked")
    public static List<String> consumeJsonPinValues(String response) {
        return JsonParser.readAny(response, List.class);
    }

    @SuppressWarnings("unchecked")
    public static List<String> consumeJsonPinValues(CloseableHttpResponse response) throws IOException {
        return JsonParser.readAny(consumeText(response), List.class);
    }

    @SuppressWarnings("unchecked")
    public static String consumeText(CloseableHttpResponse response) throws IOException {
        return EntityUtils.toString(response.getEntity());
    }

    public static SSLContext initUnsecuredSSLContext() throws NoSuchAlgorithmException, KeyManagementException {
        X509TrustManager tm = new X509TrustManager() {
            @Override
            public void checkClientTrusted(java.security.cert.X509Certificate[] x509Certificates, String s) {

            }

            @Override
            public void checkServerTrusted(java.security.cert.X509Certificate[] x509Certificates, String s) {

            }

            @Override
            public java.security.cert.X509Certificate[] getAcceptedIssuers() {
                return null;
            }
        };

        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[]{ tm }, null);

        return context;
    }

    public static Holder createHolderWithIOMock(ServerProperties serverProperties,
                                                String dbFileName) {
        return new Holder(serverProperties,
                mock(MailWrapper.class),
                mock(NtfyWrapper.class),
                mock(BlockingIOProcessor.class),
                dbFileName);
    }

    public static Holder createDefaultHolder(ServerProperties serverProperties,
                                             String dbFileName) {
        return new Holder(serverProperties,
                mock(MailWrapper.class),
                mock(NtfyWrapper.class),
                new BlockingIOProcessor(
                        serverProperties.getIntProperty("blocking.processor.thread.pool.limit", 1),
                        serverProperties.getIntProperty("notifications.queue.limit", 100)
                ), dbFileName);
    }
}
