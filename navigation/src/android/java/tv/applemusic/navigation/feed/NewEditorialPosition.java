package tv.applemusic.navigation.feed;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.util.Log;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.compose.ComposePagerBounds;
import tv.applemusic.navigation.position.PositionController;

/** Measured original New LazyColumn and its original horizontal Pager. */
final class NewEditorialPosition {
    final Method onPlaced, attached;
    private final Field spacing;
    private final Object localSpacing;
    private final Method scroll;

    static NewEditorialPosition optional(ClassLoader loader) {
        try { return new NewEditorialPosition(loader); }
        catch (ReflectiveOperationException unavailable) {
            Log.w("TVNewEditorial", "Native shelf measurements unavailable", unavailable);
            return null;
        }
    }

    private NewEditorialPosition(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> outer = Class.forName("U.P", false, loader);
        scroll = outer.getMethod("e", float.class);
        localSpacing = Class.forName("Qb.o", false, loader).getField("c").get(null);
        spacing = Class.forName("ac.l", false, loader).getField("h");
        attached = Class.forName("m1.A", false, loader).getMethod("b");
        onPlaced = Class.forName("m1.n0", false, loader).getMethod("a",
                Class.forName("O0.i", false, loader), Class.forName("pi.l", false, loader));
    }

    float gapDp(Object composer, Method consume) {
        try { return spacing.getFloat(consume.invoke(composer, localSpacing)); }
        catch (ReflectiveOperationException unavailable) { return Float.NaN; }
    }

    RegisteredComponentAdapter.Plan plan(Activity window, View root, Object state, Object pager, Object target,
            boolean card, float gapDp, boolean ensureOnly, FocusController.Request request) {
        boolean reduced = !ValueAnimator.areAnimatorsEnabled();
        try {
            double delta = ComposePagerBounds.scrollDeltaDp(window, root, state, pager, target,
                    card, ensureOnly, gapDp);
            return new RegisteredComponentAdapter.Plan(null,
                    new PositionController.Placement(new Motion(state, request), delta), reduced);
        } catch (ReflectiveOperationException | RuntimeException detached) {
            return new RegisteredComponentAdapter.Plan(null, null, reduced);
        }
    }

    private final class Motion implements PositionController.ScrollAxis {
        private final Object state;
        private final FocusController.Request request;
        private double consumed;

        Motion(Object state, FocusController.Request request) { this.state = state; this.request = request; }
        @Override public double currentOffset() { return consumed; }
        @Override public void moveTo(double offset) {
            if (request.isCancelled()) return;
            try { consumed += (Float) scroll.invoke(state, (float) (offset - consumed)); }
            catch (ReflectiveOperationException detached) { /* The original lazy owner was disposed. */ }
        }
        @Override public PositionController.Motion animateTo(double offset, int duration, Runnable finished) {
            ValueAnimator animator = ValueAnimator.ofFloat((float) consumed, (float) offset);
            animator.setDuration(duration);
            animator.addUpdateListener(frame -> moveTo((Float) frame.getAnimatedValue()));
            animator.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) { finished.run(); }
            });
            animator.start();
            return animator::cancel;
        }
    }
}
