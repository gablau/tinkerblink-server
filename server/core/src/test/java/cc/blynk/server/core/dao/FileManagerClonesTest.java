package cc.blynk.server.core.dao;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Clone codes (QR) work as long as their file exists: the old ones are deleted.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class FileManagerClonesTest {

    private static final long DAY = TimeUnit.DAYS.toMillis(1);

    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void clonesOlderThanTheLimitAreDeleted() throws Exception {
        FileManager fileManager = new FileManager(folder.getRoot().toString(), "localhost");
        assertTrue(fileManager.writeCloneProjectToDisk("OldClone01", "{\"name\":\"old\"}"));
        assertTrue(fileManager.writeCloneProjectToDisk("NewClone01", "{\"name\":\"new\"}"));
        Path old = folder.getRoot().toPath().resolve("clone").resolve("OldClone01");
        Files.setLastModifiedTime(old, FileTime.fromMillis(System.currentTimeMillis() - 31 * DAY));

        assertEquals(1, fileManager.deleteOldClones(30 * DAY));

        assertNull(fileManager.readClonedProjectFromDisk("OldClone01"));
        assertNotNull(fileManager.readClonedProjectFromDisk("NewClone01"));
        assertEquals(0, fileManager.deleteOldClones(30 * DAY));
    }

}
