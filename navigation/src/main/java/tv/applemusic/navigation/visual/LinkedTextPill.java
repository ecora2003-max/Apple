package tv.applemusic.navigation.visual;

/** Visual bounds around native text, in local pixels. The native text keeps its measured position. */
public final class LinkedTextPill {
    private LinkedTextPill() {}

    public static final class Bounds {
        public final float left, top, right, bottom, radius;

        Bounds(float left, float top, float right, float bottom) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            radius = Math.min(right - left, bottom - top) / 2;
        }
    }

    public static Bounds measure(float width, float height, float density, boolean shelfHeading) {
        if (!(width > 0 && height > 0 && density > 0)) return null;
        // Rb.Z3 puts a separate 13dp Spacer after its annotated title and inline chevron.
        float textHeight = shelfHeading ? height - Math.round(13 * density) : height;
        if (textHeight <= 0) return null;
        float padding = 6 * density;
        return new Bounds(-padding, -padding, width + padding, textHeight + padding);
    }
}
