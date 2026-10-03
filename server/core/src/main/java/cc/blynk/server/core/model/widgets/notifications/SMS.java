package cc.blynk.server.core.model.widgets.notifications;

import cc.blynk.server.core.model.widgets.NoPinWidget;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 21.03.15.
 */
//SMS was removed: the widget is kept so saved profiles still load, nothing is sent
public class SMS extends NoPinWidget {

    public String to;

    @Override
    public int getPrice() {
        return 100;
    }
}
