package cc.blynk.server.handlers.common;

import cc.blynk.server.Holder;
import cc.blynk.server.core.dao.FileManager;
import cc.blynk.server.core.dao.ProjectAssignmentDao;
import cc.blynk.server.core.dao.ReportingDiskDao;
import cc.blynk.server.core.dao.SessionDao;
import cc.blynk.server.core.dao.ShareLinkDao;
import cc.blynk.server.core.dao.UserDao;
import cc.blynk.server.core.dao.UserKey;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.Session;
import cc.blynk.server.core.model.auth.ShareLink;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.protocol.exceptions.IllegalCommandException;
import cc.blynk.server.core.protocol.model.messages.StringMessage;
import cc.blynk.server.db.DBManager;
import cc.blynk.utils.AppNameUtil;
import io.netty.channel.ChannelHandlerContext;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import static cc.blynk.server.internal.CommonByteBufUtil.ok;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/1/2015.
 * Modified by Gabriele Lauricella, 2026.
 *
 */
public final class DeleteUserLogic {

    private static final Logger log = LogManager.getLogger(DeleteUserLogic.class);

    private final UserDao userDao;

    private final ReportingDiskDao reportingDiskDao;

    private final FileManager fileManager;

    private final DBManager dbManager;

    private final SessionDao sessionDao;

    private final ProjectAssignmentDao projectAssignments;

    private final ShareLinkDao shareLinks;

    public DeleteUserLogic(Holder holder) {
        this.userDao = holder.userDao;
        this.fileManager = holder.fileManager;
        this.reportingDiskDao = holder.reportingDiskDao;
        this.dbManager = holder.dbManager;
        this.sessionDao = holder.sessionDao;
        this.projectAssignments = holder.projectAssignments;
        this.shareLinks = holder.shareLinks;
    }

    public void messageReceived(ChannelHandlerContext ctx, User user, StringMessage msg) {
        UserKey userKey = new UserKey(user.email, user.appName);
        User removeUser = userDao.delete(userKey);
        if (removeUser == null) {
            throw new IllegalCommandException("Can't find user for removal.");
        }

        fileManager.delete(user.email, user.appName);
        reportingDiskDao.delete(user);
        dbManager.deleteUser(userKey);
        Session session = sessionDao.userSession.remove(userKey);
        //personal share links of his projects stop working, and their apps are disconnected
        for (ShareLink link : shareLinks.removeOwner(user.email)) {
            if (session != null) {
                session.closeSharedAccess(link.token);
            }
        }
        //projects of this user assigned to others: their apps reconnect and reload the profile without them
        for (ProjectAssignment assignment : projectAssignments.removeUser(user.email)) {
            if (assignment.owner.equals(user.email)) {
                sessionDao.closeAppChannelsByUser(new UserKey(assignment.viewer, AppNameUtil.BLYNK));
            }
        }

        log.info("User {} successfully removed.", user.email);
        ctx.writeAndFlush(ok(msg.id), ctx.voidPromise());
    }

}
