package cc.blynk.server.core.model.widgets.notifications;

import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.serialization.View;
import cc.blynk.server.core.model.widgets.NoPinWidget;
import cc.blynk.server.notifications.push.NtfyWrapper;
import cc.blynk.server.notifications.push.enums.Priority;
import com.fasterxml.jackson.annotation.JsonView;

import java.util.concurrent.ConcurrentHashMap;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 21.03.15.
 */
public class Notification extends NoPinWidget {

    private static final int MAX_PUSH_BODY_SIZE = 255;

    @JsonView({View.Private.class, View.HttpAPIField.class})
    public volatile ConcurrentHashMap<String, String> androidTokens = new ConcurrentHashMap<>();

    @JsonView({View.Private.class, View.HttpAPIField.class})
    public volatile ConcurrentHashMap<String, String> iOSTokens = new ConcurrentHashMap<>();

    public boolean notifyWhenOffline;

    public int notifyWhenOfflineIgnorePeriod;

    public Priority priority = Priority.normal;

    public String soundUri;

    public static boolean isWrongBody(String body) {
        return body == null || body.isEmpty() || body.length() > MAX_PUSH_BODY_SIZE;
    }

    @Override
    public int getPrice() {
        return 400;
    }

    //app tokens are still stored, as the original app sends them at login, but pushes go to ntfy
    public void push(NtfyWrapper ntfyWrapper, String body, DashBoard dash) {
        ntfyWrapper.send(dash.id, dash.name, priority, body);
    }
}
