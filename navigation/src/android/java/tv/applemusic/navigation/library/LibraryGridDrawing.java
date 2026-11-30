package tv.applemusic.navigation.library;

import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.ImageView;

import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusStyle;

/** Presentation of the original, direct RecyclerView holder and its verified primary image. */
final class LibraryGridDrawing implements AndroidViewFocusBinding.Drawing {
    private final View holder;
    private final ImageView artwork;
    private final LibraryGridElevation elevation = new LibraryGridElevation();
    private final ColorFilter dim;
    private boolean applied;

    LibraryGridDrawing(View holder, ImageView artwork) {
        this.holder = holder;
        this.artwork = artwork;
        ColorMatrix brightness = new ColorMatrix();
        brightness.setScale(.65f, .65f, .65f, 1f);
        dim = new ColorMatrixColorFilter(brightness);
    }

    @Override public void present(FocusStyle.Presentation style) {
        // The policy's visualScale already includes route, real native focus and input mode.
        updateElevation(style.visualScale > 1);
        if (style.contentBrightness >= 1 || holder.isPressed() || artwork.isPressed()) {
            clearFilter();
            return;
        }
        Drawable current = artwork.getDrawable();
        if (current == null || artwork.getImageTintList() != null || current.getColorFilter() != null) return;
        if (artwork.getColorFilter() == null) {
            artwork.setColorFilter(dim);
            applied = true;
        } else if (applied && artwork.getColorFilter() == dim) {
            // A stock drawable-state change may have cleared just the drawable's filter.
            current.setColorFilter(dim);
        }
    }

    private void updateElevation(boolean focused) {
        float current = holder.getTranslationZ();
        float next = elevation.update(holder.getElevation(), current, focused);
        if (current != next) holder.setTranslationZ(next);
    }

    private void clearFilter() {
        if (applied && artwork.getColorFilter() == dim) {
            // The stock CustomImageView may have installed a native press filter directly on its drawable.
            Drawable drawable = artwork.getDrawable();
            ColorFilter current = drawable == null ? null : drawable.getColorFilter();
            artwork.clearColorFilter();
            if (drawable != null && current != null && current != dim && artwork.getDrawable() == drawable) {
                drawable.setColorFilter(current);
            }
        }
        applied = false;
    }

    @Override public void clear() {
        updateElevation(false);
        clearFilter();
    }
}
