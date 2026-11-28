package cc.blynk.server.core.model.auth;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;

/**
 * A project (dashboard) of an owner made visible in the app of another user (the viewer).
 * With control the viewer can use the widgets (commands to the devices, as a shared access);
 * without it the viewer only sees values and charts. Editing the project is never allowed.
 * Stored in project_assignments.json of the data folder: the .user files do not change.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class ProjectAssignment {

    public final String viewer;
    public final String owner;
    public final int dashId;
    public final boolean control;

    @JsonCreator
    public ProjectAssignment(@JsonProperty("viewer") String viewer,
                             @JsonProperty("owner") String owner,
                             @JsonProperty("dashId") int dashId,
                             @JsonProperty("control") boolean control) {
        this.viewer = viewer;
        this.owner = owner;
        this.dashId = dashId;
        this.control = control;
    }

    public boolean isSameProject(String viewerEmail, String ownerEmail, int projectId) {
        return viewer.equals(viewerEmail) && owner.equals(ownerEmail) && dashId == projectId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ProjectAssignment)) {
            return false;
        }
        ProjectAssignment that = (ProjectAssignment) o;
        return dashId == that.dashId && control == that.control
                && viewer.equals(that.viewer) && owner.equals(that.owner);
    }

    @Override
    public int hashCode() {
        return Objects.hash(viewer, owner, dashId, control);
    }

    @Override
    public String toString() {
        return owner + "/" + dashId + " -> " + viewer + (control ? " (control)" : " (view)");
    }

}
