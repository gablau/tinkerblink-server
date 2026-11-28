package cc.blynk.utils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

/**
 * Utility class to work with jar file. Used in order to find all static resources
 * within jar file and helps extract them into file system.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 11.12.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public final class JarUtil {

    private JarUtil() {
    }

    /**
     * Deletes the files of the unpacked static folder that are no longer in the jar, except the firmware
     * uploaded for OTA (static/ota). Returns how many files were deleted.
     * @param resources jar entries of the static folder, as "static/panel/index.html"
     */
    static int removeStaleFiles(Path base, String staticFolder, Set<String> resources) throws IOException {
        Path staticDir = base.resolve(staticFolder);
        if (!Files.isDirectory(staticDir)) {
            return 0;
        }
        Path otaDir = staticDir.resolve("ota");
        List<Path> stale = new ArrayList<>();
        try (Stream<Path> files = Files.walk(staticDir)) {
            files.filter(Files::isRegularFile)
                    .filter(file -> !file.startsWith(otaDir))
                    .filter(file -> !resources.contains(base.relativize(file).toString().replace('\\', '/')))
                    .forEach(stale::add);
        }
        for (Path file : stale) {
            Files.deleteIfExists(file);
        }
        //and the folders left empty (deepest first)
        List<Path> folders;
        try (Stream<Path> paths = Files.walk(staticDir)) {
            folders = paths.filter(Files::isDirectory)
                    .filter(dir -> !dir.equals(staticDir) && !dir.startsWith(otaDir))
                    .sorted(Comparator.reverseOrder())
                    .collect(Collectors.toList());
        }
        for (Path dir : folders) {
            try (Stream<Path> content = Files.list(dir)) {
                if (content.findAny().isEmpty()) {
                    Files.delete(dir);
                }
            }
        }
        if (!stale.isEmpty()) {
            //called before the logging is configured, as the other startup messages
            System.out.println("Removed " + stale.size() + " static files of an older version from "
                    + staticDir + ".");
        }
        return stale.size();
    }

    /**
     * Unpacks all files from staticFolder of jar and puts them to current folder within staticFolder path.
     *
     * @param staticFolder - path to resources
     */
    public static boolean unpackStaticFiles(String jarPath, String staticFolder) {
        try {
            ArrayList<String> staticResources = find(staticFolder);

            if (staticResources.size() == 0) {
                return false;
            }

            //files of an older version (old admin panel, old panel builds) must not stay online
            removeStaleFiles(Paths.get(jarPath), staticFolder, new HashSet<>(staticResources));

            for (String staticFile : staticResources) {
                try (InputStream is = JarUtil.class.getResourceAsStream("/" + staticFile)) {
                    Path newStaticFile = Paths.get(jarPath, staticFile);

                    Files.deleteIfExists(newStaticFile);
                    Files.createDirectories(newStaticFile);

                    Files.copy(is, newStaticFile, REPLACE_EXISTING);
                }
            }

            // Now override the static files with installation-specific override files.
            File overrides = new File("static-override");
            if (overrides.exists()) {
                File staticDir = new File("static");
                copyFolder(overrides.toPath(), staticDir.toPath());
            }
            return true;
        } catch (Exception e) {
            throw new RuntimeException("Error unpacking static files.", e);
        }
    }

    private static void copyFolder(Path src, Path dest) throws IOException {
        try (Stream<Path> stream = Files.walk(src)) {
            stream.forEach(from -> {
                try {
                    Path to = dest.resolve(src.relativize(from));
                    if (!Files.isDirectory(from)) {
                        Files.copy(from, to, REPLACE_EXISTING);
                    }
                } catch (Exception e) {
                    System.out.println("Error overriding static file. " + e.getMessage());
                }
            });
        }
    }

    /**
     * Returns list of resources that were found in staticResourcesFolder
     *
     * @param staticResourcesFolder - resource folder
     * @return - absolute path to resources within staticResourcesFolder
     */
    private static ArrayList<String> find(String staticResourcesFolder) throws Exception {
        if (!staticResourcesFolder.endsWith("/")) {
            staticResourcesFolder = staticResourcesFolder + "/";
        }
        CodeSource src = JarUtil.class.getProtectionDomain().getCodeSource();
        ArrayList<String> staticResources = new ArrayList<>();

        if (src != null) {
            URL jar = src.getLocation();
            try (ZipInputStream zip = new ZipInputStream(jar.openStream())) {
                ZipEntry ze;

                while ((ze = zip.getNextEntry()) != null) {
                    String entryName = ze.getName();
                    if (!ze.isDirectory() && entryName.startsWith(staticResourcesFolder)) {
                        staticResources.add(entryName);
                    }
                }
            }
        }

        return staticResources;
    }

    /**
     * Gets server version from jar file.
     *
     * @return server version
     */
    public static String getServerVersion() {
        try (InputStream is = JarUtil.class.getResourceAsStream("/META-INF/MANIFEST.MF")) {
            Properties properties = new Properties();
            properties.load(is);
            return properties.getProperty("Build-Number", "");
        } catch (Exception e) {
            return "";
        }
    }
}
