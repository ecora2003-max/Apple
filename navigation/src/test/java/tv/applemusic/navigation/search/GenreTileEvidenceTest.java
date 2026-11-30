package tv.applemusic.navigation.search;

/** Simulates Epoxy payload rebinding that retains original x rather than new x Views. */
public final class GenreTileEvidenceTest {
    public static void main(String[] args) {
        GenreTileEvidence<Object> proof = new GenreTileEvidence<>();
        Object oldView = new Object();
        Object replacement = new Object();
        Object placeholder = new Object();
        proof.record(oldView, 100, 1, "artist-a");
        proof.record(replacement, 100, 1, "artist-a");
        check(proof.matches(oldView, 100, 1, "artist-a"));
        check(proof.matches(replacement, 100, 1, "artist-a"));
        check(!proof.matches(oldView, 100, 1, "artist-b"));
        check(!proof.matches(oldView, 101, 1, "artist-a"));
        check(!proof.matches(oldView, 100, 2, "artist-a"));
        check(!proof.matches(new Object(), 100, 1, "artist-a"));
        proof.record(placeholder, 100, 2, null);
        check(proof.matches(placeholder, 100, 2, null));
        check(!proof.matches(placeholder, 100, 2, "artist-b"));
        try {
            proof.record(oldView, 100, 1, "artist-b");
            throw new AssertionError("Contradictory evidence was accepted");
        } catch (IllegalArgumentException rejected) {
            check(proof.matches(oldView, 100, 1, "artist-a"));
        }
        Object skippedSnapshotView = new Object();
        check(!proof.matchesMounted(skippedSnapshotView, 100, 1, "artist-a", replacement, "artist-a"));
        check(!proof.matchesMounted(skippedSnapshotView, 100, 1, "artist-a", skippedSnapshotView, "artist-b"));
        check(proof.matchesMounted(skippedSnapshotView, 100, 1, "artist-a", skippedSnapshotView, "artist-a"));
        check(proof.matches(skippedSnapshotView, 100, 1, "artist-a"));
        proof.clear();
        check(!proof.matches(oldView, 100, 1, "artist-a"));
        System.out.println("Genre tile identity fixtures passed (native retention, mismatch, placeholders, cleanup).");
    }

    private static void check(boolean condition) {
        if (!condition) throw new AssertionError("Genre tile evidence contract");
    }
}
