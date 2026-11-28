package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.auth.ProjectAssignment;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.utils.AppNameUtil;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Projects of a user assigned to other users (see {@link ProjectAssignment}), saved in
 * project_assignments.json of the data folder at every change. Entries whose owner, viewer or
 * project no longer exist are skipped when read and removed when the user is deleted.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class ProjectAssignmentDao {

    private static final Logger log = LogManager.getLogger(ProjectAssignmentDao.class);

    static final String FILE_NAME = "project_assignments.json";

    private final Path file;
    private final List<ProjectAssignment> assignments = new CopyOnWriteArrayList<>();

    public ProjectAssignmentDao(String dataFolder) {
        this.file = Paths.get(dataFolder, FILE_NAME);
        load();
    }

    private void load() {
        if (Files.notExists(file)) {
            return;
        }
        try {
            ProjectAssignment[] read = JsonParser.MAPPER.readValue(file.toFile(), ProjectAssignment[].class);
            Collections.addAll(assignments, read);
            log.info("Project assignments: {}.", assignments.size());
        } catch (IOException e) {
            //keep the broken file for a manual check instead of overwriting it at the next change
            Path broken = file.resolveSibling(FILE_NAME + ".broken");
            log.error("Error reading {}, moved to {}. {}", file, broken, e.getMessage());
            try {
                Files.move(file, broken, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException moveError) {
                log.error("Error moving {}.", file, moveError);
            }
        }
    }

    public List<ProjectAssignment> getAll() {
        return new ArrayList<>(assignments);
    }

    public synchronized void put(ProjectAssignment assignment) {
        assignments.removeIf(a -> a.isSameProject(assignment.viewer, assignment.owner, assignment.dashId));
        assignments.add(assignment);
        save();
    }

    public synchronized boolean remove(String viewer, String owner, int dashId) {
        boolean removed = assignments.removeIf(a -> a.isSameProject(viewer, owner, dashId));
        if (removed) {
            save();
        }
        return removed;
    }

    /**
     * Removes the assignments of a deleted user, as owner and as viewer.
     * @return the removed assignments
     */
    public synchronized List<ProjectAssignment> removeUser(String email) {
        return removeMatching(a -> a.owner.equals(email) || a.viewer.equals(email));
    }

    /**
     * Removes the assignments of a deleted project.
     * @return the removed assignments
     */
    public synchronized List<ProjectAssignment> removeProject(String owner, int dashId) {
        return removeMatching(a -> a.owner.equals(owner) && a.dashId == dashId);
    }

    private List<ProjectAssignment> removeMatching(Predicate<ProjectAssignment> filter) {
        List<ProjectAssignment> removed = new ArrayList<>();
        for (ProjectAssignment a : assignments) {
            if (filter.test(a)) {
                removed.add(a);
            }
        }
        if (!removed.isEmpty()) {
            assignments.removeAll(removed);
            save();
        }
        return removed;
    }

    /**
     * The projects the viewer can see now, by project id: owner and project must exist, and the
     * id must not clash with a project of the viewer or with another assigned project (the app
     * identifies projects only by id).
     */
    public Map<Integer, ProjectAssignment> resolve(User viewer, UserDao userDao) {
        Map<Integer, ProjectAssignment> result = new LinkedHashMap<>();
        for (ProjectAssignment a : assignments) {
            if (!a.viewer.equals(viewer.email) || a.owner.equals(viewer.email)) {
                continue;
            }
            User owner = userDao.getByName(a.owner, AppNameUtil.BLYNK);
            DashBoard dash = owner == null ? null : owner.profile.getDashById(a.dashId);
            if (dash == null || viewer.profile.getDashById(a.dashId) != null || result.containsKey(a.dashId)) {
                continue;
            }
            result.put(a.dashId, a);
        }
        return result;
    }

    private void save() {
        Path temp = file.resolveSibling(FILE_NAME + ".tmp");
        try {
            JsonParser.MAPPER.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), assignments);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            log.error("Error saving {}.", file, e);
        }
    }

}
