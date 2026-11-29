package tv.applemusic.navigation.search;

import java.util.Objects;

/** Submitted native query identity, including A→B→A within the same ViewModel. */
final class NativeResultQuery {
    private final String term;
    private final long revision;

    NativeResultQuery(String term) { this(term, 0L); }

    private NativeResultQuery(String term, long revision) {
        this.term = term;
        this.revision = revision;
    }

    NativeResultQuery commit(String next) {
        return Objects.equals(term, next) ? this : new NativeResultQuery(next, revision + 1);
    }

    boolean matches(String nativeTerm, NativeResultQuery current) {
        return current != null && revision == current.revision && Objects.equals(term, nativeTerm)
                && Objects.equals(term, current.term);
    }
}
