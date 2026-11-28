package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.device.Device;
import cc.blynk.utils.TokenGeneratorUtil;

import java.util.Collection;
import java.util.concurrent.ConcurrentMap;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 14.10.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public class TokenManager {

    private final RegularTokenManager regularTokenManager;
    private final SharedTokenManager sharedTokenManager;

    public TokenManager(ConcurrentMap<UserKey, User> users) {
        Collection<User> allUsers = users.values();
        this.regularTokenManager = new RegularTokenManager(allUsers);
        this.sharedTokenManager = new SharedTokenManager(allUsers);
    }

    public void deleteDevice(Device device) {
        String token = device.token;
        if (token != null) {
            regularTokenManager.deleteDeviceToken(token);
        }
    }

    public void deleteDash(DashBoard dash) {
        //todo clear shared token from DB?
        sharedTokenManager.deleteProject(dash);
        regularTokenManager.deleteProject(dash);
    }

    public TokenValue getTokenValueByToken(String token) {
        return regularTokenManager.getUserByToken(token);
    }

    public SharedTokenValue getUserBySharedToken(String token) {
        return sharedTokenManager.getUserByToken(token);
    }

    public void assignToken(User user, DashBoard dash, Device device, String newToken, boolean isTemporary) {
        regularTokenManager.assignToken(user, dash, device, newToken, isTemporary);
    }

    public void assignToken(User user, DashBoard dash, Device device, String newToken) {
        assignToken(user, dash, device, newToken, false);
    }

    public String refreshToken(User user, DashBoard dash, Device device) {
        String newToken = TokenGeneratorUtil.generateNewToken();
        assignToken(user, dash, device, newToken);
        return newToken;
    }

    public String refreshSharedToken(User user, DashBoard dash) {
        String newToken = TokenGeneratorUtil.generateNewToken();
        sharedTokenManager.assignToken(user, dash, newToken);
        return newToken;
    }

    public void updateRegularCache(String token, TokenValue tokenValue) {
        regularTokenManager.cache.put(token, new TokenValue(tokenValue.user, tokenValue.dash, tokenValue.device));
    }

    public void updateRegularCache(String token, User user, DashBoard dash, Device device) {
        regularTokenManager.cache.put(token, new TokenValue(user, dash, device));
    }

    public void updateSharedCache(String token, User user, int dashId) {
        sharedTokenManager.cache.put(token, new SharedTokenValue(user, dashId));
    }

    public boolean clearTemporaryTokens() {
        long now = System.currentTimeMillis();
        return regularTokenManager.cache.entrySet().removeIf(entry -> entry.getValue().isExpired(now));
    }
}
