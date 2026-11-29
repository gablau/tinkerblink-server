package cc.blynk.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class JarUtilStaleFilesTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private Path file(String relative) throws Exception {
        Path path = folder.getRoot().toPath().resolve(relative);
        Files.createDirectories(path.getParent());
        Files.writeString(path, "x");
        return path;
    }

    @Test
    public void filesOfOlderVersionsAreRemoved() throws Exception {
        Path current = file("static/panel/index.html");
        Path favicon = file("static/favicon.ico");
        Path oldPanel = file("static/admin.html");
        Path oldLibrary = file("static/js/jquery-2.2.2.min.js");
        Path oldBuild = file("static/panel/assets/index-OLD.js");
        Path firmware = file("static/ota/firmware.ota.bin");

        int removed = JarUtil.removeStaleFiles(folder.getRoot().toPath(), "static",
                Set.of("static/panel/index.html", "static/favicon.ico"));

        //the firmware uploaded by the old OTA feature goes too: it was served to anyone
        assertEquals(4, removed);
        assertTrue(Files.exists(current));
        assertTrue(Files.exists(favicon));
        assertFalse(Files.exists(firmware));
        assertFalse(Files.exists(firmware.getParent()));
        assertFalse(Files.exists(oldPanel));
        assertFalse(Files.exists(oldLibrary));
        assertFalse(Files.exists(oldBuild));
        //folders left empty go too; the ones still used stay
        assertFalse(Files.exists(oldLibrary.getParent()));
        assertFalse(Files.exists(oldBuild.getParent()));
        assertTrue(Files.exists(current.getParent()));
    }

    @Test
    public void noStaticFolderNothingToDo() throws Exception {
        assertEquals(0, JarUtil.removeStaleFiles(folder.getRoot().toPath(), "static", Set.of()));
    }

}
