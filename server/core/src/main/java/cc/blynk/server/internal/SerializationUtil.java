package cc.blynk.server.internal;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 19.09.18.
 * Modified by Gabriele Lauricella, 2026.
 */
public final class SerializationUtil {

    private final static Logger log = LogManager.getLogger(SerializationUtil.class);

    //the temp files hold only these classes: anything else is refused before it is created.
    //ConcurrentHashMap writes its segments and their locks, kept for compatibility with old JDKs.
    static final ObjectInputFilter FILTER = ObjectInputFilter.Config.createFilter(
            "maxdepth=10;"
            + "java.util.concurrent.ConcurrentHashMap*;"
            + "java.util.concurrent.locks.*;"
            + "java.lang.String;java.lang.Enum;java.lang.Number;java.lang.Integer;java.lang.Long;"
            + "cc.blynk.server.internal.token.BaseToken;"
            + "cc.blynk.server.internal.token.ResetPassToken;"
            + "cc.blynk.server.core.reporting.average.AggregationKey;"
            + "cc.blynk.server.core.reporting.average.AggregationValue;"
            + "cc.blynk.server.core.reporting.raw.BaseReportingKey;"
            + "cc.blynk.server.core.model.enums.PinType;"
            + "!*");

    private SerializationUtil() {
    }

    public static Object deserialize(Path path) {
        if (Files.exists(path)) {
            try {
                Object result = deserializeObject(path);
                if (result instanceof ConcurrentHashMap) {
                    return result;
                }
                log.error("Error reading {}, it is ignored: not a map.", path);
            } catch (Exception e) {
                log.error("Error reading {}, it is ignored. {}", path, e.toString());
            }
        }

        return new ConcurrentHashMap<>();
    }

    public static void serialize(Path path, Map<?, ?> map) {
        if (map.size() > 0) {
            try {
                serializeObject(path, map);
            } catch (Exception e) {
                log.error(e);
            }
        }
    }

    private static Object deserializeObject(Path path) throws IOException, ClassNotFoundException {
        try (InputStream is = Files.newInputStream(path);
             ObjectInputStream objectinputstream = new ObjectInputStream(is)) {
            objectinputstream.setObjectInputFilter(FILTER);
            return objectinputstream.readObject();
        }
    }

    private static void serializeObject(Path path, Object obj) throws IOException {
        try (OutputStream os = Files.newOutputStream(path);
             ObjectOutputStream oos = new ObjectOutputStream(os)) {
            oos.writeObject(obj);
        }
    }

}
