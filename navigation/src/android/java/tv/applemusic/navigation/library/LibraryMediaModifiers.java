package tv.applemusic.navigation.library;

import android.util.Log;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/** Optional presentation for the 1614 native media item and its private CombinedClickable source. */
final class LibraryMediaModifiers {
    private final LibraryCardElevation elevation;
    private final Class<?> source, clickElement, focus, unfocus;
    private final Constructor<?> nativeSource, clickable;
    private final Method tryEmit, emit;

    LibraryMediaModifiers(PinnedLibraryApi api) throws ReflectiveOperationException {
        // R8 specialized this native ZIndexElement constructor to the constant 1f.
        Object one = api.type("O0.n").getConstructor().newInstance();
        elevation = new LibraryCardElevation(api.then, api.value, one);
        source = api.type("Q.k");
        nativeSource = api.type("Q.l").getConstructor();
        Class<?> interaction = api.type("Q.j");
        tryEmit = source.getMethod("a", interaction);
        emit = source.getMethod("b", interaction, api.type("kotlin.coroutines.Continuation"));
        focus = api.type("Q.d");
        unfocus = api.type("Q.e");
        clickElement = api.type("K.W");
        Class<?> action = api.type("pi.a");
        clickable = clickElement.getDeclaredConstructor(source, api.type("K.F0"), boolean.class,
                boolean.class, action, action);
        clickable.setAccessible(true);
    }

    Object raise(Object modifier, Object raisedState, java.util.List<Object> dragKeys) {
        try {
            return elevation.apply(modifier, raisedState, dragKeys);
        } catch (ReflectiveOperationException | RuntimeException stale) {
            return modifier;
        }
    }

    Object source(PinnedLibraryApi api) throws ReflectiveOperationException {
        return api.proxy(source, new MediaFocusInteractions(nativeSource.newInstance(), focus, unfocus,
                api.unit, tryEmit, emit));
    }

    Object click(Object original, Object source, Object primaryAction, Object menuAction) {
        if (!clickElement.isInstance(original)) return original;
        try {
            // K.S.e(menuAction, primaryAction) stores primary in W.e and the menu in W.f.
            return clickable.newInstance(source, null, true, true, primaryAction, menuAction);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w("TVLibraryContent", "Native card interaction source unavailable", failure);
            return original;
        }
    }
}
