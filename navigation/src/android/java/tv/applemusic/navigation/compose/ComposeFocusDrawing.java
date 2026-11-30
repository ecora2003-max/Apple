package tv.applemusic.navigation.compose;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

import tv.applemusic.navigation.visual.FocusPresentationGroup;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;

/** Focus drawing appended to the actual native component, inside its unscaled layout position. */
final class ComposeFocusDrawing implements NativeFocusBinding.Component {
    private static final String TAG = "TVComposeFocusDrawing";
    private static final Frame DEFAULT = new Frame(1f, 0f);
    private final Api api;
    private final BooleanSupplier usable, focused;
    private final boolean scaled, round, shelfHeading;
    private final float linkDensity;
    private final Object state, render;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Frame current = DEFAULT, target = DEFAULT;
    private ValueAnimator motion;
    private boolean failed;

    ComposeFocusDrawing(Api api, FocusStyle.Role role, BooleanSupplier usable, BooleanSupplier focused,
            float linkDensity, boolean shelfHeading)
            throws ReflectiveOperationException {
        this.api = api;
        this.usable = usable;
        this.focused = focused;
        this.linkDensity = linkDensity;
        this.shelfHeading = shelfHeading;
        scaled = role == FocusStyle.Role.MEDIA || role == FocusStyle.Role.PRIMARY_FILLED;
        round = role == FocusStyle.Role.ACTION;
        state = api.common.makeState(DEFAULT);
        render = scaled ? api.common.callback(this::scale) : api.common.callback(this::draw);
    }

    Object modifier(Object modifier) {
        try {
            return scaled ? api.graphics.invoke(null, modifier, render) : api.common.drawBehind(modifier, render);
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed(error);
            return modifier;
        }
    }

    private void scale(Object scope) {
        if (failed) return;
        try {
            Frame frame = (Frame) api.common.readState(state);
            api.scaleX.invoke(scope, frame.scale);
            api.scaleY.invoke(scope, frame.scale);
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed(error);
        }
    }

    private void draw(Object scope) {
        if (failed) return;
        try {
            Frame frame = (Frame) api.common.readState(state);
            if (frame.fill <= 0f) return;
            Canvas canvas = api.common.canvas(scope);
            long size = api.common.size(scope);
            float width = Float.intBitsToFloat((int) (size >>> 32));
            float height = Float.intBitsToFloat((int) size);
            if (linkDensity > 0) {
                LinkedTextFocus.draw(canvas, paint, width, height, linkDensity, shelfHeading, frame.fill);
                return;
            }
            float radius = Math.min(width, height) * (round ? .5f : .18f);
            paint.setColor(0xffa7a7aa);
            paint.setAlpha(Math.round(168 * frame.fill));
            canvas.drawRoundRect(0, 0, width, height, radius, radius, paint);
        } catch (ReflectiveOperationException | RuntimeException error) {
            failed(error);
        }
    }

    @Override public FocusStyle.State readNativeState(NativeFocusBinding.Item item) {
        boolean live = usable.getAsBoolean();
        return new FocusStyle.State(live, live, live, focused.getAsBoolean(),
                false, false, false, false, false);
    }

    @Override public void present(FocusStyle.Presentation presentation) {
        if (failed) return;
        // The native child draws playing, selection and download markers in this same subtree.
        Frame next = new Frame((float) presentation.visualScale,
                presentation.highlight == FocusStyle.Highlight.NATIVE_GRAY_FILL ? 1f : 0f);
        int duration = scaled ? presentation.scaleDurationMs : presentation.fillDurationMs;
        if (next.same(target) && (duration != 0 || next.same(current))) return;
        cancel();
        target = next;
        if (duration == 0 || !ValueAnimator.areAnimatorsEnabled() || next.same(current)) {
            update(next);
            return;
        }
        Frame start = current;
        motion = ValueAnimator.ofFloat(0, 1);
        motion.setDuration(duration);
        motion.setInterpolator(new DecelerateInterpolator());
        motion.addUpdateListener(value -> update(start.interpolate(next, value.getAnimatedFraction())));
        motion.start();
    }

    @Override public void clearPresentation() {
        cancel();
        target = DEFAULT;
        update(DEFAULT);
    }

    private void cancel() {
        if (motion != null) motion.cancel();
        motion = null;
    }

    private void update(Frame frame) {
        current = frame;
        try { api.common.writeState(state, frame); }
        catch (ReflectiveOperationException error) { failed(error); }
    }

    private void failed(Exception error) {
        if (!failed) Log.w(TAG, "Native component focus drawing unavailable", error);
        failed = true;
        cancel();
    }

    private static final class Frame {
        final float scale, fill;

        Frame(float scale, float fill) {
            this.scale = scale;
            this.fill = fill;
        }

        boolean same(Frame other) {
            return scale == other.scale && fill == other.fill;
        }

        Frame interpolate(Frame next, float fraction) {
            return new Frame(scale + (next.scale - scale) * fraction,
                    fill + (next.fill - fill) * fraction);
        }
    }

    /** Keeps styles scoped to the owning window and actual logical peers. */
    static final class WindowPresentation implements AutoCloseable {
        private final View root;
        final FocusPresentationGroup group = new FocusPresentationGroup();
        private final ViewTreeObserver.OnWindowFocusChangeListener window;
        private final ViewTreeObserver.OnTouchModeChangeListener touch;
        private ViewTreeObserver observer;
        private boolean active, reduced;

        WindowPresentation(View root, Runnable invalidate) {
            this.root = root;
            window = focused -> invalidate.run();
            touch = inTouchMode -> invalidate.run();
        }

        void observe() {
            ViewTreeObserver next = root.getViewTreeObserver();
            if (next == observer || !next.isAlive()) return;
            detach();
            observer = next;
            observer.addOnWindowFocusChangeListener(window);
            observer.addOnTouchModeChangeListener(touch);
        }

        void refresh(boolean ownsInput) {
            boolean nextActive = ownsInput && root.isShown() && root.hasWindowFocus() && !root.isInTouchMode();
            boolean nextReduced = !ValueAnimator.areAnimatorsEnabled();
            if (active == nextActive && reduced == nextReduced) return;
            active = nextActive;
            reduced = nextReduced;
            group.context(active, true, reduced || !active);
        }

        private void detach() {
            if (observer != null && observer.isAlive()) {
                observer.removeOnWindowFocusChangeListener(window);
                observer.removeOnTouchModeChangeListener(touch);
            }
            observer = null;
        }

        @Override public void close() {
            detach();
        }
    }

    static final class Api {
        final PinnedTopDraw.Api common;
        final Method graphics, scaleX, scaleY;

        static Api optional(ClassLoader loader, Object unit) {
            try { return new Api(loader, unit); }
            catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(TAG, "Pinned native focus drawing unavailable", error);
                return null;
            }
        }

        ComposeFocusDrawing create(FocusStyle.Role role, BooleanSupplier usable, BooleanSupplier focused) {
            return create(role, usable, focused, 0f, false);
        }

        ComposeFocusDrawing createLink(View view, boolean shelfHeading, BooleanSupplier usable, BooleanSupplier focused) {
            return create(FocusStyle.Role.LINK, usable, focused, view.getResources().getDisplayMetrics().density, shelfHeading);
        }

        private ComposeFocusDrawing create(FocusStyle.Role role, BooleanSupplier usable, BooleanSupplier focused,
                float density, boolean shelfHeading) {
            try { return new ComposeFocusDrawing(this, role, usable, focused, density, shelfHeading); }
            catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(TAG, "Could not initialize component focus drawing", error);
                return null;
            }
        }

        private Api(ClassLoader loader, Object unit) throws ReflectiveOperationException {
            common = new PinnedTopDraw.Api(loader, unit);
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> callback = Class.forName("pi.l", false, loader);
            Class<?> layer = Class.forName("V0.N", false, loader);
            graphics = Class.forName("V0.M", false, loader).getMethod("a", modifier, callback);
            scaleX = layer.getMethod("t0", float.class);
            scaleY = layer.getMethod("g1", float.class);
        }
    }
}
