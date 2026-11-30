package tv.applemusic.navigation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.input.InputRouter;

/**
 * One activity route, one input owner, and three independently bound native regions.
 * Owners supply local immutable model graphs; composition adds only declared cross-zone
 * edges. No region is selected by View geometry, and stale lifecycle tokens are inert.
 */
public final class WindowRouteCoordinator {
    private static final String CONTENT_ZONE = "__window_content__";

    public static final class Exits {
        final Set<Key> shortUp, shortDown, nativeOkKeys;
        final Set<String> heldUp, heldDown;
        final Key activeTabDown;
        final Map<Key, Set<Direction>> nativeDirections;
        final Predicate<Key> beforeNativeOk;
        final boolean initialTopEntry;
        public Exits(Collection<Key> shortUp, Collection<String> heldUpGroups,
                Collection<Key> shortDown, Collection<String> heldDownGroups) {
            this(shortUp, heldUpGroups, shortDown, heldDownGroups, null);
        }
        public Exits(Collection<Key> shortUp, Collection<String> heldUpGroups,
                Collection<Key> shortDown, Collection<String> heldDownGroups, Key activeTabDown) {
            this(shortUp, heldUpGroups, shortDown, heldDownGroups, activeTabDown, Collections.emptySet());
        }
        /** Native combined-click actions keep the original short/long OK sequence.
         * Only explicitly identified, confirmed action keys may delegate it. */
        public Exits(Collection<Key> shortUp, Collection<String> heldUpGroups,
                Collection<Key> shortDown, Collection<String> heldDownGroups, Key activeTabDown,
                Collection<Key> nativeOkKeys) {
            this(shortUp, heldUpGroups, shortDown, heldDownGroups, activeTabDown, nativeOkKeys, Collections.emptyMap());
        }
        /** At explicitly declared unsupported boundaries, defer to the original direction handling. */
        public Exits(Collection<Key> shortUp, Collection<String> heldUpGroups,
                Collection<Key> shortDown, Collection<String> heldDownGroups, Key activeTabDown,
                Collection<Key> nativeOkKeys, Map<Key, ? extends Collection<Direction>> nativeDirections) {
            this(shortUp, heldUpGroups, shortDown, heldDownGroups, activeTabDown, nativeOkKeys,
                    nativeDirections, key -> true);
        }
        /** A partial region may require an exact remembered origin for Top Down. */
        public Exits(Collection<Key> shortUp, Collection<String> heldUpGroups,
                Collection<Key> shortDown, Collection<String> heldDownGroups, Key activeTabDown,
                Collection<Key> nativeOkKeys, Map<Key, ? extends Collection<Direction>> nativeDirections,
                boolean initialTopEntry) {
            this(shortUp, heldUpGroups, shortDown, heldDownGroups, activeTabDown, nativeOkKeys,
                    nativeDirections, key -> true, initialTopEntry);
        }
        /** A native OK owner may validate and capture the exact live binding before delegation. */
        public Exits(Collection<Key> shortUp, Collection<String> heldUpGroups,
                Collection<Key> shortDown, Collection<String> heldDownGroups, Key activeTabDown,
                Collection<Key> nativeOkKeys, Map<Key, ? extends Collection<Direction>> nativeDirections,
                Predicate<Key> beforeNativeOk) {
            this(shortUp, heldUpGroups, shortDown, heldDownGroups, activeTabDown, nativeOkKeys,
                    nativeDirections, beforeNativeOk, true);
        }
        private Exits(Collection<Key> shortUp, Collection<String> heldUpGroups,
                Collection<Key> shortDown, Collection<String> heldDownGroups, Key activeTabDown,
                Collection<Key> nativeOkKeys, Map<Key, ? extends Collection<Direction>> nativeDirections,
                Predicate<Key> beforeNativeOk, boolean initialTopEntry) {
            this.beforeNativeOk = Objects.requireNonNull(beforeNativeOk);
            this.initialTopEntry = initialTopEntry;
            this.shortUp = immutable(shortUp);
            this.shortDown = immutable(shortDown);
            this.heldUp = immutable(heldUpGroups);
            this.heldDown = immutable(heldDownGroups);
            this.activeTabDown = activeTabDown;
            this.nativeOkKeys = immutable(nativeOkKeys);
            Map<Key, Set<Direction>> directions = new LinkedHashMap<>();
            nativeDirections.forEach((key, value) -> directions.put(key, immutable(value)));
            this.nativeDirections = Collections.unmodifiableMap(directions);
        }
        public static Exits none() {
            return new Exits(Collections.emptySet(), Collections.emptySet(),
                    Collections.emptySet(), Collections.emptySet());
        }
        private static <T> Set<T> immutable(Collection<T> items) {
            return Collections.unmodifiableSet(new HashSet<>(Objects.requireNonNull(items)));
        }
        private void validate(NavigationGraph graph) {
            if (!graph.regionKeys().containsAll(shortUp) || !graph.regionKeys().containsAll(shortDown)
                    || !graph.regionKeys().containsAll(nativeOkKeys)
                    || !graph.regionKeys().containsAll(nativeDirections.keySet())
                    || !graph.regionGroups().containsAll(heldUp) || !graph.regionGroups().containsAll(heldDown)
                    || activeTabDown != null && graph.available(activeTabDown) == null) {
                throw new IllegalArgumentException("Cross-zone origin is not in the local model");
            }
        }
    }

    private enum Zone { TOP, CONTENT, BOTTOM, PANEL }

    public static final class Handle {
        private final Zone zone;
        private final RegisteredComponentAdapter adapter;
        private NavigationGraph graph;
        private Key entry;
        private Exits exits;
        private Handle origin;
        private NavigationHistory.Frame originFrame;
        private boolean explicitEntry;
        private InputRouter.Target panelMode;
        private Handle previousHandoff;
        private Handle(Zone zone, NavigationGraph graph, RegisteredComponentAdapter adapter,
                Key entry, Exits exits) {
            this.zone = zone;
            this.adapter = Objects.requireNonNull(adapter);
            replace(graph, entry, exits);
        }
        private void replace(NavigationGraph next, Key defaultEntry, Exits boundaries) {
            Objects.requireNonNull(next);
            Objects.requireNonNull(boundaries);
            boolean emptyBottom = zone == Zone.BOTTOM && defaultEntry == null;
            if (emptyBottom) {
                for (Key key : next.regionKeys()) {
                    if (next.available(key) != null) throw new IllegalArgumentException("Available bottom item without entry");
                }
            } else if (next.available(defaultEntry) == null) {
                throw new IllegalArgumentException("Region entry is not an available model item");
            }
            boundaries.validate(next);
            graph = next;
            entry = defaultEntry;
            exits = boundaries;
        }
    }

    private final BoundNavigationSession session;
    private final Composite adapter = new Composite();
    private final List<Handle> contents = new ArrayList<>();
    private Handle top, bottom, panel, handoff;
    private NavigationHistory.Frame panelReturn;
    private BoundNavigationSession.Scope scope;
    private NavigationGraph composed;
    private boolean refreshing;
    private boolean closed;

    WindowRouteCoordinator(BoundNavigationSession session) {
        this.session = Objects.requireNonNull(session);
    }

    public Handle registerTop(NavigationGraph graph, RegisteredComponentAdapter adapter, Key activeTab) {
        return register(Zone.TOP, graph, adapter, activeTab, Exits.none());
    }
    public Handle registerBottom(NavigationGraph graph, RegisteredComponentAdapter adapter, Key entry) {
        return register(Zone.BOTTOM, graph, adapter, entry, Exits.none());
    }
    public Handle registerContent(NavigationGraph graph, RegisteredComponentAdapter adapter,
            Key entry, Exits exits) {
        return register(Zone.CONTENT, graph, adapter, entry, exits);
    }

    /** Actual expanded player is a separate window region; underlying main
     * and bars remain registered but cannot participate in its navigation. */
    public boolean canRegisterPanel() {
        return !closed && panel == null && (handoff == null || handoff == bottom)
                && (!session.hasActiveScope() || session.isActive(scope));
    }

    public Handle registerPanel(NavigationGraph graph, RegisteredComponentAdapter adapter,
            Key entry, InputRouter.Target mode) {
        if (!canRegisterPanel())
            throw new IllegalStateException("Another native panel owns the window");
        Handle next = new Handle(Zone.PANEL, graph, adapter, entry, Exits.none());
        // Re-entering Song from a native Queue/Lyrics pane is still the same
        // expanded sheet lifetime. Preserve the earliest underlying origin.
        next.originFrame = panelReturn != null ? panelReturn : capture();
        panelReturn = null;
        next.previousHandoff = handoff;
        next.panelMode = mode;
        panel = next;
        if (handoff != null) {
            // Do not resume the suspended underlying graph (which may have
            // deferred native focus) while the actual sheet is already expanded.
            session.leave(scope);
            scope = null;
            clearHandoff();
        }
        refresh();
        return next;
    }

    public boolean updatePanel(Handle handle, NavigationGraph graph, Key entry) {
        return update(Zone.PANEL, handle, graph, entry, Exits.none());
    }

    private Handle register(Zone zone, NavigationGraph graph, RegisteredComponentAdapter localAdapter,
            Key entry, Exits exits) {
        if (closed) throw new IllegalStateException("Window closed");
        Handle handle = new Handle(zone, graph, localAdapter, entry, exits);
        validateComposition(zone, graph);
        Handle replaced = zone == Zone.TOP ? top : zone == Zone.BOTTOM ? bottom : null;
        boolean pendingPanelReturn = replaced != null && replaced == handoff && panelReturn != null;
        if (replaced == handoff && replaced != null) clearHandoff();
        if (zone == Zone.TOP) top = handle;
        else if (zone == Zone.BOTTOM) bottom = handle;
        else {
            handle.origin = content();
            handle.originFrame = capture();
            contents.add(handle);
            if (panel == null && handoff != null && !isVisibleRegion(handoff)) clearHandoff();
        }
        if (panel == null) refresh();
        if (pendingPanelReturn) restorePanelOrigin();
        return handle;
    }

    public boolean updateTop(Handle handle, NavigationGraph graph, Key activeTab) {
        return update(Zone.TOP, handle, graph, activeTab, Exits.none());
    }
    public boolean updateBottom(Handle handle, NavigationGraph graph, Key entry) {
        return update(Zone.BOTTOM, handle, graph, entry, Exits.none());
    }
    public boolean updateContent(Handle handle, NavigationGraph graph, Key entry, Exits exits) {
        return update(Zone.CONTENT, handle, graph, entry, exits);
    }

    private boolean update(Zone zone, Handle handle, NavigationGraph graph, Key entry, Exits exits) {
        if (!isRegistered(handle) || handle.zone != zone) return false;
        validateComposition(zone, graph);
        handle.replace(graph, entry, exits);
        if (isVisibleRegion(handle)) refresh();
        return true;
    }

    /** Reject duplicate model namespaces before publishing a new owner token or
     * releasing a native handoff. Hidden content can become visible on return. */
    private void validateComposition(Zone zone, NavigationGraph graph) {
        if (zone == Zone.PANEL) return;
        NavigationGraph upper = zone == Zone.TOP ? graph : top == null ? null : top.graph;
        NavigationGraph lower = zone == Zone.BOTTOM ? graph : bottom == null ? null : bottom.graph;
        if (zone == Zone.CONTENT) {
            validateCombination(upper, graph, lower);
        } else if (contents.isEmpty()) {
            validateCombination(upper, null, lower);
        } else {
            for (Handle main : contents) validateCombination(upper, main.graph, lower);
        }
    }

    private static void validateCombination(NavigationGraph upper, NavigationGraph main,
            NavigationGraph lower) {
        Set<String> groups = new HashSet<>();
        Set<String> zones = new HashSet<>();
        if (main != null) zones.add(CONTENT_ZONE);
        for (NavigationGraph part : new NavigationGraph[]{upper, main, lower}) {
            if (part == null) continue;
            for (String name : part.regionGroups()) {
                if (!groups.add(name)) throw new IllegalArgumentException("Duplicate region group: " + name);
            }
            for (String name : part.regionZoneNames()) {
                if (!zones.add(name)) throw new IllegalArgumentException("Duplicate region zone: " + name);
            }
        }
    }

    public boolean isRegistered(Handle handle) {
        return !closed && handle != null && (handle == top || handle == bottom || handle == panel || contents.contains(handle));
    }

    private Handle content() {
        return contents.isEmpty() ? null : contents.get(contents.size() - 1);
    }

    private boolean isVisibleRegion(Handle handle) {
        return isRegistered(handle) && (panel != null ? panel == handle
                : handle.zone != Zone.CONTENT || content() == handle);
    }

    public boolean ownsInput(Handle handle) {
        return isVisibleRegion(handle) && session.isInputOwned(scope)
                && handle.graph.available(session.focus().logicalFocus()) != null;
    }

    public enum ContentEntryState { ABSENT, READY, FOCUSED }

    /** Read-only inspection of the exact declared initial content entry and its current native binding. */
    public ContentEntryState inspectContentEntry(Handle handle, Key key, RegisteredComponentAdapter.Control control) {
        if (!isVisibleRegion(handle) || handle.zone != Zone.CONTENT || handoff != null
                || !handle.exits.initialTopEntry || !handle.entry.equals(key)
                || !handle.adapter.hasCurrentControl(key, control)) return ContentEntryState.ABSENT;
        FocusController focus = session.focus();
        boolean focused = ownsInput(handle) && !focus.hasPendingFocus()
                && key.equals(focus.confirmedFocus()) && key.equals(nativeKey());
        return focused ? ContentEntryState.FOCUSED : ContentEntryState.READY;
    }

    /** Read-only inspection for the private toolbar diagnostic build. */
    public static final class TopInputSnapshot {
        public enum Edge { NOT_APPLICABLE, STOP, TOP, OTHER_REGION }

        public final boolean topRegistered, topOwnsInput, pending, nativeConfirmed;
        public final Key logical, confirmed, shortTarget;
        public final int logicalTabIndex, confirmedTabIndex, targetTabIndex;
        public final Edge shortEdge;

        private TopInputSnapshot(boolean topRegistered, boolean topOwnsInput, boolean pending,
                boolean nativeConfirmed, Key logical, Key confirmed, Key shortTarget, int logicalTabIndex,
                int confirmedTabIndex, int targetTabIndex, Edge shortEdge) {
            this.topRegistered = topRegistered;
            this.topOwnsInput = topOwnsInput;
            this.pending = pending;
            this.nativeConfirmed = nativeConfirmed;
            this.logical = logical;
            this.confirmed = confirmed;
            this.shortTarget = shortTarget;
            this.logicalTabIndex = logicalTabIndex;
            this.confirmedTabIndex = confirmedTabIndex;
            this.targetTabIndex = targetTabIndex;
            this.shortEdge = shortEdge;
        }
    }

    public TopInputSnapshot inspectTopInput(InputRouter.Key key) {
        FocusController focus = session.focus();
        boolean owned = ownsInput(top);
        Key logical = topKey(focus.logicalFocus());
        Key confirmed = topKey(focus.confirmedFocus());
        boolean pending = focus.hasPendingFocus();
        boolean nativeConfirmed = !pending && confirmed != null && confirmed.equals(nativeKey());
        TopInputSnapshot.Edge edge = TopInputSnapshot.Edge.NOT_APPLICABLE;
        Key topTarget = null;
        if (owned && key.isDirection()) {
            Key target = focus.diagnosticShortTarget(Direction.valueOf(key.name()));
            topTarget = topKey(target);
            if (target == null || target.equals(logical)) edge = TopInputSnapshot.Edge.STOP;
            else edge = topTarget == null ? TopInputSnapshot.Edge.OTHER_REGION : TopInputSnapshot.Edge.TOP;
        }
        return new TopInputSnapshot(top != null, owned, pending, nativeConfirmed, logical, confirmed, topTarget,
                topTabIndex(logical), topTabIndex(confirmed), topTabIndex(topTarget), edge);
    }

    private Key topKey(Key key) {
        return top != null && top.graph.available(key) != null ? key : null;
    }

    private int topTabIndex(Key expected) {
        return expected == null ? -1 : top.graph.diagnosticTabIndex(expected);
    }

    /** A delayed native action cannot run under another route, panel, or modal suspension. */
    public boolean ownsNativeInput(Handle handle) {
        return isVisibleRegion(handle) && handoff == handle && session.ownsNativeInput(scope);
    }

    public void remove(Handle handle) {
        if (!isRegistered(handle)) return;
        if (handle == panel) {
            if (handoff == panel) clearHandoff();
            panelReturn = handle.originFrame;
            panel = null;
            Handle nativeBottom = handle.previousHandoff;
            if (nativeBottom != null && nativeBottom == bottom) {
                handoff = nativeBottom;
                if (session.isActive(scope)) session.setNativeInput(scope, true);
            }
            refresh();
            if (handoff == null) restorePanelOrigin();
            return;
        }
        if (panel != null && handle == panel.previousHandoff) panel.previousHandoff = null;
        boolean restoreOrigin = handle == content() && handle.explicitEntry
                && handle.origin != null && isRegistered(handle.origin)
                && handle.originFrame != null;
        boolean pendingPanelReturn = handoff == handle && panelReturn != null;
        if (handoff == handle) clearHandoff();
        if (handle == top) top = null;
        else if (handle == bottom) bottom = null;
        else contents.remove(handle);
        if (panel == null) refresh();
        if (pendingPanelReturn) restorePanelOrigin();
        // Only an explicitly entered detail can restore its exact still registered
        // origin. A replaced tab or destroyed owner may not revive an old route.
        if (restoreOrigin && content() == handle.origin && composed != null
                && handle.originFrame.matches(composed)
                && (!session.hasActiveScope() || session.isActive(scope)) && handoff == null) {
            scope = session.enter(composed, adapter, null, inputMode(), handle.originFrame);
        }
    }

    /** Exact registered native input event. An old owner cannot switch the route. */
    public void focused(Handle handle, Key key) {
        if (!isVisibleRegion(handle) || handle.graph.available(key) == null
                || !key.equals(handle.adapter.nativeFocusedKey())) return;
        reconcile();
    }

    /**
     * A newly shown route may explicitly request its declared entry, e.g. Play in a
     * detail header. Call only after the actual route becomes visible; registration
     * and recomposition alone never cause a navigation request.
     */
    public boolean requestEntry(Handle handle) {
        return requestEntry(handle, null);
    }

    public boolean requestEntry(Handle handle, NavigationHistory.Frame restore) {
        if (!isVisibleRegion(handle) || handle.zone != Zone.CONTENT && handle.zone != Zone.PANEL || refreshing
                || handoff != null || session.hasActiveScope() && !session.isActive(scope)) return false;
        handle.explicitEntry = true;
        List<Handle> regions = liveRegions();
        if (session.isActive(scope)) session.focus().invalidateNativeModel(adapter);
        NavigationGraph graph = compose(regions, panel == null ? content() : null, handle.entry);
        adapter.replace(regions);
        composed = graph;
        scope = session.enter(graph, adapter, null, inputMode(),
                restore != null && restore.matches(graph) ? restore : null);
        return true;
    }

    /** Called after real focus/layout/owner lifecycle events, not by polling. */
    public void reconcile() {
        if (closed || refreshing) return;
        Key nativeKey = nativeKey();
        if (session.isActive(scope)) {
            if (nativeKey != null) session.nativeFocus(scope, nativeKey);
            else if (!session.focus().hasPendingFocus() && handoff == null && session.isInputOwned(scope)) {
                session.leave(scope);
                scope = null;
            }
        } else if (nativeKey != null && handoff == null && !session.hasActiveScope()
                && session.canAcquireNativeFocus()) {
            refresh();
        }
    }

    /** A confirmed native sibling of this exact content owner supersedes its pending focus. */
    public void nativeSiblingFocused(Handle contentOwner) {
        if (refreshing || handoff != null || contentOwner == null || contentOwner.zone != Zone.CONTENT
                || !session.focus().hasPendingFocus() || !ownsInput(contentOwner)) return;
        for (Handle region : liveRegions()) {
            if (region.adapter.hasNativeFocus(region.graph)) return;
        }
        session.leave(scope);
        scope = null;
    }

    /** Exact owner may delegate to native IME/popup; stale owner cannot resume another. */
    public boolean setNativeInput(Handle handle, boolean nativeInput) {
        // A native collapse may arrive before the full-panel owner detaches.
        // Remember the actual lower-sheet state without giving it panel input.
        if (panel != null && handle != null && handle == bottom) {
            panel.previousHandoff = nativeInput ? bottom : null;
            return true;
        }
        if (!isVisibleRegion(handle) || session.hasActiveScope() && !session.isActive(scope)) return false;
        if (nativeInput) {
            if (handoff != null && handoff != handle) return false;
            handoff = handle;
            return !session.isActive(scope) || session.setNativeInput(scope, true);
        }
        if (handoff != handle) return false;
        clearHandoff();
        if (panelReturn != null) restorePanelOrigin();
        reconcile();
        return true;
    }

    private void restorePanelOrigin() {
        NavigationHistory.Frame frame = panelReturn;
        panelReturn = null;
        if (frame == null || composed == null || !frame.matches(composed)
                || session.hasActiveScope() && !session.isActive(scope)) return;
        scope = session.enter(composed, adapter, null, inputMode(), frame);
    }

    private void clearHandoff() {
        handoff = null;
        session.setNativeInput(scope, false);
    }

    public NavigationHistory.Frame capture() {
        return session.snapshot(scope, top == null ? null : top.entry.item);
    }

    /** Capture an opener only while its confirmed key uniquely owns native focus across mounted regions. */
    public NavigationHistory.Frame captureFocusedOrigin() {
        Key confirmed = session.focus().confirmedFocus();
        if (confirmed == null || handoff != null || !session.isActive(scope) || session.focus().hasPendingFocus())
            return null;
        boolean found = false;
        for (Handle handle : liveRegions()) {
            boolean inRegion = handle.graph.available(confirmed) != null;
            if ((found && inRegion) || !handle.adapter.matchesNativeFocus(inRegion ? confirmed : null))
                return null;
            if (inRegion) found = true;
        }
        return found ? capture() : null;
    }

    /** Restore only the actual originating route, never a replacement page. */
    public void restore(NavigationHistory.Frame frame) {
        if (frame == null || composed == null || !frame.matches(composed)
                || session.hasActiveScope() && !session.isActive(scope)) return;
        scope = session.enter(composed, adapter, null, inputMode(), frame);
        if (handoff != null) session.setNativeInput(scope, true);
    }

    void close() {
        if (closed) return;
        closed = true;
        session.leave(scope);
        scope = null;
        contents.clear();
        top = bottom = panel = handoff = null;
        panelReturn = null;
        adapter.routes.clear();
        composed = null;
    }

    private List<Handle> liveRegions() {
        List<Handle> regions = new ArrayList<>();
        if (panel != null) {
            regions.add(panel);
            return regions;
        }
        if (top != null) regions.add(top);
        Handle main = content();
        if (main != null) regions.add(main);
        if (bottom != null) regions.add(bottom);
        return regions;
    }

    private Key nativeKey() {
        Key found = null;
        for (Handle handle : liveRegions()) {
            Key nativeKey = handle.adapter.nativeFocusedKey();
            // A null key can also mean competing focus reports inside this region.
            if (nativeKey == null && !handle.adapter.matchesNativeFocus(null)) return null;
            if (handle.graph.available(nativeKey) == null) continue;
            if (found != null) return null; // transient double focus: never guess
            found = nativeKey;
        }
        return found;
    }

    private NavigationGraph compose(List<Handle> regions, Handle main, Key nativeKey) {
        Handle base = panel != null ? panel : main != null ? main : top != null ? top : bottom;
        NavigationGraph.Builder builder = new NavigationGraph.Builder(base.graph.route, base.graph.scope);
        for (Handle handle : regions) builder.includeRegion(handle.graph);
        if (main != null) {
            builder.rememberZone(CONTENT_ZONE, main.graph.regionGroups());
            Edge restore = Edge.returnTo(CONTENT_ZONE, main.entry.group);
            if (top != null) {
                Edge topRestore = main.exits.initialTopEntry ? restore : Edge.returnToRemembered(CONTENT_ZONE);
                for (Key key : top.graph.regionKeys()) {
                    Edge down = key.equals(top.entry) && main.exits.activeTabDown != null
                            ? Edge.to(main.exits.activeTabDown) : topRestore;
                    builder.connectItem(key, Direction.DOWN, down);
                }
                for (Key key : main.exits.shortUp) builder.connectItem(key, Direction.UP, Edge.to(top.entry));
                for (String group : main.exits.heldUp) builder.connectHeld(group, Direction.UP, Edge.to(top.entry));
            }
            if (bottom != null && bottom.entry != null) {
                for (Key key : bottom.graph.regionKeys()) builder.connectItem(key, Direction.UP, restore);
                for (Key key : main.exits.shortDown) builder.connectItem(key, Direction.DOWN, Edge.to(bottom.entry));
                for (String group : main.exits.heldDown) builder.connectHeld(group, Direction.DOWN, Edge.to(bottom.entry));
            }
        }
        Key entry = nativeKey == null ? base.entry : nativeKey;
        if (entry != null) builder.entryItem(entry);
        return builder.build();
    }

    private void refresh() {
        if (closed || refreshing) return;
        refreshing = true;
        try {
            List<Handle> regions = liveRegions();
            if (regions.isEmpty()) {
                session.leave(scope);
                scope = null;
                adapter.routes.clear();
                composed = null;
                return;
            }
            // Native work belonging to the old key→adapter mapping must be cancelled
            // before publishing a new mapping; late callbacks cannot enter a removed region.
            boolean active = session.isActive(scope);
            if (active) session.focus().invalidateNativeModel(adapter);
            Key nativeKey = nativeKey();
            NavigationGraph graph = compose(regions, panel == null ? content() : null, nativeKey);
            adapter.replace(regions);
            NavigationGraph old = composed;
            composed = graph;
            if (panel == null && panelReturn != null && !panelReturn.matches(graph)) panelReturn = null;
            if (!active) {
                if (nativeKey != null && handoff == null && !session.hasActiveScope()) {
                    scope = session.enterFocused(graph, adapter, inputMode(), nativeKey);
                }
            } else if (old != null && old.route.equals(graph.route) && old.scope.equals(graph.scope)) {
                session.update(scope, graph);
            } else if (nativeKey != null && handoff == null && session.canAcquireNativeFocus()) {
                scope = session.enterFocused(graph, adapter, inputMode(), nativeKey);
            } else {
                session.leave(scope);
                scope = null;
                if (handoff != null && !isVisibleRegion(handoff)) handoff = null;
            }
        } finally {
            refreshing = false;
        }
    }

    private InputRouter.Target inputMode() {
        NavigationInputTarget standard = new NavigationInputTarget(session.focus(), null);
        if (panel != null) return panel.panelMode == null ? standard : panel.panelMode;
        return new InputRouter.Target() {
            @Override public InputRouter.Policy policy(InputRouter.Key key) {
                Handle main = content();
                Key current = session.focus().logicalFocus();
                // Until a native region is implemented, only its explicit transition
                // boundary delegates to the original host. No fallback target search.
                if (current != null) {
                    boolean confirmedNativeTarget = !session.focus().hasPendingFocus()
                            && current.equals(session.focus().confirmedFocus())
                            && current.equals(adapter.nativeFocusedKey());
                    if (key == InputRouter.Key.OK && main != null
                            && main.exits.nativeOkKeys.contains(current)) {
                        return confirmedNativeTarget && main.exits.beforeNativeOk.test(current)
                                ? InputRouter.Policy.DELEGATE : InputRouter.Policy.CONSUME;
                    }
                    if (main != null && key.isDirection()) {
                        Direction direction = Direction.valueOf(key.name());
                        Set<Direction> nativeAtOrigin = main.exits.nativeDirections.get(current);
                        if (nativeAtOrigin != null && nativeAtOrigin.contains(direction)
                                && !session.focus().hasShortMove(direction) && !session.focus().reservesHold(direction)) {
                            return confirmedNativeTarget ? InputRouter.Policy.DELEGATE : InputRouter.Policy.CONSUME;
                        }
                    }
                    if (key == InputRouter.Key.UP && top == null && main != null
                            && main.exits.shortUp.contains(current)) {
                        return confirmedNativeTarget ? InputRouter.Policy.DELEGATE : InputRouter.Policy.CONSUME;
                    }
                    if (key == InputRouter.Key.DOWN && top != null && top.graph.available(current) != null
                            && (main == null || !main.exits.initialTopEntry
                                    && !session.focus().hasShortMove(Direction.DOWN))) {
                        return confirmedNativeTarget ? InputRouter.Policy.DELEGATE : InputRouter.Policy.CONSUME;
                    }
                    if (key == InputRouter.Key.UP && main == null && bottom != null
                            && bottom.graph.available(current) != null) {
                        return confirmedNativeTarget ? InputRouter.Policy.DELEGATE : InputRouter.Policy.CONSUME;
                    }
                }
                return standard.policy(key);
            }
            @Override public void onInput(InputRouter.Key key, InputRouter.Gesture gesture,
                    int repeatIndex, long heldMillis) {
                standard.onInput(key, gesture, repeatIndex, heldMillis);
            }
        };
    }

    private static final class Composite implements FocusController.Adapter {
        final Map<Key, RegisteredComponentAdapter> routes = new LinkedHashMap<>();

        void replace(List<Handle> regions) {
            routes.clear();
            for (Handle region : regions) {
                for (Key key : region.graph.regionKeys()) {
                    if (routes.putIfAbsent(key, region.adapter) != null) {
                        throw new IllegalArgumentException("Duplicate native region key " + key);
                    }
                }
            }
        }

        @Override public boolean owns(FocusController.Adapter candidate) {
            return this == candidate || routes.containsValue(candidate);
        }
        @Override public boolean ownsKey(FocusController.Adapter candidate, Key key) {
            return this == candidate || routes.get(key) == candidate;
        }
        private RegisteredComponentAdapter owner(FocusController.Request request) {
            return routes.get(request.target.key);
        }
        @Override public FocusController.FocusResult tryFocus(FocusController.Request request) {
            RegisteredComponentAdapter owner = owner(request);
            return owner == null ? FocusController.FocusResult.REJECTED : owner.tryFocus(request);
        }
        @Override public void materialize(FocusController.Request request, Consumer<Boolean> ready) {
            RegisteredComponentAdapter owner = owner(request);
            if (owner == null) ready.accept(false); else owner.materialize(request, ready);
        }
        @Override public void position(FocusController.Request request) {
            RegisteredComponentAdapter owner = owner(request);
            if (owner != null) owner.position(request);
        }
        @Override public void cancel(FocusController.Request request) {
            RegisteredComponentAdapter owner = owner(request);
            if (owner != null) owner.cancel(request);
        }
        @Override public boolean activate(NavigationGraph.Node node) {
            RegisteredComponentAdapter owner = routes.get(node.key);
            return owner != null && owner.activate(node);
        }
        @Override public void targetUnavailable(FocusController.Request request) {
            RegisteredComponentAdapter owner = owner(request);
            if (owner != null) owner.targetUnavailable(request);
        }
        @Override public Map<String, Integer> captureScrollOffsets() {
            Map<String, Integer> offsets = new LinkedHashMap<>();
            for (RegisteredComponentAdapter owner : new HashSet<>(routes.values())) {
                for (Map.Entry<String, Integer> value : owner.captureScrollOffsets().entrySet()) {
                    if (offsets.putIfAbsent(value.getKey(), value.getValue()) != null) {
                        throw new IllegalStateException("Duplicate native container ID " + value.getKey());
                    }
                }
            }
            return offsets;
        }
        @Override public Key nativeFocusedKey() {
            Key found = null;
            for (RegisteredComponentAdapter owner : new HashSet<>(routes.values())) {
                Key key = owner.nativeFocusedKey();
                if (key == null && !owner.matchesNativeFocus(null)) return null;
                if (key == null || routes.get(key) != owner) continue;
                if (found != null) return null;
                found = key;
            }
            return found;
        }
    }
}
