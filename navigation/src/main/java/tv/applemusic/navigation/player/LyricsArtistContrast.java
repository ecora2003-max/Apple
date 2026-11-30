package tv.applemusic.navigation.player;

/** Borrow the native primary opacity for one focused artist link and yield to external changes. */
final class LyricsArtistContrast {
    private final float secondary, primary;
    private boolean focused, ownsAlpha;

    LyricsArtistContrast(float secondary, float primary) {
        this.secondary = secondary;
        this.primary = primary;
    }

    float update(float current, boolean hasFocus) {
        if (hasFocus && !focused) {
            focused = true;
            ownsAlpha = current == secondary && secondary > 0 && secondary < primary && primary <= 1;
            if (ownsAlpha) return primary;
        }
        if (ownsAlpha && current != primary) ownsAlpha = false;
        if (!hasFocus) {
            focused = false;
            if (ownsAlpha) {
                ownsAlpha = false;
                return secondary;
            }
        }
        return current;
    }
}
