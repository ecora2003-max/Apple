package tv.applemusic.navigation.search;

import android.view.View;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodManager;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/** Schedules one native IME request for the focused field in an owning input route. */
public final class NativeImeRequest implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnPreDrawListener, ViewTreeObserver.OnWindowFocusChangeListener {
    private View field;
    private BooleanSupplier isCurrentRoute;
    private ViewTreeObserver observer;

    public void openWhenReady(View nextField, BooleanSupplier routeIsCurrent) {
        cancel();
        field = Objects.requireNonNull(nextField);
        isCurrentRoute = Objects.requireNonNull(routeIsCurrent);
        field.addOnAttachStateChangeListener(this);
        if (field.isAttachedToWindow()) {
            observe();
            attempt();
        }
    }

    public void cancel() {
        if (observer != null && observer.isAlive()) {
            observer.removeOnPreDrawListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        observer = null;
        if (field != null) {
            field.removeOnAttachStateChangeListener(this);
            field = null;
        }
        isCurrentRoute = null;
    }

    @Override
    public void onViewAttachedToWindow(View view) {
        observe();
        attempt();
    }

    @Override
    public void onViewDetachedFromWindow(View view) {
        cancel();
    }

    @Override
    public boolean onPreDraw() {
        attempt();
        return true;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        if (hasFocus) {
            attempt();
        }
    }

    private void observe() {
        observer = field.getViewTreeObserver();
        observer.addOnPreDrawListener(this);
        observer.addOnWindowFocusChangeListener(this);
    }

    private void attempt() {
        if (field == null) {
            return;
        }
        if (!isCurrentRoute.getAsBoolean()) {
            cancel();
            return;
        }
        if (!field.isFocused() || !field.hasWindowFocus() || !field.isLaidOut() || field.isLayoutRequested()) {
            return;
        }
        View ready = field;
        cancel();
        InputMethodManager input = ready.getContext().getSystemService(InputMethodManager.class);
        if (input != null) {
            input.showSoftInput(ready, InputMethodManager.SHOW_IMPLICIT);
        }
    }
}
