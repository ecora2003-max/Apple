package tv.applemusic.navigation.player;

import android.animation.ValueAnimator;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusStyle;

/** A gray shape in the original control background, retaining its drawable, ripple and padding. */
final class PlayerFocusBackground implements AndroidViewFocusBinding.Drawing {
    private static final int CURRENT_FOCUS_LAYER = View.generateViewId();
    private static final int FOCUS_GRAY = 0xe05d5d5d;
    private final View view;
    private final boolean round;
    private final View artwork, text;
    private final View[] actions;
    private GradientDrawable fill;
    private Drawable original;
    private Drawable installed, currentLayer;
    private LayerDrawable currentBackground;
    private boolean nativeHighlight;
    private ValueAnimator animation;
    private final View.OnLayoutChangeListener geometryChanged =
            (v, l, t, r, b, oldL, oldT, oldR, oldB) -> {
                if (currentBackground != null) currentBackground.invalidateSelf();
            };

    PlayerFocusBackground(View view, boolean round) {
        this.view = view;
        this.round = round;
        artwork = text = null;
        actions = null;
    }

    PlayerFocusBackground(View view, View artwork, View text, View[] actions) {
        this.view = view;
        this.artwork = artwork;
        this.text = text;
        this.actions = actions;
        round = false;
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
            if (artwork == null) {
                installed = original == null ? fill : new LayerDrawable(new Drawable[]{fill, original});
            } else {
                if (!(original instanceof LayerDrawable)) return;
                currentLayer = new DrawableWrapper(fill) {
                    final NowPlayingFocusBounds bounds = new NowPlayingFocusBounds();
                    final Rect peer = new Rect();

                    @Override public void draw(Canvas canvas) {
                        if (artwork.getParent() != view || text.getParent() != view || !artwork.isShown()
                                || !text.isShown() || !bounds.measure(view.getWidth(),
                                view.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL, artwork.getLeft(),
                                artwork.getRight(), text.getLeft(), text.getRight())) return;
                        int top = Math.min(artwork.getTop(), text.getTop());
                        int bottom = Math.max(artwork.getBottom(), text.getBottom());
                        if (top < 0 || bottom <= top || bottom > view.getHeight()) return;
                        for (View action : actions) {
                            if (action == view || !action.isShown()) continue;
                            ViewParent parent = action.getParent();
                            while (parent instanceof View && parent != view) parent = parent.getParent();
                            if (parent != view) return;
                            action.getDrawingRect(peer);
                            ((ViewGroup) view).offsetDescendantRectToMyCoords(action, peer);
                            if (peer.bottom > top && peer.top < bottom && bounds.intersects(peer.left, peer.right)) return;
                        }
                        getDrawable().setBounds(bounds.left, top, bounds.right, bottom);
                        super.draw(canvas);
                    }
                };
                // PlayerMainFragment already mutates and retains this exact native layer-list. Its theme
                // callback still resolves both original layers by ID while this extra local layer is drawn.
                currentBackground = (LayerDrawable) original;
                if (!currentBackground.setDrawableByLayerId(CURRENT_FOCUS_LAYER, currentLayer)) {
                    currentBackground.setId(currentBackground.addLayer(currentLayer), CURRENT_FOCUS_LAYER);
                }
                installed = currentBackground;
                artwork.addOnLayoutChangeListener(geometryChanged);
                text.addOnLayoutChangeListener(geometryChanged);
                for (View action : actions) action.addOnLayoutChangeListener(geometryChanged);
                nativeHighlight = view.getDefaultFocusHighlightEnabled();
                if (nativeHighlight) view.setDefaultFocusHighlightEnabled(false);
                view.invalidate();
            }
            if (currentBackground == null) setBackgroundWithoutPaddingChange(installed);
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
        if (currentBackground != null) {
            artwork.removeOnLayoutChangeListener(geometryChanged);
            text.removeOnLayoutChangeListener(geometryChanged);
            for (View action : actions) action.removeOnLayoutChangeListener(geometryChanged);
            if (currentBackground.findDrawableByLayerId(CURRENT_FOCUS_LAYER) == currentLayer) {
                // A reusable empty slot releases all references to the owner and its native children.
                currentBackground.setDrawableByLayerId(CURRENT_FOCUS_LAYER, new ColorDrawable(0));
            }
            if (nativeHighlight) view.setDefaultFocusHighlightEnabled(true);
            currentBackground = null;
            currentLayer = null;
            nativeHighlight = false;
            view.invalidate();
        } else if (installed != null && view.getBackground() == installed) {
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
