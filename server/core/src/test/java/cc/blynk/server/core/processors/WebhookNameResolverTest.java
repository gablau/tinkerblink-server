package cc.blynk.server.core.processors;

import io.netty.util.concurrent.Future;
import org.junit.Test;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Only literal addresses, so no DNS query is made.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class WebhookNameResolverTest {

    @Test
    public void localAddressesAreBlocked() throws Exception {
        WebhookNameResolver resolver = new WebhookNameResolver("");
        for (String ip : new String[] {"127.0.0.1", "::1", "0.0.0.0", "10.1.2.3", "172.16.0.1",
                "192.168.1.10", "169.254.169.254", "100.64.0.1", "fd00::1", "fe80::1", "224.0.0.1"}) {
            Future<InetAddress> result = resolver.resolve(ip).await();
            assertFalse(ip, result.isSuccess());
            assertTrue(ip, result.cause() instanceof UnknownHostException);
        }
    }

    @Test
    public void publicAddressesAreAllowed() throws Exception {
        WebhookNameResolver resolver = new WebhookNameResolver("");
        Future<List<InetAddress>> result = resolver.resolveAll("93.184.216.34").await();
        assertTrue(result.isSuccess());
        assertEquals("93.184.216.34", result.getNow().get(0).getHostAddress());
        assertTrue(resolver.resolve("100.128.0.1").await().isSuccess());
    }

    @Test
    public void allowedHostsAreReachable() throws Exception {
        WebhookNameResolver resolver = new WebhookNameResolver(" 192.168.1.10 , 127.0.0.1");
        assertTrue(resolver.resolve("192.168.1.10").await().isSuccess());
        assertTrue(resolver.resolve("127.0.0.1").await().isSuccess());
        assertFalse(resolver.resolve("192.168.1.11").await().isSuccess());
    }

}
