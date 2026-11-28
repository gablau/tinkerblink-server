package cc.blynk.server.application.handlers.main.auth;

import cc.blynk.server.Holder;
import cc.blynk.server.core.protocol.model.messages.appllication.GetServerMessage;
import cc.blynk.utils.StringUtils;
import cc.blynk.utils.validators.BlynkEmailValidator;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.SimpleChannelInboundHandler;

import static cc.blynk.server.internal.CommonByteBufUtil.illegalCommand;
import static cc.blynk.server.internal.CommonByteBufUtil.illegalCommandBody;
import static cc.blynk.server.internal.CommonByteBufUtil.makeASCIIStringMessage;


/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 13.10.16.
 * Modified by Gabriele Lauricella, 2026.
 *
 * The original app sends GET_SERVER only when it is set to the Blynk cloud. This server is
 * always the right one, so it answers with its own host.
 */
@ChannelHandler.Sharable
public class MobileGetServerHandler extends SimpleChannelInboundHandler<GetServerMessage> {

    private final String currentIp;

    public MobileGetServerHandler(Holder holder) {
        super();
        this.currentIp = holder.props.host;
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, GetServerMessage msg) {
        String[] parts = StringUtils.split2(msg.body);

        if (parts.length < 2) {
            ctx.writeAndFlush(illegalCommand(msg.id), ctx.voidPromise());
            return;
        }

        //.trim() is not used for back compatibility
        String email = parts[0] == null ? null : parts[0].toLowerCase();
        String appName = parts[1];

        if (appName == null || appName.isEmpty() || appName.length() > 100) {
            ctx.writeAndFlush(illegalCommand(msg.id), ctx.voidPromise());
            return;
        }

        if (BlynkEmailValidator.isNotValidEmail(email)) {
            ctx.writeAndFlush(illegalCommandBody(msg.id), ctx.voidPromise());
            return;
        }

        //single server: the user is always on this server
        ctx.writeAndFlush(makeASCIIStringMessage(msg.command, msg.id, currentIp), ctx.voidPromise());
    }

}
