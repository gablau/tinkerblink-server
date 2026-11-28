package cc.blynk.server.internal;

import cc.blynk.server.core.model.enums.PinType;
import cc.blynk.server.core.reporting.average.AggregationKey;
import cc.blynk.server.core.reporting.average.AggregationValue;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class SerializationUtilTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void aggregationMapRoundTrip() throws Exception {
        Path path = folder.getRoot().toPath().resolve("minute_temp.bin");
        ConcurrentHashMap<AggregationKey, AggregationValue> map = new ConcurrentHashMap<>();
        AggregationValue value = new AggregationValue();
        value.update(10);
        value.update(20);
        map.put(new AggregationKey("dima@mail.us", "Blynk", 1, 0, PinType.VIRTUAL, (short) 3, 123L), value);
        SerializationUtil.serialize(path, map);

        Map<?, ?> read = (Map<?, ?>) SerializationUtil.deserialize(path);
        assertEquals(1, read.size());
        AggregationValue readValue = (AggregationValue) read.values().iterator().next();
        assertEquals(15D, readValue.calcAverage(), 0.0001);
    }

    @Test
    public void unexpectedClassIsRefused() throws Exception {
        Path path = folder.getRoot().toPath().resolve("tokens_pool_temp.bin");
        ConcurrentHashMap<String, Object> map = new ConcurrentHashMap<>();
        map.put("token", new URL("http://example.com"));
        write(path, map);

        Object read = SerializationUtil.deserialize(path);
        assertTrue(read instanceof ConcurrentHashMap);
        assertTrue(((Map<?, ?>) read).isEmpty());
    }

    @Test
    public void notAMapIsIgnored() throws Exception {
        Path path = folder.getRoot().toPath().resolve("daily_temp.bin");
        write(path, "not a map");

        Object read = SerializationUtil.deserialize(path);
        assertTrue(read instanceof ConcurrentHashMap);
        assertTrue(((Map<?, ?>) read).isEmpty());
    }

    private static void write(Path path, Object obj) throws Exception {
        try (OutputStream os = Files.newOutputStream(path);
             ObjectOutputStream oos = new ObjectOutputStream(os)) {
            oos.writeObject(obj);
        }
    }

}
