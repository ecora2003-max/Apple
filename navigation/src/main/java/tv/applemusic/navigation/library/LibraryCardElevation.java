package tv.applemusic.navigation.library;

import java.lang.reflect.Method;
import java.util.List;

/** Native grid peers add one unit during a drag or its settling animation. */
final class LibraryCardElevation {
    private final Method then, value;
    private final Object aboveSettlingPeer;

    LibraryCardElevation(Method then, Method value, Object one) throws ReflectiveOperationException {
        this.then = then;
        this.value = value;
        aboveSettlingPeer = then.invoke(one, one);
    }

    Object apply(Object original, Object focusedState, List<?> dragKeys) throws ReflectiveOperationException {
        if (!Boolean.TRUE.equals(value.invoke(focusedState))) return original;
        for (Object activeKey : dragKeys) {
            // k is the live pointer-drag key; the settling key s independently retains its native +1.
            if (activeKey == null || value.invoke(activeKey) != null) return original;
        }
        return then.invoke(original, aboveSettlingPeer);
    }
}
