package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.utils.AppNameUtil;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class ProjectAssignmentDaoTest {

    @Rule
    public TemporaryFolder folder = new TemporaryFolder();

    private UserDao userDao;

    @Before
    public void users() {
        userDao = new UserDao(new ConcurrentHashMap<>(), "local", "127.0.0.1");
        addUser("owner@example.com", 1, 2);
        addUser("viewer@example.com", 7);
        addUser("other@example.com", 1);
    }

    private void addUser(String email, int... dashIds) {
        User user = userDao.add(email, "hash", AppNameUtil.BLYNK);
        DashBoard[] dashes = new DashBoard[dashIds.length];
        for (int i = 0; i < dashIds.length; i++) {
            dashes[i] = new DashBoard();
            dashes[i].id = dashIds[i];
        }
        user.profile.dashBoards = dashes;
    }

    private User user(String email) {
        return userDao.getByName(email, AppNameUtil.BLYNK);
    }

    @Test
    public void savedAndReadBack() {
        String data = folder.getRoot().getPath();
        ProjectAssignmentDao dao = new ProjectAssignmentDao(data);
        dao.put(new ProjectAssignment("viewer@example.com", "owner@example.com", 1, true));
        dao.put(new ProjectAssignment("viewer@example.com", "owner@example.com", 2, false));
        //same project again: replaces it
        dao.put(new ProjectAssignment("viewer@example.com", "owner@example.com", 2, true));

        ProjectAssignmentDao reloaded = new ProjectAssignmentDao(data);
        assertEquals(2, reloaded.getAll().size());
        assertTrue(reloaded.getAll()
                .contains(new ProjectAssignment("viewer@example.com", "owner@example.com", 2, true)));

        assertTrue(reloaded.remove("viewer@example.com", "owner@example.com", 1));
        assertFalse(reloaded.remove("viewer@example.com", "owner@example.com", 1));
        assertEquals(1, new ProjectAssignmentDao(data).getAll().size());
    }

    @Test
    public void resolveSkipsMissingAndClashingProjects() {
        ProjectAssignmentDao dao = new ProjectAssignmentDao(folder.getRoot().getPath());
        dao.put(new ProjectAssignment("viewer@example.com", "owner@example.com", 1, true));
        //project that does not exist
        dao.put(new ProjectAssignment("viewer@example.com", "owner@example.com", 99, true));
        //owner that does not exist
        dao.put(new ProjectAssignment("viewer@example.com", "gone@example.com", 3, true));
        //same id as an assigned project of another owner: the first one wins
        dao.put(new ProjectAssignment("viewer@example.com", "other@example.com", 1, false));
        //same id as an own project of the viewer
        dao.put(new ProjectAssignment("other@example.com", "owner@example.com", 1, true));

        Map<Integer, ProjectAssignment> viewer = dao.resolve(user("viewer@example.com"), userDao);
        assertEquals(1, viewer.size());
        assertEquals("owner@example.com", viewer.get(1).owner);
        assertTrue(dao.resolve(user("other@example.com"), userDao).isEmpty());
    }

    @Test
    public void removeUserAndProject() {
        ProjectAssignmentDao dao = new ProjectAssignmentDao(folder.getRoot().getPath());
        dao.put(new ProjectAssignment("viewer@example.com", "owner@example.com", 1, true));
        dao.put(new ProjectAssignment("viewer@example.com", "owner@example.com", 2, true));
        dao.put(new ProjectAssignment("owner@example.com", "other@example.com", 1, true));

        assertEquals(1, dao.removeProject("owner@example.com", 2).size());
        assertEquals(2, dao.removeUser("owner@example.com").size());
        assertTrue(dao.getAll().isEmpty());
    }

    @Test
    public void brokenFileIsKeptAside() throws Exception {
        Path file = folder.getRoot().toPath().resolve(ProjectAssignmentDao.FILE_NAME);
        Files.writeString(file, "not json");
        ProjectAssignmentDao dao = new ProjectAssignmentDao(folder.getRoot().getPath());
        assertTrue(dao.getAll().isEmpty());
        assertTrue(Files.exists(folder.getRoot().toPath().resolve(ProjectAssignmentDao.FILE_NAME + ".broken")));
    }

}
