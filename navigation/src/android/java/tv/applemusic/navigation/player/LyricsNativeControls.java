package tv.applemusic.navigation.player;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.graphics.Rect;
import android.view.View;
import android.view.ViewParent;
import android.widget.SeekBar;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

/** The existing Lyrics renderer's visibility animation and its standard, non-radio progress row. */
final class LyricsNativeControls {
    final Object fragment;
    final View surface;
    final SeekBar seek;
    private final View progressRoot;
    private final Method activeProgress;
    final PlayerSeekBinding seekBinding;
    private final Method animate, cancelTimer;
    private final Field animation;
    private AnimatorSet pending;
    private AnimatorListenerAdapter completion;

    static LyricsNativeControls bind(Object fragment, View root, View surface, BooleanSupplier eligible) {
        if (surface == null) return null;
        try {
            Class<?> type = fragment.getClass();
            Object binding = type.getField("l0").get(fragment);
            Object renderer = binding.getClass().getField("i0").get(binding);
            Field bindingRoot = Class.forName("androidx.databinding.ViewDataBinding", false,
                    type.getClassLoader()).getField("d");
            if (type.getMethod("S1").invoke(fragment) != surface || bindingRoot.get(renderer) != surface) return null;
            Object progress = renderer.getClass().getField("h0").get(renderer);
            Object progressRoot = bindingRoot.get(progress);
            if (!(progressRoot instanceof View) || ((View) progressRoot).getId() != 0x7f0a09a1
                    || surface.findViewById(0x7f0a09a1) != progressRoot) return null;
            View bar = ((View) progressRoot).findViewById(0x7f0a08fe);
            if (!(bar instanceof SeekBar) || root.findViewById(0x7f0a08bd) != surface) return null;
            PlayerSeekBinding seekBinding = PlayerSeekBinding.create(fragment, renderer, (SeekBar) bar, eligible,
                    LyricsPanelNavigation.SCOPE);
            if (seekBinding == null) return null;
            return new LyricsNativeControls(fragment, surface, (View) progressRoot, (SeekBar) bar, seekBinding);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return null;
        }
    }

    private LyricsNativeControls(Object fragment, View surface, View progressRoot, SeekBar seek, PlayerSeekBinding binding)
            throws ReflectiveOperationException {
        this.fragment = fragment;
        this.surface = surface;
        this.seek = seek;
        this.progressRoot = progressRoot;
        seekBinding = binding;
        Class<?> type = fragment.getClass();
        activeProgress = type.getMethod("R1");
        animate = type.getMethod("N1", int.class, int[].class);
        cancelTimer = type.getMethod("O1");
        animation = type.getField("b0");
    }

    boolean ownsTimeline() {
        try {
            return activeProgress.invoke(fragment) == progressRoot && seek.getMax() > seek.getMin();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            return false;
        }
    }

    boolean reveal(Runnable complete) {
        forgetAnimation();
        try {
            cancelTimer.invoke(fragment);
            animate.invoke(fragment, View.VISIBLE, new int[0]);
            Object value = animation.get(fragment);
            if (!(value instanceof AnimatorSet) || !((AnimatorSet) value).isStarted()) {
                complete.run();
                return true;
            }
            pending = (AnimatorSet) value;
            completion = new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator ended) {
                    if (ended != pending) return;
                    forgetAnimation();
                    complete.run();
                }
            };
            pending.addListener(completion);
            return true;
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            forgetAnimation();
            return false;
        }
    }

    void hide() {
        forgetAnimation();
        try {
            cancelTimer.invoke(fragment);
            animate.invoke(fragment, View.INVISIBLE, new int[0]);
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            // The native renderer retains its own visibility and lifecycle.
        }
    }

    void forgetAnimation() {
        if (pending != null) pending.removeListener(completion);
        pending = null;
        completion = null;
    }

    boolean visible(View child) {
        if (!surface.isAttachedToWindow() || !surface.isShown() || surface.getAlpha() < 1f
                || !child.isEnabled() || !child.isShown() || !child.isAttachedToWindow()) return false;
        Rect visible = new Rect();
        if (!child.getGlobalVisibleRect(visible) || visible.isEmpty()) return false;
        for (View next = child; next != null;) {
            if (next.getAlpha() <= 0f) return false;
            if (next == surface) return true;
            ViewParent parent = next.getParent();
            next = parent instanceof View ? (View) parent : null;
        }
        return false;
    }
}
