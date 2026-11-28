package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.auth.ShareLink;
import cc.blynk.server.core.model.serialization.JsonParser;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

/**
 * Personal share links (see {@link ShareLink}), saved in share_links.json of the data folder
 * at every change.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class ShareLinkDao {

    private static final Logger log = LogManager.getLogger(ShareLinkDao.class);

    static final String FILE_NAME = "share_links.json";

    private final Path file;
    private final List<ShareLink> links = new CopyOnWriteArrayList<>();

    public ShareLinkDao(String dataFolder) {
        this.file = Paths.get(dataFolder, FILE_NAME);
        load();
    }

    private void load() {
        if (Files.notExists(file)) {
            return;
        }
        try {
            Collections.addAll(links, JsonParser.MAPPER.readValue(file.toFile(), ShareLink[].class));
            log.info("Share links: {}.", links.size());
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

    public List<ShareLink> getAll() {
        return new ArrayList<>(links);
    }

    public ShareLink getByToken(String token) {
        if (token == null) {
            return null;
        }
        for (ShareLink link : links) {
            if (link.token.equals(token)) {
                return link;
            }
        }
        return null;
    }

    public synchronized void add(ShareLink link) {
        links.add(link);
        save();
    }

    public synchronized ShareLink remove(String token) {
        ShareLink link = getByToken(token);
        if (link != null) {
            links.remove(link);
            save();
        }
        return link;
    }

    //links of a deleted user
    public synchronized List<ShareLink> removeOwner(String owner) {
        return removeMatching(link -> link.owner.equals(owner));
    }

    //links of a deleted project
    public synchronized List<ShareLink> removeProject(String owner, int dashId) {
        return removeMatching(link -> link.owner.equals(owner) && link.dashId == dashId);
    }

    private List<ShareLink> removeMatching(Predicate<ShareLink> filter) {
        List<ShareLink> removed = new ArrayList<>();
        for (ShareLink link : links) {
            if (filter.test(link)) {
                removed.add(link);
            }
        }
        if (!removed.isEmpty()) {
            links.removeAll(removed);
            save();
        }
        return removed;
    }

    private void save() {
        Path temp = file.resolveSibling(FILE_NAME + ".tmp");
        try {
            JsonParser.MAPPER.writerWithDefaultPrettyPrinter().writeValue(temp.toFile(), links);
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            log.error("Error saving {}.", file, e);
        }
    }

}
