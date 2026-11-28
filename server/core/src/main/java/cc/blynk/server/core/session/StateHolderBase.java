package cc.blynk.server.core.session;

import cc.blynk.server.core.dao.UserKey;
import cc.blynk.server.core.model.auth.User;

/**
 * Base class for user session state.
 * Every connection has it's own info like user, tokem .deviceId, etc.
 * All info that requires quick access without any lookups.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 05.01.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public abstract class StateHolderBase {

    public final User user;
    public final UserKey userKey;

    public StateHolderBase(User user) {
        this.user = user;
        this.userKey = new UserKey(user);
    }

    public abstract boolean contains(String sharedToken);

    //true for the app connections opened with a share token instead of the owner's password
    public boolean isSharedAccess() {
        return false;
    }

    //shared access opened with a personal share link (ShareLink) instead of the project share token
    public boolean isPersonalLink() {
        return false;
    }

    public abstract boolean isSameDash(int inDashId);

    public abstract boolean isSameDevice(int deviceId);

    public abstract boolean isSameDashAndDeviceId(int inDashId, int deviceId);

}
