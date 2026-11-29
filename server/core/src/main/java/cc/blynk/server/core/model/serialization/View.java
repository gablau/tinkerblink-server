package cc.blynk.server.core.model.serialization;

/**
 * Views of the JSON: PublicOnly for whoever is not the owner (shared accesses, assigned projects, clones,
 * the HTTP API), which leaves out the fields marked Private.
 *
 * The Blynk Project.
 * Modified by Gabriele Lauricella, 2026.
 */
public class View {

    /**
     * special marker class that used to serialize all fields expect those one
     * that marked with Private annotation
     */
    public static class PublicOnly {
    }

    /**
     * special utility class that is used to mark private fields
     * that should not always be visible to the end users.
     */
    public static class Private {
    }

}
