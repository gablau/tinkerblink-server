package cc.blynk.server.core.model.widgets.notifications;

import cc.blynk.server.core.model.serialization.View;
import cc.blynk.server.core.model.widgets.NoPinWidget;
import com.fasterxml.jackson.annotation.JsonView;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 21.03.15.
 */
//Twitter was removed: the widget is kept so saved profiles still load, nothing is sent
public class Twitter extends NoPinWidget {

    @JsonView(View.Private.class)
    public String token;

    @JsonView(View.Private.class)
    public String secret;

    @JsonView(View.Private.class)
    public String username;

    @Override
    public int getPrice() {
        return 0;
    }
}
