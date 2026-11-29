package cc.blynk.server.core.protocol.model.messages;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static cc.blynk.server.core.protocol.enums.Command.GET_CLONE_CODE;
import static cc.blynk.server.core.protocol.enums.Command.GET_PROVISION_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.GET_SHARE_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.HARDWARE_LOGIN;
import static cc.blynk.server.core.protocol.enums.Command.LOGIN;
import static cc.blynk.server.core.protocol.enums.Command.REFRESH_SHARE_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.REFRESH_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.REGISTER;
import static cc.blynk.server.core.protocol.enums.Command.RESET_PASSWORD;
import static cc.blynk.server.core.protocol.enums.Command.SHARE_LOGIN;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/1/2015.
 * Modified by Gabriele Lauricella, 2026.
 */
public class StringMessage extends MessageBase {

    public final String body;
    private final Charset charset;

    public StringMessage(int messageId, short command, String body, Charset charset) {
        super(messageId, command);
        this.body = body;
        this.charset = charset;
    }

    public StringMessage(int messageId, short command, String body) {
        this(messageId, command, body, StandardCharsets.UTF_8);
    }

    @Override
    public byte[] getBytes() {
        return body.getBytes(charset);
    }

    //messages are written in the logs (trace "Incoming", errors): never the password hashes and the tokens
    //that login, registration, sharing and reset carry
    @Override
    public String toString() {
        return super.toString() + ", body='" + (hasSecret(command) ? "(hidden)" : body) + "'";
    }

    private static boolean hasSecret(short command) {
        switch (command) {
            case LOGIN :
            case REGISTER :
            case HARDWARE_LOGIN :
            case SHARE_LOGIN :
            case GET_SHARE_TOKEN :
            case REFRESH_SHARE_TOKEN :
            case REFRESH_TOKEN :
            case GET_PROVISION_TOKEN :
            case GET_CLONE_CODE :
            case RESET_PASSWORD :
                return true;
            default :
                return false;
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        if (!super.equals(o)) {
            return false;
        }

        StringMessage that = (StringMessage) o;

        return !(body != null ? !body.equals(that.body) : that.body != null);

    }

    @Override
    public int hashCode() {
        int result = super.hashCode();
        result = 31 * result + (body != null ? body.hashCode() : 0);
        return result;
    }
}
