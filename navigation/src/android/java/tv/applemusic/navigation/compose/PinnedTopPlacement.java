package tv.applemusic.navigation.compose;

import android.graphics.RectF;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/** Native Compose placement of a measured original side action, including its hit target. */
final class PinnedTopPlacement {
    static final int GAP_DP = 16;
    private static Api nativeApi;
    private final PinnedTopDraw.Api drawing;
    private final Object offsetState, offset, coordinatesObserver;
    private final Api api;
    private WeakReference<Object> coordinates = new WeakReference<>(null);
    private final WeakReference<View> view;
    private long currentOffset;
    private long appliedOffset;

    PinnedTopPlacement(PinnedTopDraw.Api drawing, ClassLoader loader, View view, Runnable update)
            throws ReflectiveOperationException {
        if (nativeApi == null) nativeApi = new Api(loader);
        api = nativeApi;
        this.drawing = drawing;
        this.view = new WeakReference<>(view);
        offsetState = api.createState.invoke(null, 0L);
        offset = Proxy.newProxyInstance(api.function.getClassLoader(), new Class<?>[]{api.function},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "hashCode": return System.identityHashCode(proxy);
                        case "equals": return proxy == args[0];
                        case "toString": return "NativeToolbarOffset";
                        case "invoke":
                            appliedOffset = (Long) api.getState.invoke(offsetState);
                            return api.intOffset.newInstance(appliedOffset);
                        default: throw new IllegalStateException("Unexpected native offset callback");
                    }
                });
        coordinatesObserver = drawing.callback(placed -> {
            coordinates = new WeakReference<>(placed);
            update.run();
        });
    }

    Object modifier(Object nativeModifier) throws ReflectiveOperationException {
        return api.offsetModifier.invoke(null, nativeModifier, offset);
    }

    Object measureButton(Object nativeModifier) throws ReflectiveOperationException {
        return drawing.positionModifier(nativeModifier, coordinatesObserver);
    }

    RectF measuredButton() throws ReflectiveOperationException {
        RectF bounds = api.screenBounds(coordinates.get());
        if (bounds != null) {
            // The native clickable is inside the translated outer Box. Recover its unshifted
            // position using the offset consumed by placement, never a pending state request.
            bounds.offset(-(int) (appliedOffset >> 32), -(int) appliedOffset);
        }
        return bounds;
    }

    RectF measuredViewport() {
        View current = view.get();
        if (current == null || !current.isAttachedToWindow() || !current.isShown()
                || current.getLayoutDirection() != View.LAYOUT_DIRECTION_LTR) return null;
        int[] location = new int[2];
        current.getLocationOnScreen(location);
        return new RectF(location[0], location[1], location[0] + current.getWidth(), location[1] + current.getHeight());
    }

    void move(int dx, int dy) throws ReflectiveOperationException {
        long packed = ((long) dx << 32) | (dy & 0xffffffffL);
        if (packed != currentOffset) {
            api.setState.invoke(offsetState, packed);
            currentOffset = packed;
        }
    }

    static RectF screenBounds(Object coordinates) throws ReflectiveOperationException {
        if (coordinates == null) return null;
        if (nativeApi == null) nativeApi = new Api(coordinates.getClass().getClassLoader());
        return nativeApi.screenBounds(coordinates);
    }

    private static final class Api {
        final Class<?> function;
        final Method offsetModifier, attached, toScreen, size, createState, getState, setState;
        final Constructor<?> intOffset;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            function = Class.forName("pi.l", false, loader);
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> coordinates = Class.forName("m1.A", false, loader);
            attached = coordinates.getMethod("b");
            toScreen = coordinates.getMethod("y", long.class);
            size = coordinates.getMethod("a");
            offsetModifier = Class.forName("S.w0", false, loader).getMethod("a", modifier, function);
            intOffset = Class.forName("O1.j", false, loader).getConstructor(long.class);
            createState = Class.forName("Fi.N", false, loader).getMethod("n", Object.class);
            getState = Class.forName("z0.A1", false, loader).getMethod("getValue");
            setState = Class.forName("z0.p0", false, loader).getMethod("setValue", Object.class);
        }

        RectF screenBounds(Object nativeCoordinates) throws ReflectiveOperationException {
            if (nativeCoordinates == null || !Boolean.TRUE.equals(attached.invoke(nativeCoordinates))) return null;
            long origin = (Long) toScreen.invoke(nativeCoordinates, 0L);
            long dimensions = (Long) size.invoke(nativeCoordinates);
            float x = Float.intBitsToFloat((int) (origin >>> 32));
            float y = Float.intBitsToFloat((int) origin);
            int width = (int) (dimensions >>> 32);
            int height = (int) dimensions;
            if (!Float.isFinite(x) || !Float.isFinite(y) || width <= 0 || height <= 0) return null;
            return new RectF(x, y, x + width, y + height);
        }
    }
}
