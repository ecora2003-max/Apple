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
        assert !opening.beginRequest(action, false); // native requester not attached yet
        assert opening.beginRequest(action, true);
        opening.result(false); // Native rejected the first real request.
        assert opening.pending() && opening.beginRequest(action, true);
        opening.result(true);
        assert !opening.pending() && !opening.beginRequest(action, true);

        ToolbarMenuOpening rejected = new ToolbarMenuOpening();
        assert rejected.beginRequest(action, true);
        rejected.result(false);
        assert rejected.beginRequest(action, true); // recomposed row, same physical popup
        rejected.result(false);
        assert !rejected.beginRequest(action, true);

        ToolbarMenuOpening replaced = new ToolbarMenuOpening();
        assert replaced.beginRequest(action, true);
        replaced.result(false);
        assert !replaced.beginRequest(more, true); // native first action changed on recomposition
        assert !replaced.pending();

        ToolbarMenuOpening neverReady = new ToolbarMenuOpening();
        for (int frame = 0; frame < 20; frame++) assert !neverReady.beginRequest(action, false);
        assert !neverReady.pending() && !neverReady.beginRequest(action, true);

        ToolbarMenuOpening existingFocus = new ToolbarMenuOpening();
        assert existingFocus.beginRequest(action, true);
        existingFocus.result(false);
        existingFocus.finish(); // a user moved focus before retry
        assert !existingFocus.beginRequest(action, true);

        ToolbarMenuOpening interrupted = new ToolbarMenuOpening();
        interrupted.windowFocus(false);
        interrupted.windowFocus(true);
        assert interrupted.beginRequest(action, true);
        interrupted.windowFocus(false); // nested popup, possibly during the native request
        interrupted.result(false);
        interrupted.windowFocus(true);
        assert !interrupted.beginRequest(action, true);

        ToolbarMenuOpening reopened = new ToolbarMenuOpening();
        reopened.windowFocus(true);
        assert reopened.beginRequest(action, true);
        reopened.result(true);
        assert !reopened.pending();
    }
}
