package tv.applemusic.navigation.library;

/** Borrow one pixel of drawing order only on a flat native grid holder. */
final class LibraryGridElevation {
    private boolean raised;

    float update(float nativeElevation, float translation, boolean focused) {
        if (focused) {
            if (!raised && nativeElevation == 0f && translation == 0f) {
                raised = true;
                return 1f;
            }
        } else if (raised) {
            raised = false;
            if (translation == 1f) return 0f;
        }
        return translation;
    }
}
