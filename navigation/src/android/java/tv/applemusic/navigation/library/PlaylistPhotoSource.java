package tv.applemusic.navigation.library;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.Configuration;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.accessibility.AccessibilityManager;
import android.widget.ListAdapter;
import android.widget.ListView;

/** Gives the stock Cover photo-source list an initial D-pad target in its own dialog. */
public final class PlaylistPhotoSource implements View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnWindowFocusChangeListener,
        PhotoSourceEntry.Attachment, PhotoSourceEntry.ListPort {
    private static final String TAG = "TVPlaylistPhoto";
    private static final String COVER = "com.apple.android.music.collection.mediaapi.fragment.PlaylistEditCoverFragment";

    private final Object fragment;
    private final Activity host;
    private final View root, decor;
    private final AlertDialog dialog;
    private final ListView list;
    private final ListAdapter adapter;
    private final int size;
    private final PhotoSourceEntry entry = new PhotoSourceEntry();
    private final PhotoSourceEntry.WindowBinding window = new PhotoSourceEntry.WindowBinding(this);
    private ViewTreeObserver observer;

    private PlaylistPhotoSource(Object fragment, Activity host, View root, AlertDialog dialog,
            View decor, ListView list, ListAdapter adapter, int size) {
        this.fragment = fragment;
        this.host = host;
        this.root = root;
        this.dialog = dialog;
        this.decor = decor;
        this.list = list;
        this.adapter = adapter;
        this.size = size;
    }

    /** Called after show() with the original fragment, dialog and setItems array. */
    public static void shown(Object fragment, AlertDialog dialog, String[] items) {
        if (Looper.myLooper() != Looper.getMainLooper() || fragment == null || !COVER.equals(fragment.getClass().getName())
                || dialog == null || !dialog.isShowing() || items == null || items.length == 0) return;
        try {
            Object activity = PinnedLibraryApi.call(fragment, "getActivity");
            Object view = PinnedLibraryApi.call(fragment, "getView");
            if (!(activity instanceof Activity) || !(view instanceof View)
                    || !"com.apple.android.music.common.MainActivity".equals(activity.getClass().getName())) return;
            Activity host = (Activity) activity;
            if (!television(host)) return;
            Window window = dialog.getWindow();
            ListView list = dialog.getListView();
            if (window == null || list == null || list.getAdapter() == null || list.getAdapter().getCount() != items.length) return;
            View decor = window.getDecorView();
            PlaylistPhotoSource owner = new PlaylistPhotoSource(fragment, host, (View) view, dialog, decor, list,
                    list.getAdapter(), items.length);
            owner.window.start();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            Log.w(TAG, "Cover photo source unavailable", unavailable);
        }
    }

    private static boolean television(Activity host) {
        AccessibilityManager access = host.getSystemService(AccessibilityManager.class);
        return !host.isFinishing() && !host.isDestroyed()
                && (host.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                    == Configuration.UI_MODE_TYPE_TELEVISION
                && (access == null || !access.isTouchExplorationEnabled());
    }

    @Override public void watchAttachment() { decor.addOnAttachStateChangeListener(this); }
    @Override public boolean attached() { return decor.isAttachedToWindow(); }

    @Override public void watchReady() {
        if (!dialog.isShowing() || !root.isAttachedToWindow() || !television(host)) {
            window.close();
            return;
        }
        observer = decor.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
        observer.addOnWindowFocusChangeListener(this);
        root.addOnAttachStateChangeListener(this);
        ready();
    }

    private void ready() {
        if (window.closed()) return;
        if (!dialog.isShowing() || !television(host) || !root.isAttachedToWindow()) {
            window.close();
            return;
        }
        if (!decor.hasWindowFocus() || !list.isLaidOut()) return;
        try {
            View focused = decor.findFocus();
            if (focused == null || focused == decor || list.hasFocus()) entry.initialize(size, this);
        } catch (RuntimeException unavailable) {
            Log.w(TAG, "Cover photo list focus unavailable", unavailable);
        } finally {
            window.close();
        }
    }

    @Override public boolean current() {
        if (window.closed() || !television(host) || !root.isAttachedToWindow() || !root.isShown()
                || root.getWindowToken() != host.getWindow().getDecorView().getWindowToken()
                || !dialog.isShowing() || !decor.hasWindowFocus() || list.getRootView() != decor.getRootView()
                || !list.isShown() || !list.isEnabled() || list.isInTouchMode()
                || list.getAdapter() != adapter || adapter.getCount() != size) return false;
        try {
            return PinnedLibraryApi.call(fragment, "getView") == root
                    && Boolean.TRUE.equals(PinnedLibraryApi.call(fragment, "isResumed"))
                    && Boolean.TRUE.equals(PinnedLibraryApi.call(fragment, "isVisible"));
        } catch (ReflectiveOperationException unavailable) {
            Log.w(TAG, "Cover photo fragment ownership unavailable", unavailable);
            return false;
        }
    }

    @Override public boolean hasFocus() { return list.hasFocus(); }
    @Override public boolean requestFocus() { return list.requestFocus(); }
    @Override public int selected() { return list.getSelectedItemPosition(); }
    @Override public int focusedRow() {
        View child = list.findFocus();
        return child == null || child == list ? ListView.INVALID_POSITION : list.getPositionForView(child);
    }
    @Override public boolean enabled(int index) { return adapter.isEnabled(index); }
    @Override public void select(int index) { list.setSelection(index); }

    @Override public void onGlobalLayout() { ready(); }
    @Override public void onWindowFocusChanged(boolean focused) { if (focused) ready(); }
    @Override public void onViewAttachedToWindow(View view) { if (view == decor) window.onAttach(); }
    @Override public void onViewDetachedFromWindow(View view) { window.close(); }

    @Override public void unwatch() {
        decor.removeOnAttachStateChangeListener(this);
        root.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
    }
}
