package tv.applemusic.navigation.player;

/** Local horizontal bounds of the existing cover and text, including their measured leading gap. */
final class NowPlayingFocusBounds {
    int left, right;

    boolean measure(int width, boolean rtl, int coverLeft, int coverRight, int textLeft, int textRight) {
        if (coverRight <= coverLeft || textRight <= textLeft) return false;
        int gap = rtl ? coverLeft - textRight : textLeft - coverRight;
        if (gap <= 0) return false;
        left = rtl ? textLeft : coverLeft - gap;
        right = rtl ? coverRight + gap : textRight;
        return left >= 0 && right <= width;
    }

    boolean intersects(int otherLeft, int otherRight) {
        return otherLeft < otherRight && otherLeft < right && left < otherRight;
    }
}
