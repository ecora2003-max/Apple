package tv.applemusic.navigation.library;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/** Keep the native item's interaction stream intact except for its redundant focus-only indication. */
final class MediaFocusInteractions implements InvocationHandler {
    private final Object original, unit;
    private final Class<?> focus, unfocus;
    private final Method tryEmit, emit;

    MediaFocusInteractions(Object original, Class<?> focus, Class<?> unfocus, Object unit,
            Method tryEmit, Method emit) {
        this.original = original;
        this.focus = focus;
        this.unfocus = unfocus;
        this.unit = unit;
        this.tryEmit = tryEmit;
        this.emit = emit;
    }

    @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if (args != null && args.length > 0 && (focus.isInstance(args[0]) || unfocus.isInstance(args[0]))) {
            if (method.equals(tryEmit)) return true;
            if (method.equals(emit)) return unit;
        }
        try { return method.invoke(original, args); }
        catch (InvocationTargetException error) { throw error.getCause(); }
    }
}
