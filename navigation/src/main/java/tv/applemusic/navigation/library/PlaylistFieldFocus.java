package tv.applemusic.navigation.library;

/** Tracks the native browsing target and the real editor independently. */
final class PlaylistFieldFocus {
    boolean browsingFocused;
    boolean editorFocused;
    boolean editing;

    boolean hasFocus() {
        return browsingFocused || editorFocused;
    }

    boolean readyToEdit() {
        return browsingFocused && !editing;
    }

    boolean finish(boolean canReturnToField, Runnable restoreBrowsingFocus) {
        if (!editing) return false;
        editing = false;
        if (canReturnToField && editorFocused && !browsingFocused) restoreBrowsingFocus.run();
        return true;
    }
}
