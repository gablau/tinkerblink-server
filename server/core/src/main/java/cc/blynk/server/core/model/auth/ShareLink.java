package cc.blynk.server.core.model.auth;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * A shared access to a project for one person, created from the admin panel: its own token and QR
 * (the QR of the original app, "blynk://token/projpriv/..."), revoked on its own.
 * The app logs in with SHARE_LOGIN owner-email token, as with the project share token.
 * Stored in share_links.json of the data folder: the .user files do not change.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class ShareLink {

    public final String token;
    public final String owner;
    public final int dashId;
    //who the link is for, only shown in the admin panel
    public final String name;
    public final boolean control;
    public final long createdAt;

    @JsonCreator
    public ShareLink(@JsonProperty("token") String token,
                     @JsonProperty("owner") String owner,
                     @JsonProperty("dashId") int dashId,
                     @JsonProperty("name") String name,
                     @JsonProperty("control") boolean control,
                     @JsonProperty("createdAt") long createdAt) {
        this.token = token;
        this.owner = owner;
        this.dashId = dashId;
        this.name = name;
        this.control = control;
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return "link '" + name + "' to " + owner + "/" + dashId + (control ? " (control)" : " (view)");
    }

}
