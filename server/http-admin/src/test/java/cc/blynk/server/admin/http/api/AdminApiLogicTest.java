package cc.blynk.server.admin.http.api;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class AdminApiLogicTest {

    @Test
    public void secretPropertiesAreRecognized() {
        for (String name : new String[] {"admin.pass", "server.ssl.key.pass", "https.key.pass", "ntfy.password",
                "ntfy.token", "some.secret", "Mail.Smtp.Password"}) {
            assertTrue(name, AdminApiLogic.isSecret(name));
        }
        for (String name : new String[] {"reset.password.url", "server.ssl.key", "ntfy.user", "ntfy.topic",
                "allow.registration", "admin.email", "trusted.proxies", "login.attempts.max"}) {
            assertFalse(name, AdminApiLogic.isSecret(name));
        }
    }

    @Test
    public void passwordLength() {
        assertNotNull(AdminApiLogic.checkPassword(null));
        assertNotNull(AdminApiLogic.checkPassword("1234567"));
        assertNull(AdminApiLogic.checkPassword("12345678"));
    }

    @Test
    public void emailFromPath() {
        assertEquals("a+b@example.com", AdminApiLogic.decodeEmail("a+b@example.com"));
        assertEquals("a+b@example.com", AdminApiLogic.decodeEmail("a%2Bb%40Example.com"));
        assertEquals("user@example.com", AdminApiLogic.decodeEmail("User@Example.com"));
    }

}
