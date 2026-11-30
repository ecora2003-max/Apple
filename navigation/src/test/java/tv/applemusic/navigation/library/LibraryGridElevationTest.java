package tv.applemusic.navigation.library;

public final class LibraryGridElevationTest {
    public static void main(String[] args) {
        LibraryGridElevation layer = new LibraryGridElevation();
        expect(1, layer.update(0, 0, true));
        expect(1, layer.update(0, 1, true));
        expect(0, layer.update(0, 1, false));
        expect(0, layer.update(0, 0, false));
        expect(0, layer.update(4, 0, true));
        expect(3, layer.update(0, 3, true));
        expect(3, layer.update(0, 3, false));
        expect(1, layer.update(0, 0, true));
        expect(7, layer.update(0, 7, false));
        // The next bind can reuse the holder after native code has restored a flat surface.
        expect(1, layer.update(0, 0, true));
        expect(0, layer.update(8, 1, false));
        System.out.println("Library grid elevation preserved native elevation, focus loss and recycler reuse.");
    }

    private static void expect(float expected, float actual) {
        if (expected != actual) throw new AssertionError("Expected " + expected + " but got " + actual);
    }
}
