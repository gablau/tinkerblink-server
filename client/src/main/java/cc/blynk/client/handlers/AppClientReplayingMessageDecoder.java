package cc.blynk.client.handlers;

import cc.blynk.client.handlers.decoders.AppClientMessageDecoder;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.DecoderException;

import javax.net.ssl.SSLException;
import java.io.IOException;

/**
 * App protocol decoder of the interactive command-line client: like
 * {@link ClientReplayingMessageDecoder}, it ends the program when the server closes the connection.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class AppClientReplayingMessageDecoder extends AppClientMessageDecoder {

    @Override
    public void channelInactive(ChannelHandlerContext ctx) throws Exception {
        throw new IOException("Server closed client connection.");
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        //the certificate of the server was refused (unknown issuer, other host name)
        Throwable reason = cause instanceof DecoderException && cause.getCause() != null ? cause.getCause() : cause;
        if (reason instanceof SSLException) {
            ctx.close();
            log.error("TLS handshake failed: {}. A test server with a self-signed certificate needs -insecure.",
                    reason.getMessage());
            System.exit(1);
        }
        //server goes down
        if (cause instanceof IOException) {
            ctx.close();
            log.error("Client socket closed. Reason : {}", cause.getMessage());
            System.exit(0);
        }
    }
}
