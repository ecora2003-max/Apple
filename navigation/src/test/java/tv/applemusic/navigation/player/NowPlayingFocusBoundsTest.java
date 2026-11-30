package tv.applemusic.navigation.player;

public final class NowPlayingFocusBoundsTest {
    public static void main(String[] args) {
        NowPlayingFocusBounds b = new NowPlayingFocusBounds();
        assert b.measure(300, false, 16, 46, 54, 220);
        assert b.left == 8 && b.right == 220;
        assert !b.intersects(30, 30);
        assert !b.intersects(220, 260) && !b.intersects(0, 8) && b.intersects(0, 9);
        assert b.measure(600, false, 168, 208, 228, 500);
        assert b.left == 148 && b.right == 500;
        assert b.measure(600, true, 392, 432, 100, 372);
        assert b.left == 100 && b.right == 452 && !b.intersects(452, 500);
        assert !b.measure(300, false, 3, 43, 51, 250);
        assert !b.measure(300, true, 257, 297, 50, 249);
        assert !b.measure(300, false, 16, 46, 46, 240);
        assert !b.measure(300, false, 16, 46, 43, 240);
        assert !b.measure(300, false, 16, 16, 24, 240);
    }
}
