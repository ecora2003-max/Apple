package tv.applemusic.navigation.compose;

import android.graphics.RectF;
import android.util.Log;
import android.os.SystemClock;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.Predicate;

/** Native Compose placement of a measured original side action, including its hit target. */
final class PinnedTopPlacement {
    static final int GAP_DP = 16;
    private static Api nativeApi;
    private final PinnedTopDraw.Api drawing;
    private final Object offsetState, offset, coordinatesObserver;
    private final Api api;
    private WeakReference<Object> coordinates = new WeakReference<>(null);
    private final WeakReference<View> view;
    private final TopSideOffset placement = new TopSideOffset();
    private final Predicate<View> dockVisible;
    private final Runnable update;
    private RectF invalidTarget, invalidViewport;
    private long invalidSince;
    private final Runnable remeasure = this::remeasure;

    private void remeasure() {
        View surface = view.get();
        if (surface != null && surface.isAttachedToWindow()) {
            update.run();
            surface.invalidate();
        }
    }

    PinnedTopPlacement(PinnedTopDraw.Api drawing, ClassLoader loader, View view, Predicate<View> dockVisible, Runnable update)
            throws ReflectiveOperationException {
        if (nativeApi == null) nativeApi = new Api(loader);
        api = nativeApi;
        this.drawing = drawing;
        this.view = new WeakReference<>(view);
        this.dockVisible = dockVisible;
        this.update = update;
        offsetState = api.createState.invoke(null, new Object[]{null});
        offset = Proxy.newProxyInstance(api.function.getClassLoader(), new Class<?>[]{api.function},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "hashCode": return System.identityHashCode(proxy);
                        case "equals": return proxy == args[0];
                        case "toString": return "NativeToolbarOffset";
                        case "invoke":
                            View surface = this.view.get();
                            if (surface == null) return api.intOffset.newInstance(0L);
                            boolean dock = dockVisible.test(surface);
                            boolean ready = placement.ready(dock);
                            long offsetValue = placement.place((Long) api.getState.invoke(offsetState), dock,
                                    Math.max(surface.getRootView().getHeight(), surface.getResources().getDisplayMetrics().heightPixels),
                                    surface.isAttachedToWindow() && surface.isShown());
                            if (ready != placement.ready(dock)) update.run();
                            long relative = TopSideOffset.relative(offsetValue,
                                    api.direction.invoke(args[0]) == api.ltr, (int) api.parentWidth.invoke(args[0]));
                            return api.intOffset.newInstance(relative);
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

    boolean ownsSurface(View surface) { return view.get() == surface; }

    boolean ready() {
        View surface = view.get();
        return surface != null && placement.ready(dockVisible.test(surface));
    }

    /** Called only with both original measurements, when the proposed hit box cannot fit. */
    boolean outsideViewport(RectF target, RectF viewport) throws ReflectiveOperationException {
        View surface = view.get();
        if (surface == null || !placement.awaitingFirstPlacement() || placement.hasMeasuredTarget()) return false;
        if (!target.equals(invalidTarget) || !viewport.equals(invalidViewport)) {
            invalidTarget = new RectF(target);
            invalidViewport = new RectF(viewport);
            invalidSince = SystemClock.uptimeMillis();
            surface.removeCallbacks(remeasure);
            surface.postDelayed(remeasure, 1500);
            return false;
        }
        if (SystemClock.uptimeMillis() - invalidSince < 1500 || !surface.isShown() || !surface.hasWindowFocus()
                || !surface.isLaidOut() || surface.isLayoutRequested() || surface.getRootView().isLayoutRequested()
                || !dockVisible.test(surface)) return false;
        api.setState.invoke(offsetState, 0L);
        placement.useNative();
        surface.requestLayout();
        Log.w("TVTopNav", "Keeping native toolbar placement: measured dock target outside original viewport");
        return true;
    }

    Object measureButton(Object nativeModifier) throws ReflectiveOperationException {
        return drawing.positionModifier(nativeModifier, coordinatesObserver);
    }

    RectF measuredButton() throws ReflectiveOperationException {
        RectF bounds = api.screenBounds(coordinates.get());
        if (bounds != null) {
            // The native clickable is inside the translated outer Box. Recover its unshifted
            // position using the offset consumed by placement, never a pending state request.
            long applied = placement.applied();
            bounds.offset(-(int) (applied >> 32), -(int) applied);
        }
        return bounds;
    }

    RectF measuredViewport() {
        View current = view.get();
        if (current == null || !current.isAttachedToWindow() || !current.isShown()) return null;
        int[] location = new int[2];
        current.getLocationOnScreen(location);
        return new RectF(location[0], location[1], location[0] + current.getWidth(), location[1] + current.getHeight());
    }

    boolean move(int dx, int dy) throws ReflectiveOperationException {
        if (invalidTarget != null) {
            View surface = view.get();
            if (surface != null) surface.removeCallbacks(remeasure);
            invalidTarget = invalidViewport = null;
        }
        long packed = TopSideOffset.pack(dx, dy);
        if (placement.needs(packed)) {
            api.setState.invoke(offsetState, packed);
            placement.requested(packed);
            return true;
        }
        return false;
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
        final Method direction, parentWidth;
        final Object ltr;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            function = Class.forName("pi.l", false, loader);
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> coordinates = Class.forName("m1.A", false, loader);
            attached = coordinates.getMethod("b");
            toScreen = coordinates.getMethod("y", long.class);
            size = coordinates.getMethod("a");
            offsetModifier = Class.forName("S.w0", false, loader).getMethod("a", modifier, function);
            Class<?> scope = Class.forName("m1.y0$a", false, loader);
            direction = scope.getMethod("f");
            parentWidth = scope.getMethod("g");
            ltr = direction.getReturnType().getField("Ltr").get(null);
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
