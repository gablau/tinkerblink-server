package cc.blynk.server.application.handlers.main.logic;

import cc.blynk.server.Holder;
import cc.blynk.server.application.handlers.main.auth.MobileStateHolder;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.Profile;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.protocol.model.messages.MessageBase;
import cc.blynk.server.core.protocol.model.messages.StringMessage;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.StringUtils;
import io.netty.channel.ChannelHandlerContext;

import java.util.LinkedHashMap;
import java.util.Map;

import static cc.blynk.server.core.model.serialization.JsonParser.gzipDash;
import static cc.blynk.server.core.model.serialization.JsonParser.gzipProfile;
import static cc.blynk.server.core.protocol.enums.Command.LOAD_PROFILE_GZIPPED;
import static cc.blynk.server.internal.CommonByteBufUtil.makeBinaryMessage;
import static cc.blynk.server.internal.CommonByteBufUtil.noData;
import static cc.blynk.server.internal.CommonByteBufUtil.notAllowed;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/1/2015.
 * Modified by Gabriele Lauricella, 2026.
 *
 */
public final class MobileLoadProfileGzippedLogic {

    private MobileLoadProfileGzippedLogic() {
    }

    public static void messageReceived(Holder holder, ChannelHandlerContext ctx,
                                       MobileStateHolder state, StringMessage message) {
        //load all
        int msgId = message.id;

        if (message.body.length() == 0) {
            Profile profile = state.user.profile;
            Map<ProjectAssignment, DashBoard> assigned = assignedDashes(holder, state);
            write(ctx, assigned.isEmpty() ? gzipProfile(profile) : gzipProfile(profile, assigned), msgId);
            return;
        }

        String[] parts = message.body.split(StringUtils.BODY_SEPARATOR_STRING);
        if (parts.length == 1) {
            //load specific by id
            int dashId = Integer.parseInt(message.body);
            DashBoard dash = state.user.profile.getDashByIdOrThrow(dashId);
            write(ctx, gzipDash(dash), msgId);
        } else {
            //loading the preview of a published app: app publishing was removed
            ctx.writeAndFlush(notAllowed(msgId), ctx.voidPromise());
        }
    }

    //the assigned projects that still exist (the owner may have deleted one after the login)
    private static Map<ProjectAssignment, DashBoard> assignedDashes(Holder holder, MobileStateHolder state) {
        Map<ProjectAssignment, DashBoard> result = new LinkedHashMap<>();
        for (ProjectAssignment a : state.assignedDashes.values()) {
            User owner = holder.userDao.getByName(a.owner, AppNameUtil.BLYNK);
            DashBoard dash = owner == null ? null : owner.profile.getDashById(a.dashId);
            if (dash != null) {
                result.put(a, dash);
            }
        }
        return result;
    }

    public static void write(ChannelHandlerContext ctx, byte[] data, int msgId) {
        if (ctx.channel().isWritable()) {
            var outputMsg = makeResponse(data, msgId);
            ctx.writeAndFlush(outputMsg, ctx.voidPromise());
        }
    }

    private static MessageBase makeResponse(byte[] data, int msgId) {
        if (data == null) {
            return noData(msgId);
        }
        return makeBinaryMessage(LOAD_PROFILE_GZIPPED, msgId, data);
    }

}
