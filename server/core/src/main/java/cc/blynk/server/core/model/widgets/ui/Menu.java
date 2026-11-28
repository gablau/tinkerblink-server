package cc.blynk.server.core.model.widgets.ui;

import cc.blynk.server.core.model.enums.PinMode;
import cc.blynk.server.core.model.enums.WidgetProperty;
import cc.blynk.server.core.model.widgets.OnePinWidget;
import cc.blynk.server.core.model.widgets.outputs.TextAlignment;
import cc.blynk.server.core.model.widgets.outputs.graph.FontSize;
import cc.blynk.utils.StringUtils;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 28.03.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public class Menu extends OnePinWidget {

    public volatile String[] labels;

    public String hint;

    public TextAlignment alignment;

    public FontSize fontSize;

    public int iconColor;

    @Override
    public PinMode getModeType() {
        return PinMode.out;
    }

    @Override
    public boolean setProperty(WidgetProperty property, String propertyValue) {
        switch (property) {
            case LABELS :
                this.labels = propertyValue.split(StringUtils.BODY_SEPARATOR_STRING);
                return true;
            default:
                return super.setProperty(property, propertyValue);
        }
    }
}
