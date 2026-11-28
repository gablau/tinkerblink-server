package cc.blynk.server.application.handlers.main.auth;

import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.session.StateHolderBase;

import java.util.Map;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 13.09.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class MobileStateHolder extends StateHolderBase {

    public final Version version;

    //projects of other users assigned to this one, by project id; set at login
    public volatile Map<Integer, ProjectAssignment> assignedDashes = Map.of();

    public MobileStateHolder(User user, Version version) {
        super(user);
        this.version = version;
    }

    @Override
    public boolean contains(String sharedToken) {
        return true;
    }

    @Override
    public boolean isSameDash(int inDashId) {
        return true;
    }

    @Override
    public boolean isSameDevice(int deviceId) {
        return true;
    }

    @Override
    public boolean isSameDashAndDeviceId(int inDashId, int deviceId) {
        return true;
    }

}
