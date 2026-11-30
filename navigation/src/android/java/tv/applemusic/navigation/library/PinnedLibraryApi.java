package tv.applemusic.navigation.library;

import android.graphics.RectF;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Public methods and slot types verified against the 7.0.0/1614 Compose runtime. */
final class PinnedLibraryApi {
    private final ClassLoader loader;
    final Class<?> observer, function, requester;
    final Method start, remembered, remember, end, action, value, setValue, keyAction;
    final Method positionHook, requesterHook, focusEvent, focusable, graphics, makeState, colorBackground;
    final Method attached, dimensions, toRoot, scaleX, scaleY;
    final Method gridState, firstIndex, firstOffset, directIndex, rawDelta, canBack, canForward;
    final Method beforePadding, afterPadding, visibleItems, itemIndex, itemKey;
    final Object active, captured, unit, categoryShape, empty;
    final Method then;

    PinnedLibraryApi(ClassLoader loader) throws ReflectiveOperationException {
        this.loader = loader;
        Class<?> modifier = type("O0.i");
        then = modifier.getMethod("d1", modifier);
        empty = type("O0.i$a").getField("a").get(null);
        Class<?> composer = type("z0.m");
        Class<?> coordinates = type("m1.A");
        Class<?> focusState = type("T0.H");
        Class<?> layoutInfo = type("V.C");
        Class<?> lazy = type("V.Y");
        Class<?> layer = type("V0.N");
        observer = type("z0.Z0");
        function = type("pi.l");
        requester = type("T0.A");
        active = focusState.getField("Active").get(null);
        captured = focusState.getField("Captured").get(null);
        unit = type("kotlin.Unit").getField("a").get(null);
        start = composer.getMethod("P", int.class);
        remembered = composer.getMethod("C");
        remember = composer.getMethod("v", Object.class);
        end = composer.getMethod("J");
        action = type("pi.a").getMethod("invoke");
        keyAction = function.getMethod("invoke", Object.class);
        value = type("z0.A1").getMethod("getValue");
        setValue = type("z0.p0").getMethod("setValue", Object.class);
        positionHook = type("m1.n0").getMethod("a", modifier, function);
        requesterHook = type("T0.D").getMethod("a", modifier, requester);
        focusEvent = type("T0.e").getMethod("a", modifier, function);
        focusable = type("K.f0").getMethod("a", modifier, boolean.class, type("Q.k"));
        graphics = type("V0.M").getMethod("a", modifier, function);
        makeState = type("Fi.N").getMethod("n", Object.class);
        colorBackground = type("K.v").getMethod("b", modifier, long.class, type("V0.g0"));
        categoryShape = type("a0.h").getMethod("a", float.class).invoke(null, 8f);
        attached = coordinates.getMethod("b");
        dimensions = coordinates.getMethod("a");
        toRoot = coordinates.getMethod("J", long.class);
        scaleX = layer.getMethod("t0", float.class);
        scaleY = layer.getMethod("g1", float.class);
        gridState = lazy.getMethod("i");
        firstIndex = lazy.getMethod("g");
        firstOffset = lazy.getMethod("h");
        directIndex = lazy.getMethod("j", int.class, int.class, boolean.class);
        rawDelta = lazy.getMethod("e", float.class);
        canBack = lazy.getMethod("c");
        canForward = lazy.getMethod("d");
        beforePadding = layoutInfo.getMethod("d");
        afterPadding = layoutInfo.getMethod("i");
        visibleItems = layoutInfo.getMethod("h");
        itemIndex = type("V.m").getMethod("getIndex");
        itemKey = type("V.m").getMethod("getKey");
    }

    Object position(Object modifier, InvocationHandler listener) throws ReflectiveOperationException {
        return positionHook.invoke(null, modifier, proxy(function, listener));
    }

    RectF bounds(Object coordinate) throws ReflectiveOperationException {
        if (coordinate == null || !Boolean.TRUE.equals(attached.invoke(coordinate))) return null;
        long extent = (Long) dimensions.invoke(coordinate);
        int w = (int) (extent >>> 32);
        int h = (int) extent;
        if (w <= 0 || h <= 0) return null;
        long start = (Long) toRoot.invoke(coordinate, 0L);
        long end = (Long) toRoot.invoke(coordinate, offset(w, h));
        float left = x(start), top = y(start), right = x(end), bottom = y(end);
        if (!Float.isFinite(top) || !Float.isFinite(bottom) || right <= left || bottom <= top) return null;
        return new RectF(left, top, right, bottom);
    }

    Object proxy(Class<?> contract, InvocationHandler callbacks) {
        return Proxy.newProxyInstance(loader, new Class<?>[]{contract}, (proxy, method, args) -> {
            switch (method.getName()) {
                case "hashCode": return System.identityHashCode(proxy);
                case "equals": return proxy == args[0];
                case "toString": return "Library Compose binding";
                default: return callbacks.invoke(proxy, method, args);
            }
        });
    }

    Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    static Object field(Object owner, String name) throws ReflectiveOperationException {
        return owner.getClass().getField(name).get(owner);
    }

    static Object call(Object owner, String name) throws ReflectiveOperationException {
        return owner.getClass().getMethod(name).invoke(owner);
    }

    private static long offset(float x, float y) {
        return ((long) Float.floatToRawIntBits(x) << 32) | (Float.floatToRawIntBits(y) & 0xffffffffL);
    }

    private static float x(long nativeOffset) { return Float.intBitsToFloat((int) (nativeOffset >>> 32)); }
    private static float y(long nativeOffset) { return Float.intBitsToFloat((int) nativeOffset); }
}
