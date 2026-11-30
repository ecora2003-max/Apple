package tv.applemusic.navigation.compose;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class ToolbarMenuOpeningTest {
    public static void main(String[] args) {
        Object first = new String("row");
        Object second = new String("row");
        Object action = new Object(), more = new Object();
        List<?> rows = Arrays.asList(first, second);
        assert ToolbarMenuOpening.first(rows, first, action, more);
        assert !ToolbarMenuOpening.first(rows, second, action, more);
        assert !ToolbarMenuOpening.first(rows, first, null, more);
        assert !ToolbarMenuOpening.first(Arrays.asList(first, first), first, action, more);
        assert ToolbarMenuOpening.first(Collections.emptyList(), first, more, more);
        assert !ToolbarMenuOpening.first(null, first, action, more);
        assert !ToolbarMenuOpening.first(null, null, more, more);

        Object anchor = new Object(), token = new Object();
        assert ToolbarMenuOpening.sameWindow(anchor, anchor, token, token, token);
        assert !ToolbarMenuOpening.sameWindow(anchor, new Object(), token, token, token);
        assert !ToolbarMenuOpening.sameWindow(anchor, anchor, token, new Object(), token);
        assert !ToolbarMenuOpening.sameWindow(anchor, anchor, token, token, new Object());
        assert !ToolbarMenuOpening.sameWindow(anchor, anchor, null, null, null);

        ToolbarMenuOpening opening = new ToolbarMenuOpening();
        assert !opening.claim(false, false);
        assert opening.claim(true, false);
        assert !opening.claim(true, false);
        ToolbarMenuOpening existingFocus = new ToolbarMenuOpening();
        assert !existingFocus.claim(false, true);
        assert !existingFocus.claim(true, false);
        ToolbarMenuOpening interrupted = new ToolbarMenuOpening();
        interrupted.windowFocus(false);
        interrupted.windowFocus(true);
        interrupted.windowFocus(false);
        interrupted.windowFocus(true);
        assert !interrupted.claim(true, false);
        ToolbarMenuOpening closed = new ToolbarMenuOpening();
        closed.finish();
        assert !closed.claim(true, false);
        ToolbarMenuOpening reopened = new ToolbarMenuOpening();
        reopened.windowFocus(true);
        assert reopened.claim(true, false);
    }
}
