package cc.blynk.server.admin.http.api;

import cc.blynk.core.http.BaseHttpHandler;
import cc.blynk.core.http.Response;
import cc.blynk.core.http.annotation.Consumes;
import cc.blynk.core.http.annotation.Context;
import cc.blynk.core.http.annotation.DELETE;
import cc.blynk.core.http.annotation.GET;
import cc.blynk.core.http.annotation.POST;
import cc.blynk.core.http.annotation.PUT;
import cc.blynk.core.http.annotation.Path;
import cc.blynk.core.http.annotation.PathParam;
import cc.blynk.server.Holder;
import cc.blynk.server.admin.http.api.AdminDto.AssignmentInfo;
import cc.blynk.server.admin.http.api.AdminDto.AssignmentRequest;
import cc.blynk.server.admin.http.api.AdminDto.ConfigEntry;
import cc.blynk.server.admin.http.api.AdminDto.CreateUserRequest;
import cc.blynk.server.admin.http.api.AdminDto.DeviceInfo;
import cc.blynk.server.admin.http.api.AdminDto.DeviceToken;
import cc.blynk.server.admin.http.api.AdminDto.DeviceTokenRequest;
import cc.blynk.server.admin.http.api.AdminDto.PasswordRequest;
import cc.blynk.server.admin.http.api.AdminDto.ProjectInfo;
import cc.blynk.server.admin.http.api.AdminDto.ServerStatus;
import cc.blynk.server.admin.http.api.AdminDto.SessionInfo;
import cc.blynk.server.admin.http.api.AdminDto.ShareLinkInfo;
import cc.blynk.server.admin.http.api.AdminDto.ShareLinkRequest;
import cc.blynk.server.admin.http.api.AdminDto.SuperAdminRequest;
import cc.blynk.server.admin.http.api.AdminDto.UserSummary;
import cc.blynk.server.core.dao.SessionDao;
import cc.blynk.server.core.dao.UserKey;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.Session;
import cc.blynk.server.core.model.auth.ShareLink;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.device.Device;
import cc.blynk.server.core.model.device.Status;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.JarUtil;
import cc.blynk.utils.QRCodeUtil;
import cc.blynk.utils.SHA256Util;
import cc.blynk.utils.TokenGeneratorUtil;
import cc.blynk.utils.http.MediaType;
import cc.blynk.utils.properties.ServerProperties;
import cc.blynk.utils.validators.BlynkEmailValidator;
import com.fasterxml.jackson.annotation.JsonAutoDetect;
import com.fasterxml.jackson.annotation.PropertyAccessor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectWriter;
import com.fasterxml.jackson.databind.json.JsonMapper;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.epoll.Epoll;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.handler.ssl.OpenSsl;
import io.netty.util.ReferenceCountUtil;

import java.lang.management.ManagementFactory;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import static cc.blynk.core.http.Response.badRequest;
import static cc.blynk.core.http.Response.notFound;
import static cc.blynk.utils.http.MediaType.APPLICATION_JSON;

/**
 * JSON API of the admin panel, under /admin/api. Only for logged in super admins (session cookie);
 * requests that change something must also carry the X-Requested-With header (CSRF), which
 * other sites cannot add without a CORS preflight that this server never accepts.
 * Every change is written in the log with the admin's email, never with passwords or tokens.
 *
 * Created by Gabriele Lauricella, 2026.
 */
@Path("/api")
@ChannelHandler.Sharable
public class AdminApiLogic extends BaseHttpHandler {

    public static final String CSRF_HEADER = "X-Requested-With";
    public static final String CSRF_VALUE = "blynk-admin";
    static final int MIN_PASSWORD_LENGTH = 8;
    static final int MAX_LINK_NAME_LENGTH = 60;
    private static final int QR_SIZE = 300;
    private static final Pattern DEVICE_TOKEN = Pattern.compile("[A-Za-z0-9_-]{8,64}");

    //property names whose values are secrets: admin.pass, server.ssl.key.pass, ntfy.password, ntfy.token...
    private static final Pattern SECRET_PROPERTY = Pattern.compile("(.*[._])?(pass|password|secret|token|apikey)");
    private static final String JSON = APPLICATION_JSON + ";charset=utf-8";

    //false and 0 are values too: unlike the profile mapper, keep them
    private static final ObjectWriter WRITER = JsonMapper.builder()
            .visibility(PropertyAccessor.ALL, JsonAutoDetect.Visibility.NONE)
            .visibility(PropertyAccessor.FIELD, JsonAutoDetect.Visibility.PUBLIC_ONLY)
            .build()
            .writer();

    private final Holder holder;

    public AdminApiLogic(Holder holder, String rootPath) {
        super(holder, rootPath);
        this.holder = holder;
    }

    @Override
    public boolean process(ChannelHandlerContext ctx, HttpRequest req) {
        if (!req.uri().startsWith(rootPath + "/api/")) {
            return false;
        }
        Response refusal = null;
        if (admin(ctx) == null) {
            refusal = Response.unauthorized("Not logged in.");
        } else if (req.method() != HttpMethod.GET && !CSRF_VALUE.equals(req.headers().get(CSRF_HEADER))) {
            refusal = Response.forbidden("Missing " + CSRF_HEADER + " header.");
        }
        if (refusal == null) {
            return super.process(ctx, req);
        }
        ReferenceCountUtil.release(req);
        ctx.writeAndFlush(refusal);
        return true;
    }

    @GET
    @Path("/session")
    public Response session(@Context ChannelHandlerContext ctx) {
        return json(new SessionInfo(admin(ctx).email));
    }

    @GET
    @Path("/users")
    public Response users() {
        List<UserSummary> result = new ArrayList<>();
        for (User user : holder.userDao.getUsers().values()) {
            result.add(summary(user));
        }
        result.sort(Comparator.comparing(u -> u.email));
        return json(result);
    }

    @POST
    @Consumes(value = MediaType.APPLICATION_JSON)
    @Path("/users")
    public Response createUser(@Context ChannelHandlerContext ctx, CreateUserRequest request) {
        String email = request.email == null ? "" : request.email.trim().toLowerCase(Locale.ROOT);
        if (BlynkEmailValidator.isNotValidEmail(email)) {
            return badRequest("Invalid email address.");
        }
        String passwordError = checkPassword(request.password);
        if (passwordError != null) {
            return badRequest(passwordError);
        }
        if (holder.userDao.isUserExists(email, AppNameUtil.BLYNK)) {
            return badRequest("A user with this email already exists.");
        }

        //same hash the app sends at login
        String hash = SHA256Util.makeHash(request.password, email);
        holder.userDao.add(email, hash, AppNameUtil.BLYNK, request.isSuperAdmin);
        User user = holder.userDao.getByName(email, AppNameUtil.BLYNK);
        if (request.name != null && !request.name.isBlank()) {
            user.name = request.name.trim();
        }
        user.lastModifiedTs = System.currentTimeMillis();

        log.info("Admin {}: created user {}{}.", admin(ctx).email, email,
                request.isSuperAdmin ? " (super admin)" : "");
        return json(summary(user));
    }

    @PUT
    @Consumes(value = MediaType.APPLICATION_JSON)
    @Path("/users/{email}/password")
    public Response changePassword(@Context ChannelHandlerContext ctx,
                                   @PathParam("email") String emailParam,
                                   PasswordRequest request) {
        User user = findUser(emailParam);
        if (user == null) {
            return notFound();
        }
        String passwordError = checkPassword(request.password);
        if (passwordError != null) {
            return badRequest(passwordError);
        }

        user.resetPass(SHA256Util.makeHash(request.password, user.email));
        //the owner's apps must log in with the new password; shared accesses stay connected
        Session session = holder.sessionDao.get(new UserKey(user));
        if (session != null) {
            session.closeOwnerAppChannels();
        }

        log.info("Admin {}: changed the password of {}.", admin(ctx).email, user.email);
        return json(summary(user));
    }

    @PUT
    @Consumes(value = MediaType.APPLICATION_JSON)
    @Path("/users/{email}/superadmin")
    public Response setSuperAdmin(@Context ChannelHandlerContext ctx,
                                  @PathParam("email") String emailParam,
                                  SuperAdminRequest request) {
        User user = findUser(emailParam);
        if (user == null) {
            return notFound();
        }
        User admin = admin(ctx);
        if (!request.isSuperAdmin && user.email.equals(admin.email)) {
            return badRequest("You cannot remove your own admin rights.");
        }

        user.isSuperAdmin = request.isSuperAdmin;
        user.lastModifiedTs = System.currentTimeMillis();

        log.info("Admin {}: {} is {} super admin.",
                admin.email, user.email, request.isSuperAdmin ? "now" : "no longer");
        return json(summary(user));
    }

    @DELETE
    @Path("/users/{email}")
    public Response deleteUser(@Context ChannelHandlerContext ctx, @PathParam("email") String emailParam) {
        User user = findUser(emailParam);
        if (user == null) {
            return notFound();
        }
        User admin = admin(ctx);
        if (user.email.equals(admin.email)) {
            return badRequest("You cannot delete your own user.");
        }

        UserKey userKey = new UserKey(user);
        holder.userDao.delete(userKey);
        //device and share tokens must stop working at once
        for (DashBoard dash : user.profile.dashBoards) {
            holder.tokenManager.deleteDash(dash);
        }
        Session session = holder.sessionDao.userSession.remove(userKey);
        if (session != null) {
            session.closeAll();
        }
        //and the admin panel sessions of the user, if an administrator
        holder.sessionDao.removeAdminSessions(user);
        //the file is moved to the "deleted" folder; a user never saved has no file
        if (!holder.fileManager.delete(user.email, user.appName)) {
            log.debug("No profile file to delete for {}.", user.email);
        }
        holder.reportingDiskDao.delete(user);
        holder.dbManager.deleteUser(userKey);
        //his personal share links (their apps were closed with the session)
        holder.shareLinks.removeOwner(user.email);
        //projects of this user assigned to others: their apps reconnect and reload the profile
        for (ProjectAssignment assignment : holder.projectAssignments.removeUser(user.email)) {
            if (assignment.owner.equals(user.email)) {
                holder.sessionDao.closeAppChannelsByUser(new UserKey(assignment.viewer, AppNameUtil.BLYNK));
            }
        }

        log.info("Admin {}: deleted user {}.", admin.email, user.email);
        return json(new SessionInfo(user.email));
    }

    @GET
    @Path("/users/{email}/projects")
    public Response projects(@PathParam("email") String emailParam) {
        User user = findUser(emailParam);
        if (user == null) {
            return notFound();
        }
        List<ProjectInfo> result = new ArrayList<>();
        for (DashBoard dash : user.profile.dashBoards) {
            List<DeviceInfo> devices = new ArrayList<>();
            for (Device device : dash.devices) {
                devices.add(deviceInfo(user, dash, device));
            }
            result.add(new ProjectInfo(dash.id, dash.name, dash.createdAt, dash.updatedAt, dash.widgets.length,
                    dash.isShared, devices));
        }
        return json(result);
    }

    @GET
    @Path("/users/{email}/projects/{dashId}/devices/{deviceId}/token")
    public Response deviceToken(@Context ChannelHandlerContext ctx,
                                @PathParam("email") String emailParam,
                                @PathParam("dashId") int dashId,
                                @PathParam("deviceId") int deviceId) {
        User user = findUser(emailParam);
        DashBoard dash = user == null ? null : user.profile.getDashById(dashId);
        Device device = dash == null ? null : user.profile.getDeviceById(dash, deviceId);
        if (device == null) {
            return notFound();
        }
        log.info("Admin {}: shown the token of device {} in project {} of {}.",
                admin(ctx).email, deviceId, dashId, user.email);
        return json(new DeviceToken(device.token));
    }

    @POST
    @Path("/users/{email}/projects/{dashId}/devices/{deviceId}/token")
    public Response refreshDeviceToken(@Context ChannelHandlerContext ctx,
                                       @PathParam("email") String emailParam,
                                       @PathParam("dashId") int dashId,
                                       @PathParam("deviceId") int deviceId) {
        User user = findUser(emailParam);
        DashBoard dash = user == null ? null : user.profile.getDashById(dashId);
        Device device = dash == null ? null : user.profile.getDeviceById(dash, deviceId);
        if (device == null) {
            return notFound();
        }

        //as REFRESH_TOKEN from the app: the old token stops working and the device is disconnected
        String token = holder.tokenManager.refreshToken(user, dash, device);
        Session session = holder.sessionDao.get(new UserKey(user));
        if (session != null) {
            session.closeHardwareChannelByDeviceId(dashId, deviceId);
        }

        log.info("Admin {}: new token for device {} in project {} of {}.",
                admin(ctx).email, deviceId, dashId, user.email);
        return json(new DeviceToken(token));
    }

    /**
     * Gives the device a chosen token, for instance the old one of a device already programmed with it
     * (as /admin/users/token/assign of the old panel): the old token stops working.
     */
    @PUT
    @Consumes(value = MediaType.APPLICATION_JSON)
    @Path("/users/{email}/projects/{dashId}/devices/{deviceId}/token")
    public Response setDeviceToken(@Context ChannelHandlerContext ctx,
                                   @PathParam("email") String emailParam,
                                   @PathParam("dashId") int dashId,
                                   @PathParam("deviceId") int deviceId,
                                   DeviceTokenRequest request) {
        User user = findUser(emailParam);
        DashBoard dash = user == null ? null : user.profile.getDashById(dashId);
        Device device = dash == null ? null : user.profile.getDeviceById(dash, deviceId);
        if (device == null) {
            return notFound();
        }
        String token = request.token == null ? "" : request.token.trim();
        if (!DEVICE_TOKEN.matcher(token).matches()) {
            return badRequest("Invalid token: 8 to 64 letters, digits, '-' or '_'.");
        }
        if (token.equals(device.token)) {
            return json(new DeviceToken(token));
        }
        if (holder.tokenManager.getTokenValueByToken(token) != null) {
            return badRequest("This token is already used by another device.");
        }

        holder.tokenManager.assignToken(user, dash, device, token);
        user.lastModifiedTs = System.currentTimeMillis();
        Session session = holder.sessionDao.get(new UserKey(user));
        if (session != null) {
            session.closeHardwareChannelByDeviceId(dashId, deviceId);
        }

        log.info("Admin {}: chosen token for device {} in project {} of {}.",
                admin(ctx).email, deviceId, dashId, user.email);
        return json(new DeviceToken(token));
    }

    @GET
    @Path("/assignments")
    public Response assignments() {
        List<AssignmentInfo> result = new ArrayList<>();
        Map<String, Map<Integer, ProjectAssignment>> activeByViewer = new HashMap<>();
        for (ProjectAssignment a : holder.projectAssignments.getAll()) {
            User owner = holder.userDao.getByName(a.owner, AppNameUtil.BLYNK);
            DashBoard dash = owner == null ? null : owner.profile.getDashById(a.dashId);
            User viewer = holder.userDao.getByName(a.viewer, AppNameUtil.BLYNK);
            boolean active = false;
            if (viewer != null) {
                active = a.equals(activeByViewer
                        .computeIfAbsent(a.viewer, v -> holder.projectAssignments.resolve(viewer, holder.userDao))
                        .get(a.dashId));
            }
            result.add(new AssignmentInfo(a.viewer, a.owner, a.dashId, dash == null ? null : dash.name,
                    a.control, active));
        }
        result.sort(Comparator.comparing((AssignmentInfo i) -> i.viewer).thenComparing(i -> i.owner)
                .thenComparingInt(i -> i.dashId));
        return json(result);
    }

    @POST
    @Consumes(value = MediaType.APPLICATION_JSON)
    @Path("/assignments")
    public Response assign(@Context ChannelHandlerContext ctx, AssignmentRequest request) {
        User viewer = request.viewer == null ? null : findUser(request.viewer);
        User owner = request.owner == null ? null : findUser(request.owner);
        if (viewer == null || owner == null) {
            return badRequest("User not found.");
        }
        if (viewer == owner) {
            return badRequest("A user already sees their own projects.");
        }
        DashBoard dash = owner.profile.getDashById(request.dashId);
        if (dash == null) {
            return badRequest("Project not found.");
        }
        //the app identifies the projects only by id
        if (viewer.profile.getDashById(request.dashId) != null) {
            return badRequest("The user already owns a project with the same id: it cannot be assigned.");
        }
        for (ProjectAssignment a : holder.projectAssignments.getAll()) {
            if (a.viewer.equals(viewer.email) && a.dashId == request.dashId && !a.owner.equals(owner.email)) {
                return badRequest("Another project with the same id is already assigned to the user.");
            }
        }

        ProjectAssignment assignment = new ProjectAssignment(viewer.email, owner.email, dash.id, request.control);
        holder.projectAssignments.put(assignment);
        //the viewer's apps reconnect and load the profile with the project
        holder.sessionDao.closeAppChannelsByUser(new UserKey(viewer));

        log.info("Admin {}: project {} of {} assigned to {} ({}).", admin(ctx).email, dash.id, owner.email,
                viewer.email, request.control ? "control" : "view only");
        return json(new AssignmentInfo(viewer.email, owner.email, dash.id, dash.name, request.control, true));
    }

    @DELETE
    @Path("/assignments/{viewer}/{owner}/{dashId}")
    public Response unassign(@Context ChannelHandlerContext ctx,
                             @PathParam("viewer") String viewerParam,
                             @PathParam("owner") String ownerParam,
                             @PathParam("dashId") int dashId) {
        String viewer = decodeEmail(viewerParam);
        String owner = decodeEmail(ownerParam);
        if (!holder.projectAssignments.remove(viewer, owner, dashId)) {
            return notFound();
        }
        holder.sessionDao.closeAppChannelsByUser(new UserKey(viewer, AppNameUtil.BLYNK));

        log.info("Admin {}: project {} of {} no longer assigned to {}.", admin(ctx).email, dashId, owner, viewer);
        return json(new SessionInfo(viewer));
    }

    @GET
    @Path("/sharelinks")
    public Response shareLinks() {
        List<ShareLinkInfo> result = new ArrayList<>();
        for (ShareLink link : holder.shareLinks.getAll()) {
            result.add(shareLinkInfo(link));
        }
        result.sort(Comparator.comparing((ShareLinkInfo i) -> i.owner).thenComparingInt(i -> i.dashId)
                .thenComparingLong(i -> i.createdAt));
        return json(result);
    }

    @POST
    @Consumes(value = MediaType.APPLICATION_JSON)
    @Path("/sharelinks")
    public Response createShareLink(@Context ChannelHandlerContext ctx, ShareLinkRequest request) {
        User owner = request.owner == null ? null : findUser(request.owner);
        if (owner == null) {
            return badRequest("User not found.");
        }
        DashBoard dash = owner.profile.getDashById(request.dashId);
        if (dash == null) {
            return badRequest("Project not found.");
        }
        String name = request.name == null ? "" : request.name.trim();
        if (name.isEmpty() || name.length() > MAX_LINK_NAME_LENGTH) {
            return badRequest("Enter who the link is for (at most " + MAX_LINK_NAME_LENGTH + " characters).");
        }

        ShareLink link = new ShareLink(TokenGeneratorUtil.generateNewToken(), owner.email, dash.id, name,
                request.control, System.currentTimeMillis());
        holder.shareLinks.add(link);

        log.info("Admin {}: created share {}.", admin(ctx).email, link);
        return json(shareLinkInfo(link));
    }

    @DELETE
    @Path("/sharelinks/{token}")
    public Response deleteShareLink(@Context ChannelHandlerContext ctx, @PathParam("token") String token) {
        ShareLink link = holder.shareLinks.remove(token);
        if (link == null) {
            return notFound();
        }
        //the apps opened with the link are disconnected at once
        Session session = holder.sessionDao.get(new UserKey(link.owner, AppNameUtil.BLYNK));
        if (session != null) {
            session.closeSharedAccess(link.token);
        }

        log.info("Admin {}: revoked share {}.", admin(ctx).email, link);
        return json(new SessionInfo(link.owner));
    }

    @GET
    @Path("/sharelinks/{token}/qr")
    public Response shareLinkQr(@PathParam("token") String token) {
        ShareLink link = holder.shareLinks.getByToken(token);
        if (link == null) {
            return notFound();
        }
        return Response.ok(QRCodeUtil.png(shareLinkUrl(link), QR_SIZE), "image/png");
    }

    /**
     * Text of the QR of a shared project, as the original app writes it (Uri.Builder):
     * blynk://token/projpriv/TOKEN?username=OWNER&amp;server=HOST&amp;port=PORT&amp;dashId=ID&amp;dashTitle=NAME
     */
    String shareLinkUrl(ShareLink link) {
        User owner = holder.userDao.getByName(link.owner, AppNameUtil.BLYNK);
        DashBoard dash = owner == null ? null : owner.profile.getDashById(link.dashId);
        String title = dash == null || dash.name == null ? "" : dash.name;
        return "blynk://token/projpriv/" + link.token
                + "?username=" + encodeQueryValue(link.owner)
                + "&server=" + encodeQueryValue(holder.props.getShareQrHost())
                + "&port=" + holder.props.getShareQrPort()
                + "&dashId=" + link.dashId
                + "&dashTitle=" + encodeQueryValue(title);
    }

    //as android.net.Uri: spaces as %20
    static String encodeQueryValue(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private ShareLinkInfo shareLinkInfo(ShareLink link) {
        User owner = holder.userDao.getByName(link.owner, AppNameUtil.BLYNK);
        DashBoard dash = owner == null ? null : owner.profile.getDashById(link.dashId);
        Session session = holder.sessionDao.get(new UserKey(link.owner, AppNameUtil.BLYNK));
        return new ShareLinkInfo(link.token, link.owner, link.dashId, dash == null ? null : dash.name, link.name,
                link.control, link.createdAt, session == null ? 0 : session.countSharedAccess(link.token),
                shareLinkUrl(link));
    }

    @GET
    @Path("/devices")
    public Response devices() {
        List<DeviceInfo> result = new ArrayList<>();
        for (User user : holder.userDao.getUsers().values()) {
            for (DashBoard dash : user.profile.dashBoards) {
                for (Device device : dash.devices) {
                    result.add(deviceInfo(user, dash, device));
                }
            }
        }
        result.sort(Comparator.comparing((DeviceInfo d) -> d.owner)
                .thenComparingInt(d -> d.projectId).thenComparingInt(d -> d.id));
        return json(result);
    }

    @GET
    @Path("/status")
    public Response status() {
        int apps = 0;
        int devices = 0;
        for (Session session : holder.sessionDao.userSession.values()) {
            apps += session.appChannels.size();
            devices += session.hardwareChannels.size();
        }
        ServerProperties props = holder.props;
        Runtime runtime = Runtime.getRuntime();
        long startedAt = ManagementFactory.getRuntimeMXBean().getStartTime();
        String ntfyUrl = props.getNtfyUrl();
        return json(new ServerStatus(
                JarUtil.getServerVersion(),
                Runtime.version().toString(),
                startedAt,
                System.currentTimeMillis() - startedAt,
                runtime.totalMemory() - runtime.freeMemory(),
                runtime.maxMemory(),
                holder.userDao.getUsers().size(),
                apps,
                devices,
                OpenSsl.isAvailable(),
                Epoll.isAvailable(),
                props.isRegistrationAllowed(),
                ntfyUrl != null && !ntfyUrl.isBlank(),
                props.isDBEnabled()));
    }

    @GET
    @Path("/config")
    public Response config() {
        List<ConfigEntry> result = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : holder.props.entrySet()) {
            String name = String.valueOf(entry.getKey());
            String value = String.valueOf(entry.getValue());
            boolean secret = isSecret(name);
            //an empty secret is shown as empty: it tells that it is not set
            result.add(new ConfigEntry(name, secret && !value.isEmpty() ? "********" : value, secret));
        }
        result.sort(Comparator.comparing(c -> c.name));
        return json(result);
    }

    static boolean isSecret(String propertyName) {
        return SECRET_PROPERTY.matcher(propertyName.toLowerCase(Locale.ROOT)).matches();
    }

    static String checkPassword(String password) {
        if (password == null || password.length() < MIN_PASSWORD_LENGTH) {
            return "The password must be at least " + MIN_PASSWORD_LENGTH + " characters long.";
        }
        return null;
    }

    //email from the path: percent-decoded, without turning '+' into a space (it is valid in emails)
    static String decodeEmail(String pathValue) {
        String decoded = URLDecoder.decode(pathValue.replace("+", "%2B"), StandardCharsets.UTF_8);
        return decoded.trim().toLowerCase(Locale.ROOT);
    }

    private User findUser(String emailParam) {
        return holder.userDao.getByName(decodeEmail(emailParam), AppNameUtil.BLYNK);
    }

    private static User admin(ChannelHandlerContext ctx) {
        return ctx.channel().attr(SessionDao.userAttributeKey).get();
    }

    private UserSummary summary(User user) {
        int devices = 0;
        int online = 0;
        for (DashBoard dash : user.profile.dashBoards) {
            for (Device device : dash.devices) {
                devices++;
                if (device.status == Status.ONLINE) {
                    online++;
                }
            }
        }
        Session session = holder.sessionDao.get(new UserKey(user));
        int apps = session == null ? 0 : session.countOwnerAppChannels();
        return new UserSummary(user.email, user.appName, user.name, user.isSuperAdmin,
                user.profile.dashBoards.length, devices, online, user.lastLoggedAt, user.lastLoggedIP,
                user.lastModifiedTs, apps);
    }

    private static DeviceInfo deviceInfo(User user, DashBoard dash, Device device) {
        var info = device.hardwareInfo;
        return new DeviceInfo(user.email, dash.id, dash.name, device.id, device.name,
                device.boardType == null ? null : device.boardType.label,
                device.connectionType == null ? null : device.connectionType.name(),
                device.status == Status.ONLINE, device.connectTime, device.disconnectTime,
                device.dataReceivedAt, device.lastLoggedIP,
                info == null ? null : info.blynkVersion,
                info == null ? null : info.version,
                device.token != null);
    }

    private static Response json(Object body) {
        try {
            return Response.ok(WRITER.writeValueAsString(body), JSON);
        } catch (JsonProcessingException e) {
            log.error("Error writing admin API answer.", e);
            return Response.serverError("Error writing the answer.");
        }
    }

}
