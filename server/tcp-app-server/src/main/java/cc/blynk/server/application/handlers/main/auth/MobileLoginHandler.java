package cc.blynk.server.application.handlers.main.auth;

import cc.blynk.server.Holder;
import cc.blynk.server.application.handlers.main.MobileHandler;
import cc.blynk.server.application.handlers.main.MobileResetPasswordHandler;
import cc.blynk.server.application.handlers.sharing.auth.MobileShareLoginHandler;
import cc.blynk.server.common.handlers.UserNotLoggedHandler;
import cc.blynk.server.core.ClientIp;
import cc.blynk.server.core.dao.UserKey;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.Session;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.protocol.model.messages.appllication.LoginMessage;
import cc.blynk.server.internal.ReregisterChannelUtil;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.SHA256Util;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.DefaultChannelPipeline;
import io.netty.channel.SimpleChannelInboundHandler;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static cc.blynk.server.core.protocol.enums.Command.BLYNK_INTERNAL;
import static cc.blynk.server.core.protocol.enums.Command.OUTDATED_APP_NOTIFICATION;
import static cc.blynk.server.core.protocol.handlers.DefaultExceptionHandler.handleGeneralException;
import static cc.blynk.server.internal.CommonByteBufUtil.facebookUserLoginWithPass;
import static cc.blynk.server.internal.CommonByteBufUtil.illegalCommand;
import static cc.blynk.server.internal.CommonByteBufUtil.makeASCIIStringMessage;
import static cc.blynk.server.internal.CommonByteBufUtil.notAllowed;
import static cc.blynk.server.internal.CommonByteBufUtil.notAuthenticated;
import static cc.blynk.server.internal.CommonByteBufUtil.notRegistered;
import static cc.blynk.server.internal.CommonByteBufUtil.ok;
import static cc.blynk.utils.StringUtils.BODY_SEPARATOR_STRING;


/**
 * Handler responsible for managing apps login messages.
 * Initializes netty channel with a state tied with user.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/1/2015.
 * Modified by Gabriele Lauricella, 2026.
 *
 */
@ChannelHandler.Sharable
public class MobileLoginHandler extends SimpleChannelInboundHandler<LoginMessage> {

    private static final Logger log = LogManager.getLogger(MobileLoginHandler.class);

    private final Holder holder;
    private final boolean allowStoreIp;

    public MobileLoginHandler(Holder holder) {
        this.holder = holder;
        this.allowStoreIp = holder.props.getAllowStoreIp();
    }

    private static void cleanPipeline(DefaultChannelPipeline pipeline) {
        pipeline.removeIfExists(MobileLoginHandler.class);
        pipeline.removeIfExists(UserNotLoggedHandler.class);
        pipeline.removeIfExists(MobileGetServerHandler.class);
        pipeline.removeIfExists(MobileRegisterHandler.class);
        pipeline.removeIfExists(MobileShareLoginHandler.class);
        pipeline.removeIfExists(MobileResetPasswordHandler.class);
    }

    @Override
    protected void channelRead0(ChannelHandlerContext ctx, LoginMessage message) {
        String[] messageParts = message.body.split(BODY_SEPARATOR_STRING);

        if (messageParts.length < 2) {
            log.error("Wrong income message format.");
            ctx.writeAndFlush(illegalCommand(message.id), ctx.voidPromise());
            return;
        }

        ///.trim() is not used for back compatibility
        String email = messageParts[0].toLowerCase();

        Version version = messageParts.length > 3
                ? new Version(messageParts[2], messageParts[3])
                : Version.UNKNOWN_VERSION;

        if (messageParts.length == 5) {
            if (AppNameUtil.FACEBOOK.equals(messageParts[4])) {
                log.warn("Facebook login for '{}' refused: it is no longer supported.", email);
                ctx.writeAndFlush(notAllowed(message.id), ctx.voidPromise());
            } else {
                String appName = messageParts[4];
                blynkLogin(ctx, message.id, email, messageParts[1], version, appName);
            }
        } else {
            //todo this is for back compatibility
            blynkLogin(ctx, message.id, email, messageParts[1], version, AppNameUtil.BLYNK);
        }
    }

    private void blynkLogin(ChannelHandlerContext ctx, int msgId, String email, String pass,
                            Version version, String appName) {
        var ip = ClientIp.of(ctx.channel());
        var limiter = holder.loginAttemptLimiter;
        if (limiter.isBlocked(ip)) {
            log.warn("Login of '{}' refused: {} is blocked after too many failed logins.", email, ip);
            ctx.writeAndFlush(notAllowed(msgId), ctx.voidPromise());
            return;
        }

        var user = holder.userDao.getByName(email, appName);

        if (user == null) {
            log.warn("User '{}' not registered. {}", email, ip);
            limiter.failed(ip, "app login");
            ctx.writeAndFlush(notRegistered(msgId), ctx.voidPromise());
            return;
        }

        if (user.pass == null) {
            log.warn("Facebook user '{}' tries to login with pass. {}", email, ip);
            limiter.failed(ip, "app login");
            ctx.writeAndFlush(facebookUserLoginWithPass(msgId), ctx.voidPromise());
            return;
        }

        if (!SHA256Util.isSameHash(user.pass, pass)) {
            log.warn("User '{}' credentials are wrong. {}", email, ip);
            limiter.failed(ip, "app login");
            ctx.writeAndFlush(notAuthenticated(msgId), ctx.voidPromise());
            return;
        }

        limiter.succeeded(ip);
        login(ctx, msgId, user, version);
    }

    private void login(ChannelHandlerContext ctx, int messageId, User user, Version version) {
        var pipeline = (DefaultChannelPipeline) ctx.pipeline();
        cleanPipeline(pipeline);

        var appStateHolder = new MobileStateHolder(user, version);
        pipeline.addLast("AAppHandler", new MobileHandler(holder, appStateHolder));

        var channel = ctx.channel();

        //todo back compatibility code. remove in future.
        if (user.region == null || user.region.isEmpty()) {
            user.region = holder.props.region;
        }

        var session = holder.sessionDao.getOrCreateSessionByUser(appStateHolder.userKey, channel.eventLoop());
        if (session.isSameEventLoop(channel)) {
            completeLogin(channel, session, appStateHolder, messageId, version);
        } else {
            log.debug("Re registering app channel. {}", ctx.channel());
            ReregisterChannelUtil.reRegisterChannel(ctx, session, channelFuture ->
                    completeLogin(channelFuture.channel(), session, appStateHolder, messageId, version));
        }
    }

    private void completeLogin(Channel channel, Session session, MobileStateHolder state, int msgId,
                               Version version) {
        var user = state.user;
        if (allowStoreIp) {
            user.lastLoggedIP = ClientIp.of(channel);
        }
        user.lastLoggedAt = System.currentTimeMillis();

        session.addAppChannel(channel);
        addAssignedProjects(channel, state);
        channel.writeAndFlush(ok(msgId), channel.voidPromise());
        for (DashBoard dashBoard : user.profile.dashBoards) {
            if (dashBoard.isAppConnectedOn && dashBoard.isActive) {
                log.trace("{}-{}. Sending App Connected event to hardware for project {}.",
                        user.email, user.appName, dashBoard.id);
                session.sendMessageToHardware(dashBoard.id, BLYNK_INTERNAL, 7777, "acon");
            }
        }

        if (version.isOutdated()) {
            channel.writeAndFlush(
                    makeASCIIStringMessage(OUTDATED_APP_NOTIFICATION, msgId,
                            "Your app is outdated. Please update to the latest app version. "
                                    + "Ignoring this notice may affect your projects."),
                    channel.voidPromise());
        }

        log.info("{} {}-app ({}) joined.", user.email, user.appName, version);
    }

    /**
     * Projects of other users assigned to this one: the app gets them with the profile, and this
     * connection joins the owners' sessions as a viewer of those projects only.
     */
    private void addAssignedProjects(Channel channel, MobileStateHolder state) {
        Map<Integer, ProjectAssignment> assigned = holder.projectAssignments.resolve(state.user, holder.userDao);
        state.assignedDashes = assigned;
        if (assigned.isEmpty()) {
            return;
        }
        Map<String, Set<Integer>> byOwner = new HashMap<>();
        for (ProjectAssignment a : assigned.values()) {
            byOwner.computeIfAbsent(a.owner, k -> new HashSet<>()).add(a.dashId);
        }
        for (Map.Entry<String, Set<Integer>> entry : byOwner.entrySet()) {
            Session ownerSession = holder.sessionDao.getOrCreateSessionByUser(
                    new UserKey(entry.getKey(), AppNameUtil.BLYNK), channel.eventLoop());
            ownerSession.addViewerChannel(channel, entry.getValue());
        }
        log.info("{} sees {} assigned projects.", state.user.email, assigned.size());
    }

    @Override
    public void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) {
        handleGeneralException(ctx, cause);
    }

}
