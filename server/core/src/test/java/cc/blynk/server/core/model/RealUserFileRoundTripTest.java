package cc.blynk.server.core.model;

import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.serialization.JsonParser;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

/**
 * Safety net for model changes: every real ".user" file must survive
 * a load + save cycle without losing or changing any field.
 *
 * Real user files hold password hashes and device tokens, so they are never
 * part of the repository. Point the test to a folder with a copy of them:
 * mvn test -Dblynk.real.data.dir=/path/to/copy
 * Without that property the test is skipped.
 *
 * Only the JSON paths that differ are reported, never the values.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class RealUserFileRoundTripTest {

    private static final String DATA_DIR_PROPERTY = "blynk.real.data.dir";

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    public void realUserFilesSurviveLoadAndSave() throws Exception {
        String dataDir = System.getProperty(DATA_DIR_PROPERTY);
        assumeTrue(DATA_DIR_PROPERTY + " is not set.", dataDir != null && !dataDir.isEmpty());

        List<Path> userFiles;
        try (Stream<Path> files = Files.list(Paths.get(dataDir))) {
            userFiles = files.filter(path -> path.toString().endsWith(".user")).collect(Collectors.toList());
        }
        assertTrue("No .user files in " + dataDir, userFiles.size() > 0);

        List<String> differences = new ArrayList<>();
        int fileIndex = 0;
        for (Path userFile : userFiles) {
            String original = new String(Files.readAllBytes(userFile), StandardCharsets.UTF_8);
            User user = JsonParser.parseUserFromString(original);
            String saved = user.toString();

            //file names are emails, so files are reported by index.
            collectDifferences("file" + fileIndex++, MAPPER.readTree(original), MAPPER.readTree(saved), differences);
        }

        assertTrue(differences.size() + " differences after load and save:\n"
                + String.join("\n", differences), differences.isEmpty());
    }

    private static void collectDifferences(String path, JsonNode expected, JsonNode actual, List<String> differences) {
        if (expected.isObject() && actual.isObject()) {
            TreeSet<String> fieldNames = new TreeSet<>();
            for (Iterator<String> it = expected.fieldNames(); it.hasNext();) {
                fieldNames.add(it.next());
            }
            for (Iterator<String> it = actual.fieldNames(); it.hasNext();) {
                fieldNames.add(it.next());
            }
            for (String fieldName : fieldNames) {
                String fieldPath = path + "." + fieldName;
                if (!actual.has(fieldName)) {
                    differences.add(fieldPath + " : lost");
                } else if (!expected.has(fieldName)) {
                    differences.add(fieldPath + " : added");
                } else {
                    collectDifferences(fieldPath, expected.get(fieldName), actual.get(fieldName), differences);
                }
            }
        } else if (expected.isArray() && actual.isArray()) {
            if (expected.size() != actual.size()) {
                differences.add(path + " : array size " + expected.size() + " -> " + actual.size());
                return;
            }
            for (int i = 0; i < expected.size(); i++) {
                collectDifferences(path + "[" + i + "]" + typeOf(expected.get(i)),
                        expected.get(i), actual.get(i), differences);
            }
        } else if (!expected.equals(actual)) {
            differences.add(path + " : changed (" + expected.getNodeType() + " -> " + actual.getNodeType() + ")");
        }
    }

    private static String typeOf(JsonNode node) {
        return node.isObject() && node.has("type") ? "(" + node.get("type").asText() + ")" : "";
    }

}
