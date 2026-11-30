package tv.applemusic.navigation.library;

public final class PlaylistDialogBackTest {
    public static void main(String[] args) {
        pendingEditorBackClaimsOneSequence();
        nativeBackKeepsItsWholeSequence();
        cancelledReleaseDoesNotEndEditing();
        replacingOwnerBeforeReleaseDoesNotEndEditing();
        losingAndRegainingWindowRevokesClaimedAction();
        callbackReplacementClearsEditAndLeavesOldReleaseInert();
    }

    private static void pendingEditorBackClaimsOneSequence() {
        Dialog dialog = new Dialog();
        assert dialog.down(100, false);
        assert dialog.down(100, true);
        assert dialog.up(100, false);
        assert dialog.ended == 1;
        assert !dialog.up(100, false);
        assert !dialog.down(200, false);
        assert !dialog.up(200, false);
    }

    private static void nativeBackKeepsItsWholeSequence() {
        Dialog dialog = new Dialog();
        dialog.imeVisible = true;
        assert !dialog.down(100, false);
        dialog.imeVisible = false;
        assert !dialog.down(100, true);
        assert !dialog.up(100, false);
        assert dialog.ended == 0;
    }

    private static void cancelledReleaseDoesNotEndEditing() {
        Dialog dialog = new Dialog();
        assert dialog.down(100, false);
        assert !dialog.up(99, false);
        assert dialog.up(100, true);
        assert dialog.ended == 0;
        assert dialog.down(200, false);
        assert dialog.up(200, false);
        assert dialog.ended == 1;
    }

    private static void replacingOwnerBeforeReleaseDoesNotEndEditing() {
        Dialog dialog = new Dialog();
        assert dialog.down(100, false);
        dialog.ownsWindow = false;
        assert dialog.up(100, false);
        assert dialog.ended == 0;
        assert !dialog.down(200, false);
        assert !dialog.up(200, false);
    }

    private static void losingAndRegainingWindowRevokesClaimedAction() {
        Dialog dialog = new Dialog();
        assert dialog.down(100, false);
        dialog.ownsWindow = false;
        dialog.back.invalidateAction();
        dialog.ownsWindow = true;

        assert dialog.down(100, true);
        assert !dialog.up(99, false);
        assert dialog.up(100, false);
        assert dialog.ended == 0;
        assert dialog.down(200, false);
        assert dialog.up(200, false);
        assert dialog.ended == 1;
    }

    private static void callbackReplacementClearsEditAndLeavesOldReleaseInert() {
        PlaylistDialogBack back = new PlaylistDialogBack();
        PlaylistFieldFocus focus = new PlaylistFieldFocus();
        focus.browsingFocused = true;
        focus.editing = true;
        Runnable restoreFocus = () -> { throw new AssertionError("Replaced callback requested field focus"); };
        assert back.down(100, false, () -> focus.editing);
        focus.browsingFocused = false;
        focus.editorFocused = true;

        back.invalidateAction();
        assert focus.finish(false, restoreFocus);
        assert !focus.editing;
        focus.editorFocused = false;
        focus.browsingFocused = true;
        assert focus.readyToEdit();
        focus.editing = true;
        assert back.up(100, false, () -> focus.finish(false, restoreFocus));
        assert focus.editing;
        assert back.down(200, false, () -> focus.editing);
        assert back.up(200, false, () -> focus.finish(false, restoreFocus));
        assert !focus.editing;
    }

    private static final class Dialog {
        final PlaylistDialogBack back = new PlaylistDialogBack();
        boolean ownsWindow = true, imeVisible;
        int ended;

        boolean down(long time, boolean repeat) { return back.down(time, repeat, this::pending); }

        boolean up(long time, boolean cancelled) {
            return back.up(time, cancelled, () -> {
                if (pending()) ended++;
            });
        }

        boolean pending() { return ownsWindow && !imeVisible && ended == 0; }
    }
}
