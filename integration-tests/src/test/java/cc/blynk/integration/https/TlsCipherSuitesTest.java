package cc.blynk.integration.https;

import cc.blynk.integration.BaseTest;
import cc.blynk.server.Holder;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import io.netty.bootstrap.Bootstrap;
import io.netty.channel.Channel;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.MultiThreadIoEventLoopGroup;
import io.netty.channel.nio.NioIoHandler;
import io.netty.channel.socket.SocketChannel;
import io.netty.channel.socket.nio.NioSocketChannel;
import io.netty.handler.ssl.OpenSsl;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslHandler;
import io.netty.handler.ssl.SslProvider;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;
import io.netty.util.concurrent.Future;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.List;
import java.util.concurrent.TimeUnit;

import static cc.blynk.integration.TestUtil.createDefaultHolder;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * TLS suites of the app port. The client uses OpenSSL (BoringSSL) like the server on Linux x86_64:
 * the JDK client has no TLS_RSA_* suites, the ones of the ESP8266 boards (axTLS).
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class TlsCipherSuitesTest extends BaseTest {

    private static final String ESP8266_SUITE = "TLS_RSA_WITH_AES_128_CBC_SHA";
    private static final String MODERN_SUITE = "TLS_ECDHE_RSA_WITH_AES_128_GCM_SHA256";

    private static EventLoopGroup clientGroup;

    private BaseServer appServer;
    private Holder serverHolder;

    @BeforeClass
    public static void startClient() {
        clientGroup = new MultiThreadIoEventLoopGroup(1, NioIoHandler.newFactory());
    }

    @AfterClass
    public static void stopClient() {
        clientGroup.shutdownGracefully(0, 1, TimeUnit.SECONDS);
    }

    @After
    public void shutdown() {
        if (appServer != null) {
            appServer.close().awaitUninterruptibly();
        }
        if (serverHolder != null) {
            serverHolder.close();
        }
        properties.remove("tls.legacy.ciphers");
    }

    private void startServer() throws Exception {
        Assume.assumeTrue("OpenSSL not available", OpenSsl.isAvailable());
        serverHolder = createDefaultHolder(properties, "no-db.properties");
        appServer = new MobileAndHttpsServer(serverHolder).start();
    }

    @Test
    public void esp8266SuiteAcceptedByDefault() throws Exception {
        startServer();
        assertEquals(ESP8266_SUITE, handshake(List.of(ESP8266_SUITE)));
    }

    @Test
    public void serverPrefersModernSuites() throws Exception {
        startServer();
        //the client lists the legacy suite first, the server chooses
        assertEquals(MODERN_SUITE, handshake(List.of(ESP8266_SUITE, MODERN_SUITE)));
    }

    @Test
    public void legacySuitesCanBeDisabled() throws Exception {
        properties.setProperty("tls.legacy.ciphers", "false");
        startServer();
        assertEquals(MODERN_SUITE, handshake(List.of(MODERN_SUITE)));
        assertEquals(null, handshake(List.of(ESP8266_SUITE)));
    }

    /**
     * @return the suite chosen by the server, null if the handshake failed
     */
    private String handshake(List<String> clientSuites) throws Exception {
        SslContext clientContext = SslContextBuilder.forClient()
                .sslProvider(SslProvider.OPENSSL)
                .trustManager(InsecureTrustManagerFactory.INSTANCE)
                .protocols("TLSv1.2")
                .ciphers(clientSuites)
                .build();
        int port = properties.getHttpsPort();
        Channel channel = new Bootstrap()
                .group(clientGroup)
                .channel(NioSocketChannel.class)
                .handler(new ChannelInitializer<SocketChannel>() {
                    @Override
                    protected void initChannel(SocketChannel ch) {
                        ch.pipeline().addLast(clientContext.newHandler(ch.alloc(), "localhost", port));
                    }
                })
                .connect("localhost", port).sync().channel();
        try {
            SslHandler sslHandler = channel.pipeline().get(SslHandler.class);
            Future<Channel> handshake = sslHandler.handshakeFuture();
            assertTrue("handshake timeout", handshake.await(5, TimeUnit.SECONDS));
            if (!handshake.isSuccess()) {
                return null;
            }
            assertFalse(sslHandler.engine().getSession().getProtocol().startsWith("TLSv1.3"));
            return sslHandler.engine().getSession().getCipherSuite();
        } finally {
            channel.close().awaitUninterruptibly();
        }
    }

}
