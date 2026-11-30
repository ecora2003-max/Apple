package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.input.InputRouter.Key.BACK;
import static tv.applemusic.navigation.input.InputRouter.Key.LEFT;
import static tv.applemusic.navigation.input.InputRouter.Key.OK;
import static tv.applemusic.navigation.input.InputRouter.Key.RIGHT;
import static tv.applemusic.navigation.input.InputRouter.Phase.*;

import tv.applemusic.navigation.input.InputRouter;

public final class CoverIndicatorRowTest {
    public static void main(String[] args) {
        movesOnlyFocus(false);
        movesOnlyFocus(true);
        mirroredIndicesAndStockKeys();
        staleRepeatAfterFocusOrWindowLoss();
        retiredOrUnconfirmedTargetCannotAdvance();
        System.out.println("Cover indicator row: native focus order, RTL, boundaries, repeat and lifecycle passed");
    }

    private static void movesOnlyFocus(boolean gainFirst) {
        Form form = new Form(gainFirst);
        assert form.key(RIGHT, DOWN, 10);
        assert form.focus == form.middle && form.selected == 0;
        assert form.key(RIGHT, REPEAT, 10);
        assert form.focus == form.last && form.selected == 0;
        assert form.key(RIGHT, REPEAT, 10) && form.focus == form.last;
        assert form.key(RIGHT, UP, 10);
        assert !form.key(OK, DOWN, 20);
        assert !form.key(OK, UP, 20);
        form.nativeClick();
        assert form.selected == 2 && form.nativeClicks == 1;
    }

    private static void mirroredIndicesAndStockKeys() {
        Form form = new Form(false);
        form.rtl = true;
        assert form.key(RIGHT, DOWN, 10) && form.focus == form.first;
        assert form.key(LEFT, DOWN, 20) && form.focus == form.middle;
        assert !form.key(InputRouter.Key.DOWN, DOWN, 25);
        assert !form.key(BACK, DOWN, 26);
        form.pages = 2;
        assert form.key(LEFT, REPEAT, 20) && form.focus == form.middle;
        assert form.selected == 0;
    }

    private static void staleRepeatAfterFocusOrWindowLoss() {
        Form form = new Form(false);
        assert form.key(RIGHT, DOWN, 10) && form.focus == form.middle;
        form.row.cancelInput();
        assert form.key(RIGHT, REPEAT, 10) && form.focus == form.middle;
        assert form.key(RIGHT, DOWN, 50) && form.focus == form.last;
        assert form.key(LEFT, DOWN, 60) && form.focus == form.middle;
        form.setFocus(null);
        form.row.reconcileFocus();
        form.setFocus(form.middle);
        assert form.key(LEFT, REPEAT, 60) && form.focus == form.middle;
        assert form.key(LEFT, DOWN, 90) && form.focus == form.first;
    }

    private static void retiredOrUnconfirmedTargetCannotAdvance() {
        Form form = new Form(false);
        form.middle.accept = false;
        assert form.key(RIGHT, DOWN, 10);
        assert form.key(RIGHT, REPEAT, 10);
        assert form.focus == form.first && form.middle.requests == 1;
        form.middle.accept = true;
        form.middle.delay = true;
        assert form.key(RIGHT, DOWN, 20);
        assert form.key(RIGHT, REPEAT, 20) && form.middle.requests == 2 && form.focus == form.first;
        form.setFocus(form.middle);
        assert form.key(RIGHT, REPEAT, 20) && form.focus == form.last;
        Item replacement = form.newItem(1);
        form.row.detach(1, form.middle);
        assert form.key(LEFT, DOWN, 25) && form.focus == replacement;
        form.row.detach(1, replacement);
        assert form.key(LEFT, DOWN, 26) && form.focus == replacement;
        form.setFocus(form.first);
        assert form.key(RIGHT, DOWN, 30) && form.focus == form.first;
        assert form.selected == 0;
    }

    private static final class Form {
        final CoverIndicatorRow row = new CoverIndicatorRow();
        final Item first = newItem(0), middle = newItem(1), last = newItem(2);
        final boolean gainFirst;
        boolean rtl;
        int pages = 3, selected, nativeClicks;
        Item focus;

        Form(boolean gainFirst) {
            this.gainFirst = gainFirst;
            setFocus(first);
        }

        Item newItem(int index) {
            Item item = new Item(this, index);
            row.attach(index, item);
            return item;
        }

        void setFocus(Item next) {
            Item old = focus;
            focus = next;
            if (gainFirst && next != null) row.focusChanged(next.index, next, true);
            if (old != null) row.focusChanged(old.index, old, false);
            if (!gainFirst && next != null) row.focusChanged(next.index, next, true);
        }

        boolean key(InputRouter.Key key, InputRouter.Phase phase, long time) {
            return row.navigate(focus.index, focus, pages, rtl, key, phase, time, time + (phase == DOWN ? 0 : 10));
        }

        void nativeClick() { selected = focus.index; nativeClicks++; }
    }

    private static final class Item implements CoverIndicatorRow.Indicator {
        final Form form;
        final int index;
        int requests;
        boolean accept = true, delay;
        Item(Form form, int index) { this.form = form; this.index = index; }

        @Override public boolean focused() { return form.focus == this; }

        @Override public boolean requestFocus() {
            requests++;
            if (accept && !delay) form.setFocus(this);
            return accept;
        }
    }
}
