package cc.blynk.server.core.model.widgets.controls;

import cc.blynk.server.core.model.enums.PinMode;
import cc.blynk.server.core.model.widgets.OnePinWidget;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 21.03.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class QR extends OnePinWidget {

    @Override
    public PinMode getModeType() {
        return PinMode.out;
    }
}
