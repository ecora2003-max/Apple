package tv.applemusic.navigation.feed;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.RegisteredComponentAdapter;
import tv.applemusic.navigation.WindowRouteCoordinator;
import tv.applemusic.navigation.feed.EditorialShelfOrder.Section;
import tv.applemusic.navigation.feed.NewEditorialShelfOwner.Heading;
import tv.applemusic.navigation.feed.NewEditorialShelfOwner.Link;
import tv.applemusic.navigation.feed.NewEditorialShelfOwner.ListBinding;
import tv.applemusic.navigation.feed.NewEditorialShelfOwner.Row;
import tv.applemusic.navigation.host.AndroidWindowNavigation;
import tv.applemusic.navigation.position.PositionController;

/** Coordinates consecutive proven shelves in the same original New lazy list. */
final class NewEditorialPage extends NewEditorialShelfOwner.Lifecycle {
    private static final String LOG = "TVNewEditorial";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final WeakReference<Activity> activity;
    private final WeakReference<View> view;
    private final Object state;
    private final Method revealSection;
    private final NativeFeedOrigin origin;
    final String route;
    private final NavigableMap<Integer, Shelf> shelves = new TreeMap<>();
    private final Map<String, Shelf> registered = new LinkedHashMap<>();
    private Map<Object, Integer> indexes = Collections.emptyMap();
    private int firstIndex, nativeCount;
    private boolean plainPrefix, posted, initialEntryOnly;
    private WindowRouteCoordinator regions;
    private WindowRouteCoordinator.Handle handle;
    private RegisteredComponentAdapter adapter;
    private FocusController focus;
    private NavigableMap<Integer, Section> bound = new TreeMap<>();
    private Pending pending;
    private Object nativeLinkAction;
    float gapDp = Float.NaN;
    private NativeFeedOrigin.Watch visibility;

    NewEditorialPage(Activity activity, View view, Object state, Method revealSection, NativeFeedOrigin origin) {
        this(activity, view, state, revealSection, origin, NewEditorialShelfOwner.ROUTE);
    }

    NewEditorialPage(Activity activity, View view, Object state, Method revealSection, NativeFeedOrigin origin, String route) {
        this.route = route;
        this.activity = new WeakReference<>(activity);
        this.view = new WeakReference<>(view);
        this.state = state;
        this.revealSection = revealSection;
        this.origin = origin;
    }

    boolean matches(Object state, View view, NativeFeedOrigin origin) {
        return this.state == state && this.view.get() == view && this.origin == origin;
    }

    void beforeActivation(Key key) {
        if (origin != null) origin.beforeActivation(regions, handle, key);
    }

    int indexOf(Object section, View view) {
        Integer index = indexes.get(section);
        return index == null || this.view.get() != view ? -1 : index;
    }

    void update(List<?> nativeSections, int prefix, boolean plainPrefix) throws ReflectiveOperationException {
        Class<?> editorial = Class.forName("com.apple.android.music.mediaapi.models.EditorialElement",
                false, state.getClass().getClassLoader());
        Map<Object, Integer> next = EditorialSectionIndex.build(nativeSections, prefix, editorial,
                editorial.getMethod("getId"));
        updateIndexes(next, prefix, nativeSections.size(), plainPrefix);
    }

    void updateIndexes(Map<Object, Integer> next, int prefix, int count, boolean plainPrefix) {
        if (prefix != firstIndex || this.plainPrefix != plainPrefix || nativeCount != count
                || !sameIndex(next)) {
            closeGraph();
            shelves.clear();
            firstIndex = prefix;
            nativeCount = count;
            this.plainPrefix = plainPrefix;
            indexes = next;
        }
        post();
    }

    private boolean sameIndex(Map<Object, Integer> next) {
        if (next.size() != indexes.size()) return false;
        for (Map.Entry<Object, Integer> item : next.entrySet()) {
            if (!item.getValue().equals(indexes.get(item.getKey()))) return false;
        }
        return true;
    }

    void linkAction(Object callback) {
        if (nativeLinkAction == callback) return;
        if (shelves.values().stream().anyMatch(shelf -> shelf.column != null)) {
            closeGraph();
            shelves.values().removeIf(shelf -> shelf.column != null);
        }
        nativeLinkAction = callback;
    }

    EditorialLinkColumn column(View surface, int ordinal, List<?> items, int index, Object callback)
            throws ReflectiveOperationException {
        if (view.get() != surface || origin == null) return null;
        EditorialLinkColumn next = EditorialLinkColumn.resolve(indexes, firstIndex, ordinal, items, index, nativeLinkAction, callback);
        if (next == null) return null;
        Shelf shelf = shelves.get(next.slot);
        if (shelf != null) {
            if (shelf.column == null) return null;
            if (shelf.column.section == next.section && shelf.model.equals(next.model)
                    && shelf.column.current(items)) return shelf.column;
            closeGraph();
        }
        shelf = new Shelf(next.slot, next.model.entry().group);
        shelf.column = next;
        shelf.model = next.model;
        shelves.put(next.slot, shelf);
        return next;
    }

    void mount(Link link) {
        Shelf shelf = shelves.get(link.column.slot);
        if (shelf != null && shelf.column == link.column) {
            Link old = shelf.links.put(link.key, link);
            if (old != null && old != link) old.close();
            post();
        }
    }

    void unmount(Link link) {
        Shelf shelf = shelves.get(link.column.slot);
        if (shelf != null && shelf.links.remove(link.key, link)) post();
    }

    boolean owns(Link link) {
        Shelf shelf = shelves.get(link.column.slot);
        View surface = link.view.get();
        return live && surface != null && shelf != null && shelf.column == link.column
                && shelf.links.get(link.key) == link && indexOf(link.column.section, surface) == shelf.index
                && origin != null && origin.ownsVisibleView(surface);
    }

    void observe(ListBinding list) {
        if (!live || !list.live || list.source.binding.get() != list || list.mounted.isEmpty()
                || list.source.ids.isEmpty() || indexOf(list.source.section.get(), list.view.get()) != list.sectionIndex) {
            post();
            return;
        }
        Heading heading = list.source.heading.get();
        if (list.source.linkedHeading && (heading == null || !heading.usable())) return;
        Shelf shelf = shelves.get(list.sectionIndex);
        if (shelf == null) {
            shelf = new Shelf(list.sectionIndex, list.source.group);
            shelves.put(list.sectionIndex, shelf);
        }
        if (shelf.column != null) return;
        shelf.model = new Section(heading == null ? null : heading.key, list.source.ids);
        shelf.binding = new WeakReference<>(list);
        post();
    }

    @Override void attached() {
        if (origin != null) visibility = origin.watch(view.get(), this::post);
        post();
    }

    @Override void detached() {
        if (visibility != null) {
            visibility.check();
            visibility.close();
            visibility = null;
        }
        closeGraph();
        shelves.clear();
        indexes = Collections.emptyMap();
        NewEditorialShelfOwner.forgetPage(this);
    }

    void post() {
        if (!live || posted) return;
        posted = true;
        handler.post(() -> {
            posted = false;
            reconcile();
        });
    }

    private void reconcile() {
        Activity window = activity.get();
        View surface = view.get();
        if (!live || window == null || surface == null || !surface.isShown() || !surface.isAttachedToWindow()
                || !Objects.equals(surface.getWindowToken(), window.getWindow().getDecorView().getWindowToken())) {
            closeGraph();
            return;
        }
        Key nativeFocus = null;
        for (Shelf shelf : shelves.values()) {
            if (shelf.column != null) {
                if (!shelf.columnProved && shelf.links.size() == shelf.model.cards.size()) {
                    shelf.columnProved = shelf.links.values().stream().allMatch(Link::usable);
                }
                if (shelf.columnProved) {
                    for (Link link : shelf.links.values()) {
                        if (link.focused && link.usable()) {
                            if (nativeFocus != null) return;
                            nativeFocus = link.key;
                        }
                    }
                }
                continue;
            }
            ListBinding list = shelf.current();
            if (list == null) continue;
            Heading heading = shelf.heading(list);
            if (heading != null && heading.focused) {
                if (nativeFocus != null) return;
                nativeFocus = heading.key;
            }
            for (Row row : list.mounted.values()) {
                if (row.focused && row.usable()) {
                    if (nativeFocus != null) return;
                    nativeFocus = row.key;
                }
            }
        }
        Frame restore = origin == null ? null : origin.ready(this::knows);
        boolean passive = nativeFocus == null && restore == null;
        if (passive) {
            if (handle == null || initialEntryOnly) {
                // An initial Down edge is safe only when its exact original entry is already bound.
                if (!hasInitialEntry(surface)) {
                    if (initialEntryOnly) closeGraph();
                    return;
                }
            } else {
                Key lastConfirmed = focus.confirmedFocus();
                if (!focus.hasPendingFocus() && (lastConfirmed == null || isInBoundSection(lastConfirmed))) {
                    // A registered shelf lost focus to a native owner outside this graph.
                    closeGraph();
                    return;
                }
            }
        } else {
            initialEntryOnly = false;
        }
        try {
            if (adapter == null) {
                BoundNavigationSession session = AndroidWindowNavigation.forActivity(window).session();
                regions = session.regions();
                focus = session.focus();
                adapter = new RegisteredComponentAdapter(focus, new PositionController());
            }
            NavigableMap<Integer, Section> next = new TreeMap<>();
            Map<Key, RegisteredComponentAdapter.Slot> slots = new LinkedHashMap<>();
            for (Shelf shelf : shelves.values()) {
                if (shelf.column != null && (!shelf.columnProved || !shelf.column.current(shelf.column.items))) continue;
                Section model = focus.hasPendingFocus() && handle != null ? bound.get(shelf.index) : shelf.model;
                if (model == null) continue;
                next.put(shelf.index, model);
                if (registered.putIfAbsent(shelf.group, shelf) == null) {
                    adapter.registerContainer(shelf.group, shelf);
                }
                if (model.heading != null) slots.put(model.heading, new RegisteredComponentAdapter.Slot(shelf.group, 0));
                for (int index = 0; index < model.cards.size(); index++) {
                    slots.put(model.cards.get(index), new RegisteredComponentAdapter.Slot(shelf.group, index));
                }
            }
            if (next.isEmpty()) {
                closeGraph();
                return;
            }
            boolean changed = !next.equals(bound);
            if (changed) adapter.setModel(slots);
            for (Shelf shelf : shelves.values()) {
                ListBinding list = shelf.current();
                if (!shelf.model.equals(next.get(shelf.index))) continue;
                for (Link link : shelf.links.values()) link.bind(adapter);
                if (list != null) {
                    Heading heading = shelf.heading(list);
                    if (heading != null) heading.bind(adapter);
                    for (Row row : list.mounted.values()) row.bind(adapter);
                }
            }
            if (changed || handle == null || !regions.isRegistered(handle)) {
                NavigationGraph graph = EditorialShelfOrder.graph(route,
                        NewEditorialShelfOwner.SCOPE, next);
                Key entry = next.firstEntry().getValue().entry();
                WindowRouteCoordinator.Exits exits = boundaries(next);
                if (handle == null || !regions.isRegistered(handle)) {
                    handle = regions.registerContent(graph, adapter, entry, exits);
                    initialEntryOnly = passive;
                } else {
                    regions.updateContent(handle, graph, entry, exits);
                }
                bound = next;
            }
            if (restore != null && regions.requestEntry(handle, restore)) origin.restored(restore);
            if (nativeFocus != null) {
                if (origin != null) origin.nativeFocus(nativeFocus);
                regions.focused(handle, nativeFocus);
            }
            regions.reconcile();
            for (Shelf shelf : shelves.values()) {
                ListBinding list = shelf.binding.get();
                if (list != null) list.updateStack();
            }
            if (pending != null) pending.advance();
        } catch (RuntimeException error) {
            Log.w(LOG, "Native New editorial page unavailable", error);
            closeGraph();
        }
    }

    boolean ownsCard(Key key) {
        return live && regions != null && regions.ownsInput(handle) && focus.hasConfirmedNativeFocus(key);
    }

    private boolean hasInitialEntry(View surface) {
        Map.Entry<Integer, Shelf> first = shelves.firstEntry();
        if (first == null || !EditorialShelfOrder.startsAtTop(first.getKey(), firstIndex, plainPrefix)
                || origin == null || !origin.ownsVisibleView(surface)) return false;
        Shelf shelf = first.getValue();
        if (shelf.column != null) {
            Link entry = shelf.links.get(shelf.model.entry());
            return shelf.columnProved && entry != null && entry.usable();
        }
        ListBinding list = shelf.current();
        if (list == null) return false;
        Row row = list.mounted.get(shelf.model.entry());
        return row != null && row.usable();
    }

    private boolean knows(Key key) {
        for (Shelf shelf : shelves.values()) {
            if ((shelf.column == null || shelf.columnProved && shelf.column.current(shelf.column.items))
                    && shelf.model.contains(key)) return true;
        }
        return false;
    }

    private boolean isInBoundSection(Key key) {
        for (Section section : bound.values()) {
            if (section.contains(key)) return true;
        }
        return false;
    }

    private WindowRouteCoordinator.Exits boundaries(NavigableMap<Integer, Section> known) {
        Set<Key> shortUp = new HashSet<>();
        Set<String> heldUp = new HashSet<>();
        Set<String> heldDown = new HashSet<>();
        Map<Key, Set<Direction>> unbound = new LinkedHashMap<>();
        Set<Key> combinedClicks = new HashSet<>();
        int lastIndex = firstIndex + nativeCount - 1;
        for (Map.Entry<Integer, Section> shelf : known.entrySet()) {
            int index = shelf.getKey();
            Section model = shelf.getValue();
            List<Key> keys = model.cards;
            String group = keys.get(0).group;
            if (!model.links) combinedClicks.addAll(keys);
            boolean first = EditorialShelfOrder.startsAtTop(index, firstIndex, plainPrefix);
            if (first) {
                if (model.links) shortUp.add(model.entry());
                else if (model.heading == null) shortUp.addAll(keys);
                else shortUp.add(model.heading);
            }
            boolean nativeUp = !first && !known.containsKey(index - 1);
            boolean nativeDown = index < lastIndex && !known.containsKey(index + 1);
            if (!nativeUp || model.heading != null) heldUp.add(group);
            if (!nativeDown) heldDown.add(group);
            if (model.heading != null) {
                if (nativeUp) unbound.put(model.heading, EnumSet.of(Direction.UP));
                else heldUp.add(model.heading.group);
                heldDown.add(model.heading.group);
            }
            if (model.links) {
                for (int pos = 0; pos < keys.size(); pos++) {
                    EnumSet<Direction> edge = EnumSet.noneOf(Direction.class);
                    if (pos == 0 && nativeUp) edge.add(Direction.UP);
                    if (pos == keys.size() - 1 && nativeDown) edge.add(Direction.DOWN);
                    if (!edge.isEmpty()) unbound.put(keys.get(pos), edge);
                }
                continue;
            }
            EnumSet<Direction> directions = EnumSet.noneOf(Direction.class);
            if (nativeUp && model.heading == null) directions.add(Direction.UP);
            if (nativeDown) directions.add(Direction.DOWN);
            if (!directions.isEmpty()) {
                for (Key key : keys) unbound.put(key, directions);
            }
        }
        boolean initialEntry = EditorialShelfOrder.startsAtTop(known.firstKey(), firstIndex, plainPrefix);
        return new WindowRouteCoordinator.Exits(shortUp, heldUp, Collections.emptySet(), heldDown,
                null, combinedClicks, unbound, key -> {
                    if (!RadioStationMedia.ROUTE.equals(route)) return true;
                    for (Shelf shelf : shelves.values()) {
                        ListBinding list = shelf.current();
                        Row row = list == null ? null : list.mounted.get(key);
                        if (row != null && row.usable() && row.focused) {
                            beforeActivation(key);
                            return true;
                        }
                    }
                    return false;
                }, initialEntry);
    }

    private void closeGraph() {
        if (pending != null) pending.finish(false);
        if (handle != null) regions.remove(handle);
        for (Shelf shelf : shelves.values()) {
            for (Link link : shelf.links.values()) link.close();
            ListBinding binding = shelf.binding.get();
            if (binding != null) {
                binding.mediaStack.clear();
                Heading heading = binding.source.heading.get();
                if (heading != null) heading.close();
                for (Row row : binding.mounted.values()) row.close();
            }
        }
        handle = null;
        initialEntryOnly = false;
        adapter = null;
        focus = null;
        regions = null;
        bound.clear();
        registered.clear();
    }

    private final class Shelf implements RegisteredComponentAdapter.Container {
        final int index;
        final String group;
        Section model;
        EditorialLinkColumn column;
        boolean columnProved;
        final Map<Key, Link> links = new LinkedHashMap<>();
        WeakReference<ListBinding> binding = new WeakReference<>(null);

        Shelf(int index, String group) {
            this.index = index;
            this.group = group;
        }

        ListBinding current() {
            ListBinding list = binding.get();
            return list != null && list.live && list.source.binding.get() == list
                    && (list.source.radio == null || list.source.radio.current(list.source))
                    && indexOf(list.source.section.get(), list.view.get()) == index
                    && list.source.ids.equals(model.cards) ? list : null;
        }

        Heading heading(ListBinding list) {
            Heading candidate = list.source.heading.get();
            return candidate != null && candidate.usable() && candidate.key.equals(model.heading) ? candidate : null;
        }

        @Override public void materialize(int cardIndex, FocusController.Request request, Consumer<Boolean> ready) {
            boolean targetHeading = request.target.key.equals(model.heading);
            if (!targetHeading && (cardIndex >= model.cards.size() || !model.cards.get(cardIndex).equals(request.target.key))) {
                ready.accept(false);
                return;
            }
            if (pending != null) pending.finish(false);
            Pending target = new Pending(this, cardIndex, targetHeading, request, ready);
            pending = target;
            handler.postDelayed(target.timeout, 800);
            handler.post(target::advance);
        }

        @Override public void cancel(FocusController.Request request) {
            if (pending != null && pending.request == request) pending.clear();
        }

        @Override public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
                Consumer<RegisteredComponentAdapter.Plan> ready) {
            if (column != null) {
                View surface = view.get();
                if (surface == null) return;
                surface.postOnAnimation(() -> {
                    Link link = links.get(request.target.key);
                    Activity window = activity.get();
                    NewEditorialPosition geometry = NewEditorialShelfOwner.position();
                    if (link == null || !link.usable() || link.control != control || !control.focused()
                            || request.isCancelled() || window == null || geometry == null) return;
                    // A button has no pager. Only reveal its real clickable inside the outer viewport.
                    ready.accept(geometry.plan(window, surface, state, null, link.bounds.coordinates.get(),
                            true, gapDp, true, request));
                });
                return;
            }
            EditorialPagerPosition saved = savedPosition(current(), request);
            if (saved != null && !request.isCancelled() && control.usable() && control.focused()) {
                ListBinding list = current();
                try {
                    if (list != null && (list.pageIndex() != saved.index || list.pageFraction() != saved.fraction)) {
                        list.reveal(saved.index, saved.fraction);
                    }
                } catch (ReflectiveOperationException | RuntimeException failure) {
                    Log.w(LOG, "Native New editorial pager position unavailable", failure);
                }
            }
            View surface = view.get();
            if (surface == null) return;
            // Wait for the focused native clickable's layout pass and recheck its model binding.
            surface.postOnAnimation(() -> {
                ListBinding list = current();
                Activity window = activity.get();
                NewEditorialPosition geometry = NewEditorialShelfOwner.position();
                if (request.isCancelled() || !live || list == null || window == null) return;
                Heading heading = heading(list);
                Row row = list.mounted.get(request.target.key);
                Object target;
                if (heading != null && heading.control == control) target = heading.bounds.coordinates.get();
                else if (row != null && row.control == control && row.usable()) target = row.bounds.coordinates.get();
                else return;
                boolean internal = request.direction != null && model.contains(request.source);
                if (row != null) list.alignFocused(control, request, internal);
                if (geometry == null) return;
                boolean ensureOnly = EditorialPagerPosition.preserveOuterPosition(request, internal);
                ready.accept(geometry.plan(window, surface, state, list.state, target, row != null,
                        gapDp, ensureOnly, request));
            });
        }

        @Override public int offset() {
            ListBinding list = current();
            return list == null ? 0 : list.offset();
        }

        EditorialPagerPosition savedPosition(ListBinding list, FocusController.Request request) {
            Frame frame = request.restoreFrame;
            if (frame == null) return null;
            Key key = request.target.key;
            EditorialPagerPosition own = EditorialPagerPosition.restore(model, frame, key);
            View surface = view.get();
            if (own != null || list == null || surface == null) return own;
            try {
                String geometry = list.alignment().measuredLayout(surface.getLayoutDirection());
                return EditorialPagerPosition.restore(model, frame, key, geometry);
            } catch (ReflectiveOperationException | RuntimeException unavailable) {
                return null;
            }
        }

        @Override public void captureOffsets(String id, Map<String, Integer> offsets) {
            ListBinding list = current();
            if (list == null || !model.equals(bound.get(index))) return;
            try {
                int primary = list.pageIndex();
                EditorialPagerPosition.capture(model, primary, list.pageFraction(), offsets);
                Row row = list.mounted.get(focus.confirmedFocus());
                View surface = view.get();
                if (surface != null && row != null && row.index != primary && row.control != null && row.usable()
                        && row.control.focused() && focus.hasConfirmedNativeFocus(row.key)
                        && list.alignment().measuresBoth(primary, row.index)) {
                    EditorialPagerPosition.capturePair(model, primary, row.key,
                            list.alignment().measuredLayout(surface.getLayoutDirection()), offsets);
                }
            } catch (ReflectiveOperationException | RuntimeException failure) {
                Log.w(LOG, "Native New editorial pager snapshot unavailable", failure);
            }
        }
    }

    private final class Pending {
        final Shelf shelf;
        final int cardIndex;
        final boolean targetHeading, sameSectionMove;
        final FocusController.Request request;
        final Consumer<Boolean> ready;
        final Runnable timeout = () -> finish(false);
        boolean outerRequested, innerRequested;

        Pending(Shelf shelf, int cardIndex, boolean targetHeading, FocusController.Request request,
                Consumer<Boolean> ready) {
            this.shelf = shelf;
            this.cardIndex = cardIndex;
            this.targetHeading = targetHeading;
            sameSectionMove = request.direction != null && request.restoreFrame == null
                    && shelf.model.contains(request.source);
            this.request = request;
            this.ready = ready;
        }

        void advance() {
            if (pending != this) return;
            if (request.isCancelled() || !live) {
                clear();
                return;
            }
            try {
                if (shelf.column != null) {
                    if (!shelf.column.current(shelf.column.items)) { finish(false); return; }
                    Link link = shelf.links.get(request.target.key);
                    if (link != null && link.index == cardIndex && link.control != null && link.usable()) {
                        finish(true);
                    } else if (!outerRequested && !sameSectionMove) {
                        outerRequested = true;
                        revealSection.invoke(state, shelf.index, 0, true);
                    }
                    return;
                }
                ListBinding list = shelf.current();
                if (list == null) {
                    // A same-shelf heading/card handoff may briefly recompose its pager. Do not
                    // snap the entire outer slot back to offset zero while awaiting that binding.
                    if (!sameSectionMove && !outerRequested) {
                        outerRequested = true;
                        revealSection.invoke(state, shelf.index, 0, true);
                    }
                    return;
                }
                if (targetHeading) {
                    Heading heading = shelf.heading(list);
                    if (heading != null && heading.control != null && heading.key.equals(request.target.key)) finish(true);
                    return;
                }
                Row row = list.mounted.get(request.target.key);
                if (row != null && row.index == cardIndex && row.control != null && row.usable()) {
                    finish(true);
                } else if (!innerRequested) {
                    innerRequested = true;
                    EditorialPagerPosition saved = shelf.savedPosition(list, request);
                    if (saved == null) list.reveal(cardIndex);
                    else list.reveal(saved.index, saved.fraction);
                }
            } catch (ReflectiveOperationException | RuntimeException error) {
                Log.w(LOG, "Native New editorial target unavailable", error);
                finish(false);
            }
        }

        void finish(boolean available) {
            if (pending != this) return;
            clear();
            ready.accept(available);
            post();
        }

        void clear() {
            handler.removeCallbacks(timeout);
            if (pending == this) pending = null;
        }
    }
}
