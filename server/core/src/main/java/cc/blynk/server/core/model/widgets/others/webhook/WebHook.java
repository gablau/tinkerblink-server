package cc.blynk.server.core.model.widgets.others.webhook;

import cc.blynk.server.core.model.enums.PinMode;
import cc.blynk.server.core.model.enums.PinType;
import cc.blynk.server.core.model.serialization.View;
import cc.blynk.server.core.model.widgets.OnePinWidget;
import com.fasterxml.jackson.annotation.JsonView;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 05.09.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public class WebHook extends OnePinWidget {

    //url, headers and body often hold secrets (a bot token in the url, an Authorization header): only
    //the owner sees them, not shared accesses, assigned projects, clones or GET /{token}/project
    @JsonView(View.Private.class)
    public String url;

    //GET is always default so we don't do null checks
    public SupportedWebhookMethod method = SupportedWebhookMethod.GET;

    @JsonView(View.Private.class)
    public Header[] headers;

    @JsonView(View.Private.class)
    public String body;

    public transient volatile int failureCounter = 0;

    public static boolean isValidUrl(String url) {
        return url != null && !url.isEmpty() && url.regionMatches(true, 0, "http", 0, 4);
    }

    public boolean isNotFailed(int webhookFailureLimit) {
        return failureCounter < webhookFailureLimit;
    }

    //a bit ugly but as quick fix ok
    public boolean isSameWebHook(int deviceId, short pin, PinType type) {
        return super.isSame(deviceId, pin, type);
    }

    @Override
    public void sendAppSync(Channel appChannel, int dashId, int targetId) {
    }

    @Override
    public void sendHardSync(ChannelHandlerContext ctx, int msgId, int deviceId) {
    }

    @Override
    public boolean updateIfSame(int deviceId, short pin, PinType type, String value) {
        return false;
    }

    @Override
    public boolean isSame(int deviceId, short pin, PinType type) {
        return false;
    }

    @Override
    //supports only virtual pins
    public PinMode getModeType() {
        return null;
    }
}
