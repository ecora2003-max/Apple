package tv.applemusic.navigation.library;

import java.util.function.BooleanSupplier;

/** Keep the two halves of an intercepted pending-editor Back in the same dialog. */
final class PlaylistDialogBack {
    private boolean claimed, actionAllowed;
    private long downTime;

    boolean down(long eventDownTime, boolean repeat, BooleanSupplier canEndPendingEditor) {
        if (!repeat) {
            claimed = canEndPendingEditor.getAsBoolean();
            actionAllowed = claimed;
            downTime = eventDownTime;
        }
        return claimed && downTime == eventDownTime;
    }

    boolean up(long eventDownTime, boolean cancelled, Runnable endPendingEditor) {
        if (!claimed || downTime != eventDownTime) return false;
        claimed = false;
        boolean runAction = actionAllowed && !cancelled;
        actionAllowed = false;
        if (runAction) endPendingEditor.run();
        return true;
    }

    /** A revoked press still owns its matched release if it reaches this callback. */
    void invalidateAction() {
        actionAllowed = false;
    }
}
