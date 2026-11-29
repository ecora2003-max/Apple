package tv.applemusic.navigation.feed;

import java.lang.ref.WeakReference;
import java.util.function.Predicate;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;

/** One pending Back position bound to the actual feed fragment in its original window. */
public final class FeedReturnPoint {
    private final WeakReference<Object> fragment;
    private final WeakReference<Object> window;
    private Frame saved;
    private boolean departed;

    public FeedReturnPoint(Object fragment, Object window) {
        this.fragment = new WeakReference<>(fragment);
        this.window = new WeakReference<>(window);
    }

    public boolean owns(Object fragment, Object window) {
        return fragment != null && window != null && fragment == this.fragment.get() && window == this.window.get();
    }

    public void capture(Object fragment, Object window, Key focused, Frame frame) {
        if (!owns(fragment, window) || frame == null || frame.focus == null || !frame.focus.key.equals(focused)) return;
        saved = frame;
        departed = false;
    }

    public void obscured(Object fragment, Object window) {
        if (owns(fragment, window) && saved != null) departed = true;
    }

    public void focusedWithinOrigin(Key focused) {
        if (saved != null && !departed && focused != null && !focused.equals(saved.focus.key)) saved = null;
    }

    public Frame ready(Object fragment, Object window, Predicate<Key> available) {
        return owns(fragment, window) && departed && saved != null && available.test(saved.focus.key) ? saved : null;
    }

    public void restored(Frame frame) {
        if (frame == saved) {
            saved = null;
            departed = false;
        }
    }
}
