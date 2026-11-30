package tv.applemusic.navigation.search;

import tv.applemusic.navigation.visual.FocusStyle;

public final class GenreTileTitleColorTest {
    public static void main(String[] args) {
        double dimmed = FocusStyle.DIMMED_BRIGHTNESS;
        assert GenreTileTitleColor.dim(0xffffffff, dimmed) == 0xffcccccc;
        assert GenreTileTitleColor.dim(0x8055aaff, dimmed) == 0x804488cc;
        assert GenreTileTitleColor.dim(0x007f3f01, 1) == 0x007f3f01;
        assert GenreTileTitleColor.dim(0x80000005, 0) == 0x80000000;
    }
}
