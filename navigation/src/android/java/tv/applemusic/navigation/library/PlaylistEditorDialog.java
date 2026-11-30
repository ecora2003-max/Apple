package tv.applemusic.navigation.library;

import android.app.Dialog;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.function.BooleanSupplier;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;

/** The isolated input session for the exact DialogHost playlist child. */
final class PlaylistEditorDialog implements View.OnAttachStateChangeListener {
    private final AndroidWindowNavigation host;
    private final Dialog dialog;
    private final View root;
    private final BooleanSupplier canEndPendingEditor;
    private final Runnable endPendingEditor;
    private final AndroidInputDispatcher dispatcher;
    private final PlaylistDialogBack back = new PlaylistDialogBack();
    final BoundNavigationSession session;
    private AndroidWindowNavigation.ModalToken modal;
    private Window window;
    private Window.Callback original, installed;
    private boolean closed;

    PlaylistEditorDialog(AndroidWindowNavigation host, Dialog dialog, View root, BooleanSupplier canEndPendingEditor,
            Runnable endPendingEditor) {
        this.host = host;
        this.dialog = dialog;
        this.root = root;
        this.canEndPendingEditor = canEndPendingEditor;
        this.endPendingEditor = endPendingEditor;
        InputRouter router = new InputRouter();
        dispatcher = new AndroidInputDispatcher(router);
        session = new BoundNavigationSession(router, dispatcher::setContext);
        session.suspend();
    }

    boolean update() {
        if (closed) return false;
        Window actual = dialog.getWindow();
        if (installed == null && dialog.isShowing() && actual != null && root.isAttachedToWindow()
                && root.getWindowToken() != null && actual.getDecorView().getWindowToken() == root.getWindowToken()) {
            install(actual);
        }
        if (installed != null && (actual != window || window.getCallback() != installed)) {
            close();
            return false;
        }
        boolean active = active();
        if (active) session.resume();
        else suspend();
        return active;
    }

    boolean active() {
        return !closed && modal != null && host.isTopModal(modal) && dialog.isShowing()
                && dialog.getWindow() == window && window.getCallback() == installed
                && root.isAttachedToWindow() && root.isShown() && root.hasWindowFocus();
    }

    boolean installed() {
        return !closed && installed != null && dialog.getWindow() == window && window.getCallback() == installed;
    }

    boolean retired() {
        return closed;
    }

    boolean matches(Dialog candidate) {
        // Recomposition of the same retired window must keep its replacement callback intact.
        return dialog == candidate;
    }

    void invalidateBackAction() {
        back.invalidateAction();
    }

    private void suspend() {
        invalidateBackAction();
        dispatcher.onWindowFocusLost();
        session.suspend();
    }

    private void install(Window actual) {
        Window.Callback delegate = actual.getCallback();
        if (delegate == null) return;
        Window.Callback callback = (Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(),
                new Class<?>[]{Window.Callback.class}, (proxy, method, args) -> {
                    if (method.getName().equals("dispatchKeyEvent") && dispatch((KeyEvent) args[0])) return true;
                    if (!closed && method.getName().equals("onWindowFocusChanged") && Boolean.FALSE.equals(args[0]))
                        suspend();
                    try {
                        return method.invoke(delegate, args);
                    } catch (InvocationTargetException failure) {
                        throw failure.getCause();
                    }
                });
        modal = host.pushModal();
        window = actual;
        original = delegate;
        installed = callback;
        actual.setCallback(callback);
        root.addOnAttachStateChangeListener(this);
    }

    private boolean dispatch(KeyEvent event) {
        if (!AndroidInputDispatcher.isNavigationEvent(event)) return false;
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (!active()) invalidateBackAction();
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                boolean repeat = event.getRepeatCount() != 0;
                if (closed && !repeat) return false;
                return back.down(event.getDownTime(), repeat,
                        () -> active() && canEndPendingEditor.getAsBoolean());
            }
            return back.up(event.getDownTime(), event.isCanceled(), () -> {
                if (active() && canEndPendingEditor.getAsBoolean()) endPendingEditor.run();
            });
        }
        if (closed) return false;
        update();
        return !closed && dispatcher.dispatch(event);
    }

    @Override public void onViewAttachedToWindow(View view) {}

    @Override public void onViewDetachedFromWindow(View view) { close(); }

    void close() {
        if (closed) return;
        closed = true;
        invalidateBackAction();
        root.removeOnAttachStateChangeListener(this);
        if (window != null && window.getCallback() == installed) window.setCallback(original);
        dispatcher.detach();
        session.close();
        host.closeModal(modal);
        modal = null;
    }
}
