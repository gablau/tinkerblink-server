package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.auth.ShareLink;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * Personal share links in share_links.json of the data folder.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class ShareLinkDaoTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private static ShareLink link(String token, String owner, int dashId, boolean control) {
        return new ShareLink(token, owner, dashId, "Mum", control, 1_800_000_000_000L);
    }

    @Test
    public void savedAndReadBack() {
        String data = folder.getRoot().getPath();
        ShareLinkDao dao = new ShareLinkDao(data);
        dao.add(link("token-one", "owner@example.com", 1, true));
        dao.add(link("token-two", "owner@example.com", 2, false));

        ShareLinkDao reloaded = new ShareLinkDao(data);
        assertEquals(2, reloaded.getAll().size());
        ShareLink one = reloaded.getByToken("token-one");
        assertEquals("owner@example.com", one.owner);
        assertEquals(1, one.dashId);
        assertEquals("Mum", one.name);
        assertTrue(one.control);
        assertEquals(1_800_000_000_000L, one.createdAt);
        assertFalse(reloaded.getByToken("token-two").control);

        assertEquals("token-one", reloaded.remove("token-one").token);
        assertNull(reloaded.remove("token-one"));
        assertEquals(1, new ShareLinkDao(data).getAll().size());
    }

    @Test
    public void unknownTokens() {
        ShareLinkDao dao = new ShareLinkDao(folder.getRoot().getPath());
        dao.add(link("token-one", "owner@example.com", 1, true));
        assertNull(dao.getByToken(null));
        assertNull(dao.getByToken(""));
        assertNull(dao.getByToken("TOKEN-ONE"));
    }

    @Test
    public void removeProjectAndOwner() {
        String data = folder.getRoot().getPath();
        ShareLinkDao dao = new ShareLinkDao(data);
        dao.add(link("a", "owner@example.com", 1, true));
        dao.add(link("b", "owner@example.com", 1, false));
        dao.add(link("c", "owner@example.com", 2, true));
        //same project id of another user
        dao.add(link("d", "other@example.com", 1, true));

        List<ShareLink> project = dao.removeProject("owner@example.com", 1);
        assertEquals(2, project.size());
        assertTrue(dao.removeProject("owner@example.com", 1).isEmpty());
        assertEquals(1, dao.removeOwner("owner@example.com").size());

        List<ShareLink> left = new ShareLinkDao(data).getAll();
        assertEquals(1, left.size());
        assertEquals("d", left.get(0).token);
    }

    //a copy is returned: changing it does not change the links
    @Test
    public void getAllIsACopy() {
        ShareLinkDao dao = new ShareLinkDao(folder.getRoot().getPath());
        dao.add(link("a", "owner@example.com", 1, true));
        dao.getAll().clear();
        assertEquals(1, dao.getAll().size());
    }

    @Test
    public void brokenFileIsKeptAside() throws Exception {
        Path file = folder.getRoot().toPath().resolve(ShareLinkDao.FILE_NAME);
        Files.writeString(file, "not json");
        ShareLinkDao dao = new ShareLinkDao(folder.getRoot().getPath());
        assertTrue(dao.getAll().isEmpty());
        assertTrue(Files.exists(folder.getRoot().toPath().resolve(ShareLinkDao.FILE_NAME + ".broken")));
        //the next change writes a new file, the broken one stays
        dao.add(link("a", "owner@example.com", 1, true));
        assertEquals(1, new ShareLinkDao(folder.getRoot().getPath()).getAll().size());
        assertTrue(Files.exists(folder.getRoot().toPath().resolve(ShareLinkDao.FILE_NAME + ".broken")));
    }

}
