package cc.blynk.server.db;

import cc.blynk.server.core.BlockingIOProcessor;
import cc.blynk.server.core.dao.UserKey;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.Profile;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.DateTimeUtils;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Map;
import java.util.TimeZone;
import java.util.UUID;
import java.util.concurrent.ConcurrentMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 19.02.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public class DBManagerTest {

    private static DBManager dbManager;
    private static BlockingIOProcessor blockingIOProcessor;
    private static final Calendar UTC = Calendar.getInstance(TimeZone.getTimeZone("UTC"));

    @BeforeClass
    public static void init() throws Exception {
        blockingIOProcessor = new BlockingIOProcessor(4, 10000);
        dbManager = new DBManager("db-test.properties", blockingIOProcessor, true);
        assertNotNull(dbManager.getConnection());
    }

    @AfterClass
    public static void close() {
        dbManager.close();
    }

    @Before
    public void cleanAll() throws Exception {
        //clean everything just in case
        dbManager.executeSQL("DELETE FROM users");
    }

    @Test
    public void test() throws Exception {
        assertNotNull(dbManager.getConnection());
    }

    @Test
    public void testDbVersion() throws Exception {
        int dbVersion = dbManager.userDBDao.getDBVersion();
        assertTrue(dbVersion >= 90500);
    }

    @Test
    public void testUpsertForDifferentApps() throws Exception {
        ArrayList<User> users = new ArrayList<>();
        users.add(new User("test1@gmail.com", "pass", "testapp2", "local", "127.0.0.1", false, false));
        users.add(new User("test1@gmail.com", "pass", "testapp1", "local", "127.0.0.1", false, false));
        dbManager.userDBDao.save(users);
        ConcurrentMap<UserKey, User> dbUsers = dbManager.userDBDao.getAllUsers("local");
        assertEquals(2, dbUsers.size());
    }

    @Test
    public void testUpsertAndSelect() throws Exception {
        ArrayList<User> users = new ArrayList<>();
        for (int i = 0; i < 10000; i++) {
            users.add(new User("test" + i + "@gmail.com", "pass", AppNameUtil.BLYNK, "local", "127.0.0.1", false, false));
        }
        //dbManager.saveUsers(users);
        dbManager.userDBDao.save(users);

        ConcurrentMap<UserKey, User> dbUsers = dbManager.userDBDao.getAllUsers("local");
        System.out.println("Records : " + dbUsers.size());
    }

    @Test
    public void testUpsertUser() throws Exception {
        ArrayList<User> users = new ArrayList<>();
        User user = new User("test@gmail.com", "pass", AppNameUtil.BLYNK, "local", "127.0.0.1", false, false);
        user.name = "123";
        user.lastModifiedTs = 0;
        user.lastLoggedAt = 1;
        user.lastLoggedIP = "127.0.0.1";
        users.add(user);
        user = new User("test@gmail.com", "pass", AppNameUtil.BLYNK, "local", "127.0.0.1", false, false);
        user.lastModifiedTs = 0;
        user.lastLoggedAt = 1;
        user.lastLoggedIP = "127.0.0.1";
        user.name = "123";
        users.add(user);
        user = new User("test2@gmail.com", "pass", AppNameUtil.BLYNK, "local", "127.0.0.1", false, false);
        user.lastModifiedTs = 0;
        user.lastLoggedAt = 1;
        user.lastLoggedIP = "127.0.0.1";
        user.name = "123";
        users.add(user);

        dbManager.userDBDao.save(users);

        try (Connection connection = dbManager.getConnection();
             Statement statement = connection.createStatement();
             ResultSet rs = statement.executeQuery("select * from users where email = 'test@gmail.com'")) {
            while (rs.next()) {
                assertEquals("test@gmail.com", rs.getString("email"));
                assertEquals(AppNameUtil.BLYNK, rs.getString("appName"));
                assertEquals("local", rs.getString("region"));
                assertEquals("123", rs.getString("name"));
                assertEquals("pass", rs.getString("pass"));
                assertEquals(0, rs.getTimestamp("last_modified", DateTimeUtils.UTC_CALENDAR).getTime());
                assertEquals(1, rs.getTimestamp("last_logged", DateTimeUtils.UTC_CALENDAR).getTime());
                assertEquals("127.0.0.1", rs.getString("last_logged_ip"));
                assertFalse(rs.getBoolean("is_facebook_user"));
                assertFalse(rs.getBoolean("is_super_admin"));
                assertEquals(2000, rs.getInt("energy"));

                assertEquals("{}", rs.getString("json"));
            }
            connection.commit();
        }
    }

    @Test
    public void testUpsertUserFieldUpdated() throws Exception {
        ArrayList<User> users = new ArrayList<>();
        User user = new User("test@gmail.com", "pass", AppNameUtil.BLYNK, "local", "127.0.0.1", false, false);
        user.lastModifiedTs = 0;
        user.lastLoggedAt = 1;
        user.lastLoggedIP = "127.0.0.1";
        users.add(user);

        dbManager.userDBDao.save(users);

        users = new ArrayList<>();
        user = new User("test@gmail.com", "pass2", AppNameUtil.BLYNK, "local2", "127.0.0.1", true, true);
        user.name = "1234";
        user.lastModifiedTs = 1;
        user.lastLoggedAt = 2;
        user.lastLoggedIP = "127.0.0.2";
        user.energy = 1000;
        user.profile = new Profile();
        DashBoard dash = new DashBoard();
        dash.id = 1;
        dash.name = "123";
        user.profile.dashBoards = new DashBoard[]{dash};

        users.add(user);

        dbManager.userDBDao.save(users);

        ConcurrentMap<UserKey, User>  persistent = dbManager.userDBDao.getAllUsers("local2");

        user = persistent.get(new UserKey("test@gmail.com", AppNameUtil.BLYNK));

        assertEquals("test@gmail.com", user.email);
        assertEquals(AppNameUtil.BLYNK, user.appName);
        assertEquals("local2", user.region);
        assertEquals("pass2", user.pass);
        assertEquals("1234", user.name);
        assertEquals("127.0.0.1", user.ip);
        assertEquals(1, user.lastModifiedTs);
        assertEquals(2, user.lastLoggedAt);
        assertEquals("127.0.0.2", user.lastLoggedIP);
        assertTrue(user.isFacebookUser);
        assertTrue(user.isSuperAdmin);
        assertEquals(1000, user.energy);

        assertEquals("{\"dashBoards\":[{\"id\":1,\"parentId\":-1,\"isPreview\":false,\"name\":\"123\",\"createdAt\":0,\"updatedAt\":0,\"theme\":\"Blynk\",\"keepScreenOn\":false,\"isAppConnectedOn\":false,\"isNotificationsOff\":false,\"isShared\":false,\"isActive\":false,\"widgetBackgroundOn\":false,\"color\":-1,\"isDefaultColor\":true}]}", user.profile.toString());
    }

    @Test
    public void testInsertAndGetUser() throws Exception {
        ArrayList<User> users = new ArrayList<>();
        User user = new User("test@gmail.com", "pass", AppNameUtil.BLYNK, "local", "127.0.0.1", true, true);
        user.lastModifiedTs = 0;
        user.lastLoggedAt = 1;
        user.lastLoggedIP = "127.0.0.1";
        user.profile = new Profile();
        DashBoard dash = new DashBoard();
        dash.id = 1;
        dash.name = "123";
        user.profile.dashBoards = new DashBoard[]{dash};
        users.add(user);

        dbManager.userDBDao.save(users);

        ConcurrentMap<UserKey, User> dbUsers = dbManager.userDBDao.getAllUsers("local");

        assertNotNull(dbUsers);
        assertEquals(1, dbUsers.size());
        User dbUser = dbUsers.get(new UserKey(user.email, user.appName));

        assertEquals("test@gmail.com", dbUser.email);
        assertEquals(AppNameUtil.BLYNK, dbUser.appName);
        assertEquals("local", dbUser.region);
        assertEquals("pass", dbUser.pass);
        assertEquals(0, dbUser.lastModifiedTs);
        assertEquals(1, dbUser.lastLoggedAt);
        assertEquals("127.0.0.1", dbUser.lastLoggedIP);
        assertEquals("{\"dashBoards\":[{\"id\":1,\"parentId\":-1,\"isPreview\":false,\"name\":\"123\",\"createdAt\":0,\"updatedAt\":0,\"theme\":\"Blynk\",\"keepScreenOn\":false,\"isAppConnectedOn\":false,\"isNotificationsOff\":false,\"isShared\":false,\"isActive\":false,\"widgetBackgroundOn\":false,\"color\":-1,\"isDefaultColor\":true}]}", dbUser.profile.toString());
        assertTrue(dbUser.isFacebookUser);
        assertTrue(dbUser.isSuperAdmin);
        assertEquals(2000, dbUser.energy);

        assertEquals("{\"dashBoards\":[{\"id\":1,\"parentId\":-1,\"isPreview\":false,\"name\":\"123\",\"createdAt\":0,\"updatedAt\":0,\"theme\":\"Blynk\",\"keepScreenOn\":false,\"isAppConnectedOn\":false,\"isNotificationsOff\":false,\"isShared\":false,\"isActive\":false,\"widgetBackgroundOn\":false,\"color\":-1,\"isDefaultColor\":true}]}", dbUser.profile.toString());
    }

    @Test
    public void testInsertGetDeleteUser() throws Exception {
        ArrayList<User> users = new ArrayList<>();
        User user = new User("test@gmail.com", "pass", AppNameUtil.BLYNK, "local", "127.0.0.1", true, true);
        user.lastModifiedTs = 0;
        user.lastLoggedAt = 1;
        user.lastLoggedIP = "127.0.0.1";
        user.profile = new Profile();
        DashBoard dash = new DashBoard();
        dash.id = 1;
        dash.name = "123";
        user.profile.dashBoards = new DashBoard[]{dash};
        users.add(user);

        dbManager.userDBDao.save(users);

        Map<UserKey, User> dbUsers = dbManager.userDBDao.getAllUsers("local");

        assertNotNull(dbUsers);
        assertEquals(1, dbUsers.size());
        User dbUser = dbUsers.get(new UserKey(user.email, user.appName));

        assertEquals("test@gmail.com", dbUser.email);
        assertEquals(AppNameUtil.BLYNK, dbUser.appName);
        assertEquals("local", dbUser.region);
        assertEquals("pass", dbUser.pass);
        assertEquals(0, dbUser.lastModifiedTs);
        assertEquals(1, dbUser.lastLoggedAt);
        assertEquals("127.0.0.1", dbUser.lastLoggedIP);
        assertEquals("{\"dashBoards\":[{\"id\":1,\"parentId\":-1,\"isPreview\":false,\"name\":\"123\",\"createdAt\":0,\"updatedAt\":0,\"theme\":\"Blynk\",\"keepScreenOn\":false,\"isAppConnectedOn\":false,\"isNotificationsOff\":false,\"isShared\":false,\"isActive\":false,\"widgetBackgroundOn\":false,\"color\":-1,\"isDefaultColor\":true}]}", dbUser.profile.toString());
        assertTrue(dbUser.isFacebookUser);
        assertTrue(dbUser.isSuperAdmin);
        assertEquals(2000, dbUser.energy);

        assertEquals("{\"dashBoards\":[{\"id\":1,\"parentId\":-1,\"isPreview\":false,\"name\":\"123\",\"createdAt\":0,\"updatedAt\":0,\"theme\":\"Blynk\",\"keepScreenOn\":false,\"isAppConnectedOn\":false,\"isNotificationsOff\":false,\"isShared\":false,\"isActive\":false,\"widgetBackgroundOn\":false,\"color\":-1,\"isDefaultColor\":true}]}", dbUser.profile.toString());

        assertTrue(dbManager.userDBDao.deleteUser(new UserKey(user.email, user.appName)));
        dbUsers = dbManager.userDBDao.getAllUsers("local");
        assertNotNull(dbUsers);
        assertEquals(0, dbUsers.size());
    }

}
