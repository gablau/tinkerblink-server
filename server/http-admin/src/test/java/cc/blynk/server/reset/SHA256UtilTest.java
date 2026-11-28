package cc.blynk.server.reset;

import cc.blynk.utils.SHA256Util;
import org.junit.Test;

import static org.junit.Assert.*;

/**
 * Modified by Gabriele Lauricella, 2026.
 */
public class SHA256UtilTest {

    @Test
    public void testPasswordHash() {
        final String hashedPassword = SHA256Util.makeHash("123", "test@gmail.com");
        assertEquals("/pyQf3JCj5XoczfsYJ4LUb+y0DONGMl/AFzLiBTo8LA=", hashedPassword);
    }

    @Test
    public void testIsSameHash() {
        String hash = SHA256Util.makeHash("123", "test@gmail.com");
        assertTrue(SHA256Util.isSameHash(hash, SHA256Util.makeHash("123", "test@gmail.com")));
        assertFalse(SHA256Util.isSameHash(hash, SHA256Util.makeHash("124", "test@gmail.com")));
        assertFalse(SHA256Util.isSameHash(hash, hash.substring(1)));
        assertFalse(SHA256Util.isSameHash(null, hash));
        assertFalse(SHA256Util.isSameHash(hash, null));
    }
}
