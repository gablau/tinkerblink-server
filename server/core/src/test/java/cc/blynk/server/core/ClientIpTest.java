package cc.blynk.server.core;

import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import io.netty.handler.codec.http.HttpHeaders;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.net.SocketAddress;

import static org.junit.Assert.assertEquals;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class ClientIpTest {

    @Test
    public void forwardedAddressFromLoopbackProxy() {
        EmbeddedChannel channel = channelFrom("127.0.0.1");
        new ClientIp("").rememberForwardedAddress(channel, headers("X-Real-IP", "93.184.216.34"));
        assertEquals("93.184.216.34", ClientIp.of(channel));
    }

    @Test
    public void lastForwardedForEntryWhenNoRealIp() {
        EmbeddedChannel channel = channelFrom("10.0.0.5");
        new ClientIp("10.0.0.0/8").rememberForwardedAddress(channel,
                headers("X-Forwarded-For", "6.6.6.6, 93.184.216.34"));
        assertEquals("93.184.216.34", ClientIp.of(channel));
    }

    @Test
    public void headersFromUntrustedClientsAreIgnored() {
        EmbeddedChannel channel = channelFrom("93.184.216.34");
        new ClientIp("10.0.0.0/8").rememberForwardedAddress(channel, headers("X-Real-IP", "1.1.1.1"));
        assertEquals("93.184.216.34", ClientIp.of(channel));
    }

    private static HttpHeaders headers(String name, String value) {
        return new DefaultHttpHeaders().add(name, value);
    }

    private static EmbeddedChannel channelFrom(String ip) {
        InetSocketAddress remote = new InetSocketAddress(ip, 40000);
        return new EmbeddedChannel() {
            @Override
            protected SocketAddress remoteAddress0() {
                return remote;
            }
        };
    }

}
