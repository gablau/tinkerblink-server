package cc.blynk.server.api.http.logic;

import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.server.core.model.widgets.Widget;
import cc.blynk.server.core.model.widgets.notifications.Notification;
import cc.blynk.server.core.model.widgets.notifications.Twitter;
import cc.blynk.server.core.model.widgets.others.webhook.Header;
import cc.blynk.server.core.model.widgets.others.webhook.WebHook;
import org.junit.Test;

import java.util.concurrent.ConcurrentHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 08.07.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public class TestHideSecureInfoForCloning {

    @Test
    public void testHideInfo() throws Exception {
        DashBoard dashBoard = new DashBoard();
        dashBoard.name = "123";
        dashBoard.widgets = new Widget[2];
        Twitter twitter = new Twitter();
        twitter.secret = "secret";
        twitter.token = "token";
        twitter.username = "username";
        dashBoard.widgets[0] = twitter;
        Notification notification = new Notification();
        notification.iOSTokens = new ConcurrentHashMap<>();
        notification.iOSTokens.put("uid", "token");
        notification.androidTokens = new ConcurrentHashMap<>();
        notification.androidTokens.put("uid2", "token2");
        dashBoard.widgets[1] = notification;

        assertEquals("{\"id\":0,\"parentId\":-1,\"isPreview\":false,\"name\":\"123\",\"createdAt\":0,\"updatedAt\":0,\"widgets\":[{\"type\":\"TWITTER\",\"id\":0,\"x\":0,\"y\":0,\"color\":0,\"width\":0,\"height\":0,\"tabId\":0,\"isDefaultColor\":false},{\"type\":\"NOTIFICATION\",\"id\":0,\"x\":0,\"y\":0,\"color\":0,\"width\":0,\"height\":0,\"tabId\":0,\"isDefaultColor\":false,\"notifyWhenOffline\":false,\"notifyWhenOfflineIgnorePeriod\":0,\"priority\":\"normal\"}],\"theme\":\"Blynk\",\"keepScreenOn\":false,\"isAppConnectedOn\":false,\"isNotificationsOff\":false,\"isShared\":false,\"isActive\":false,\"widgetBackgroundOn\":false,\"color\":-1,\"isDefaultColor\":true}", JsonParser.restrictiveDashWriter.writeValueAsString(dashBoard));
    }

    //url, headers and body of a webhook often hold secrets: only the owner gets them
    @Test
    public void webhookSecretsStayWithTheOwner() {
        DashBoard dashBoard = new DashBoard();
        WebHook webHook = new WebHook();
        webHook.url = "https://api.example.com/bot123456:SECRET/sendMessage";
        webHook.headers = new Header[] {new Header("Authorization", "Bearer SECRET-TOKEN")};
        webHook.body = "{\"key\":\"SECRET-KEY\"}";
        dashBoard.widgets = new Widget[] {webHook};

        //shared accesses, assigned projects, clones and GET /{token}/project
        String restricted = JsonParser.toJsonRestrictiveDashboard(dashBoard);
        assertFalse(restricted, restricted.contains("SECRET"));
        assertTrue(restricted.contains("\"type\":\"WEBHOOK\""));

        //the owner and the .user file
        String full = JsonParser.toJson(dashBoard);
        assertTrue(full.contains("bot123456:SECRET"));
        assertTrue(full.contains("Bearer SECRET-TOKEN"));
        assertTrue(full.contains("SECRET-KEY"));
    }

}
