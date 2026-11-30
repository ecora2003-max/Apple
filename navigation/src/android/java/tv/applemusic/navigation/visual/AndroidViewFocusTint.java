package tv.applemusic.navigation.visual;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;

import java.util.Objects;

/** Opt-in gray focus treatment for a native background the component can tint in all its states. */
public final class AndroidViewFocusTint implements AndroidViewFocusBinding.Drawing {
    private final View view;
    private final ColorStateList focusTint;
    private final AndroidViewFocusBackground emptyBackground;
    private Drawable tintedBackground;
    private ColorStateList originalTint;

    public AndroidViewFocusTint(View view, ColorStateList focusTint) {
        this(view, focusTint, null);
    }

    /** Opt in when the owning layout supplies an empty or ripple-only native background. */
    public AndroidViewFocusTint(View view, ColorStateList focusTint, boolean round) {
        this(view, focusTint, new AndroidViewFocusBackground(view, focusTint.getDefaultColor(), round));
    }

    private AndroidViewFocusTint(View view, ColorStateList focusTint,
            AndroidViewFocusBackground emptyBackground) {
        this.view = Objects.requireNonNull(view, "view");
        this.focusTint = Objects.requireNonNull(focusTint, "focusTint");
        this.emptyBackground = emptyBackground;
    }

    /**
     * The original drawable, its state and tint mode remain on the same View. Supply a stateful
     * tint where applicable. Components that need a transition or special palette own that draw.
     */
    @Override
    public void present(FocusStyle.Presentation presentation) {
        Drawable background = view.getBackground();
        if (presentation.highlight != FocusStyle.Highlight.NATIVE_GRAY_FILL) {
            clear();
            return;
        }
        if (emptyBackground != null) {
            if (emptyBackground.ownsBackground() || hasNoIdleFill(background)) {
                clearTint();
                emptyBackground.present(presentation);
                return;
            }
            emptyBackground.clear();
        }
        if (background == null) {
            clearTint();
            return;
        }
        if (tintedBackground == background && view.getBackgroundTintList() == focusTint) {
            return;
        }
        clearTint();
        tintedBackground = background;
        originalTint = view.getBackgroundTintList();
        view.setBackgroundTintList(focusTint);
    }

    @Override
    public void clear() {
        if (emptyBackground != null) emptyBackground.clear();
        clearTint();
    }

    private void clearTint() {
        if (tintedBackground != null) {
            if (view.getBackgroundTintList() == focusTint) {
                view.setBackgroundTintList(originalTint);
            }
            tintedBackground = null;
            originalTint = null;
        }
    }

    private static boolean hasNoIdleFill(Drawable background) {
        if (background == null) return true;
        if (background instanceof ColorDrawable) {
            return Color.alpha(((ColorDrawable) background).getColor()) == 0;
        }
        if (background instanceof RippleDrawable) {
            RippleDrawable ripple = (RippleDrawable) background;
            for (int index = 0; index < ripple.getNumberOfLayers(); index++) {
                if (ripple.getId(index) != android.R.id.mask && !hasNoIdleFill(ripple.getDrawable(index))) return false;
            }
            return true;
        }
        return false;
    }
}
