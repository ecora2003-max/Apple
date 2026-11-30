package tv.applemusic.navigation.player;

import android.content.res.Resources;
import android.view.View;

import tv.applemusic.navigation.visual.AndroidViewFocusBinding;
import tv.applemusic.navigation.visual.FocusStyle;

/** Focus drawing on the actual artist text only. The favorite and more icons have independent native states. */
final class LyricsArtistDrawing implements AndroidViewFocusBinding.Drawing {
    private static final int SECONDARY_ALPHA = 0x7f070523;
    private static final int PRIMARY_ALPHA = 0x7f070521;
    private final View view;
    private final PlayerFocusBackground background;
    private final LyricsArtistContrast contrast;

    static AndroidViewFocusBinding.Drawing bind(View view) {
        PlayerFocusBackground background = new PlayerFocusBackground(view, false);
        Resources resources = view.getResources();
        try {
            return new LyricsArtistDrawing(view, background, new LyricsArtistContrast(
                    resources.getFloat(SECONDARY_ALPHA), resources.getFloat(PRIMARY_ALPHA)));
        } catch (Resources.NotFoundException unavailable) {
            return background;
        }
    }

    private LyricsArtistDrawing(View view, PlayerFocusBackground background, LyricsArtistContrast contrast) {
        this.view = view;
        this.background = background;
        this.contrast = contrast;
    }

    @Override public void present(FocusStyle.Presentation value) {
        background.present(value);
        updateAlpha(value.highlight == FocusStyle.Highlight.NATIVE_GRAY_FILL);
    }

    @Override public void clear() {
        background.clear();
        updateAlpha(false);
    }

    private void updateAlpha(boolean focused) {
        float current = view.getAlpha();
        float next = contrast.update(current, focused);
        if (next != current) view.setAlpha(next);
    }
}
