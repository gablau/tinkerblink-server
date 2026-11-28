package cc.blynk.utils;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Path;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class FileUtilsResolveInsideTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void fileInsideTheBase() throws Exception {
        String base = folder.getRoot().getPath();
        Path expected = folder.getRoot().toPath().toAbsolutePath().resolve("static").resolve("admin.html");
        assertEquals(expected, FileUtils.resolveInside(base, "/static/admin.html"));
        assertEquals(expected, FileUtils.resolveInside(base, "//static/./admin.html"));
        assertEquals(expected, FileUtils.resolveInside(base, "/static/js/../admin.html"));
    }

    @Test
    public void pathsOutsideTheBaseAreRefused() {
        String base = folder.getRoot().getPath();
        assertNull(FileUtils.resolveInside(base, "/static/../../etc/passwd"));
        assertNull(FileUtils.resolveInside(base, "/.."));
        assertNull(FileUtils.resolveInside(base, "/"));
        assertNull(FileUtils.resolveInside(base, "/static/.."));
    }

    @Test
    public void backslashNeverLeavesTheBase() {
        Path base = folder.getRoot().toPath().toAbsolutePath();
        //a separator on Windows, a plain character elsewhere
        Path resolved = FileUtils.resolveInside(base.toString(), "/static/..\\..\\..\\etc\\passwd");
        assertTrue(resolved == null || resolved.startsWith(base));
        assertNull(FileUtils.resolveInside(base.toString(), "/static/a\u0000b"));
    }

    @Test
    public void percentEncodingIsNotDecoded() throws Exception {
        String base = folder.getRoot().getPath();
        Path resolved = FileUtils.resolveInside(base, "/static/%2e%2e/%2e%2e/etc/passwd");
        //a literal folder named "%2e%2e" inside the base, which does not exist
        assertEquals(folder.getRoot().toPath().toAbsolutePath().resolve("static"),
                resolved.getParent().getParent().getParent().getParent());
    }

}
