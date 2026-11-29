package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.auth.User;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Map;
import java.util.concurrent.ConcurrentMap;

/**
 * Helper class for holding info regarding registered users and profiles.
 *
 * User: ddumanskiy
 * Date: 8/11/13
 * Time: 4:02 PM
 *
 * Modified by Gabriele Lauricella, 2026.
 */
public class UserDao {

    private static final Logger log = LogManager.getLogger(UserDao.class);

    public final ConcurrentMap<UserKey, User> users;
    private final String region;
    private final String host;

    public UserDao(ConcurrentMap<UserKey, User> users, String region, String host) {
        //reading DB to RAM.
        this.users = users;
        this.region = region;
        this.host = host;
        log.info("Region : {}. Host : {}.", region, host);
    }

    public boolean isUserExists(String name, String appName) {
        return users.get(new UserKey(name, appName)) != null;
    }

    public boolean isSuperAdminExists() {
        User user = getSuperAdmin();
        return user != null;
    }

    public User getSuperAdmin() {
        for (User user : users.values()) {
            if (user.isSuperAdmin) {
                return user;
            }
        }
        return null;
    }

    public User getByName(String name, String appName) {
        return users.get(new UserKey(name, appName));
    }

    //for tests only
    public Map<UserKey, User> getUsers() {
        return users;
    }

    public User delete(UserKey userKey) {
        return users.remove(userKey);
    }

    public User delete(String name, String appName) {
        return delete(new UserKey(name, appName));
    }

    public void add(User user) {
        users.put(new UserKey(user), user);
    }

    public User add(String email, String passHash, String appName) {
        log.debug("Adding new user {}. App : {}", email, appName);
        User newUser = new User(email, passHash, appName, region, host, false, false);
        users.put(new UserKey(email, appName), newUser);
        return newUser;
    }

    public void add(String email, String passHash, String appName, boolean isSuperAdmin) {
        log.debug("Adding new user {}. App : {}", email, appName);
        User newUser = new User(email, passHash, appName, region, host, false, isSuperAdmin);
        users.put(new UserKey(email, appName), newUser);
    }

}
