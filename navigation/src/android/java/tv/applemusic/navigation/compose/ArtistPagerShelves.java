package tv.applemusic.navigation.compose;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections.Block;
import tv.applemusic.navigation.detail.ArtistNavigation;

/** Verified outer Artist intervals for the swiping pager and stacked sections. */
final class ArtistPagerShelves {
    private final String route;
    private final Map<Integer, Shelf> declared = new LinkedHashMap<>();
    private final Set<Integer> decorative = new LinkedHashSet<>();
    private final Map<Key, Target> targets = new LinkedHashMap<>();
    private final List<Shelf> shelves = new ArrayList<>();
    private int gridTitleIndex;
    private Object gridTitleAction;

    ArtistPagerShelves(String route) { this.route = route; }

    void begin() {
        declared.clear();
        decorative.clear();
        gridTitleIndex = -1;
        gridTitleAction = null;
    }

    void decorative(int outerIndex) { decorative.add(outerIndex); }

    void gridTitle(int index, Object action) {
        gridTitleIndex = index;
        gridTitleAction = action;
    }

    void declare(Object renderer, String nativeKey, int outerIndex) throws ReflectiveOperationException {
        List<?> entities = (List<?>) field(renderer, "k");
        if (entities.isEmpty() || nativeKey.isEmpty()) return;
        int rows = (Integer) field(renderer, "x");
        if (rows < 1) return;
        String group = route + "/pager/" + nativeKey;
        Shelf shelf = new Shelf(renderer, entities, group, outerIndex + 1, rows, true);
        Set<String> ids = new LinkedHashSet<>();
        for (int index = 0; index < entities.size(); index++) {
            Object entity = entities.get(index);
            String id = (String) entity.getClass().getMethod("getId").invoke(entity);
            if (id == null || id.isEmpty() || !ids.add(id)) return;
            shelf.cards.add(new Target(shelf, new Key(group + "/cards", id), index, outerIndex, nativeKey));
        }
        Object relationship = field(renderer, "f");
        String title = (String) field(renderer, "d");
        if (title != null && headingIsClickable(renderer, relationship, title, entities.size())) {
            shelf.heading = new Target(shelf, new Key(group + "/title", "open"), -1, outerIndex, nativeKey);
        }
        declared.put(outerIndex, shelf);
    }

    Target declareGrid(Object renderer, Object factory, Object callback, int first, int rowCount)
            throws ReflectiveOperationException {
        int columns = (Integer) field(renderer, "d");
        List<?> entities = (List<?>) field(renderer, "e");
        String section = (String) field(renderer, "f");
        if (columns < 2 || entities.isEmpty() || section == null || section.isEmpty()
                || (entities.size() - 1) / columns + 1 != rowCount || field(factory, "d") != entities
                || (Integer) field(factory, "a") != 0 || (Integer) field(factory, "c") != columns
                || !section.equals(field(factory, "b"))) return null;
        return declareRows(renderer, factory, callback, first, rowCount, columns, entities, section);
    }

    Target declareSingleColumn(Object renderer, Object factory, Object callback, int first)
            throws ReflectiveOperationException {
        List<?> entities = (List<?>) field(renderer, "c");
        String section = (String) field(renderer, "d");
        if (entities.isEmpty() || section == null || section.isEmpty() || field(factory, "c") != entities
                || (Integer) field(factory, "a") != 0 || !section.equals(field(factory, "b"))) return null;
        return declareRows(renderer, factory, callback, first, entities.size(), 1, entities, section);
    }

    private Target declareRows(Object renderer, Object factory, Object callback, int first, int rowCount,
            int columns, List<?> entities, String section) throws ReflectiveOperationException {
        String group = route + "/grid/" + section;
        Shelf shelf = new Shelf(renderer, entities, group, first + rowCount, columns, false);
        Set<String> ids = new LinkedHashSet<>(), rowKeys = new LinkedHashSet<>();
        Method keyAt = factory.getClass().getMethod("invoke", Object.class);
        String rowKey = null;
        for (int index = 0; index < entities.size(); index++) {
            if (index % columns == 0) {
                rowKey = (String) keyAt.invoke(factory, index / columns);
                if (rowKey == null || rowKey.isEmpty() || !rowKeys.add(rowKey)) return null;
            }
            Object entity = entities.get(index);
            String id = (String) entity.getClass().getMethod("getId").invoke(entity);
            if (id == null || id.isEmpty() || !ids.add(id)) return null;
            shelf.cards.add(new Target(shelf, new Key(group + "/cards", id), index, first + index / columns, rowKey));
        }
        int start = first;
        if (gridTitleIndex == first - 1) {
            if (gridTitleAction != null) {
                if (field(gridTitleAction, "a") != field(callback, "a")
                        || !Objects.equals(field(gridTitleAction, "b"), field(callback, "b"))) return null;
                shelf.heading = new Target(shelf, new Key(group + "/title", "open"), -1, gridTitleIndex, null);
            }
            start = gridTitleIndex;
        }
        declared.put(start, shelf);
        return shelf.heading;
    }

    Object gridHeadingAction() { return gridTitleAction; }

    int firstStackedItem(int tracks) {
        return gridTitleAction == null && gridTitleIndex >= 0 && gridTitleIndex == tracks - 1
                ? gridTitleIndex : tracks;
    }

    boolean hasUnregisteredInterval(int start, int end) {
        for (int index = start; index < end; index++) {
            if (!decorative.contains(index)) return true;
        }
        return false;
    }

    private static boolean headingIsClickable(Object renderer, Object relationship, String title, int shown)
            throws ReflectiveOperationException {
        ClassLoader loader = renderer.getClass().getClassLoader();
        Class<?> relationshipType = Class.forName("com.apple.android.music.mediaapi.models.internals.Relationship",
                false, loader);
        Method nativeCondition = Class.forName("la.M", false, loader)
                .getMethod("l", relationshipType, String.class, int.class, int.class);
        List<?> source = (List<?>) field(renderer, "y");
        return Boolean.TRUE.equals(nativeCondition.invoke(null, relationship, title, shown, source.size()));
    }

    void complete(int afterKnownContent, int total) {
        Map<Key, Target> previous = new LinkedHashMap<>(targets);
        targets.clear();
        shelves.clear();
        Set<String> groups = new LinkedHashSet<>();
        for (int index = afterKnownContent; index < total; index++) {
            if (decorative.contains(index)) continue;
            Shelf next = declared.get(index);
            if (next == null || next.end > total || !groups.add(next.group)) break;
            for (Target card : next.cards) {
                Target old = previous.get(card.key);
                if (next.pager == null && old != null && old.shelf.renderer == next.renderer) {
                    next.pager = old.shelf.pager;
                }
                targets.put(card.key, card);
            }
            if (next.heading != null) targets.put(next.heading.key, next.heading);
            shelves.add(next);
            index = next.end - 1;
        }
    }

    int trailingFunctionalCount(int count) {
        while (count > 0 && decorative.contains(count - 1)) count--;
        return count;
    }

    Target target(Key key) { return targets.get(key); }

    boolean hasContentAfter(int outerIndex) {
        return !shelves.isEmpty() && shelves.get(0).cards.get(0).outerIndex > outerIndex;
    }

    Map<Key, Integer> append(Map<Key, Integer> indices, List<Block> blocks, List<Key> cards) {
        Map<Key, Integer> layout = new LinkedHashMap<>();
        for (Shelf shelf : shelves) {
            Node heading = null;
            if (shelf.heading != null) {
                Key key = shelf.heading.key;
                indices.put(key, shelf.heading.outerIndex);
                heading = new Node(key, "LINK", true);
            }
            List<Node> children = new ArrayList<>();
            for (Target target : shelf.cards) {
                indices.put(target.key, target.outerIndex);
                layout.put(target.key, shelf.capacity);
                cards.add(target.key);
                children.add(shelf.paged ? ArtistNavigation.pagerCard(target.key, target.innerIndex, shelf.capacity)
                        : ArtistNavigation.gridCard(target.key, target.innerIndex, shelf.capacity));
            }
            if (shelf.paged) {
                blocks.add(Block.shelf(shelf.group, heading, shelf.capacity == 1 ? NavigationGraph.Layout.HORIZONTAL
                        : NavigationGraph.Layout.COLUMN_SHELF, children));
            } else {
                if (heading != null) blocks.add(Block.content(NavigationGraph.Layout.EXPLICIT,
                        Collections.singletonList(heading)));
                blocks.add(Block.content(shelf.capacity == 1 ? NavigationGraph.Layout.VERTICAL
                        : NavigationGraph.Layout.GRID, children));
            }
        }
        return layout;
    }

    Target heading(Object callback) throws ReflectiveOperationException {
        Shelf result = null;
        for (Shelf shelf : shelves) {
            if (!shelf.paged || shelf.heading == null || field(shelf.renderer, "H") != field(callback, "a")
                    || !Objects.equals(field(shelf.renderer, "e"), field(callback, "b"))
                    || field(shelf.renderer, "f") != field(callback, "c")
                    || field(shelf.renderer, "g") != field(callback, "d")) continue;
            if (result != null) return null;
            result = shelf;
        }
        return result == null ? null : result.heading;
    }

    Shelf match(List<?> list, Object callback) throws ReflectiveOperationException {
        Shelf result = null;
        for (Shelf shelf : shelves) {
            if (!shelf.paged || shelf.entities != list || field(shelf.renderer, "H") != field(callback, "a")
                    || !Objects.equals(field(shelf.renderer, "e"), field(callback, "b"))
                    || !Objects.equals(field(shelf.renderer, "d"), field(callback, "c"))
                    || !Objects.equals(field(shelf.renderer, "c"), field(callback, "d"))) continue;
            if (result != null) return null;
            result = shelf;
        }
        return result;
    }

    Shelf matchGrid(List<?> list, Object callback) throws ReflectiveOperationException {
        Shelf result = null;
        for (Shelf shelf : shelves) {
            if (shelf.paged || shelf.entities != list) continue;
            if (field(shelf.renderer, shelf.capacity == 1 ? "e" : "g") != callback) continue;
            if (result != null) return null;
            result = shelf;
        }
        return result;
    }

    private static Object field(Object receiver, String name) throws ReflectiveOperationException {
        return receiver.getClass().getField(name).get(receiver);
    }

    static final class Shelf {
        final Object renderer;
        final List<?> entities;
        final String group;
        final int end, capacity;
        final boolean paged;
        final List<Target> cards = new ArrayList<>();
        Target heading;
        AlbumRelatedShelves.Pager pager;

        Shelf(Object renderer, List<?> entities, String group, int end, int capacity, boolean paged) {
            this.renderer = renderer;
            this.entities = entities;
            this.group = group;
            this.end = end;
            this.capacity = capacity;
            this.paged = paged;
        }
    }

    static final class Target {
        final Shelf shelf;
        final Key key;
        final int innerIndex, outerIndex;
        final String nativeKey;

        Target(Shelf shelf, Key key, int innerIndex, int outerIndex, String nativeKey) {
            this.shelf = shelf;
            this.key = key;
            this.innerIndex = innerIndex;
            this.outerIndex = outerIndex;
            this.nativeKey = nativeKey;
        }

        int page() { return !shelf.paged || innerIndex < 0 ? -1 : innerIndex / shelf.capacity; }
    }
}
