package tv.applemusic.navigation.search;

import java.lang.ref.WeakReference;
import java.util.HashSet;
import java.util.Set;

/** Accepts a proven response only when a native request term uniquely identifies its generation. */
final class LibraryHintQuery {
    private final Set<String> started = new HashSet<>();
    private String query;
    private boolean unique;
    private WeakReference<Object> section = new WeakReference<>(null);

    void begin(String term) {
        query = term;
        unique = term != null && !term.isEmpty() && started.add(term);
        section.clear();
    }

    boolean publish(String term, Object responseSection) {
        if (!unique || responseSection == null || !query.equals(term)) return false;
        section = new WeakReference<>(responseSection);
        return true;
    }

    boolean matches(String term, Object actualSection) {
        return unique && actualSection != null && query.equals(term) && section.get() == actualSection;
    }
}
