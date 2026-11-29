package cc.blynk.utils;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 12.05.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public final class TokenGeneratorUtil {

    private static final SecureRandom secureRandom = new SecureRandom();
    private static final Base64.Encoder base64Encoder = Base64.getUrlEncoder();

    private TokenGeneratorUtil() {
    }

    public static String generateNewToken() {
        byte[] randomBytes = new byte[24];
        secureRandom.nextBytes(randomBytes);
        return base64Encoder.encodeToString(randomBytes);
    }

    //reset tokens: 64 characters from the reset page of the server (/resetPassword), 32 from the reset
    //started in the app (resetPass start), whose mail links to /restore
    public static boolean isNotValidResetToken(String token) {
        if (token == null || (token.length() != 32 && token.length() != 64)) {
            return true;
        }
        for (int i = 0; i < token.length(); i++) {
            char c = token.charAt(i);
            if (!(Character.isLetterOrDigit(c) || c == '-' || c == '_')) {
                return true;
            }
        }
        return false;
    }

}
