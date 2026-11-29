package cc.blynk.server.core.protocol.handlers.decoders;

import cc.blynk.server.Limits;
import cc.blynk.server.core.protocol.enums.Command;
import cc.blynk.server.core.protocol.model.messages.StringMessage;
import cc.blynk.server.core.stats.GlobalStats;
import cc.blynk.utils.properties.ServerProperties;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.websocketx.BinaryWebSocketFrame;
import io.netty.handler.codec.http.websocketx.WebSocketHandshakeException;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

/**
 * Messages of the app over WebSocket: one binary frame is command (1 byte), id (2 bytes) and body.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class WSMessageDecoderTest {

    private final List<Throwable> errors = new ArrayList<>();

    private EmbeddedChannel channel() {
        WSMessageDecoder decoder = new WSMessageDecoder(new GlobalStats(),
                new Limits(new ServerProperties(Collections.emptyMap())));
        return new EmbeddedChannel(decoder, new ChannelInboundHandlerAdapter() {
            @Override
            public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
                errors.add(cause);
            }
        });
    }

    @Test
    public void theBodyIsWhatFollowsCommandAndIdEvenInALargerBuffer() {
        byte[] body = "vw\u00001\u0000hello".getBytes(StandardCharsets.UTF_8);
        //a buffer with room left, as the frames of a real connection may have
        ByteBuf buf = Unpooled.buffer(256);
        buf.writeByte(Command.HARDWARE);
        buf.writeShort(7);
        buf.writeBytes(body);

        EmbeddedChannel channel = channel();
        channel.writeInbound(new BinaryWebSocketFrame(buf));

        StringMessage message = channel.readInbound();
        assertEquals(Command.HARDWARE, message.command);
        assertEquals(7, message.id);
        assertEquals("vw\u00001\u0000hello", message.body);
        assertEquals(0, buf.refCnt());
    }

    @Test
    public void otherErrorsGoOnToTheNextHandlers() {
        EmbeddedChannel channel = channel();
        IllegalStateException error = new IllegalStateException("boom");
        channel.pipeline().fireExceptionCaught(error);

        assertEquals(1, errors.size());
        assertSame(error, errors.get(0));
        assertTrue(channel.isOpen());
    }

    @Test
    public void aFailedHandshakeClosesTheChannel() {
        EmbeddedChannel channel = channel();
        channel.pipeline().fireExceptionCaught(new WebSocketHandshakeException("bad handshake"));

        assertTrue(errors.isEmpty());
        assertFalse(channel.isOpen());
    }

}
