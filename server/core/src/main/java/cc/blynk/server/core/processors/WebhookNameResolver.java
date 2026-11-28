package cc.blynk.server.core.processors;

import io.netty.resolver.InetNameResolver;
import io.netty.util.concurrent.ImmediateEventExecutor;
import io.netty.util.concurrent.Promise;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Name resolver for webhooks: a webhook may not reach the server itself or the local network
 * (loopback, private, link-local, unique local, carrier-grade NAT, multicast addresses), unless the
 * host or address is listed in webhooks.allowed.hosts. The check runs on the resolved addresses,
 * at connection time, so a public name pointing to a private address is blocked too.
 * Like the default resolver of async-http-client, it resolves in the calling thread.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class WebhookNameResolver extends InetNameResolver {

    private static final Logger log = LogManager.getLogger(WebhookNameResolver.class);

    private final Set<String> allowedHosts = new HashSet<>();

    /**
     * @param allowedHosts comma separated host names or addresses allowed even if private
     */
    public WebhookNameResolver(String allowedHosts) {
        super(ImmediateEventExecutor.INSTANCE);
        if (allowedHosts != null) {
            for (String host : allowedHosts.split(",")) {
                String value = host.trim().toLowerCase(Locale.ROOT);
                if (!value.isEmpty()) {
                    this.allowedHosts.add(value);
                }
            }
        }
    }

    @Override
    protected void doResolve(String inetHost, Promise<InetAddress> promise) {
        try {
            List<InetAddress> addresses = resolveAllowed(inetHost);
            if (addresses.isEmpty()) {
                promise.setFailure(blocked(inetHost));
            } else {
                promise.setSuccess(addresses.get(0));
            }
        } catch (UnknownHostException e) {
            promise.setFailure(e);
        }
    }

    @Override
    protected void doResolveAll(String inetHost, Promise<List<InetAddress>> promise) {
        try {
            List<InetAddress> addresses = resolveAllowed(inetHost);
            if (addresses.isEmpty()) {
                promise.setFailure(blocked(inetHost));
            } else {
                promise.setSuccess(addresses);
            }
        } catch (UnknownHostException e) {
            promise.setFailure(e);
        }
    }

    private List<InetAddress> resolveAllowed(String inetHost) throws UnknownHostException {
        //literal addresses are parsed without any DNS query
        InetAddress[] all = InetAddress.getAllByName(inetHost);
        boolean hostAllowed = allowedHosts.contains(inetHost.toLowerCase(Locale.ROOT));
        List<InetAddress> result = new ArrayList<>(all.length);
        for (InetAddress address : all) {
            if (hostAllowed || !isLocal(address) || allowedHosts.contains(address.getHostAddress())) {
                result.add(address);
            }
        }
        return result;
    }

    private static UnknownHostException blocked(String inetHost) {
        log.warn("Webhook to {} blocked: it resolves to a local address. See webhooks.allowed.hosts.", inetHost);
        return new UnknownHostException(inetHost + " resolves to a local address, not allowed for webhooks.");
    }

    static boolean isLocal(InetAddress address) {
        if (address.isLoopbackAddress() || address.isAnyLocalAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet6Address) {
            //unique local fc00::/7
            return (bytes[0] & 0xFE) == 0xFC;
        }
        //carrier-grade NAT 100.64.0.0/10
        return (bytes[0] & 0xFF) == 100 && (bytes[1] & 0xC0) == 64;
    }

}
