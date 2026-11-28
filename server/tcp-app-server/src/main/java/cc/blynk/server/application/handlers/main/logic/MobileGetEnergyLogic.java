package cc.blynk.server.application.handlers.main.logic;

import cc.blynk.server.core.protocol.model.messages.StringMessage;
import io.netty.channel.ChannelHandlerContext;

import static cc.blynk.server.core.protocol.enums.Command.GET_ENERGY;
import static cc.blynk.server.internal.CommonByteBufUtil.makeASCIIStringMessage;

/**
 * Energy was removed: nothing costs energy any more. The original app still asks for the balance
 * and checks it before adding widgets, so it always gets a large fixed amount.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 14.03.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public final class MobileGetEnergyLogic {

    static final int UNLIMITED_ENERGY = 1_000_000;

    private MobileGetEnergyLogic() {
    }

    public static void messageReceived(ChannelHandlerContext ctx, StringMessage message) {
        if (ctx.channel().isWritable()) {
            ctx.writeAndFlush(makeASCIIStringMessage(GET_ENERGY, message.id, String.valueOf(UNLIMITED_ENERGY)),
                    ctx.voidPromise());
        }
    }

}
