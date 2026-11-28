package cc.blynk.server.core.model.widgets.outputs;

import cc.blynk.server.core.model.enums.PinMode;
import cc.blynk.server.core.model.widgets.OnePinReadingWidget;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 21.03.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class LevelDisplay extends OnePinReadingWidget {

    public boolean isAxisFlipOn;

    public boolean showValueOn = true;

    @Override
    public PinMode getModeType() {
        return PinMode.in;
    }
}
