package tv.applemusic.navigation.compose;

import static tv.applemusic.navigation.compose.PinnedRememberObserver.ABANDONED;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.FORGOTTEN;
import static tv.applemusic.navigation.compose.PinnedRememberObserver.REMEMBERED;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewTreeObserver;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.host.NativeComposeControl;
import tv.applemusic.navigation.host.PinnedComposeRequester;
import tv.applemusic.navigation.position.PositionController;
import tv.applemusic.navigation.settings.SettingsListOwner;
import tv.applemusic.navigation.library.LibraryRefreshAction;

/** Binds the real top tabs and proven Aa.C side action render branches to the window route. */
public final class PinnedTopComposeOwner {
    private static final String LOG = "TVTopComposeOwner";
    private static final String ROUTE = ComposeTabRow.ROUTE;
    private static final String SCOPE = ComposeTabRow.SCOPE;
    private static final String GROUP = ComposeTabRow.GROUP;
    private static final String MENU = ComposeTabRow.MENU;
    // A separate Compose replaceable group in a stable, pinned call site.
    private static final int REMEMBER_GROUP = 0x4f1a6b31;
    private static final Map<Activity, Owner> OWNERS = new WeakHashMap<>();
    private static final List<TaggedAction> LIBRARY_MENUS = new ArrayList<>();
    private static final List<TaggedAction> SHELLS = new ArrayList<>();
    // Aa.C.o passes its remembered open action and state directly into Aa.C.g/e on this thread.
    private static WeakReference<Tag> pendingDefaultLeading = new WeakReference<>(null);
    private static final List<PendingOverflow> pendingOverflows = new ArrayList<>();
    // Native lambdas hold their own model. Tags must never hold a strong reference to the key.
    private static final List<TaggedAction> TAGS = new ArrayList<>();
    private static NativeApi nativeApi;
    private static PinnedTopDraw.Api drawingApi;

    private PinnedTopComposeOwner() {}

    /** Called after the exact List cast, prior to the native composable's iterator. */
    public static void model(Object fragment, Object tabs) {
        if (tabs != null && !(tabs instanceof List)) return;
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            Owner owner = owner(fragment);
            if (owner == null) return;
            owner.centerOrder = Collections.emptyList();
            owner.reconcileLater();
            if (tabs != null) {
                ArrayList<String> order = new ArrayList<>();
                order.add(MENU);
                for (Object tab : (List<?>) tabs) {
                    String id = nativeTabId(tab);
                    if (order.contains(id)) throw new IllegalStateException("Duplicate top native tab");
                    order.add(id);
                }
                owner.centerOrder = order;
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native top model unavailable", error);
        }
    }

    /** Called before the exact native f1 menu button composable. */
    public static void tagMenu(Object fragment, Object originalAction) {
        try {
            NativeNavigationDrawer.observe(activity(fragment));
            tag(fragment, MENU, originalAction);
        }
        catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native top menu unavailable", error);
        }
    }

    /** Called before the exact native g1 search/text button composables. */
    public static void tagTab(Object fragment, Object nativeTab, Object originalAction) {
        try { tag(fragment, nativeTabId(nativeTab), originalAction); }
        catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native top tab unavailable", error);
        }
    }

    /** Reads the exact selected enum already fetched by the original tab renderer. */
    public static void selected(Object fragment, Object originalSelectedTab) {
        try {
            Owner owner = owner(fragment);
            if (owner == null) return;
            String next = originalSelectedTab == null ? null : enumTabId(originalSelectedTab);
            if (!Objects.equals(owner.selectedTab, next)) {
                owner.selectedTab = next;
                owner.reconcileLater();
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native top selection unavailable", error);
        }
    }

    public static void destroy(Object fragment) {
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        for (Iterator<Owner> it = OWNERS.values().iterator(); it.hasNext();) {
            Owner owner = it.next();
            if (owner.fragment.get() == fragment) {
                owner.destroy();
                TAGS.removeIf(item -> item.tag.owner == owner);
                LIBRARY_MENUS.removeIf(item -> item.tag.owner == owner);
                SHELLS.removeIf(item -> item.tag.owner == owner);
                it.remove();
                return;
            }
        }
    }

    /** The pinned Library v1 producer supplies this callback only on its native New Playlist branch. */
    public static void libraryPlaylist(Object fragment, Object action) {
        try {
            Owner owner = owner(activity(fragment));
            if (owner != null) remember(TAGS, action, new Tag(owner, ComposeTabRow.NEW_PLAYLIST, 0, null));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native library action unavailable", error);
        }
    }

    /** The original Done action rendered by either native Library edit mode. */
    public static void libraryEditDone(Object fragment, Object action) {
        try {
            Owner owner = owner(activity(fragment));
            if (owner != null) remember(TAGS, action, new Tag(owner, ComposeTabRow.LIBRARY_EDIT_DONE, 0, null));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native library Done action unavailable", error);
        }
    }

    private static final String MAIN_LIBRARY = "com.apple.android.music.library3.LibraryComposeContentFragment";
    private static final int REFRESH_GROUP = 0x4f1a6b32;
    private static RefreshRenderer refreshRenderer;

    private static Activity mainLibraryTv(Object fragment) throws ReflectiveOperationException {
        if (fragment == null || !MAIN_LIBRARY.equals(fragment.getClass().getName())) return null;
        Activity activity = activity(fragment);
        return activity != null && isTv(activity) ? activity : null;
    }

    /** The TV action owns busy feedback. Other routes keep their original pull/status indicator. */
    public static boolean libraryContentIndicator(Object fragment) {
        try {
            return mainLibraryTv(fragment) == null;
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Library indicator mode unavailable", error);
            return true;
        }
    }

    /** Keep the content scrollable; drop only the confirmed pull nested-scroll modifier on TV. */
    public static Object libraryPullModifier(Object fragment, Object pull, Object empty) {
        try {
            return mainLibraryTv(fragment) == null ? pull : empty;
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Library input mode unavailable", error);
            return pull;
        }
    }

    /** Emit the TV action as a sibling of the native menu. Preserve its original list by identity. */
    public static List<?> libraryRefresh(Object fragment, Object toolbar, Object padding, Object composer,
            List<?> nativeItems) {
        try {
            Activity activity = mainLibraryTv(fragment);
            if (activity == null) return nativeItems;
            Owner owner = owner(activity);
            if (owner == null) return nativeItems;
            NativeApi api = api(composer);
            if (refreshRenderer == null) refreshRenderer = new RefreshRenderer(composer.getClass().getClassLoader());
            api.start.invoke(composer, REFRESH_GROUP);
            try {
                Object slot = api.remembered.invoke(composer);
                RefreshClick click;
                if (slot instanceof RefreshClick && ((RefreshClick) slot).fragment == fragment) {
                    click = (RefreshClick) slot;
                } else {
                    click = new RefreshClick(fragment, LibraryRefreshAction.click(fragment));
                    api.remember.invoke(composer, click);
                }
                remember(TAGS, click.callback, new Tag(owner, ComposeTabRow.LIBRARY_REFRESH, 0, null));
                Object nativeState = LibraryRefreshAction.refreshingState(fragment);
                Object state = refreshRenderer.collect.invoke(null, nativeState, composer);
                boolean busy = Boolean.TRUE.equals(api.stateValue.invoke(state));
                String resource = busy ? "ic_clock_black_24dp" : "quickactions_refresh";
                int icon = activity.getResources().getIdentifier(resource, "drawable", activity.getPackageName());
                if (icon == 0) throw new IllegalStateException("Native library status icon missing");
                String label = busy ? LibraryRefreshAction.busyLabel(activity) : LibraryRefreshAction.label(activity);
                refreshRenderer.draw(toolbar, padding, label, icon, click.callback, composer);
            } finally {
                api.end.invoke(composer);
            }
        } catch (ReflectiveOperationException | LinkageError error) {
            // A renderer may already have entered a native Compose group. Never resume a broken composition.
            throw new IllegalStateException("Pinned library refresh toolbar contract failed", error);
        }
        return nativeItems;
    }

    private static final class RefreshClick {
        final Object fragment, callback;
        RefreshClick(Object fragment, Object callback) { this.fragment = fragment; this.callback = callback; }
    }

    /** The same vector loader and action renderer used by the native Library New Playlist bubble. */
    private static final class RefreshRenderer {
        final Method vector, button, collect;
        final Object modifier;
        RefreshRenderer(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> image = Class.forName("b1.d", false, loader);
            Class<?> mod = Class.forName("O0.i", false, loader);
            modifier = Class.forName("O0.i$a", false, loader).getField("a").get(null);
            collect = Class.forName("q3.b", false, loader).getMethod("c", Class.forName("Rj.x0", false, loader), composer);
            vector = Class.forName("u1.f", false, loader).getMethod("b", int.class, composer, int.class);
            button = Class.forName("Aa.C", false, loader).getMethod("f", mod,
                    Class.forName("S.I0", false, loader), String.class, image, Class.forName("V0.z", false, loader),
                    Class.forName("pi.a", false, loader), composer, int.class, int.class);
        }

        void draw(Object toolbar, Object padding, String label, int icon, Object click, Object composer)
                throws ReflectiveOperationException {
            Object image = vector.invoke(null, icon, composer, 0);
            button.invoke(toolbar, modifier, padding, label, image, null, click, composer, 0, 16);
        }
    }

    /** The original menu list and its independent overflow action. */
    public static void libraryMenu(Object fragment, Object nativeItems) {
        try {
            Owner owner = owner(activity(fragment));
            if (owner != null) remember(LIBRARY_MENUS, nativeItems, new Tag(owner, ComposeTabRow.OVERFLOW, 0, null));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native library menu unavailable", error);
        }
    }

    public static void libraryOverflow(Object list, Object action, Object openState) {
        Tag tag = find(LIBRARY_MENUS, list);
        if (tag != null) {
            sideOverflow(tag.owner, action, openState, list, false);
        } else if (action != null && openState != null && Looper.myLooper() == Looper.getMainLooper()) {
            pendingOverflows.removeIf(pending -> pending.action.get() == null || pending.action.get() == action);
            pendingOverflows.add(new PendingOverflow(action, openState, list));
        }
    }

    /**
     * The full native shared-side renderer already has the actual top layout coordinates.
     * Require an attached coordinate of the top row in this exact Compose window.
     */
    public static void sharedShell(Object renderer, Object topCoordinates, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || topCoordinates == null) return;
        try {
            NativeApi api = api(composer);
            if (!Boolean.TRUE.equals(api.coordinatesAttached.invoke(topCoordinates))) return;
            Object context = api.consume.invoke(composer, api.localActivity);
            Object surface = api.consume.invoke(composer, api.localView);
            if (!(context instanceof Activity) || !(surface instanceof View)) return;
            Activity activity = (Activity) context;
            View view = (View) surface;
            if (!view.isAttachedToWindow() || !Objects.equals(view.getWindowToken(),
                    activity.getWindow().getDecorView().getWindowToken())) return;
            Owner owner = owner(activity);
            if (owner != null && owner.coordinates() == topCoordinates) {
                Tag shell = new Tag(owner, "", 0, null);
                shell.surface = new WeakReference<>(view);
                remember(SHELLS, renderer, shell);
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native shared-side shell unavailable", error);
        }
    }

    public static void childShell(Object parent, Object child) {
        Tag tag = find(SHELLS, parent);
        if (tag != null) remember(SHELLS, child, tag);
    }

    public static void leading(Object renderer, Object action) {
        Tag tag = find(SHELLS, renderer);
        pendingDefaultLeading.clear();
        if (tag == null) return;
        if (action != null) {
            remember(TAGS, action, new Tag(tag.owner, ComposeTabRow.LEADING, 0, null));
        } else {
            // Aa.w calls Aa.C.c synchronously. A skipped composition must not leave provenance
            // available to a later event. Aa.u additionally has to capture this exact LocalView.
            WeakReference<Tag> current = new WeakReference<>(tag);
            pendingDefaultLeading = current;
            tag.owner.handler.post(current::clear);
        }
    }

    /** Aa.C.c supplies the actual clickable through its remembered Aa.u wrapper. */
    public static void wrapLeading(Object original, Object nativeClick) {
        if (original == null) {
            Tag shell = pendingDefaultLeading.get();
            pendingDefaultLeading.clear();
            if (shell == null || shell.owner.destroyed || !PinnedPageToolbar.isDefaultBack(
                    nativeClick, shell.surface.get())) return;
            remember(TAGS, nativeClick, new Tag(shell.owner, ComposeTabRow.LEADING, 0, null));
            return;
        }
        Tag tag = find(TAGS, original);
        if (tag != null && ComposeTabRow.LEADING.equals(tag.id) && !tag.owner.destroyed) {
            remember(TAGS, nativeClick, tag);
        }
    }

    public static void trailing(Object renderer, Object action, int nextOrdinal) {
        Tag tag = find(SHELLS, renderer);
        if (tag != null && action != null && nextOrdinal > 0) {
            remember(TAGS, action, new Tag(tag.owner, tag.owner.sideId(action), nextOrdinal, null));
        }
    }

    public static void sharedMore(Object renderer, Object action) {
        sharedOverflow(renderer, action, null);
    }

    public static void sharedOverflow(Object renderer, Object action, Object openState) {
        Tag tag = find(SHELLS, renderer);
        if (tag != null) sideOverflow(tag.owner, action, openState, renderer, true);
    }

    private static void sideOverflow(Owner owner, Object action, Object openState, Object source, boolean shared) {
        Tag tag = new Tag(owner, ComposeTabRow.OVERFLOW, 0, openState);
        tag.menuSource = ToolbarMenuEntry.Source.capture(source, openState, shared);
        remember(TAGS, action, tag);
        owner.reconcileLater();
    }

    static ToolbarMenuEntry.Source openMenu(Activity activity, View parent) throws ReflectiveOperationException {
        Owner owner = OWNERS.get(activity);
        if (owner == null || owner.destroyed) return null;
        Entry entry = owner.entries.get(ComposeTabRow.OVERFLOW);
        if (entry == null || entry.view.get() != parent || !entry.mounted() || !entry.enabled) return null;
        Object state = entry.tag.openState.get();
        return state != null && Boolean.TRUE.equals(entry.api.stateValue.invoke(state)) ? entry.tag.menuSource : null;
    }

    private static void tag(Object fragment, String id, Object action) throws ReflectiveOperationException {
        Owner owner = owner(fragment);
        if (owner != null) remember(TAGS, action, new Tag(owner, id, 0, null));
    }

    private static void remember(List<TaggedAction> tags, Object action, Tag tag) {
        if (action == null || Looper.myLooper() != Looper.getMainLooper()) return;
        for (Iterator<TaggedAction> it = tags.iterator(); it.hasNext();) {
            TaggedAction item = it.next();
            Object candidate = item.action.get();
            if (candidate == null) it.remove();
            else if (candidate == action) {
                Tag prior = item.tag;
                if (prior.owner == tag.owner && prior.id.equals(tag.id)) {
                    tag.placement = prior.placement;
                    tag.entry = prior.entry;
                    tag.containerColor = prior.containerColor;
                }
                it.remove();
            }
        }
        tags.add(new TaggedAction(action, tag));
    }

    private static String nativeTabId(Object model) throws ReflectiveOperationException {
        return enumTabId(model.getClass().getField("a").get(model));
    }

    private static String enumTabId(Object value) {
        if (!(value instanceof Enum) || !"com.apple.android.music.common.B".equals(value.getClass().getName())) {
            throw new IllegalArgumentException("Unexpected native top tab");
        }
        return "tab:" + ((Enum<?>) value).name();
    }

    private static Owner owner(Object fragment) throws ReflectiveOperationException {
        Owner owner = owner(activity(fragment));
        if (owner != null) owner.fragment = new WeakReference<>(fragment);
        return owner;
    }

    private static Owner owner(Activity activity) {
        if (Looper.myLooper() != Looper.getMainLooper() || activity == null || !isTv(activity)) return null;
        Owner owner = OWNERS.get(activity);
        if (owner == null) {
            owner = new Owner(activity);
            OWNERS.put(activity, owner);
        }
        return owner;
    }

    private static Activity activity(Object fragment) throws ReflectiveOperationException {
        if (fragment == null) return null;
        Object activity = fragment.getClass().getMethod("getActivity").invoke(fragment);
        return activity instanceof Activity ? (Activity) activity : null;
    }

    /** Bottom of the named original top Compose host, or -1 if absent in this window. */
    public static int bottomInWindow(Activity activity) {
        Owner owner = OWNERS.get(activity);
        View host = owner == null ? null : owner.host.get();
        if (host == null) host = topHost(activity);
        if (!usableTopHost(host)) return -1;
        int[] location = new int[2];
        host.getLocationInWindow(location);
        return location[1] + host.getHeight();
    }

    private static View topHost(Activity activity) {
        int id = activity.getResources().getIdentifier("top_nav_tabs", "id", activity.getPackageName());
        return id == 0 ? null : activity.findViewById(id);
    }

    private static boolean usableTopHost(View host) {
        return host != null && host.isAttachedToWindow() && host.isShown() && host.getHeight() > 0;
    }

    private static boolean isTv(Activity activity) {
        return (activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_TYPE_MASK)
                == Configuration.UI_MODE_TYPE_TELEVISION;
    }

    /**
     * The native modifier is extended before the original clickable modifier. All non-tagged
     * buttons and all non-TV routes return the original modifier untouched. Original action and
     * enabled/selected flags are not replaced. The composed lifecycle retains the requester;
     * actual T0.H focus events confirm requests, and RememberObserver releases the binding.
     */
    public static Object decorate(Object modifier, Object originalAction, Object composer, boolean enabled) {
        if (Looper.myLooper() != Looper.getMainLooper()) return modifier;
        Tag tag = find(TAGS, originalAction);
        if (tag == null || tag.owner.destroyed) return modifier;
        NativeApi api;
        try {
            api = api(composer);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Pinned Compose API unavailable", error);
            return modifier;
        }
        boolean opened = false;
        try {
            api.start.invoke(composer, REMEMBER_GROUP);
            opened = true;
            Object remembered = api.remembered.invoke(composer);
            Entry entry = null;
            if (api.observerType.isInstance(remembered) && Proxy.isProxyClass(remembered.getClass())) {
                InvocationHandler handler = Proxy.getInvocationHandler(remembered);
                if (handler instanceof Entry) entry = (Entry) handler;
            }
            Object nativeView = api.consume.invoke(composer, api.localView);
            if (entry == null || entry.tag.owner != tag.owner || !entry.tag.id.equals(tag.id)) {
                entry = new Entry(tag, api, originalAction, enabled);
                api.remember.invoke(composer, entry.observer);
            } else {
                entry.tag = tag;
                entry.action = originalAction;
                entry.enabled = enabled;
                tag.owner.reconcileLater();
            }
            tag.entry = new WeakReference<>(entry);
            if (nativeView instanceof View) entry.view = new WeakReference<>((View) nativeView);
            Object withRequester = api.requesterModifier.invoke(null, modifier, entry.requester);
            Object nativeFocus = api.eventModifier.invoke(null, withRequester, entry.event);
            try {
                return entry.installDrawing(nativeFocus, composer);
            } catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native button focus drawing unavailable", error);
                return nativeFocus;
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            tag.owner.fail();
            Log.w(LOG, "Top Compose modifier attachment failed", error);
            return modifier;
        } finally {
            if (opened) {
                try { api.end.invoke(composer); }
                catch (ReflectiveOperationException | RuntimeException error) {
                    // A group must never go unclosed: native composition cannot safely continue.
                    throw new IllegalStateException("Unable to close native Compose remember group", error);
                }
            }
        }
    }

    public static Object decorateSide(Object modifier, Object action, Object composer) {
        if (Looper.myLooper() == Looper.getMainLooper() && find(TAGS, action) == null) {
            return SettingsListOwner.decorateToolbar(modifier, action, composer);
        }
        Tag tag = find(TAGS, action);
        if (tag != null && tag.placement != null) {
            try { modifier = tag.placement.measureButton(modifier); }
            catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native side-action measurement unavailable", error);
            }
        }
        return decorate(modifier, action, composer, true);
    }

    /** Offset the original Box enclosing the blur renderer, the shape, the icon and the clickable. */
    public static Object placeSide(Object modifier, Object action, Object composer) {
        if (Looper.myLooper() != Looper.getMainLooper() || action == null) return modifier;
        Tag tag = find(TAGS, action);
        PendingOverflow pending = tag == null ? PendingOverflow.forAction(action) : null;
        if (tag == null && pending == null) return modifier;
        try {
            NativeApi api = api(composer);
            Object view = api.consume.invoke(composer, api.localView);
            if (!(view instanceof View)) return modifier;
            if (tag == null) {
                Object state = pending.state.get();
                Object list = pending.items.get();
                boolean nativeDefault = pending.defaultMenu;
                Object context = api.consume.invoke(composer, api.localActivity);
                if (!(context instanceof Activity) || state == null || (list == null && !nativeDefault)) return modifier;
                Activity current = (Activity) context;
                if (!PinnedPageToolbar.isSearchSurface(current, (View) view)
                        && !(nativeDefault && PinnedPageToolbar.isDefaultMenuSurface(current, (View) view))) return modifier;
                Owner owner = owner((Activity) context);
                if (owner == null) return modifier;
                sideOverflow(owner, action, state, list, false);
                pendingOverflows.remove(pending);
                tag = find(TAGS, action);
                if (tag != null && nativeDefault) tag.menuSource = ToolbarMenuEntry.Source.captureDefault(action, state);
            }
            if (tag == null || tag.owner.destroyed || !tag.id.startsWith("side:")) return modifier;
            if (tag.placement == null || !tag.placement.ownsSurface((View) view)) {
                Entry prior = tag.owner.entries.get(tag.id);
                PinnedTopPlacement existing = prior == null ? null : prior.tag.placement;
                if (existing != null && existing.ownsSurface((View) view)) tag.placement = existing;
            }
            if (tag.placement == null || !tag.placement.ownsSurface((View) view)) {
                tag.placement = new PinnedTopPlacement(drawing(composer), composer.getClass().getClassLoader(),
                        (View) view, tag.owner::hasSharedDock, tag.owner::reconcileLater);
            }
            return tag.placement.modifier(modifier);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native side-action placement unavailable", error);
            return modifier;
        }
    }

    /** Called inside the original centered native row before its children are composed. */
    public static Object drawRow(Object modifier, Object fragment, Object nativeModel, Object composer) {
        try {
            Owner owner = owner(fragment);
            if (owner == null) return modifier;
            NativeApi nativeControls = api(composer);
            Object surface = nativeControls.consume.invoke(composer, nativeControls.localView);
            View host = PinnedPageToolbar.topRowHost(fragment, surface);
            if (host == null) return modifier;
            owner.model = new WeakReference<>(nativeModel);
            owner.observeTopHost(host);
            PinnedTopDraw.Api drawApi = drawing(composer);
            if (owner.rowDraw == null) owner.rowDraw = new PinnedTopDraw(drawApi, true);
            if (owner.onRowPositioned == null) owner.onRowPositioned = drawApi.callback(placed -> {
                if (owner.host.get() == host) {
                    owner.rowCoordinates = new WeakReference<>(placed);
                    owner.placementDirty = true;
                }
            });
            owner.reconcileLater();
            return drawApi.positionModifier(owner.rowDraw.modifier(modifier), owner.onRowPositioned);
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native tab bubble unavailable", error);
            return modifier;
        }
    }

    /** g1 supplies the native sRGB container fill separately from the selected text/icon state. */
    public static long tabContainerColor(long original, Object action) {
        Tag tag = find(TAGS, action);
        if (tag == null || tag.owner.destroyed || tag.owner.failed || tag.owner.rowDraw == null
                || !ComposeTabRow.isTab(tag.id)) return original;
        int color = (int) (original >>> 32);
        if (!Objects.equals(tag.containerColor, color)) {
            tag.containerColor = color;
            Entry current = tag.entry.get();
            if (current != null) current.tag.containerColor = color;
            tag.owner.reconcileLater();
        }
        return 0L;
    }

    /** l5 supplies the native text surface after the minimum hit-target layout and before clickable. */
    public static Object tabSurface(Object modifier, Object action, Object composer) {
        Tag tag = find(TAGS, action);
        if (tag == null || !ComposeTabRow.isTab(tag.id) || tag.owner.destroyed) return modifier;
        Entry entry = tag.entry.get();
        if (entry == null) return modifier;
        try {
            return entry.measure(modifier, drawing(composer));
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native tab surface measurement unavailable", error);
            return modifier;
        }
    }

    /** Applies the selection accent in the original text/icon renderer's selected branch. */
    public static long selectedColor(long original, Object composer) {
        try {
            NativeApi api = api(composer);
            Object activity = api.consume.invoke(composer, api.localActivity);
            if (activity instanceof Activity && isTv((Activity) activity)) {
                // Compose Color stores an unsigned 32-bit sRGB ARGB value in the high word.
                return 0xff65b2ff00000000L;
            }
        } catch (ReflectiveOperationException | RuntimeException error) {
            Log.w(LOG, "Native selected tab accent unavailable", error);
        }
        return original;
    }

    private static PinnedTopDraw.Api drawing(Object composer) throws ReflectiveOperationException {
        if (drawingApi == null) {
            drawingApi = new PinnedTopDraw.Api(composer.getClass().getClassLoader(), api(composer).unit);
        }
        return drawingApi;
    }

    static NativeApi api(Object composer) throws ReflectiveOperationException {
        if (nativeApi == null) nativeApi = new NativeApi(composer.getClass().getClassLoader());
        return nativeApi;
    }

    static final class NativeApi {
        final Class<?> observerType, eventType, requesterType;
        final Method start, remembered, remember, end, requesterModifier, eventModifier, actionInvoke;
        final Method consume, coordinatesAttached, stateValue;
        final Object localActivity, localView;
        final Object unit, active, captured;
        NativeApi(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> modifier = Class.forName("O0.i", false, loader);
            Class<?> composer = Class.forName("z0.m", false, loader);
            Class<?> action = Class.forName("pi.a", false, loader);
            observerType = Class.forName("z0.Z0", false, loader);
            eventType = Class.forName("pi.l", false, loader);
            requesterType = Class.forName("T0.A", false, loader);
            Class<?> state = Class.forName("T0.H", false, loader);
            active = state.getField("Active").get(null);
            captured = state.getField("Captured").get(null);
            unit = Class.forName("kotlin.Unit", false, loader).getField("a").get(null);
            start = composer.getMethod("P", int.class);
            remembered = composer.getMethod("C");
            remember = composer.getMethod("v", Object.class);
            end = composer.getMethod("J");
            requesterModifier = Class.forName("T0.D", false, loader).getMethod("a", modifier, requesterType);
            eventModifier = Class.forName("T0.e", false, loader).getMethod("a", modifier, eventType);
            actionInvoke = action.getMethod("invoke");
            consume = composer.getMethod("A", Class.forName("z0.z", false, loader));
            localActivity = Class.forName("f.h", false, loader).getField("a").get(null);
            localView = Class.forName("androidx.compose.ui.platform.AndroidCompositionLocals_androidKt", false, loader)
                    .getField("f").get(null);
            coordinatesAttached = Class.forName("m1.A", false, loader).getMethod("b");
            stateValue = Class.forName("z0.A1", false, loader).getMethod("getValue");
        }
    }

    private static Tag find(List<TaggedAction> tags, Object action) {
        if (action == null || Looper.myLooper() != Looper.getMainLooper()) return null;
        Tag result = null;
        for (Iterator<TaggedAction> it = tags.iterator(); it.hasNext();) {
            TaggedAction item = it.next();
            Object candidate = item.action.get();
            if (candidate == null) it.remove();
            else if (candidate == action) result = item.tag;
        }
        return result;
    }

    private static final class PendingOverflow {
        final WeakReference<Object> action, state, items;
        final boolean defaultMenu;

        PendingOverflow(Object action, Object state, Object items) {
            this.action = new WeakReference<>(action);
            this.state = new WeakReference<>(state);
            this.items = new WeakReference<>(items);
            defaultMenu = items == null;
        }

        static PendingOverflow forAction(Object action) {
            for (Iterator<PendingOverflow> it = pendingOverflows.iterator(); it.hasNext();) {
                PendingOverflow item = it.next();
                Object candidate = item.action.get();
                if (candidate == action) return item;
                if (candidate == null) it.remove();
            }
            return null;
        }
    }

    private static final class TaggedAction {
        final WeakReference<Object> action;
        final Tag tag;
        TaggedAction(Object action, Tag tag) {
            this.action = new WeakReference<>(action);
            this.tag = tag;
        }
    }

    private static final class Tag {
        final Owner owner;
        final String id;
        final int ordinal;
        final WeakReference<Object> openState;
        PinnedTopPlacement placement;
        WeakReference<Entry> entry = new WeakReference<>(null);
        Integer containerColor;
        WeakReference<View> surface = new WeakReference<>(null);
        ToolbarMenuEntry.Source menuSource;
        Tag(Owner owner, String id, int ordinal, Object openState) {
            this.owner = owner;
            this.id = id;
            this.ordinal = ordinal;
            this.openState = new WeakReference<>(openState);
        }
    }

    static Object objectMethod(Object proxy, Method method, Object[] args) {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return "PinnedNativeComposeTop@" + Integer.toHexString(System.identityHashCode(proxy));
            default: throw new IllegalArgumentException(method.getName());
        }
    }

    private static final class Entry implements InvocationHandler {
        Tag tag;
        final NativeApi api;
        final Object requester, observer, event;
        Object action;
        boolean enabled, focused, attached;
        NativeComposeControl control;
        WeakReference<Object> coordinates = new WeakReference<>(null);
        WeakReference<View> view = new WeakReference<>(null);
        Object layoutCallback;
        PinnedTopDraw draw;

        Entry(Tag tag, NativeApi api, Object action, boolean enabled) throws ReflectiveOperationException {
            this.tag = tag; this.api = api; this.action = action; this.enabled = enabled;
            requester = api.requesterType.getConstructor().newInstance();
            observer = Proxy.newProxyInstance(api.observerType.getClassLoader(), new Class<?>[]{api.observerType}, this);
            event = Proxy.newProxyInstance(api.eventType.getClassLoader(), new Class<?>[]{api.eventType},
                    (proxy, method, args) -> {
                        if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
                        if (!"invoke".equals(method.getName()) || args == null || args.length != 1) {
                            throw new IllegalStateException("Unexpected native focus event method");
                        }
                        boolean next = args[0] == api.active || args[0] == api.captured;
                        focused = next;
                        publishFocus();
                        tag.owner.reconcileLater();
                        return api.unit;
                    });
        }

        Object installDrawing(Object modifier, Object composer) throws ReflectiveOperationException {
            PinnedTopDraw.Api drawing = drawing(composer);
            // Icon buttons already arrive after the native size and background. Text buttons
            // attach their measurement separately in l5, inside their larger interactive target.
            if (MENU.equals(tag.id) || "tab:SEARCH".equals(tag.id)) return measure(modifier, drawing);
            if (ComposeTabRow.isTab(tag.id)) {
                // Earlier pinned stages have no inner-surface hook or separated container color.
                return tag.containerColor == null ? measure(modifier, drawing) : modifier;
            }
            if (draw == null) draw = new PinnedTopDraw(drawing, false);
            return draw.modifier(modifier);
        }

        Object measure(Object modifier, PinnedTopDraw.Api drawing) throws ReflectiveOperationException {
            if (layoutCallback == null) {
                layoutCallback = drawing.callback(value -> {
                    coordinates = new WeakReference<>(value);
                    tag.owner.reconcileLater();
                });
            }
            return drawing.positionModifier(modifier, layoutCallback);
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) {
            if (method.getDeclaringClass() == Object.class) return objectMethod(proxy, method, args);
            switch (method.getName()) {
                case REMEMBERED:
                    attached = true;
                    tag.owner.add(this);
                    break;
                case ABANDONED:
                case FORGOTTEN:
                    attached = false;
                    tag.owner.remove(this);
                    if (draw != null) draw.dispose();
                    break;
                default: throw new IllegalStateException("Unknown RememberObserver method");
            }
            return null;
        }

        boolean originalAction() {
            if (!visible() || !enabled || !nativeFocused()) return false;
            try {
                api.actionInvoke.invoke(action);
                tag.owner.syncOverflow();
                return true;
            } catch (ReflectiveOperationException | RuntimeException error) {
                tag.owner.fail();
                Log.w(LOG, "Native top action failed", error);
                return false;
            }
        }

        boolean visible() {
            return mounted() && (tag.placement == null || tag.placement.ready());
        }

        boolean mounted() {
            View surface = view.get();
            return attached && surface != null && surface.isAttachedToWindow() && surface.isShown();
        }

        boolean nativeFocused() {
            View surface = view.get();
            return focused && visible() && surface.hasFocus();
        }

        void publishFocus() {
            boolean current = nativeFocused();
            if (control != null && control.focused() != current) control.onFocusChanged(current);
        }

        void closeControl() {
            if (control != null) {
                control.close();
                control = null;
            }
        }
    }

    private static final class Owner {
        final WeakReference<Activity> activity;
        WeakReference<Object> fragment = new WeakReference<>(null);
        WeakReference<Object> model = new WeakReference<>(null);
        private WeakReference<View> host = new WeakReference<>(null);
        private final View.OnLayoutChangeListener layout = (view, left, top, right, bottom, oldLeft,
                oldTop, oldRight, oldBottom) -> reconcileLater();
        private final android.view.ViewTreeObserver.OnWindowFocusChangeListener windowFocus = focused -> reconcileLater();
        private final android.view.ViewTreeObserver.OnTouchModeChangeListener touchMode = inTouchMode -> reconcileLater();
        private final ViewTreeObserver.OnGlobalFocusChangeListener nativeFocus = (before, after) -> reconcileLater();
        private final ViewTreeObserver.OnPreDrawListener preDraw = this::placeBeforeDraw;
        private boolean deferredLastDraw;
        private boolean placementDirty = true;
        private Object onRowPositioned;
        private WeakReference<Object> rowCoordinates = new WeakReference<>(null);
        private ViewTreeObserver observedTree;
        private final View.OnAttachStateChangeListener attachedHost = new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {
                if (host.get() == view) observeTree(view);
                reconcileLater();
            }
            @Override public void onViewDetachedFromWindow(View view) {
                if (host.get() == view) {
                    unobserveTree();
                    release();
                }
            }
        };

        void observeTopHost(View next) {
            View previous = host.get();
            if (previous == next) return;
            unobserveTopHost();
            host = new WeakReference<>(next);
            if (next != null) {
                next.addOnLayoutChangeListener(layout);
                next.addOnAttachStateChangeListener(attachedHost);
                if (next.isAttachedToWindow()) observeTree(next);
            }
        }

        private void observeTree(View view) {
            unobserveTree();
            observedTree = view.getViewTreeObserver();
            observedTree.addOnWindowFocusChangeListener(windowFocus);
            observedTree.addOnTouchModeChangeListener(touchMode);
            observedTree.addOnGlobalFocusChangeListener(nativeFocus);
            observedTree.addOnPreDrawListener(preDraw);
        }

        private void unobserveTree() {
            if (observedTree != null && observedTree.isAlive()) {
                observedTree.removeOnWindowFocusChangeListener(windowFocus);
                observedTree.removeOnTouchModeChangeListener(touchMode);
                observedTree.removeOnGlobalFocusChangeListener(nativeFocus);
                observedTree.removeOnPreDrawListener(preDraw);
            }
            observedTree = null;
            deferredLastDraw = false;
        }

        void unobserveTopHost() {
            unobserveTree();
            rowCoordinates.clear();
            onRowPositioned = null;
            View previous = host.get();
            if (previous == null) return;
            previous.removeOnLayoutChangeListener(layout);
            previous.removeOnAttachStateChangeListener(attachedHost);
            host.clear();
        }

        Object coordinates() throws ReflectiveOperationException {
            Object nativeModel = model.get();
            return nativeModel == null ? null
                    : nativeModel.getClass().getMethod("getTopNavTabsCoordinates").invoke(nativeModel);
        }

        boolean hasSharedDock(View source) {
            Activity window = activity.get();
            if (destroyed || window == null) return false;
            View current = host.get();
            if (current != null && current.isShown() && current.isAttachedToWindow()
                    && current.getWindowToken() == source.getWindowToken()) return true;
            try {
                // Content and top tabs can compose in either order. Read their actual shared fragment binding.
                return PinnedPageToolbar.expectedTopHost(window, source) != null;
            } catch (ReflectiveOperationException | RuntimeException error) {
                return false;
            }
        }

        final Handler handler = new Handler(Looper.getMainLooper());
        final Map<String, Entry> entries = new HashMap<>();
        final Map<String, WeakReference<Object>> sideActions = new LinkedHashMap<>();
        long nextSideAction;
        List<String> centerOrder = Collections.emptyList();
        List<String> boundOrder = Collections.emptyList();
        Set<String> boundEnabled = Collections.emptySet();
        String selectedTab, boundSelected;
        RegisteredComponentAdapter adapter;
        FocusController focusController;
        WindowRouteCoordinator regions;
        PinnedTopDraw rowDraw;
        WindowRouteCoordinator.Handle handle;
        boolean pending, failed, destroyed;

        Owner(Activity activity) { this.activity = new WeakReference<>(activity); }

        String sideId(Object action) {
            for (Iterator<Map.Entry<String, WeakReference<Object>>> it = sideActions.entrySet().iterator(); it.hasNext();) {
                Map.Entry<String, WeakReference<Object>> known = it.next();
                Object callback = known.getValue().get();
                if (callback == action) return known.getKey();
                if (callback == null) it.remove();
            }
            String id = "side:action:" + nextSideAction++;
            sideActions.put(id, new WeakReference<>(action));
            return id;
        }

        void add(Entry entry) {
            Entry old = entries.put(entry.tag.id, entry);
            if (old != null && old != entry) old.closeControl();
            reconcileLater();
        }

        void remove(Entry entry) {
            if (entries.remove(entry.tag.id, entry)) entry.closeControl();
            reconcileLater();
        }

        void fail() { failed = true; reconcileLater(); }

        void reconcileLater() {
            placementDirty = true;
            if (!destroyed && !pending) {
                pending = true;
                handler.post(() -> { pending = false; reconcile(); });
            }
        }

        void reconcile() {
            Activity window = activity.get();
            if (destroyed || failed || window == null || centerOrder.isEmpty() || selectedTab == null
                    || !entries.keySet().containsAll(centerOrder)) {
                release();
                return;
            }
            View decor = window.getWindow().getDecorView();
            View currentTop = host.get();
            if (!decor.isAttachedToWindow() || !usableTopHost(currentTop)) {
                release();
                return;
            }
            List<String> trailingIds = visibleTrailing();
            List<String> left = ComposeTabRow.leadingActions(hasVisibleEntry(ComposeTabRow.LIBRARY_REFRESH),
                    hasVisibleEntry(ComposeTabRow.LEADING));
            boolean overflow = hasVisibleEntry(ComposeTabRow.OVERFLOW);
            List<String> order = ComposeTabRow.order(left, centerOrder, trailingIds, overflow);
            reconcileControls(window, decor, order);
        }

        private List<String> visibleTrailing() {
            List<Entry> trailing = new ArrayList<>();
            for (Entry entry : entries.values()) {
                String id = entry.tag.id;
                if (entry.mounted() && id.startsWith("side:")
                        && !ComposeTabRow.LEADING.equals(id) && !ComposeTabRow.LIBRARY_REFRESH.equals(id)
                        && !ComposeTabRow.OVERFLOW.equals(id)) {
                    trailing.add(entry);
                }
            }
            trailing.sort(Comparator.comparingInt((Entry entry) -> entry.tag.ordinal)
                    .thenComparing(entry -> entry.tag.id));
            List<String> trailingIds = new ArrayList<>();
            for (Entry entry : trailing) trailingIds.add(entry.tag.id);
            return trailingIds;
        }

        private void reconcileControls(Activity window, View decor, List<String> order) {
            Entry focused = null;
            Set<String> enabled = new HashSet<>();
            for (String id : order) {
                Entry entry = entries.get(id);
                entry.publishFocus();
                if (entry.visible() && entry.enabled) {
                    enabled.add(id);
                    if (entry.nativeFocused()) {
                        if (focused != null) return;
                        focused = entry;
                    }
                }
            }
            if (!enabled.contains(selectedTab)) {
                release();
                return;
            }
            draw(decor, focused);
            try {
                BoundNavigationSession session = AndroidWindowNavigation.forActivity(window).session();
                if (regions != null && regions != session.regions()) release();
                if (adapter == null) initialize(session);
                update(order, enabled);
                regions.focused(handle, focused == null ? null : ComposeTabRow.key(focused.tag.id));
                syncOverflow();
                regions.reconcile();
            } catch (RuntimeException error) {
                failed = true;
                release();
                Log.w(LOG, "Native row binding failed", error);
            }
        }

        private void draw(View decor, Entry focused) {
            boolean active = decor.hasWindowFocus() && !decor.isInTouchMode();
            if (focused == null && active && focusController != null && focusController.hasPendingFocus()) {
                NavigationGraph.Key next = focusController.logicalFocus();
                if (next != null && GROUP.equals(next.group)) return;
            }
            for (Entry entry : entries.values()) {
                if (entry.draw != null) entry.draw.target(null, entry == focused, active);
            }
            if (rowDraw == null) return;
            Entry target = focused == null ? entries.get(selectedTab) : focused;
            if (target == null || !ComposeTabRow.isTab(target.tag.id) && !MENU.equals(target.tag.id)) {
                rowDraw.target(null, false, false);
                return;
            }
            Entry colorSource = MENU.equals(target.tag.id) ? entries.get(selectedTab) : target;
            if (colorSource != null && colorSource.tag.containerColor != null) {
                rowDraw.palette(colorSource.tag.containerColor);
            }
            try {
                RectF bounds = drawingApi.bounds(coordinates(), target.coordinates.get());
                rowDraw.target(bounds, focused != null, active);
            } catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native tab bounds unavailable", error);
            }
        }

        private boolean hasVisibleEntry(String id) {
            Entry entry = entries.get(id);
            return entry != null && entry.mounted();
        }

        private boolean placeBeforeDraw() {
            Activity window = activity.get();
            if (!placementDirty || destroyed || window == null || !usableTopHost(host.get())) return true;
            placementDirty = false;
            List<String> left = ComposeTabRow.leadingActions(hasVisibleEntry(ComposeTabRow.LIBRARY_REFRESH),
                    hasVisibleEntry(ComposeTabRow.LEADING));
            List<String> right = visibleTrailing();
            if (hasVisibleEntry(ComposeTabRow.OVERFLOW)) right.add(ComposeTabRow.OVERFLOW);
            List<String> ids = new ArrayList<>(left);
            ids.addAll(right);
            if (ids.isEmpty()) return true;
            View decor = window.getWindow().getDecorView();
            try {
                boolean moved = placeMeasured(decor, left, right, ids);
                if (moved && !deferredLastDraw) {
                    deferredLastDraw = true;
                    placementDirty = true;
                    decor.requestLayout();
                    return false;
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native side-action layout unavailable", error);
            }
            deferredLastDraw = false;
            return true;
        }

        private boolean placeMeasured(View decor, List<String> left, List<String> right, List<String> ids)
                throws ReflectiveOperationException {
            RectF row = PinnedTopPlacement.screenBounds(rowCoordinates.get());
            if (row == null) return false;
            Map<String, RectF> nativeBounds = new LinkedHashMap<>();
            Map<String, RectF> viewports = new LinkedHashMap<>();
            Map<String, Double> widths = new LinkedHashMap<>();
            for (String id : ids) {
                PinnedTopPlacement placement = entries.get(id).tag.placement;
                if (placement == null) continue;
                RectF bounds = placement.measuredButton();
                RectF viewport = placement.measuredViewport();
                if (bounds == null || viewport == null) continue;
                widths.put(id, (double) bounds.width());
                nativeBounds.put(id, bounds);
                viewports.put(id, viewport);
            }
            int[] location = new int[2];
            decor.getLocationOnScreen(location);
            double gap = PinnedTopPlacement.GAP_DP * decor.getResources().getDisplayMetrics().density;
            if (row.left < location[0] || row.right > location[0] + decor.getWidth()) return false;
            // Obtain the requested slot even if it exceeds a clipping parent, to distinguish a
            // measured impossible placement from a merely absent coordinate or neighbor.
            Map<String, Double> centers = ComposeTabRow.mountedSideCenters(-Float.MAX_VALUE, Float.MAX_VALUE,
                    row.left, row.right, gap, widths, left, right);
            boolean moved = false;
            for (String id : centers.keySet()) {
                RectF original = nativeBounds.get(id);
                float x = centers.get(id).floatValue() - original.width() / 2;
                float y = row.centerY() - original.height() / 2;
                RectF target = new RectF(x, y, x + original.width(), y + original.height());
                RectF viewport = viewports.get(id);
                PinnedTopPlacement slot = entries.get(id).tag.placement;
                if (!viewport.contains(target) || target.left < location[0] || target.right > location[0] + decor.getWidth()) {
                    moved |= slot.outsideViewport(target, viewport);
                    continue;
                }
                moved |= slot.move(Math.round(target.left - original.left),
                        Math.round(target.top - original.top));
            }
            return moved;
        }

        private void initialize(BoundNavigationSession session) {
            regions = session.regions();
            focusController = session.focus();
            adapter = new RegisteredComponentAdapter(session.focus(), new PositionController());
            adapter.registerContainer(GROUP, new RegisteredComponentAdapter.Container() {
                @Override public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
                    ready.accept(false);
                }
                @Override public void cancel(FocusController.Request request) {}
                @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                        Consumer<RegisteredComponentAdapter.Plan> ready) {
                    ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
                }
                @Override public int offset() { return 0; }
            });
        }

        private void update(List<String> order, Set<String> enabled) {
            if (handle != null && !regions.isRegistered(handle)) handle = null;
            boolean changed = !order.equals(boundOrder) || !enabled.equals(boundEnabled)
                    || !selectedTab.equals(boundSelected);
            if (handle == null || changed) {
                for (Entry entry : entries.values()) {
                    if (!order.contains(entry.tag.id)) entry.closeControl();
                }
                Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
                for (int index = 0; index < order.size(); index++) {
                    slots.put(ComposeTabRow.key(order.get(index)), new RegisteredComponentAdapter.Slot(GROUP, index));
                }
                adapter.setModel(slots);
            }
            for (String id : order) {
                Entry entry = entries.get(id);
                if (entry.control == null) {
                    entry.control = new NativeComposeControl(adapter, ComposeTabRow.key(id), ROUTE, SCOPE,
                            () -> entry.visible() && entry.enabled, entry::originalAction,
                            new PinnedComposeRequester(entry.requester));
                    entry.publishFocus();
                }
            }
            if (handle == null || changed) {
                NavigationGraph graph = new ComposeTabRow(order, enabled, selectedTab).graph();
                NavigationGraph.Key active = ComposeTabRow.key(selectedTab);
                if (handle == null) handle = regions.registerTop(graph, adapter, active);
                else if (!regions.updateTop(handle, graph, active)) {
                    throw new IllegalStateException("Native top handle no longer registered");
                }
                boundOrder = new ArrayList<>(order);
                boundEnabled = new HashSet<>(enabled);
                boundSelected = selectedTab;
            }
        }

        void syncOverflow() {
            if (handle == null) return;
            Entry overflow = entries.get(ComposeTabRow.OVERFLOW);
            Object state = overflow == null || !overflow.mounted() ? null : overflow.tag.openState.get();
            try {
                regions.setNativeInput(handle, state != null && Boolean.TRUE.equals(overflow.api.stateValue.invoke(state)));
            } catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native overflow state unavailable", error);
            }
        }

        void destroy() {
            destroyed = true;
            unobserveTopHost();
            release();
            entries.clear();
            if (rowDraw != null) rowDraw.dispose();
        }

        void release() {
            if (handle != null) regions.remove(handle);
            handle = null;
            adapter = null;
            regions = null;
            focusController = null;
            boundOrder = Collections.emptyList();
            boundEnabled = Collections.emptySet();
            boundSelected = null;
            for (Entry entry : entries.values()) {
                entry.closeControl();
                if (entry.draw != null) entry.draw.target(null, false, false);
            }
            if (rowDraw != null) rowDraw.target(null, false, false);
        }
    }
}
