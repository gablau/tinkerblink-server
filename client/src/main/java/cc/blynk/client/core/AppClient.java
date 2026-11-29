package cc.blynk.client.core;

import cc.blynk.client.CommandParserUtil;
import cc.blynk.client.handlers.AppClientReplayingMessageDecoder;
import cc.blynk.server.core.protocol.enums.Command;
import cc.blynk.server.core.protocol.handlers.encoders.MobileMessageEncoder;
import cc.blynk.server.core.protocol.model.messages.MessageBase;
import cc.blynk.server.core.stats.GlobalStats;
import cc.blynk.utils.SHA256Util;
import cc.blynk.utils.properties.ServerProperties;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.socket.SocketChannel;
import io.netty.handler.ssl.SslContext;
import io.netty.handler.ssl.SslContextBuilder;
import io.netty.handler.ssl.SslProvider;
import io.netty.handler.ssl.util.InsecureTrustManagerFactory;

import javax.net.ssl.SSLException;
import java.io.File;
import java.util.Arrays;
import java.util.Random;

import static cc.blynk.server.core.protocol.model.messages.MessageFactory.produce;
import static cc.blynk.utils.StringUtils.BODY_SEPARATOR_STRING;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 11.03.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class AppClient extends BaseClient {

    protected SslContext sslCtx;

    /**
     * Interactive client of the app protocol (TLS port), used by the command-line launcher. The certificate
     * of the server is checked (trusted chain and host name), unless insecure: a test server with a
     * self-signed certificate. Without the check whoever is in the middle gets the login hash.
     */
    public AppClient(String host, int port, boolean insecure) {
        super(host, port, new Random());
        log.info("Creating app client. Host {}, sslPort : {}", host, port);
        this.sslCtx = insecure ? insecureSslContext() : verifyingSslContext();
    }

    protected AppClient(String host, int port, Random msgIdGenerator, ServerProperties properties) {
        super(host, port, msgIdGenerator, properties);
        log.info("Creating app client. Host {}, sslPort : {}", host, port);
        File serverCert = makeCertificateFile("server.ssl.cert");
        File clientCert = makeCertificateFile("client.ssl.cert");
        File clientKey = makeCertificateFile("client.ssl.key");
        if (!serverCert.exists() || !clientCert.exists() || !clientKey.exists()) {
            this.sslCtx = insecureSslContext();
        } else {
            log.info("Enabling mutual auth.");
            String clientPass = props.getProperty("client.ssl.key.pass");
            try {
                this.sslCtx = SslContextBuilder.forClient()
                        .sslProvider(SslProvider.JDK)
                        .trustManager(serverCert)
                        .keyManager(clientCert, clientKey, clientPass)
                        .build();
            } catch (SSLException e) {
                throw sslError(e);
            }
        }
    }

    private static SslContext verifyingSslContext() {
        try {
            return SslContextBuilder.forClient().sslProvider(SslProvider.JDK).build();
        } catch (SSLException e) {
            throw sslError(e);
        }
    }

    private static SslContext insecureSslContext() {
        log.info("Enabling one-way auth with no certs checks.");
        try {
            return SslContextBuilder.forClient().sslProvider(SslProvider.JDK)
                    .trustManager(InsecureTrustManagerFactory.INSTANCE)
                    .build();
        } catch (SSLException e) {
            throw sslError(e);
        }
    }

    private static RuntimeException sslError(SSLException e) {
        log.error("Error initializing SSL context. Reason : {}", e.getMessage());
        log.debug(e);
        return new RuntimeException(e);
    }

    /**
     * "login email password [os version appName]" and "register email password [appName]": the app
     * sends the password hash, and the fields are separated by '\0'.
     */
    @Override
    protected MessageBase parseUserInput(String line, int msgId) {
        String[] input = line.trim().split(" +");
        short command;
        try {
            command = CommandParserUtil.parseCommand(input[0]);
        } catch (IllegalArgumentException e) {
            return super.parseUserInput(line, msgId);
        }
        if ((command != Command.LOGIN && command != Command.REGISTER) || input.length < 3) {
            return super.parseUserInput(line, msgId);
        }
        String email = input[1];
        input[2] = SHA256Util.makeHash(input[2], email);
        String body = String.join(BODY_SEPARATOR_STRING, Arrays.copyOfRange(input, 1, input.length));
        return produce(msgId, command, body);
    }

    @Override
    public ChannelInitializer<SocketChannel> getChannelInitializer() {
        return new ChannelInitializer<>() {
            @Override
            public void initChannel(SocketChannel ch) {
                ChannelPipeline pipeline = ch.pipeline();
                if (sslCtx != null) {
                    pipeline.addLast(sslCtx.newHandler(ch.alloc(), host, port));
                }
                pipeline.addLast(new AppClientReplayingMessageDecoder());
                pipeline.addLast(new MobileMessageEncoder(new GlobalStats()));
            }
        };
    }
}
