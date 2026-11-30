package tv.applemusic.navigation.input;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.KeyEvent;

import java.util.Objects;

/** Dispatches a bound activity or dialog's own Android key events on the main looper. */
public final class AndroidInputDispatcher {
    private final InputRouter router;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private InputRouter.HoldDeadline scheduledDeadline;
    private Runnable timer;

    public AndroidInputDispatcher(InputRouter router) {
        this.router = Objects.requireNonNull(router);
    }

    public void setContext(InputRouter.Context context) {
        router.setContext(context);
        updateHoldTimer();
    }

    /**
     * Returns false for native events so the owning activity or dialog can dispatch them
     * through its original implementation. The host chooses the context from its own lifecycle.
     */
    /** Other system/media key events must bypass the TV bridge entirely. */
    public static boolean isNavigationEvent(KeyEvent event) {
        return key(event.getKeyCode()) != InputRouter.Key.OTHER
                && (event.getAction() == KeyEvent.ACTION_DOWN || event.getAction() == KeyEvent.ACTION_UP);
    }

    public static boolean beginsFocusNavigationPress(KeyEvent event) {
        InputRouter.Key key = navigationKey(event);
        return event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                && (key.isDirection() || key == InputRouter.Key.OK);
    }

    public static InputRouter.Key navigationKey(KeyEvent event) {
        return key(event.getKeyCode());
    }

    public boolean dispatch(KeyEvent event) {
        InputRouter.Key key = key(event.getKeyCode());
        if (key == InputRouter.Key.OTHER) {
            return false;
        }
        final InputRouter.Phase phase;
        switch (event.getAction()) {
            case KeyEvent.ACTION_DOWN:
                phase = event.getRepeatCount() == 0 ? InputRouter.Phase.DOWN : InputRouter.Phase.REPEAT;
                break;
            case KeyEvent.ACTION_UP:
                phase = InputRouter.Phase.UP;
                if (event.isCanceled()) {
                    router.cancelActivePresses();
                }
                break;
            default:
                return false;
        }
        try {
            return router.handle(key, phase, event.getEventTime());
        } finally {
            updateHoldTimer();
        }
    }

    public void onWindowFocusLost() {
        router.cancelActivePresses();
        updateHoldTimer();
    }

    public void detach() {
        setContext(InputRouter.Context.nativeSurface());
        onWindowFocusLost();
    }

    private void updateHoldTimer() {
        InputRouter.HoldDeadline deadline = router.pendingHold();
        if (deadline == scheduledDeadline) {
            return;
        }
        if (timer != null) {
            handler.removeCallbacks(timer);
        }
        scheduledDeadline = deadline;
        timer = null;
        if (deadline != null) {
            timer = () -> dispatchHold(deadline);
            handler.postAtTime(timer, deadline.uptimeMillis());
        }
    }

    private void dispatchHold(InputRouter.HoldDeadline deadline) {
        if (scheduledDeadline != deadline) {
            return;
        }
        scheduledDeadline = null;
        timer = null;
        try {
            router.onHoldDeadline(deadline, SystemClock.uptimeMillis());
        } finally {
            updateHoldTimer();
        }
    }

    private static InputRouter.Key key(int code) {
        switch (code) {
            case KeyEvent.KEYCODE_DPAD_UP:
                return InputRouter.Key.UP;
            case KeyEvent.KEYCODE_DPAD_DOWN:
                return InputRouter.Key.DOWN;
            case KeyEvent.KEYCODE_DPAD_LEFT:
                return InputRouter.Key.LEFT;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
                return InputRouter.Key.RIGHT;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
                return InputRouter.Key.OK;
            case KeyEvent.KEYCODE_BACK:
                return InputRouter.Key.BACK;
            default:
                return InputRouter.Key.OTHER;
        }
    }
}
