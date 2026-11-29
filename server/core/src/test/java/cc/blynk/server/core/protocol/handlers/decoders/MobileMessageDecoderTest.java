package cc.blynk.server.core.protocol.handlers.decoders;

import cc.blynk.server.Limits;
import cc.blynk.server.core.protocol.enums.Command;
import cc.blynk.server.core.protocol.model.messages.StringMessage;
import cc.blynk.server.core.stats.GlobalStats;
import cc.blynk.utils.properties.ServerProperties;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.DecoderException;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

/**
 * Messages of the app: command (1 byte), id (2 bytes), body length (4 bytes) and body.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class MobileMessageDecoderTest {

    //user.profile.max.size=16 (KB): messages up to 32 KB
    private static EmbeddedChannel channel() {
        Limits limits = new Limits(new ServerProperties(Map.of("user.profile.max.size", "16")));
        return new EmbeddedChannel(new MobileMessageDecoder(new GlobalStats(), limits));
    }

    private static ByteBuf header(short command, int id, long length) {
        ByteBuf buf = Unpooled.buffer();
        buf.writeByte(command);
        buf.writeShort(id);
        buf.writeInt((int) length);
        return buf;
    }

    @Test
    public void aMessageArrivingInPiecesIsDecoded() {
        byte[] body = "1\u0000{\"id\":1}".getBytes(StandardCharsets.UTF_8);
        EmbeddedChannel channel = channel();

        channel.writeInbound(header(Command.UPDATE_DASH, 5, body.length));
        channel.writeInbound(Unpooled.wrappedBuffer(body, 0, 3));
        channel.writeInbound(Unpooled.wrappedBuffer(body, 3, body.length - 3));

        StringMessage message = channel.readInbound();
        assertEquals(5, message.id);
        assertEquals("1\u0000{\"id\":1}", message.body);
    }

    @Test
    public void aMessageAnnouncingAHugeBodyIsRefusedBeforeItsBody() {
        EmbeddedChannel channel = channel();
        //only the header: the decoder must not wait for 100 MB
        assertThrows(DecoderException.class,
                () -> channel.writeInbound(header(Command.UPDATE_DASH, 1, 100L * 1024 * 1024)));
    }

    @Test
    public void lengthsAboveTwiceTheProfileLimitAreRefused() {
        assertThrows(DecoderException.class,
                () -> channel().writeInbound(header(Command.UPDATE_DASH, 1, 32 * 1024 + 1)));
        //4 GB announced: negative once read as an int
        assertThrows(DecoderException.class,
                () -> channel().writeInbound(header(Command.UPDATE_DASH, 1, 0xFFFFFFFFL)));
    }

}
