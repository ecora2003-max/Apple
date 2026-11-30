package tv.applemusic.navigation.visual;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;

import java.util.function.Supplier;

/** A native background for controls whose normal background only draws pressed feedback. */
public final class AndroidViewFocusBackground implements AndroidViewFocusBinding.Drawing {
    private final View view;
    private final int color;
    private final boolean round;
    private final Supplier<Rect> contentBounds;
    private FocusLayer installed;
    private ValueAnimator animation;

    public AndroidViewFocusBackground(View view, int color, boolean round) {
        this(view, color, round, null);
    }

    /** A compact native title fill above the row background and behind its existing text and arrow. */
    public AndroidViewFocusBackground(View view, int color, boolean round, Supplier<Rect> contentBounds) {
        this.contentBounds = contentBounds;
        this.view = view;
        this.color = color;
        this.round = round;
    }

    boolean ownsBackground() { return installed != null && view.getBackground() == installed; }

    @Override public void present(FocusStyle.Presentation presentation) {
        if (presentation.highlight != FocusStyle.Highlight.NATIVE_GRAY_FILL) {
            clear();
            return;
        }
        if (ownsBackground()) {
            if (presentation.fillDurationMs == 0 && animation != null) {
                cancelAnimation();
                installed.fill.setAlpha(255);
            }
            return;
        }
        clear();
        GradientDrawable fill = new GradientDrawable();
        fill.setColor(color);
        if (round) fill.setShape(GradientDrawable.OVAL);
        else fill.setCornerRadius(10f * view.getResources().getDisplayMetrics().density);
        Drawable original = view.getBackground();
        FocusLayer layer = new FocusLayer(fill, original, contentBounds);
        installed = layer;
        int durationMs = presentation.fillDurationMs;
        if (durationMs > 0) fill.setAlpha(0);
        setBackground(layer);
        // View.setBackground detaches the old root and clears its callback.
        if (original != null) original.setCallback(layer);
        if (durationMs == 0) return;
        ValueAnimator motion = ValueAnimator.ofInt(0, 255);
        motion.setDuration(durationMs);
        motion.addUpdateListener(animator -> {
            if (animation == animator) fill.setAlpha((int) animator.getAnimatedValue());
        });
        motion.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animator) {
                if (animation == animator) animation = null;
            }
        });
        animation = motion;
        motion.start();
    }

    @Override public void clear() {
        cancelAnimation();
        FocusLayer layer = installed;
        installed = null;
        if (layer != null && view.getBackground() == layer) setBackground(layer.original);
    }

    private void cancelAnimation() {
        if (animation != null) {
            ValueAnimator previous = animation;
            animation = null;
            previous.cancel();
        }
    }

    private void setBackground(Drawable background) {
        int left = view.getPaddingLeft(), right = view.getPaddingRight();
        int start = view.getPaddingStart(), end = view.getPaddingEnd();
        int top = view.getPaddingTop(), bottom = view.getPaddingBottom();
        boolean relative = view.isPaddingRelative();
        view.setBackground(background);
        if (relative) view.setPaddingRelative(start, top, end, bottom);
        else view.setPadding(left, top, right, bottom);
    }

    private static final class FocusLayer extends LayerDrawable {
        final GradientDrawable fill;
        final Drawable original;

        private final Supplier<Rect> contentBounds;

        FocusLayer(GradientDrawable fill, Drawable original, Supplier<Rect> contentBounds) {
            super(original == null ? new Drawable[]{fill} : contentBounds == null
                    ? new Drawable[]{fill, original} : new Drawable[]{original, fill});
            this.contentBounds = contentBounds;
            this.fill = fill;
            this.original = original;
        }

        @Override public void draw(Canvas canvas) {
            if (contentBounds != null) {
                Rect bounds = contentBounds.get();
                if (!fill.getBounds().equals(bounds)) {
                    fill.setBounds(bounds);
                    fill.setCornerRadius(bounds.height() / 2f);
                }
            }
            super.draw(canvas);
        }

        @Override public boolean isStateful() { return true; }

        @Override public boolean hasFocusStateSpecified() { return true; }

        @Override public void getOutline(Outline outline) {
            if (original == null) super.getOutline(outline);
            else original.getOutline(outline);
        }

        @Override public void setTintList(ColorStateList tint) {
            if (original != null) original.setTintList(tint);
        }

        @Override public void setTintMode(PorterDuff.Mode mode) {
            if (original != null) original.setTintMode(mode);
        }

        @Override public void setTintBlendMode(BlendMode mode) {
            if (original != null) original.setTintBlendMode(mode);
        }
    }
}
