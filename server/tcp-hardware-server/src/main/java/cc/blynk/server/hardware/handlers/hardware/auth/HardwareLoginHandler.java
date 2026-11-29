package cc.blynk.server.hardware.handlers.hardware.auth;

import cc.blynk.server.Holder;
import cc.blynk.server.core.ClientIp;
import cc.blynk.server.core.dao.TokenValue;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.auth.Session;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.device.Device;
import cc.blynk.server.core.protocol.model.messages.appllication.LoginMessage;
import cc.blynk.server.core.session.HardwareStateHolder;
import cc.blynk.server.hardware.handlers.hardware.HardwareHandler;
import cc.blynk.server.internal.ReregisterChannelUtil;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.SimpleChannelInboundHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;


import static cc.blynk.server.core.protocol.enums.Command.HARDWARE;
import static cc.blynk.server.core.protocol.enums.Command.HARDWARE_CONNECTED;
import static cc.blynk.server.internal.CommonByteBufUtil.invalidToken;
import static cc.blynk.server.internal.CommonByteBufUtil.makeASCIIStringMessage;
import static cc.blynk.server.internal.CommonByteBufUtil.ok;
import static cc.blynk.utils.StringUtils.DEVICE_SEPARATOR;

/**
 * Handler responsible for managing hardware and apps login messages.
 * Initializes netty channel with a state tied with user.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/1/2015.
 * Modified by Gabriele Lauricella, 2026.
 *
 */
@ChannelHandler.Sharable
public class HardwareLoginHandler extends SimpleChannelInboundHandler<LoginMessage> {

    private static final Logger log = LogManager.getLogger(HardwareLoginHandler.class);

    private static final int HARDWARE_PIN_MODE_MSG_ID = 1;

    private final Holder holder;
    private final boolean allowStoreIp;

    public HardwareLoginHandler(Holder holder) {
        this.holder = holder;
        this.allowStoreIp = holder.props.getAllowStoreIp();
    }

    private void completeLogin(Channel channel, Session session, User user,
                                      DashBoard dash, Device device, int msgId) {
        log.debug("completeLogin. {}", channel);

        session.addHardChannel(channel);
        channel.write(ok(msgId));

        String body = dash.buildPMMessage(device.id);
        if (dash.isActive && body != null) {
            channel.write(makeASCIIStringMessage(HARDWARE, HARDWARE_PIN_MODE_MSG_ID, body));
        }

        channel.flush();

        String responseBody = String.valueOf(dash.id) + DEVICE_SEPARATOR + device.id;
        session.sendToApps(HARDWARE_CONNECTED, msgId, dash.id, responseBody);
        log.trace("Connected device id {}, dash id {}", device.id, dash.id);
        device.connected();
        if (device.firstConnectTime == 0) {
            device.firstConnectTime = device.connectTime;
        }
        if (allowStoreIp) {
            //behind nginx (WebSocket on the HTTPS port) the address sent by the proxy
            device.lastLoggedIP = ClientIp.of(channel);
        }

        log.info("{} hardware joined.", user.email);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, LoginMessage message) {
        String token = message.body.trim();
        TokenValue tokenValue = holder.tokenManager.getTokenValueByToken(token);

        if (tokenValue == null) {
            log.debug("HardwareLogic token is invalid. Token '{}', '{}'", token, ctx.channel().remoteAddress());
            ctx.writeAndFlush(invalidToken(message.id), ctx.voidPromise());
            return;
        }

        User user = tokenValue.user;
        Device device = tokenValue.device;
        DashBoard dash = tokenValue.dash;

        if (tokenValue.isTemporary()) {
            holder.tokenManager.updateRegularCache(token, tokenValue);
            user.profile.addDevice(dash, device);
            user.lastModifiedTs = System.currentTimeMillis();
        }

        createSessionAndReregister(ctx, user, dash, device, message.id);
    }

    private void createSessionAndReregister(ChannelHandlerContext ctx,
                                            User user, DashBoard dash, Device device, int msgId) {
        HardwareStateHolder hardwareStateHolder = new HardwareStateHolder(user, dash, device);

        ChannelPipeline pipeline = ctx.pipeline();
        pipeline.replace(this, "HHArdwareHandler", new HardwareHandler(holder, hardwareStateHolder));

        Session session = holder.sessionDao.getOrCreateSessionByUser(
                hardwareStateHolder.userKey, ctx.channel().eventLoop());

        if (session.isSameEventLoop(ctx)) {
            completeLogin(ctx.channel(), session, user, dash, device, msgId);
        } else {
            log.debug("Re registering hard channel. {}", ctx.channel());
            ReregisterChannelUtil.reRegisterChannel(ctx, session, channelFuture ->
                    completeLogin(channelFuture.channel(), session, user, dash, device, msgId));
        }
    }

}
