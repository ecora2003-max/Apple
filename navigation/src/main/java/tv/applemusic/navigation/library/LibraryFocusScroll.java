package tv.applemusic.navigation.library;

import java.util.function.Predicate;

/** One native focus-gain scroll may be claimed during the exact Library requester's call. */
public final class LibraryFocusScroll {
    private static final ThreadLocal<Predicate<Object>> REQUEST = new ThreadLocal<>();

    private LibraryFocusScroll() {}

    static void requesting(Predicate<Object> owner, Runnable focus) {
        Predicate<Object> previous = REQUEST.get();
        REQUEST.set(owner);
        try {
            focus.run();
        } finally {
            if (previous == null) REQUEST.remove();
            else REQUEST.set(previous);
        }
    }

    /** Called on the gain branch immediately before Compose launches its focus-only scroll coroutine. */
    public static boolean owns(Object gainingNode) {
        Predicate<Object> owner = REQUEST.get();
        if (owner == null || !owner.test(gainingNode)) return false;
        REQUEST.remove();
        return true;
    }
}
