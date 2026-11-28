package cc.blynk.server.core.device;

import cc.blynk.server.core.model.device.BoardType;
import cc.blynk.server.core.model.serialization.JsonParser;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Modified by Gabriele Lauricella, 2026.
 */
public class SerializationForBoardTypeTest {

    @Test
    public void someTEst() throws Exception {
        assertEquals("\"Arduino UNO\"", JsonParser.MAPPER.writeValueAsString(BoardType.Arduino_UNO));
        assertEquals(BoardType.Arduino_UNO, JsonParser.MAPPER.readValue("\"Arduino UNO\"", BoardType.class));
    }

    @Test
    public void labelWithSpecialChars() throws Exception {
        assertEquals("\"Raspberry Pi 3 A+/B+\"",
                JsonParser.MAPPER.writeValueAsString(BoardType.Raspberry_Pi_3_A_B_plus));
        assertEquals(BoardType.Raspberry_Pi_3_A_B_plus,
                JsonParser.MAPPER.readValue("\"Raspberry Pi 3 A+/B+\"", BoardType.class));
        assertEquals(BoardType.ESP32_C3_SuperMini,
                JsonParser.MAPPER.readValue("\"ESP32-C3 SuperMini\"", BoardType.class));
    }

    @Test
    public void labelsAreUnique() {
        Set<String> labels = new HashSet<>();
        for (BoardType type : BoardType.values()) {
            assertTrue("duplicate label " + type.label, labels.add(type.label));
            assertEquals(type, BoardType.fromLabel(type.label));
        }
    }

    @Test
    public void testUnknownProperty() throws Exception {
        assertEquals(BoardType.Generic_Board, JsonParser.MAPPER.readValue("\"\"", BoardType.class));
        assertEquals(BoardType.Generic_Board, JsonParser.MAPPER.readValue("\"aaaa\"", BoardType.class));
    }

}
