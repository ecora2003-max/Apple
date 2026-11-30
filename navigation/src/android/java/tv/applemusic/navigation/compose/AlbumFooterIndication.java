package tv.applemusic.navigation.compose;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/** Use the track's theme Ripple factory on the original, full-width, single-click footer node. */
final class AlbumFooterIndication {
    private final Method ripple, clickable;
    private final Field trackColor;
    private final Constructor<?> source;

    AlbumFooterIndication(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> palette = Class.forName("Rb.C5", false, loader);
        trackColor = palette.getField("j");
        ripple = Class.forName("w0.F3", false, loader).getMethod("a", float.class, int.class, long.class, boolean.class);
        source = Class.forName("Q.l", false, loader).getConstructor();
        clickable = Class.forName("K.S", false, loader).getMethod("a", Class.forName("O0.i", false, loader),
                Class.forName("Q.k", false, loader), Class.forName("K.y0", false, loader), boolean.class,
                Class.forName("w1.l", false, loader), Class.forName("pi.a", false, loader));
    }

    Object newSource() throws ReflectiveOperationException { return source.newInstance(); }

    Object click(Object base, Object palette, Object action, Object events) throws ReflectiveOperationException {
        Object trackRipple = ripple.invoke(null, 0f, 3, trackColor.getLong(palette), false);
        return clickable.invoke(null, base, events, trackRipple, true, null, action);
    }
}
