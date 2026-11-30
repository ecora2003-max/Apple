package tv.applemusic.navigation.library;

public final class PlaylistFieldFocusTest {
    public static void main(String[] args) {
        delayedKeyboardLeavesNativeSiblingFocused(false);
        delayedKeyboardLeavesNativeSiblingFocused(true);
        restoresBrowsingFocusFromFocusedEditor();
        cancelledWindowCannotRestoreFocus();
    }

    private static void delayedKeyboardLeavesNativeSiblingFocused(boolean editorReceivedFocus) {
        Form form = new Form();
        form.pressOkOnDescription();
        if (editorReceivedFocus) {
            form.focus.browsingFocused = false;
            form.focus.editorFocused = true;
        }
        form.moveNativelyToSave();

        // The keyboard never appeared and the region still owns its input handoff.
        assert form.focus.finish(true, form::focusDescription);
        assert form.saveFocused && !form.focus.hasFocus() && !form.focus.editing;
        assert form.focusRequests == 0 && form.saves == 0;
        form.pressOkOnSave();
        assert form.saves == 1;
    }

    private static void restoresBrowsingFocusFromFocusedEditor() {
        Form form = new Form();
        form.pressOkOnDescription();
        form.focus.browsingFocused = false;
        form.focus.editorFocused = true;
        assert form.focus.finish(true, form::focusDescription);
        assert form.focus.browsingFocused && !form.focus.editorFocused && !form.focus.editing;
        assert form.focusRequests == 1 && form.saves == 0;
        assert !form.focus.finish(true, form::focusDescription);
        assert form.focusRequests == 1;
    }

    private static void cancelledWindowCannotRestoreFocus() {
        Form form = new Form();
        form.pressOkOnDescription();
        form.focus.browsingFocused = false;
        form.focus.editorFocused = true;
        assert form.focus.finish(false, form::focusDescription);
        assert form.focusRequests == 0;
    }

    private static final class Form {
        final PlaylistFieldFocus focus = new PlaylistFieldFocus();
        boolean saveFocused;
        int focusRequests, saves;

        void pressOkOnDescription() {
            focus.browsingFocused = true;
            assert focus.readyToEdit();
            focus.editing = true;
        }

        void moveNativelyToSave() {
            focus.browsingFocused = false;
            focus.editorFocused = false;
            saveFocused = true;
        }

        void focusDescription() {
            focusRequests++;
            focus.browsingFocused = true;
            focus.editorFocused = false;
            saveFocused = false;
        }

        void pressOkOnSave() {
            if (saveFocused) saves++;
        }
    }
}
