package cc.blynk.server.application.handlers.sharing.auth;

import cc.blynk.server.application.handlers.main.auth.MobileStateHolder;
import cc.blynk.server.application.handlers.main.auth.Version;
import cc.blynk.server.core.dao.SharedTokenManager;
import cc.blynk.server.core.model.auth.User;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 13.09.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public final class MobileShareStateHolder extends MobileStateHolder {

    public final String token;
    public final int dashId;
    //opened with a personal share link, which may be view only
    public final boolean personalLink;
    public final boolean control;

    MobileShareStateHolder(User user, Version version, String token, int dashId) {
        this(user, version, token, dashId, false, true);
    }

    MobileShareStateHolder(User user, Version version, String token, int dashId,
                           boolean personalLink, boolean control) {
        super(user, version);
        this.token = token;
        this.dashId = dashId;
        this.personalLink = personalLink;
        this.control = control;
    }

    @Override
    public boolean isPersonalLink() {
        return personalLink;
    }

    @Override
    public boolean contains(String sharedToken) {
        return token.equals(sharedToken) || SharedTokenManager.ALL.equals(sharedToken);
    }

    @Override
    public boolean isSharedAccess() {
        return true;
    }

    @Override
    public boolean isSameDash(int inDashId) {
        return this.dashId == inDashId;
    }

    @Override
    public boolean isSameDashAndDeviceId(int inDashId, int deviceId) {
        return isSameDash(inDashId);
    }

}
