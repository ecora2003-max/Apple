package tv.applemusic.navigation.compose;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.Log;
import android.view.animation.DecelerateInterpolator;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.diagnostics.TopNavigationTrace;
import tv.applemusic.navigation.visual.TopTabBubble;

/** Draw modifiers attached directly to the original row and original round action buttons. */
final class PinnedTopDraw {
    private static final String LOG = "TVTopComposeDraw";
    private final Api api;
    private final Object state;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Object drawBlock;
    private final boolean row;
    private ValueAnimator animation;
    private TopTabBubble.Frame current = new TopTabBubble.Frame(0, 0, 0);
    private TopTabBubble.Frame target = current;
    private float top, bottom;
    private boolean drawFailed;
    private Key traceKey;
    private int traceIndex, lastTraceFlags = -1;
    private boolean traceFocused, traceBounds;

    PinnedTopDraw(Api api, boolean row) throws ReflectiveOperationException {
        this.api = api;
        this.row = row;
        state = api.makeState(current);
        drawBlock = api.callback(this::draw);
    }

    Object modifier(Object modifier) throws ReflectiveOperationException {
        return api.drawBehind(modifier, drawBlock);
    }

    void target(RectF bounds, boolean focused, boolean visible) {
        if (!row) {
            retarget(new TopTabBubble.Frame(0, 0, focused && visible ? 0.66 : 0), 150);
        } else if (bounds == null || !visible) {
            retarget(new TopTabBubble.Frame(target.x, target.width, 0), TopTabBubble.DURATION_MS);
        } else {
            top = bounds.top;
            bottom = bounds.bottom;
            TopTabBubble.Frame next = new TopTabBubble.Frame(bounds.left, bounds.width(), focused ? 0.68 : 0.25);
            if (current.width == 0) update(new TopTabBubble.Frame(next.x, next.width, 0));
            retarget(next, TopTabBubble.DURATION_MS);
        }
    }

    private void retarget(TopTabBubble.Frame next, int durationMs) {
        if (same(target, next)) return;
        target = next;
        if (animation != null) animation.cancel();
        animation = null;
        if (!ValueAnimator.areAnimatorsEnabled()) {
            update(target);
            return;
        }
        TopTabBubble.Frame start = current;
        animation = ValueAnimator.ofFloat(0, 1);
        animation.setDuration(durationMs);
        animation.setInterpolator(new DecelerateInterpolator());
        animation.addUpdateListener(value -> update(start.interpolate(next, value.getAnimatedFraction())));
        animation.start();
    }

    private static boolean same(TopTabBubble.Frame first, TopTabBubble.Frame second) {
        return first.x == second.x && first.width == second.width && first.opacity == second.opacity;
    }

    private void update(TopTabBubble.Frame frame) {
        current = frame;
        try { api.writeState(state, frame); }
        catch (ReflectiveOperationException | RuntimeException error) { failed(error); }
    }

    void traceTarget(Key key, int index, boolean focused, boolean bounds) {
        if (Objects.equals(traceKey, key) && traceIndex == index && traceFocused == focused
                && traceBounds == bounds) return;
        traceKey = key;
        traceIndex = index;
        traceFocused = focused;
        traceBounds = bounds;
        lastTraceFlags = -1;
    }

    void clearTraceTarget() {
        traceKey = null;
        lastTraceFlags = -1;
    }

    private void reportDraw(boolean bounds, boolean attempted, boolean succeeded) {
        if (traceKey == null) return;
        int flags = (bounds ? 1 : 0) | (attempted ? 2 : 0) | (succeeded ? 4 : 0);
        if (lastTraceFlags == flags) return;
        lastTraceFlags = flags;
        TopNavigationTrace.draw(traceKey, traceIndex, traceFocused, bounds, attempted, succeeded);
    }

    private void draw(Object scope) {
        boolean bounds = traceBounds;
        boolean attempted = false;
        boolean succeeded = false;
        try {
            if (drawFailed) return;
            TopTabBubble.Frame frame = (TopTabBubble.Frame) api.readState(state);
            if (frame.opacity <= 0) return;
            attempted = true;
            Canvas canvas = api.canvas(scope);
            paint.setColor(0xffa7a7aa);
            paint.setAlpha((int) Math.round(255 * frame.opacity));
            if (row) {
                float radius = (bottom - top) / 2;
                canvas.drawRoundRect((float) frame.x, top, (float) (frame.x + frame.width), bottom,
                        radius, radius, paint);
            } else {
                long size = api.size(scope);
                float width = Float.intBitsToFloat((int) (size >>> 32));
                float height = Float.intBitsToFloat((int) size);
                if (traceKey != null) bounds = width > 0f && height > 0f;
                float radius = Math.min(width, height) / 2;
                canvas.drawRoundRect(0, 0, width, height, radius, radius, paint);
            }
            succeeded = true;
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed(error);
        } finally {
            reportDraw(bounds, attempted, succeeded);
        }
    }

    void dispose() {
        if (animation != null) animation.cancel();
    }

    private void failed(Exception error) {
        if (!drawFailed) Log.w(LOG, "Native toolbar animation unavailable", error);
        drawFailed = true;
        dispose();
    }

    static final class Api {
        private final Class<?> callbackType;
        private final Object unit;
        private final Method drawBehind, drawContext, drawCanvas, androidCanvas, drawSize;
        private final Method createState, setState, getState, positioned, attached, relativeBounds;
        private final Field left, top, right, bottom;

        Api(ClassLoader loader, Object unit) throws ReflectiveOperationException {
            this.unit = unit;
            Class<?> modifier = Class.forName("O0.i", false, loader);
            callbackType = Class.forName("pi.l", false, loader);
            drawBehind = Class.forName("S0.l", false, loader).getMethod("a", modifier, callbackType);
            Class<?> drawScope = Class.forName("X0.e", false, loader);
            drawContext = drawScope.getMethod("G1");
            drawSize = drawScope.getMethod("c");
            drawCanvas = Class.forName("X0.a$b", false, loader).getMethod("a");
            androidCanvas = Class.forName("V0.c", false, loader)
                    .getMethod("b", Class.forName("V0.x", false, loader));
            createState = Class.forName("Fi.N", false, loader).getMethod("n", Object.class);
            setState = Class.forName("z0.p0", false, loader).getMethod("setValue", Object.class);
            getState = Class.forName("z0.A1", false, loader).getMethod("getValue");
            positioned = Class.forName("m1.n0", false, loader).getMethod("a", modifier, callbackType);
            Class<?> coordinates = Class.forName("m1.A", false, loader);
            attached = coordinates.getMethod("b");
            relativeBounds = coordinates.getMethod("K", coordinates, boolean.class);
            Class<?> rect = Class.forName("U0.d", false, loader);
            left = rect.getField("a");
            top = rect.getField("b");
            right = rect.getField("c");
            bottom = rect.getField("d");
        }

        Object drawBehind(Object modifier, Object callback) throws ReflectiveOperationException {
            return drawBehind.invoke(null, modifier, callback);
        }

        Object makeState(Object initial) throws ReflectiveOperationException {
            return createState.invoke(null, initial);
        }

        Object readState(Object state) throws ReflectiveOperationException {
            return getState.invoke(state);
        }

        void writeState(Object state, Object value) throws ReflectiveOperationException {
            setState.invoke(state, value);
        }

        Canvas canvas(Object scope) throws ReflectiveOperationException {
            Object context = drawContext.invoke(scope);
            return (Canvas) androidCanvas.invoke(null, drawCanvas.invoke(context));
        }

        long size(Object scope) throws ReflectiveOperationException {
            return (Long) drawSize.invoke(scope);
        }

        Object callback(Consumer<Object> value) {
            return Proxy.newProxyInstance(callbackType.getClassLoader(), new Class<?>[]{callbackType},
                    (proxy, method, args) -> {
                        switch (method.getName()) {
                            case "hashCode": return System.identityHashCode(proxy);
                            case "equals": return proxy == args[0];
                            case "toString": return "NativeToolbarDraw";
                            case "invoke": value.accept(args[0]); return unit;
                            default: throw new IllegalStateException("Unexpected native drawing callback");
                        }
                    });
        }

        Object positionModifier(Object modifier, Object callback) throws ReflectiveOperationException {
            return positioned.invoke(null, modifier, callback);
        }

        RectF bounds(Object row, Object item) throws ReflectiveOperationException {
            if (row == null || item == null || !Boolean.TRUE.equals(attached.invoke(row))
                    || !Boolean.TRUE.equals(attached.invoke(item))) return null;
            Object bounds = relativeBounds.invoke(row, item, false);
            return new RectF(left.getFloat(bounds), top.getFloat(bounds), right.getFloat(bounds), bottom.getFloat(bounds));
        }
    }
}
