package cc.blynk.server.application.handlers.main.auth;

import cc.blynk.server.core.protocol.model.messages.appllication.RegisterMessage;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import static cc.blynk.server.internal.CommonByteBufUtil.notAllowed;

/**
 * Registration from the app no longer exists: accounts are created from the admin panel. The original
 * app still offers it, so REGISTER gets NOT_ALLOWED and the app shows that the action is not allowed.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/1/2015.
 * Modified by Gabriele Lauricella, 2026.
 */
@ChannelHandler.Sharable
public class MobileRegisterHandler extends SimpleChannelInboundHandler<RegisterMessage> {

    private static final Logger log = LogManager.getLogger(MobileRegisterHandler.class);

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, RegisterMessage message) {
        log.debug("Registration from the app refused: accounts are created from the admin panel. {}",
                ctx.channel().remoteAddress());
        ctx.writeAndFlush(notAllowed(message.id), ctx.voidPromise());
    }

}
