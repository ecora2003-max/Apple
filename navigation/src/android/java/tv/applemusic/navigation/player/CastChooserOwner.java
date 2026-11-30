package tv.applemusic.navigation.player;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.database.DataSetObserver;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;
import android.widget.ListAdapter;
import android.widget.ListView;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.input.AndroidInputDispatcher;
import tv.applemusic.navigation.input.InputRouter;

/** Stable DPAD selection for the actual native Cast chooser list. */
public final class CastChooserOwner implements DialogInterface.OnKeyListener, InputRouter.Target,
        View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener,
        ViewTreeObserver.OnGlobalFocusChangeListener, ViewTreeObserver.OnWindowFocusChangeListener {
    private static final String DIALOG = "androidx.mediarouter.app.e";
    private static final String ADAPTER = DIALOG + "$c";
    private static final int ROUTE_LIST = 0x7f0a07d2;

    private final Dialog dialog;
    private final View decor;
    private final AndroidWindowNavigation activityHost;
    private final NavigationHistory.Frame origin;
    private final AccessibilityManager accessibility;
    private final Field routeId;
    private final CastChooserSelection selection = new CastChooserSelection();
    private final InputRouter router = new InputRouter();
    private final AndroidInputDispatcher dispatcher = new AndroidInputDispatcher(router);
    private final InputRouter.Context chooserInput = new InputRouter.Context(new InputRouter.Scope(this, null), null);
    private final AccessibilityManager.TouchExplorationStateChangeListener touchExploration = enabled -> {
        syncInput();
        if (!enabled) schedule();
    };
    private final Runnable update = this::reconcile;
    private final DataSetObserver data = new DataSetObserver() {
        @Override public void onChanged() { routesChanged(); }
        @Override public void onInvalidated() { routesChanged(); }
    };

    private AndroidWindowNavigation.ModalToken modal;
    private ViewTreeObserver observer;
    private ListView list;
    private ListAdapter adapter;
    private boolean awaitingLayout, enteredList;
    private boolean closingRoute;
    private boolean closed;

    private CastChooserOwner(Dialog dialog, Activity activity, AccessibilityManager accessibility)
            throws ReflectiveOperationException {
        this.dialog = dialog;
        this.accessibility = accessibility;
        decor = dialog.getWindow().getDecorView();
        activityHost = AndroidWindowNavigation.forActivity(activity);
        origin = activityHost.session().regions().captureFocusedOrigin();
        routeId = Class.forName("N4.m$g", false, dialog.getClass().getClassLoader()).getField("c");
        if (routeId.getType() != String.class) throw new IllegalArgumentException("Unexpected Cast identity");
    }

    /** At the exact original themed chooser factory return. */
    public static void attach(Dialog dialog, Context context) {
        if (dialog == null || !DIALOG.equals(dialog.getClass().getName()) || dialog.getWindow() == null) return;
        Activity activity = activity(context);
        if (activity == null || (activity.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_TYPE_MASK) != Configuration.UI_MODE_TYPE_TELEVISION) return;
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        if (accessibility != null && accessibility.isTouchExplorationEnabled()) return;
        try {
            CastChooserOwner owner = new CastChooserOwner(dialog, activity, accessibility);
            owner.decor.addOnAttachStateChangeListener(owner);
            if (owner.decor.isAttachedToWindow()) owner.onViewAttachedToWindow(owner.decor);
        } catch (ReflectiveOperationException | IllegalArgumentException ignored) {
            // The original chooser retains its ordinary input.
        }
    }

    private static Activity activity(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            Context base = ((ContextWrapper) context).getBaseContext();
            if (base == context) break;
            context = base;
        }
        return null;
    }

    @Override public void onViewAttachedToWindow(View view) {
        if (closed || observer != null) return;
        observer = decor.getViewTreeObserver();
        observer.addOnGlobalLayoutListener(this);
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnWindowFocusChangeListener(this);
        bindList();
        schedule();
    }

    @Override public void onViewDetachedFromWindow(View view) {
        if (closed) return;
        closed = true;
        decor.removeCallbacks(update);
        decor.removeOnAttachStateChangeListener(this);
        if (observer != null && observer.isAlive()) {
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        if (adapter != null) {
            adapter.unregisterDataSetObserver(data);
            if (accessibility != null) accessibility.removeTouchExplorationStateChangeListener(touchExploration);
            dialog.setOnKeyListener(null);
        }
        dispatcher.detach();
        activityHost.closeModal(modal);
    }

    @Override public void onGlobalLayout() {
        bindList();
        if (list != null && !list.isLayoutRequested()) awaitingLayout = false;
        reconcile();
    }

    @Override public void onGlobalFocusChanged(View previous, View current) {
        if (previous == list || current == list) {
            router.cancelActivePresses();
            reconcile();
        }
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        if (!focused) router.cancelActivePresses();
        else schedule();
    }

    private void bindList() {
        if (closed || list != null) return;
        View original = dialog.findViewById(ROUTE_LIST);
        if (!(original instanceof ListView)) return;
        ListView routeList = (ListView) original;
        ListAdapter routeAdapter = routeList.getAdapter();
        if (routeAdapter == null || !ADAPTER.equals(routeAdapter.getClass().getName())
                || routeList.getOnItemClickListener() != routeAdapter) return;
        list = routeList;
        adapter = routeAdapter;
        modal = activityHost.pushModal(origin);
        adapter.registerDataSetObserver(data);
        if (accessibility != null) accessibility.addTouchExplorationStateChangeListener(touchExploration);
        syncInput();
        dialog.setOnKeyListener(this);
    }

    private void routesChanged() {
        awaitingLayout = true;
        router.cancelActivePresses();
        schedule();
    }

    private void schedule() {
        if (!closed && decor.isAttachedToWindow()) {
            decor.removeCallbacks(update);
            decor.postOnAnimation(update);
        }
    }

    private String idAt(int position) {
        if (adapter == null || position < 0 || position >= adapter.getCount() || !adapter.isEnabled(position)) return null;
        Object item = adapter.getItem(position);
        if (!routeId.getDeclaringClass().isInstance(item)) return null;
        try {
            return (String) routeId.get(item);
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }

    private void syncInput() {
        dispatcher.setContext(!closed && adapter != null && !touchExplorationEnabled()
                ? chooserInput : InputRouter.Context.nativeSurface());
    }

    private boolean touchExplorationEnabled() {
        return accessibility != null && accessibility.isTouchExplorationEnabled();
    }

    private void reconcile() {
        syncInput();
        if (closed || adapter == null || touchExplorationEnabled() || list.getAdapter() != adapter) return;
        List<String> nativeOrder = new ArrayList<>(adapter.getCount());
        for (int index = 0; index < adapter.getCount(); index++) nativeOrder.add(idAt(index));
        selection.update(nativeOrder);
        if (!enteredList && selection.index() >= 0 && dialog.isShowing() && decor.hasWindowFocus()
                && list.isShown() && list.isEnabled() && !list.isInTouchMode() && activityHost.isTopModal(modal)) {
            // requestFocus can synchronously invoke the global focus listener.
            enteredList = true;
            if (!list.isFocused() && !list.requestFocus()) enteredList = false;
        }
        if (ownsListInput() && selection.index() >= 0 && list.getSelectedItemPosition() != selection.index()) {
            focusSelection();
        }
    }

    private boolean ownsListInput() {
        return !closed && list != null && !touchExplorationEnabled() && dialog.isShowing() && decor.hasWindowFocus()
                && list.isShown() && list.isEnabled() && list.isFocused()
                && !list.isInTouchMode() && list.getAdapter() == adapter
                && list.getOnItemClickListener() == adapter && activityHost.isTopModal(modal);
    }

    private void focusSelection() {
        awaitingLayout = true;
        list.setSelection(selection.index());
    }

    @Override public boolean onKey(DialogInterface window, int keyCode, KeyEvent event) {
        if (window != dialog || closed || !AndroidInputDispatcher.isNavigationEvent(event)) return false;
        syncInput();
        // A canceled TV sequence still owns its repeats and release.
        return dispatcher.dispatch(event);
    }

    @Override public InputRouter.Policy policy(InputRouter.Key key) {
        if (!ownsListInput()) return InputRouter.Policy.DELEGATE;
        if (key == InputRouter.Key.UP || key == InputRouter.Key.DOWN) {
            return closingRoute ? InputRouter.Policy.CONSUME : InputRouter.Policy.REPEAT;
        }
        if (key == InputRouter.Key.OK) return closingRoute ? InputRouter.Policy.CONSUME : InputRouter.Policy.PRESS;
        return InputRouter.Policy.DELEGATE;
    }

    @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture, int repeat, long heldMillis) {
        if (!ownsListInput() || closingRoute) return;
        reconcile();
        if (key == InputRouter.Key.UP || key == InputRouter.Key.DOWN) {
            if (selection.move(key == InputRouter.Key.UP ? -1 : 1)) focusSelection();
        } else if (key == InputRouter.Key.OK && gesture == InputRouter.Gesture.PRESS) {
            activateSelected();
        }
    }

    private void activateSelected() {
        if (awaitingLayout || list.isLayoutRequested()) return;
        int position = list.getSelectedItemPosition();
        View row = list.getSelectedView();
        if (row == null || !row.isAttachedToWindow() || !row.isShown() || !row.isEnabled()
                || list.getPositionForView(row) != position) return;
        String route = idAt(position);
        if (!selection.beginActivation(route, position)) return;
        closingRoute = true;
        try {
            if (!list.performItemClick(row, position, adapter.getItemId(position))) selection.abandonActivation(route);
        } finally {
            closingRoute = false;
        }
    }
}
