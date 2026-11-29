package tv.applemusic.navigation.player;

import android.animation.ValueAnimator;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;

import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusStyle;

/** A gray shape in the original control background, retaining its drawable, ripple and padding. */
final class PlayerFocusBackground implements AndroidViewFocusBinding.Drawing {
    private static final int FOCUS_GRAY = 0xe05d5d5d;
    private final View view;
    private final boolean round;
    private GradientDrawable fill;
    private Drawable original;
    private Drawable installed;
    private ValueAnimator animation;

    PlayerFocusBackground(View view, boolean round) {
        this.view = view;
        this.round = round;
    }

    @Override
    public void present(FocusStyle.Presentation presentation) {
        if (presentation.highlight != FocusStyle.Highlight.NATIVE_GRAY_FILL) {
            clear();
        } else if (installed == null || view.getBackground() != installed) {
            clear();
            original = view.getBackground();
            fill = new GradientDrawable();
            fill.setShape(round ? GradientDrawable.OVAL : GradientDrawable.RECTANGLE);
            if (!round) fill.setCornerRadius(12f * view.getResources().getDisplayMetrics().density);
            fill.setColor(FOCUS_GRAY);
            installed = original == null ? fill : new LayerDrawable(new Drawable[]{fill, original});
            setBackgroundWithoutPaddingChange(installed);
            if (presentation.fillDurationMs > 0) {
                fill.setAlpha(0);
                animation = ValueAnimator.ofInt(0, 255);
                animation.setDuration(presentation.fillDurationMs);
                animation.addUpdateListener(animator -> {
                    if (fill != null) fill.setAlpha((int) animator.getAnimatedValue());
                });
                animation.start();
            }
        }
    }

    @Override
    public void clear() {
        if (animation != null) {
            animation.cancel();
            animation = null;
        }
        if (installed != null && view.getBackground() == installed) {
            setBackgroundWithoutPaddingChange(original);
        }
        fill = null;
        installed = null;
        original = null;
    }

    private void setBackgroundWithoutPaddingChange(Drawable background) {
        int start = view.getPaddingStart();
        int top = view.getPaddingTop();
        int end = view.getPaddingEnd();
        int bottom = view.getPaddingBottom();
        view.setBackground(background);
        view.setPaddingRelative(start, top, end, bottom);
    }
}
