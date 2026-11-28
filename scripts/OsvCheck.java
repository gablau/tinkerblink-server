import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Looks up the known vulnerabilities of Maven and npm packages in OSV (https://osv.dev).
 * Input: output files of "mvn dependency:list" (lines group:artifact:type[:classifier]:version:scope)
 * and npm package-lock.json files (all the installed packages, development tools included).
 * Exit code 0 when no artifact has known vulnerabilities, 1 when some have, 2 on errors.
 * Run with the JDK 21 single-file launcher: java scripts/OsvCheck.java <file>...
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class OsvCheck {

    private static final String OSV_BATCH_URL = "https://api.osv.dev/v1/querybatch";
    private static final Pattern ID = Pattern.compile("\"id\"\\s*:\\s*\"([^\"]+)\"");

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("Usage: java scripts/OsvCheck.java <dependency list or package-lock.json>...");
            System.exit(2);
        }
        List<String[]> artifacts = new ArrayList<>();
        for (String file : args) {
            artifacts.addAll(file.endsWith("package-lock.json")
                    ? readNpmLock(Path.of(file)) : readArtifacts(Path.of(file)));
        }
        if (artifacts.isEmpty()) {
            System.err.println("No packages found in " + String.join(", ", args));
            System.exit(2);
        }

        StringBuilder query = new StringBuilder("{\"queries\":[");
        for (int i = 0; i < artifacts.size(); i++) {
            String[] a = artifacts.get(i);
            query.append(i == 0 ? "" : ",")
                    .append("{\"package\":{\"ecosystem\":\"").append(a[0]).append("\",\"name\":\"").append(a[1])
                    .append("\"},\"version\":\"").append(a[2]).append("\"}");
        }
        query.append("]}");

        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
        HttpRequest request = HttpRequest.newBuilder(URI.create(OSV_BATCH_URL))
                .timeout(Duration.ofSeconds(60))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(query.toString()))
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            System.err.println("OSV answered " + response.statusCode() + ": " + response.body());
            System.exit(2);
        }

        List<String> results = resultElements(response.body());
        if (results.size() != artifacts.size()) {
            System.err.println("Unexpected OSV answer: " + results.size() + " results for "
                    + artifacts.size() + " artifacts");
            System.exit(2);
        }

        int vulnerable = 0;
        for (int i = 0; i < artifacts.size(); i++) {
            Set<String> ids = new LinkedHashSet<>();
            Matcher matcher = ID.matcher(results.get(i));
            while (matcher.find()) {
                ids.add(matcher.group(1));
            }
            String[] a = artifacts.get(i);
            if (ids.isEmpty()) {
                System.out.println("ok    " + a[0] + " " + a[1] + " " + a[2]);
            } else {
                vulnerable++;
                System.out.println("VULN  " + a[0] + " " + a[1] + " " + a[2]);
                for (String id : ids) {
                    System.out.println("      https://osv.dev/vulnerability/" + id);
                }
            }
        }
        System.out.println(artifacts.size() + " packages checked, " + vulnerable + " with known vulnerabilities.");
        System.exit(vulnerable == 0 ? 0 : 1);
    }

    //group:artifact and version, without the project modules and without duplicates
    private static List<String[]> readArtifacts(Path file) throws Exception {
        Set<String> seen = new LinkedHashSet<>();
        List<String[]> result = new ArrayList<>();
        for (String line : Files.readAllLines(file)) {
            String value = line.trim();
            int module = value.indexOf(" -- ");
            if (module >= 0) {
                value = value.substring(0, module);
            }
            String[] parts = value.split(":");
            if (parts.length < 5 || parts[0].startsWith("cc.blynk")) {
                continue;
            }
            String name = parts[0] + ":" + parts[1];
            String version = parts[parts.length - 2];
            if (seen.add(name + " " + version)) {
                result.add(new String[] {"Maven", name, version});
            }
        }
        return result;
    }

    //"node_modules/name" (also nested and scoped: node_modules/a/node_modules/@scope/b) and its version
    private static final Pattern NPM_PACKAGE = Pattern.compile(
            "\"(?:[^\"]*/)?node_modules/((?:@[^/\"]+/)?[^/\"]+)\"\\s*:\\s*\\{\\s*\"version\"\\s*:\\s*\"([^\"]+)\"");

    private static List<String[]> readNpmLock(Path file) throws Exception {
        Set<String> seen = new LinkedHashSet<>();
        List<String[]> result = new ArrayList<>();
        Matcher matcher = NPM_PACKAGE.matcher(Files.readString(file));
        while (matcher.find()) {
            if (seen.add(matcher.group(1) + " " + matcher.group(2))) {
                result.add(new String[] {"npm", matcher.group(1), matcher.group(2)});
            }
        }
        return result;
    }

    //the elements of the "results" array, in order: one per query
    private static List<String> resultElements(String json) {
        List<String> elements = new ArrayList<>();
        int start = json.indexOf('[', json.indexOf("\"results\""));
        int depth = 0;
        boolean inString = false;
        int elementStart = -1;
        for (int i = start + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '{' || c == '[') {
                if (depth == 0) {
                    elementStart = i;
                }
                depth++;
            } else if (c == '}' || c == ']') {
                if (depth == 0) {
                    break;
                }
                depth--;
                if (depth == 0) {
                    elements.add(json.substring(elementStart, i + 1));
                }
            }
        }
        return elements;
    }

}
