package tv.applemusic.navigation.detail;

import java.util.Objects;

/** A remembered Artist composition belongs to one fragment view lifecycle, across transient detaches. */
public final class ArtistViewLifetime {
    private final Object fragment, activity, root, viewOwner, window;
    private final Runnable resumeInput, suspendInput, release;
    private boolean attached, closed;

    public ArtistViewLifetime(Object fragment, Object activity, Object root, Object viewOwner, Object window,
            Runnable resumeInput, Runnable suspendInput, Runnable release) {
        this.fragment = Objects.requireNonNull(fragment);
        this.activity = Objects.requireNonNull(activity);
        this.root = Objects.requireNonNull(root);
        this.viewOwner = Objects.requireNonNull(viewOwner);
        this.window = Objects.requireNonNull(window);
        this.resumeInput = Objects.requireNonNull(resumeInput);
        this.suspendInput = Objects.requireNonNull(suspendInput);
        this.release = Objects.requireNonNull(release);
    }

    public boolean matches(Object fragment, Object activity, Object root, Object viewOwner, Object window) {
        return !closed && this.fragment == fragment && this.activity == activity && this.root == root
                && this.viewOwner == viewOwner && this.window == window;
    }

    public void attach(Object fragment, Object activity, Object root, Object viewOwner, Object window) {
        if (!matches(fragment, activity, root, viewOwner, window)) {
            destroy();
        } else if (!attached) {
            attached = true;
            resumeInput.run();
        }
    }

    public void detach() {
        if (attached) {
            attached = false;
            suspendInput.run();
        }
    }

    public void destroy() {
        if (closed) return;
        closed = true;
        try { detach(); }
        finally { release.run(); }
    }

    public boolean attached() { return attached; }
    public boolean closed() { return closed; }
}
