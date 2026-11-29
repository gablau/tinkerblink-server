package cc.blynk.server.core.dao;

import cc.blynk.utils.FileUtils;
import org.junit.Test;

import static org.junit.Assert.assertEquals;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 29.06.17.
 * Modified by Gabriele Lauricella, 2026.
 */
public class CSVGeneratorTest {

    @Test
    public void testForcePort80Property() {
        assertEquals("http://myhost/", FileUtils.downloadUrl("myhost", "8080", true));
        assertEquals("http://myhost:8080/", FileUtils.downloadUrl("myhost", "8080", false));
    }

}
