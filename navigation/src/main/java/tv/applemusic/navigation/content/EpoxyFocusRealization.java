package tv.applemusic.navigation.content;

import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph.Key;

/** A single, cancellable lookup in a vertical Epoxy adapter and an optional nested carousel. */
public final class EpoxyFocusRealization {
    public enum Step { WAIT, JUMP_ROW, JUMP_CARD, READY, INVALIDATED }

    private final Key key;
    private final int row, column;
    private boolean jumpedRow, jumpedCard, finished;

    public EpoxyFocusRealization(Key key, int row, int column) {
        if (row < 0 || column < -1) throw new IllegalArgumentException("Invalid native indices");
        this.key = Objects.requireNonNull(key);
        this.row = row;
        this.column = column;
    }

    /** Feed this only evidence for the exact current model slot and actual attached holder. */
    public Step observe(Key current, int currentRow, int currentColumn, boolean outerAttached,
            boolean nestedAdapterReady, boolean childAttached, boolean controlBound) {
        if (finished) return Step.WAIT;
        if (!key.equals(current) || row != currentRow || column != currentColumn) {
            finished = true;
            return Step.INVALIDATED;
        }
        if (!outerAttached) {
            if (jumpedRow) return Step.WAIT;
            jumpedRow = true;
            return Step.JUMP_ROW;
        }
        if (controlBound && (column < 0 || childAttached)) {
            finished = true;
            return Step.READY;
        }
        if (column >= 0 && nestedAdapterReady && !childAttached && !jumpedCard) {
            jumpedCard = true;
            return Step.JUMP_CARD;
        }
        return Step.WAIT;
    }
}
