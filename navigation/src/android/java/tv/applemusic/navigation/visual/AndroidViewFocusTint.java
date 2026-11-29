package tv.applemusic.navigation.visual;

import android.content.res.ColorStateList;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.util.Objects;

/** Opt-in gray focus treatment for a native background the component can tint in all its states. */
public final class AndroidViewFocusTint implements AndroidViewFocusBinding.Drawing {
    private final View view;
    private final ColorStateList focusTint;
    private Drawable tintedBackground;
    private ColorStateList originalTint;

    public AndroidViewFocusTint(View view, ColorStateList focusTint) {
        this.view = Objects.requireNonNull(view, "view");
        this.focusTint = Objects.requireNonNull(focusTint, "focusTint");
    }

    /**
     * The original drawable, its state and tint mode remain on the same View. Supply a stateful
     * tint where applicable. Components that need a transition or special palette own that draw.
     */
    @Override
    public void present(FocusStyle.Presentation presentation) {
        Drawable background = view.getBackground();
        if (presentation.highlight != FocusStyle.Highlight.NATIVE_GRAY_FILL || background == null) {
            clear();
            return;
        }
        if (tintedBackground == background && view.getBackgroundTintList() == focusTint) {
            return;
        }
        clear();
        tintedBackground = background;
        originalTint = view.getBackgroundTintList();
        view.setBackgroundTintList(focusTint);
    }

    @Override
    public void clear() {
        if (tintedBackground != null) {
            if (view.getBackgroundTintList() == focusTint) {
                view.setBackgroundTintList(originalTint);
            }
            tintedBackground = null;
            originalTint = null;
        }
    }
}
