package cc.blynk.server.application.handlers.main.logic;

import cc.blynk.server.Holder;
import cc.blynk.server.application.handlers.main.auth.MobileStateHolder;
import cc.blynk.server.application.handlers.main.logic.dashboard.device.MobileGetDevicesLogic;
import cc.blynk.server.application.handlers.main.logic.dashboard.widget.MobileGetWidgetLogic;
import cc.blynk.server.application.handlers.main.logic.graph.MobileGetEnhancedGraphDataLogic;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.Session;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.server.core.protocol.model.messages.StringMessage;
import cc.blynk.utils.AppNameUtil;
import com.fasterxml.jackson.databind.JsonNode;
import io.netty.channel.ChannelHandlerContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import static cc.blynk.server.core.model.widgets.MobileSyncWidget.ANY_TARGET;
import static cc.blynk.server.core.protocol.enums.Command.ACTIVATE_DASHBOARD;
import static cc.blynk.server.core.protocol.enums.Command.ADD_PUSH_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.APP_SYNC;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_DASH;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_DEVICE;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_REPORT;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_TAG;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_TILE_TEMPLATE;
import static cc.blynk.server.core.protocol.enums.Command.CREATE_WIDGET;
import static cc.blynk.server.core.protocol.enums.Command.DEACTIVATE_DASHBOARD;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_DASH;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_DEVICE;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_DEVICE_DATA;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_ENHANCED_GRAPH_DATA;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_REPORT;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_TAG;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_TILE_TEMPLATE;
import static cc.blynk.server.core.protocol.enums.Command.DELETE_WIDGET;
import static cc.blynk.server.core.protocol.enums.Command.EMAIL;
import static cc.blynk.server.core.protocol.enums.Command.EXPORT_GRAPH_DATA;
import static cc.blynk.server.core.protocol.enums.Command.EXPORT_REPORT;
import static cc.blynk.server.core.protocol.enums.Command.GET_CLONE_CODE;
import static cc.blynk.server.core.protocol.enums.Command.GET_DEVICES;
import static cc.blynk.server.core.protocol.enums.Command.GET_ENHANCED_GRAPH_DATA;
import static cc.blynk.server.core.protocol.enums.Command.GET_PROVISION_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.GET_SHARE_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.GET_TAGS;
import static cc.blynk.server.core.protocol.enums.Command.GET_WIDGET;
import static cc.blynk.server.core.protocol.enums.Command.HARDWARE;
import static cc.blynk.server.core.protocol.enums.Command.HARDWARE_RESEND_FROM_BLUETOOTH;
import static cc.blynk.server.core.protocol.enums.Command.LOAD_PROFILE_GZIPPED;
import static cc.blynk.server.core.protocol.enums.Command.MOBILE_GET_DEVICE;
import static cc.blynk.server.core.protocol.enums.Command.REFRESH_SHARE_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.REFRESH_TOKEN;
import static cc.blynk.server.core.protocol.enums.Command.SET_WIDGET_PROPERTY;
import static cc.blynk.server.core.protocol.enums.Command.SHARING;
import static cc.blynk.server.core.protocol.enums.Command.UPDATE_DASH;
import static cc.blynk.server.core.protocol.enums.Command.UPDATE_DEVICE;
import static cc.blynk.server.core.protocol.enums.Command.UPDATE_PROJECT_SETTINGS;
import static cc.blynk.server.core.protocol.enums.Command.UPDATE_REPORT;
import static cc.blynk.server.core.protocol.enums.Command.UPDATE_TAG;
import static cc.blynk.server.core.protocol.enums.Command.UPDATE_TILE_TEMPLATE;
import static cc.blynk.server.core.protocol.enums.Command.UPDATE_WIDGET;
import static cc.blynk.server.core.protocol.handlers.DefaultExceptionHandler.handleGeneralException;
import static cc.blynk.server.internal.CommonByteBufUtil.notAllowed;
import static cc.blynk.server.internal.CommonByteBufUtil.ok;

/**
 * Commands of an app on a project of another user assigned to it (ProjectAssignment).
 * The app sees the project as one of its own; here the commands run on the owner's project:
 * values, charts and syncs always, widget commands to the devices only with control,
 * never changes to the project, its devices or its history (answered NOT_ALLOWED).
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class MobileAssignedProjectLogic {

    private static final Logger log = LogManager.getLogger(MobileAssignedProjectLogic.class);

    private final Holder holder;
    private final MobileHardwareLogic hardwareLogic;

    public MobileAssignedProjectLogic(Holder holder, MobileHardwareLogic hardwareLogic) {
        this.holder = holder;
        this.hardwareLogic = hardwareLogic;
    }

    /**
     * Id of the project a command refers to, null for the commands without a project.
     */
    public static Integer dashIdOf(StringMessage message) {
        switch (message.command) {
            case CREATE_DASH :
            case UPDATE_DASH :
                return dashIdOfJson(message.body);
            case HARDWARE :
            case APP_SYNC :
            case ACTIVATE_DASHBOARD :
            case DEACTIVATE_DASHBOARD :
            case LOAD_PROFILE_GZIPPED :
            case GET_ENHANCED_GRAPH_DATA :
            case DELETE_ENHANCED_GRAPH_DATA :
            case EXPORT_GRAPH_DATA :
            case DELETE_DEVICE_DATA :
            case ADD_PUSH_TOKEN :
            case DELETE_DASH :
            case CREATE_WIDGET :
            case UPDATE_WIDGET :
            case DELETE_WIDGET :
            case GET_WIDGET :
            case CREATE_TILE_TEMPLATE :
            case UPDATE_TILE_TEMPLATE :
            case DELETE_TILE_TEMPLATE :
            case UPDATE_PROJECT_SETTINGS :
            case CREATE_DEVICE :
            case UPDATE_DEVICE :
            case DELETE_DEVICE :
            case GET_DEVICES :
            case MOBILE_GET_DEVICE :
            case CREATE_TAG :
            case UPDATE_TAG :
            case DELETE_TAG :
            case GET_TAGS :
            case REFRESH_TOKEN :
            case SHARING :
            case GET_SHARE_TOKEN :
            case REFRESH_SHARE_TOKEN :
            case GET_CLONE_CODE :
            case SET_WIDGET_PROPERTY :
            case HARDWARE_RESEND_FROM_BLUETOOTH :
            case GET_PROVISION_TOKEN :
            case EMAIL :
            case CREATE_REPORT :
            case UPDATE_REPORT :
            case DELETE_REPORT :
            case EXPORT_REPORT :
                return leadingInt(message.body);
            default :
                return null;
        }
    }

    //"123", "123-0 vw 1 1", "123\0..."
    static Integer leadingInt(String body) {
        int end = 0;
        if (end < body.length() && body.charAt(end) == '-') {
            end++;
        }
        while (end < body.length() && Character.isDigit(body.charAt(end)) && end < 11) {
            end++;
        }
        try {
            return Integer.valueOf(body.substring(0, end));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    //CREATE_DASH may start with "no_token\0"
    private static Integer dashIdOfJson(String body) {
        int json = body.indexOf('{');
        if (json < 0) {
            return null;
        }
        try {
            JsonNode id = JsonParser.MAPPER.readTree(body.substring(json)).get("id");
            return id != null && id.canConvertToInt() ? id.intValue() : null;
        } catch (Exception e) {
            return null;
        }
    }

    private static boolean isAllowed(short command, ProjectAssignment assignment) {
        switch (command) {
            case APP_SYNC :
            case ACTIVATE_DASHBOARD :
            case DEACTIVATE_DASHBOARD :
            case LOAD_PROFILE_GZIPPED :
            case GET_ENHANCED_GRAPH_DATA :
            case GET_WIDGET :
            case GET_DEVICES :
            case ADD_PUSH_TOKEN :
                return true;
            case HARDWARE :
                return assignment.control;
            default :
                return false;
        }
    }

    public void messageReceived(ChannelHandlerContext ctx, MobileStateHolder viewer,
                                ProjectAssignment assignment, StringMessage message) {
        User owner = holder.userDao.getByName(assignment.owner, AppNameUtil.BLYNK);
        DashBoard dash = owner == null ? null : owner.profile.getDashById(assignment.dashId);
        if (dash == null || !isAllowed(message.command, assignment)) {
            log.debug("{}: command {} on assigned project {} refused.", viewer.user.email, message.command, assignment);
            ctx.writeAndFlush(notAllowed(message.id), ctx.voidPromise());
            return;
        }

        MobileStateHolder ownerState = new MobileStateHolder(owner, viewer.version);
        Session ownerSession = holder.sessionDao.getOrCreateSessionByUser(ownerState.userKey,
                ctx.channel().eventLoop());
        //the owner's profile is changed only from the thread of the owner's session, as for his own apps
        ownerSession.initialEventLoop.execute(() -> {
            try {
                run(ctx, ownerState, assignment, dash, message);
            } catch (Exception e) {
                handleGeneralException(ctx, e);
            }
        });
    }

    private void run(ChannelHandlerContext ctx, MobileStateHolder ownerState, ProjectAssignment assignment,
                     DashBoard dash, StringMessage message) {
        User owner = ownerState.user;
        switch (message.command) {
            case HARDWARE :
                hardwareLogic.messageReceived(ctx, ownerState, message);
                break;
            case APP_SYNC :
                MobileSyncLogic.messageReceived(ctx, ownerState, message);
                break;
            case ACTIVATE_DASHBOARD :
                if (assignment.control) {
                    //as the owner pressing play: widget commands reach the devices only on an active project
                    MobileActivateDashboardLogic.messageReceived(holder, ctx, ownerState, message);
                } else {
                    ctx.write(ok(message.id), ctx.voidPromise());
                }
                owner.profile.sendAppSyncs(dash, ctx.channel(), ANY_TARGET);
                ctx.flush();
                break;
            case DEACTIVATE_DASHBOARD :
                //the owner or other users may still be using it
                ctx.writeAndFlush(ok(message.id), ctx.voidPromise());
                break;
            case LOAD_PROFILE_GZIPPED :
                MobileLoadProfileGzippedLogic.write(ctx, JsonParser.gzipAssignedDash(assignment, dash), message.id);
                break;
            case GET_ENHANCED_GRAPH_DATA :
                MobileGetEnhancedGraphDataLogic.messageReceived(holder, ctx, ownerState, message);
                break;
            case GET_WIDGET :
                MobileGetWidgetLogic.messageReceived(ctx, ownerState, message);
                break;
            case GET_DEVICES :
                MobileGetDevicesLogic.messageReceived(ctx, owner, message, false);
                break;
            case ADD_PUSH_TOKEN :
                //sent by the app for the projects with a Notification widget: the owner's widget must not
                //change, and push notifications go through ntfy anyway
                ctx.writeAndFlush(ok(message.id), ctx.voidPromise());
                break;
            default :
                ctx.writeAndFlush(notAllowed(message.id), ctx.voidPromise());
                break;
        }
    }

}
