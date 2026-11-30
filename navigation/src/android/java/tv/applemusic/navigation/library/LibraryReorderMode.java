package tv.applemusic.navigation.library;

import static tv.applemusic.navigation.library.PinnedLibraryApi.call;

import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.input.InputRouter;

/** Shared remote gesture and bounded native realization for Library editing scopes. */
final class LibraryReorderMode {
    interface Host {
        WindowRouteCoordinator.Handle region();
        Key destination(Key from, Direction direction);
        boolean visible();
    }

    interface Row {
        Key key();
        boolean usable();
        boolean focused();
        void activate();
        void moving(boolean value) throws ReflectiveOperationException;
    }

    private static final String LOG = "TVLibraryReorder";
    private static final long LAYOUT_TIMEOUT_MS = 1000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private final PinnedLibraryApi api;
    private final LibraryReorderBinding.Kind kind;
    private final Object grid, fragment;
    private final WindowRouteCoordinator regions;
    private final Host host;
    private final Method previewKey;
    private final Field nativeKeyEvent;
    private final Runnable hold = this::startMove;
    private final Runnable expireMove = this::cancelPendingMove;
    private final ViewTreeObserver.OnWindowFocusChangeListener windowFocus = focused -> {
        if (!focused) closeScope();
    };
    private Map<Key, Slot> slots = Collections.emptyMap();
    private LibraryReorderBinding reorder, pendingMove;
    private Row heldRow, movingRow;
    private Key pendingDestination;
    private NavigationHistory.Frame origin;
    private ViewTreeObserver observedWindow;
    private boolean holdTriggered, warned;
    private long heldDownTime = -1, backDownTime = -1;

    LibraryReorderMode(PinnedLibraryApi api, LibraryReorderBinding.Kind kind, Object grid, Object fragment,
            WindowRouteCoordinator regions, Host host) throws ReflectiveOperationException {
        this.api = api;
        this.kind = kind;
        this.grid = grid;
        this.fragment = fragment;
        this.regions = regions;
        this.host = host;
        previewKey = api.type("g1.e").getMethod("b", api.type("O0.i"), api.function);
        nativeKeyEvent = api.type("g1.b").getField("a");
    }

    void bind(Object renderer, Object factory, int start, List<?> rows, Map<Key, Slot> slots) {
        this.slots = slots;
        if (renderer == null) {
            reorder = null;
            return;
        }
        try {
            if (reorder == null || !reorder.matches(renderer, start, rows)) {
                reorder = new LibraryReorderBinding(api, kind, grid, fragment, renderer, factory, start, rows, slots);
            }
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            reorder = null;
            if (!warned) {
                warned = true;
                Log.w(LOG, "Original Library movement unavailable", unavailable);
            }
        }
    }

    boolean available() { return reorder != null; }
    boolean waitingForLayout() { return pendingMove != null; }

    Object callback(Row row) {
        return api.proxy(api.function, (proxy, method, args) -> {
            Object event = nativeKeyEvent.get(args[0]);
            return event instanceof KeyEvent && dispatch(row, (KeyEvent) event);
        });
    }

    Object modifier(Object modifier, Object callback) throws ReflectiveOperationException {
        return previewKey.invoke(null, modifier, callback);
    }

    private boolean dispatch(Row row, KeyEvent event) {
        int code = event.getKeyCode();
        boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
        boolean up = event.getAction() == KeyEvent.ACTION_UP;
        if (!down && !up || !row.usable() || !row.focused()) return false;
        if (code == KeyEvent.KEYCODE_BACK && up && backDownTime == event.getDownTime()) {
            backDownTime = -1;
            return true;
        }
        boolean ok = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER
                || code == KeyEvent.KEYCODE_NUMPAD_ENTER;
        if (movingRow != null) {
            if (ok && heldDownTime == event.getDownTime()) {
                if (up) cancelHold();
                return true;
            }
            if (code == KeyEvent.KEYCODE_BACK || ok) {
                if (down && event.getRepeatCount() == 0) {
                    if (!ok) backDownTime = event.getDownTime();
                    finishMove(true);
                }
                return true;
            }
            Direction direction = direction(code);
            if (direction == null) return false;
            if (down && event.getRepeatCount() == 0 && movingRow == row) tryMove(direction);
            return true;
        }
        if (!ok || !available() || !regions.ownsInput(host.region())) return false;
        if (down && event.getRepeatCount() == 0) {
            cancelHold();
            if (!trackWindow()) return true;
            heldRow = row;
            heldDownTime = event.getDownTime();
            MAIN.postDelayed(hold, InputRouter.DEFAULT_HOLD_MILLIS);
        } else if (up && heldDownTime == event.getDownTime()) {
            if (!event.isCanceled() && !holdTriggered
                    && event.getEventTime() - heldDownTime >= InputRouter.DEFAULT_HOLD_MILLIS) startMove();
            boolean activate = !event.isCanceled() && !holdTriggered && heldRow == row;
            cancelHold();
            if (activate) row.activate();
        }
        return true;
    }

    void focusChanged(Row row) {
        if (!row.focused() && heldRow == row && movingRow == null) cancelHold();
    }

    void forget(Row row) {
        if (heldRow == row) cancelHold();
        if (movingRow == row) finishMove(true);
    }

    void closeScope() {
        cancelHold();
        finishMove(false);
        backDownTime = -1;
    }

    private void startMove() {
        Row row = heldRow;
        if (row == null) return;
        holdTriggered = true;
        WindowRouteCoordinator.Handle handle = host.region();
        if (!row.focused() || !row.usable() || !available() || slots.size() < 2 || !host.visible()
                || !regions.ownsInput(handle)) return;
        try {
            if (!windowFocused() || !reorder.current()) return;
            NavigationHistory.Frame frame = regions.capture();
            if (!regions.setNativeInput(handle, true)) return;
            origin = frame;
            movingRow = row;
            row.moving(true);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            moveFailed(failure);
        }
    }

    private void tryMove(Direction direction) {
        if (!available() || pendingMove != null || !host.visible()) return;
        Key from = movingRow.key();
        Key to = host.destination(from, direction);
        if (to == null) return;
        try {
            if (!canDispatchMove()) {
                finishMove(false);
                return;
            }
            if (reorder.move(from, to, slots) != LibraryReorderBinding.Result.NEED_ITEMS) return;
            pendingMove = reorder;
            pendingDestination = to;
            // The earlier grid slot keeps both known endpoints eligible for one realization request.
            api.directIndex.invoke(grid, Math.min(slots.get(from).index, slots.get(to).index), 0, true);
            MAIN.postDelayed(expireMove, LAYOUT_TIMEOUT_MS);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            moveFailed(failure);
        }
    }

    void confirm(Key nativeFocus) {
        if (movingRow != null && !available()) finishMove(true);
        if (pendingMove == null) return;
        if (reorder != pendingMove || movingRow == null || !host.visible()) {
            cancelPendingMove();
            return;
        }
        Key from = movingRow.key();
        if (!from.equals(nativeFocus) || !movingRow.usable()) return;
        try {
            if (!canDispatchMove()) {
                finishMove(false);
                return;
            }
            if (pendingMove.move(from, pendingDestination, slots) != LibraryReorderBinding.Result.NEED_ITEMS) {
                cancelPendingMove();
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            moveFailed(failure);
        }
    }

    private boolean canDispatchMove() throws ReflectiveOperationException {
        return regions.ownsNativeInput(host.region()) && windowFocused();
    }

    private boolean trackWindow() {
        try {
            Object nativeRoot = call(fragment, "getView");
            if (!(nativeRoot instanceof View) || !((View) nativeRoot).hasWindowFocus()) return false;
            observedWindow = ((View) nativeRoot).getViewTreeObserver();
            observedWindow.addOnWindowFocusChangeListener(windowFocus);
            return true;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            Log.w(LOG, "Library reorder window unavailable", failure);
            return false;
        }
    }

    private void stopWatchingWindow() {
        if (observedWindow != null && observedWindow.isAlive()) {
            observedWindow.removeOnWindowFocusChangeListener(windowFocus);
        }
        observedWindow = null;
    }

    private boolean windowFocused() throws ReflectiveOperationException {
        Object view = call(fragment, "getView");
        return view instanceof View && ((View) view).hasWindowFocus();
    }

    private void moveFailed(Exception failure) {
        Log.w(LOG, "Original Library movement failed", failure);
        finishMove(true);
    }

    private void cancelPendingMove() {
        pendingMove = null;
        pendingDestination = null;
        MAIN.removeCallbacks(expireMove);
    }

    private void cancelHold() {
        MAIN.removeCallbacks(hold);
        heldRow = null;
        heldDownTime = -1;
        holdTriggered = false;
        if (movingRow == null) stopWatchingWindow();
    }

    private void finishMove(boolean restore) {
        cancelPendingMove();
        Row row = movingRow;
        if (row == null) return;
        movingRow = null;
        if (heldRow == null) stopWatchingWindow();
        NavigationHistory.Frame frame = origin;
        origin = null;
        try { row.moving(false); }
        catch (ReflectiveOperationException error) { Log.w(LOG, "Library move focus styling unavailable", error); }
        WindowRouteCoordinator.Handle handle = host.region();
        if (handle != null && regions.setNativeInput(handle, false) && restore && !row.focused()
                && host.visible() && slots.containsKey(row.key())) {
            regions.requestEntry(handle, frame);
        }
    }

    private static Direction direction(int key) {
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_UP: return Direction.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN: return Direction.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT: return Direction.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return Direction.RIGHT;
            default: return null;
        }
    }
}
