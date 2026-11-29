package tv.applemusic.navigation.host;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.view.View;

import java.util.Objects;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;

import tv.applemusic.navigation.position.PositionController;

/** One measured native scroll axis. The owner supplies its actual offset, bounds and movement. */
public final class NativeScrollAxis implements PositionController.ScrollAxis {
    private final DoubleSupplier current;
    private final DoubleSupplier maximum;
    private final IntConsumer move;

    public NativeScrollAxis(DoubleSupplier current, DoubleSupplier maximum, IntConsumer move) {
        this.current = Objects.requireNonNull(current);
        this.maximum = Objects.requireNonNull(maximum);
        this.move = Objects.requireNonNull(move);
    }

    /** Native ScrollView/HorizontalScrollView or another explicitly owned View scroll axis. */
    public static NativeScrollAxis forView(View view, boolean horizontal, DoubleSupplier max) {
        return horizontal ? new NativeScrollAxis(view::getScrollX, max, value -> view.scrollTo(value, view.getScrollY()))
                : new NativeScrollAxis(view::getScrollY, max, value -> view.scrollTo(view.getScrollX(), value));
    }

    @Override public double currentOffset() { return current.getAsDouble(); }

    @Override public void moveTo(double offset) {
        move.accept((int) Math.round(Math.max(0, Math.min(maximum.getAsDouble(), offset))));
    }

    @Override public PositionController.Motion animateTo(double offset, int durationMs, Runnable completed) {
        ValueAnimator animation = ValueAnimator.ofFloat((float) currentOffset(), (float) offset);
        animation.setDuration(durationMs);
        animation.addUpdateListener(value -> moveTo(((Float) value.getAnimatedValue()).doubleValue()));
        animation.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator value) { completed.run(); }
        });
        animation.start();
        return animation::cancel;
    }
}
