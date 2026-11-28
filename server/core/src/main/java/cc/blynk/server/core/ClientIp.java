package cc.blynk.server.core;

import cc.blynk.utils.IPUtils;
import io.netty.channel.Channel;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.ipfilter.IpFilterRuleType;
import io.netty.handler.ipfilter.IpSubnetFilterRule;
import io.netty.util.AttributeKey;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;

/**
 * Address of the client behind a connection. When the connection comes from a trusted reverse proxy
 * (nginx in front of the WebSockets and HTTPS), the address is taken from X-Real-IP or, failing that,
 * from the last entry of X-Forwarded-For: the one the proxy itself added.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class ClientIp {

    private static final AttributeKey<String> REAL_IP = AttributeKey.valueOf("BLYNK_REAL_IP");

    private final List<IpSubnetFilterRule> trustedProxies = new ArrayList<>();

    /**
     * @param trustedProxies comma separated addresses or subnets (CIDR) of the reverse proxies;
     *                       loopback is always trusted
     */
    public ClientIp(String trustedProxies) {
        if (trustedProxies == null) {
            return;
        }
        for (String entry : trustedProxies.split(",")) {
            String value = entry.trim();
            if (value.isEmpty()) {
                continue;
            }
            String[] parts = value.split("/");
            int cidr = parts.length == 2 ? Integer.parseInt(parts[1]) : (value.contains(":") ? 128 : 32);
            this.trustedProxies.add(new IpSubnetFilterRule(parts[0], cidr, IpFilterRuleType.ACCEPT));
        }
    }

    public static String of(Channel channel) {
        String realIp = channel.attr(REAL_IP).get();
        return realIp != null ? realIp : IPUtils.getIp(channel.remoteAddress());
    }

    /**
     * Remembers the address sent by a trusted proxy for this connection. Headers from other clients
     * are ignored, as anyone can send them.
     */
    public void rememberForwardedAddress(Channel channel, HttpHeaders headers) {
        if (!(channel.remoteAddress() instanceof InetSocketAddress)) {
            return;
        }
        InetSocketAddress remote = (InetSocketAddress) channel.remoteAddress();
        if (!isTrusted(remote)) {
            return;
        }
        String forwarded = headers.get("X-Real-IP");
        if (forwarded == null || forwarded.isBlank()) {
            String forwardedFor = headers.get("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                String[] chain = forwardedFor.split(",");
                forwarded = chain[chain.length - 1];
            }
        }
        if (forwarded != null && !forwarded.isBlank()) {
            channel.attr(REAL_IP).set(forwarded.trim());
        }
    }

    private boolean isTrusted(InetSocketAddress remote) {
        if (remote.getAddress() != null && remote.getAddress().isLoopbackAddress()) {
            return true;
        }
        for (IpSubnetFilterRule rule : trustedProxies) {
            if (rule.matches(remote)) {
                return true;
            }
        }
        return false;
    }

}
