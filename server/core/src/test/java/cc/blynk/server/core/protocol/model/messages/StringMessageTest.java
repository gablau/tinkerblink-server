package cc.blynk.server.core.protocol.model.messages;

import cc.blynk.server.core.protocol.enums.Command;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Messages are written in the logs: the ones that carry a password hash or a token must not show it.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class StringMessageTest {

    @Test
    public void credentialsAreHidden() {
        String login = new StringMessage(1, Command.LOGIN, "user@example.com\0SecretHash==\0Android").toString();
        assertFalse(login, login.contains("SecretHash"));
        assertTrue(login, login.contains("(hidden)"));

        String hardwareLogin = new StringMessage(1, Command.HARDWARE_LOGIN, "DeviceToken0123").toString();
        assertFalse(hardwareLogin, hardwareLogin.contains("DeviceToken0123"));
    }

    @Test
    public void otherMessagesShowTheirBody() {
        assertTrue(new StringMessage(7, Command.HARDWARE, "vw\u00001\u00002").toString().contains("vw"));
    }

}
