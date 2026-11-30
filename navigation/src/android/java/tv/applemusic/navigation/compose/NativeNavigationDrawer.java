package tv.applemusic.navigation.compose;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.view.Gravity;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.accessibility.AccessibilityManager;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.visual.AndroidViewFocusBackground;
import tv.applemusic.navigation.visual.FocusStyle;
import tv.applemusic.navigation.visual.NativeFocusBinding;

/** The Material drawer lives in the activity window, whose underlying TV routes must yield to it. */
final class NativeNavigationDrawer implements InvocationHandler, View.OnAttachStateChangeListener,
        ViewTreeObserver.OnGlobalFocusChangeListener, ViewTreeObserver.OnGlobalLayoutListener,
        ViewTreeObserver.OnWindowFocusChangeListener {
    private static final String DRAWER = "androidx.drawerlayout.widget.DrawerLayout";
    private static final String NAV = "com.google.android.material.navigation.NavigationView";
    private static final String MATERIAL = "com.google.android.material.internal.NavigationMenu";
    private static final Map<View, NativeNavigationDrawer> ATTACHED = new IdentityHashMap<>();

    private final Activity activity;
    private final ViewGroup drawer, nav, list;
    private final Menu menu;
    private final Class<?> rowType;
    private final Method itemData, isOpen;
    private final Object listener;
    private final AndroidWindowNavigation host;
    private final Runnable refresh = this::refresh;
    private AndroidWindowNavigation.ModalToken token;
    private boolean fullyOpen, entryPending, posted;
    private RowFocus highlight;

    static void observe(Activity activity) {
        if (activity == null || !"com.apple.android.music.common.MainActivity".equals(activity.getClass().getName())
                || (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                != Configuration.UI_MODE_TYPE_TELEVISION) return;
        try {
            ViewGroup drawer = (ViewGroup) activity.getClass().getMethod("f1").invoke(activity);
            if (drawer == null || !DRAWER.equals(drawer.getClass().getName()) || ATTACHED.containsKey(drawer)
                    || !drawer.isAttachedToWindow() || drawer.getRootView() != activity.getWindow().getDecorView()) return;
            ViewGroup nav = (ViewGroup) activity.getClass().getMethod("g1").invoke(activity);
            if (nav == null || !NAV.equals(nav.getClass().getName()) || nav.getParent() != drawer
                    || drawer.getClass().getMethod("e", int.class).invoke(drawer, Gravity.START) != nav) return;
            Object presenter = nav.getClass().getField("j").get(nav);
            ViewGroup list = (ViewGroup) presenter.getClass().getField("a").get(presenter);
            if (list == null || !(MATERIAL + "View").equals(list.getClass().getName()) || list.getParent() != nav) return;
            NativeNavigationDrawer owner = new NativeNavigationDrawer(activity, drawer, nav, list);
            ATTACHED.put(drawer, owner);
            drawer.addOnAttachStateChangeListener(owner);
            if ((boolean) owner.isOpen.invoke(drawer, nav)) owner.opened();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            // Other activity layouts own their original input.
        }
    }

    private NativeNavigationDrawer(Activity activity, ViewGroup drawer, ViewGroup nav, ViewGroup list)
            throws ReflectiveOperationException {
        this.activity = activity;
        this.drawer = drawer;
        this.nav = nav;
        this.list = list;
        ClassLoader loader = nav.getClass().getClassLoader();
        rowType = Class.forName(MATERIAL + "ItemView", false, loader);
        itemData = rowType.getMethod("getItemData");
        isOpen = drawer.getClass().getMethod("l", View.class);
        menu = (Menu) nav.getClass().getMethod("getMenu").invoke(nav);
        host = AndroidWindowNavigation.forActivity(activity);
        Class<?> callbacks = Class.forName(DRAWER + "$e", false, loader);
        listener = Proxy.newProxyInstance(loader, new Class<?>[]{callbacks}, this);
        drawer.getClass().getMethod("a", callbacks).invoke(drawer, listener);
    }

    @Override public Object invoke(Object proxy, Method method, Object[] args) {
        if (method.getDeclaringClass() == Object.class) return PinnedTopComposeOwner.objectMethod(proxy, method, args);
        if (args == null || args.length == 0 || args[0] != nav || ATTACHED.get(drawer) != this) return null;
        switch (method.getName()) {
            case "c":
                if ((float) args[1] > 0f) begin();
                else if (!fullyOpen) end(); // An interrupted opening has no final onDrawerClosed callback.
                break;
            case "a": opened(); break;
            case "b": end(); break;
            default: break;
        }
        return null;
    }

    private void begin() {
        if (token != null || !drawer.isAttachedToWindow() || !drawer.hasWindowFocus()) return;
        token = host.pushModal(host.session().regions().captureFocusedOrigin());
        ViewTreeObserver observer = drawer.getViewTreeObserver();
        observer.addOnGlobalFocusChangeListener(this);
        observer.addOnGlobalLayoutListener(this);
        observer.addOnWindowFocusChangeListener(this);
        entryPending = true;
    }

    private void opened() {
        begin();
        fullyOpen = true;
        schedule();
    }

    private void schedule() {
        if (token == null || !fullyOpen || posted) return;
        posted = true;
        drawer.postOnAnimation(refresh);
    }

    private void refresh() {
        posted = false;
        AccessibilityManager accessibility = activity.getSystemService(AccessibilityManager.class);
        if (token == null || !fullyOpen || !host.isTopModal(token) || !drawer.hasWindowFocus() || drawer.isInTouchMode()
                || !nav.isShown() || accessibility != null && accessibility.isTouchExplorationEnabled()) {
            clearHighlight();
            return;
        }
        try {
            if (!(boolean) isOpen.invoke(drawer, nav)) return;
            Map<MenuItem, View> mounted = new IdentityHashMap<>();
            for (int i = 0; i < list.getChildCount(); i++) {
                View view = list.getChildAt(i);
                if (!rowType.isInstance(view) || !view.isFocusable() || !view.isEnabled() || !view.isShown()
                        || !view.hasOnClickListeners() || !view.getLocalVisibleRect(new Rect())) continue;
                Object value = itemData.invoke(view);
                if (!(value instanceof MenuItem)) continue;
                MenuItem item = (MenuItem) value;
                if (item.isEnabled() && item.isVisible() && menu.findItem(item.getItemId()) == item) mounted.put(item, view);
            }
            View focused = drawer.findFocus();
            if (entryPending) {
                if (mounted.containsValue(focused)) entryPending = false;
                else {
                    View first = firstMounted(menu, mounted);
                    if (first != null && first.requestFocus() && first.isFocused()) {
                        entryPending = false;
                        focused = first;
                    }
                }
            }
            if (!mounted.containsValue(focused)) clearHighlight();
            else {
                MenuItem item = (MenuItem) itemData.invoke(focused);
                if (highlight == null || highlight.view != focused || highlight.item != item) {
                    clearHighlight();
                    highlight = new RowFocus(focused, item);
                }
                highlight.present();
            }
        } catch (ReflectiveOperationException | RuntimeException stale) {
            clearHighlight();
        }
    }

    private static View firstMounted(Menu menu, Map<MenuItem, View> mounted) {
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (!item.isVisible() || !item.isEnabled()) continue;
            View row = mounted.get(item);
            if (row == null && item.hasSubMenu()) row = firstMounted(item.getSubMenu(), mounted);
            if (row != null) return row;
        }
        return null;
    }

    private void clearHighlight() {
        if (highlight != null) highlight.binding.detach(highlight.identity);
        highlight = null;
    }

    private void end() {
        if (token == null) return;
        fullyOpen = entryPending = posted = false;
        drawer.removeCallbacks(refresh);
        clearHighlight();
        ViewTreeObserver observer = drawer.getViewTreeObserver();
        if (observer.isAlive()) {
            observer.removeOnGlobalFocusChangeListener(this);
            observer.removeOnGlobalLayoutListener(this);
            observer.removeOnWindowFocusChangeListener(this);
        }
        AndroidWindowNavigation.ModalToken old = token;
        token = null;
        host.closeModal(old);
    }

    @Override public void onGlobalFocusChanged(View before, View after) { schedule(); }
    @Override public void onGlobalLayout() { schedule(); }
    @Override public void onWindowFocusChanged(boolean focused) { if (focused) schedule(); else clearHighlight(); }
    @Override public void onViewAttachedToWindow(View view) {}
    @Override public void onViewDetachedFromWindow(View view) {
        ATTACHED.remove(drawer);
        drawer.removeOnAttachStateChangeListener(this);
        try {
            Object listeners = drawer.getClass().getField("U").get(drawer);
            if (listeners instanceof List) ((List<?>) listeners).remove(listener);
        } catch (ReflectiveOperationException ignored) {
            // An old listener cannot acquire another drawer's token.
        }
        end();
    }

    private static final class RowFocus implements NativeFocusBinding.Component {
        final View view;
        final MenuItem item;
        final AndroidViewFocusBackground background;
        final NativeFocusBinding binding = new NativeFocusBinding(this);
        final NativeFocusBinding.Item identity;

        RowFocus(View view, MenuItem item) {
            this.view = view;
            this.item = item;
            int inset = view.getResources().getDimensionPixelSize(0x7f070125);
            background = new AndroidViewFocusBackground(view, 0x90606060, false,
                    () -> new Rect(inset, 0, Math.max(inset, view.getWidth() - inset), view.getHeight()));
            identity = binding.bind("navigation-drawer", "material-menu", "items",
                    Integer.toString(item.getItemId()), FocusStyle.Role.OPTION);
        }
        void present() { binding.present(identity, null, true, true, !ValueAnimator.areAnimatorsEnabled()); }
        @Override public FocusStyle.State readNativeState(NativeFocusBinding.Item key) {
            return new FocusStyle.State(view.isShown(), view.isEnabled(), view.isFocusable(), view.isFocused(),
                    view.isPressed(), item.isChecked(), false, false, false);
        }
        @Override public void present(FocusStyle.Presentation presentation) { background.present(presentation); }
        @Override public void clearPresentation() { background.clear(); }
    }
}
