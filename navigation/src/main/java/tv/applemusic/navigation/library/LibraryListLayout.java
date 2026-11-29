package tv.applemusic.navigation.library;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.RegisteredComponentAdapter.Slot;

/** Placement from native adapter indices and its span lookup. Zero identities are structural rows. */
final class LibraryListLayout {
    static final String LIST = "library-list";

    static final class Item {
        final int index;
        final long persistentId;
        final Key key;

        Item(int index, long persistentId, Key key) {
            this.index = index;
            this.persistentId = persistentId;
            this.key = key;
        }
    }

    static final class NativeOrder {
        final int[] mediaIndices;
        final int featuredIndex;

        NativeOrder(int adapterCount, int nativeMediaCount, int prefix, List<Integer> sections,
                boolean featured) {
            if (adapterCount != nativeMediaCount + prefix + sections.size() + (featured ? 3 : 0)
                    || prefix < 0 || prefix > 1 || nativeMediaCount < 0) {
                throw new IllegalArgumentException("Unsupported native library section metadata");
            }
            int previous = prefix - 1;
            boolean[] structural = new boolean[adapterCount];
            if (prefix == 1) structural[0] = true;
            for (Integer section : sections) {
                if (section == null || section <= previous || section >= adapterCount) {
                    throw new IllegalArgumentException("Invalid native media section index");
                }
                structural[section] = true;
                previous = section;
            }
            int header = -1;
            mediaIndices = new int[nativeMediaCount];
            int contentIndex = 0;
            for (int index = 0; index < adapterCount; index++) {
                if (structural[index]) continue;
                if (!featured || contentIndex >= 3) mediaIndices[contentIndex - (featured ? 3 : 0)] = index;
                else if (contentIndex == 1) header = index;
                contentIndex++;
            }
            featuredIndex = header;
        }

        long[] place(long[] identities, long featured, int adapterCount) {
            if (identities.length != mediaIndices.length) {
                throw new IllegalArgumentException("Native media identity count changed");
            }
            long[] rows = new long[adapterCount];
            if (featuredIndex >= 0) rows[featuredIndex] = featured;
            for (int i = 0; i < mediaIndices.length; i++) rows[mediaIndices[i]] = identities[i];
            return rows;
        }
    }

    final NavigationGraph graph;
    final Key first;
    final List<Key> top;
    final String group;
    final Map<Key, Slot> slots;
    final Map<Integer, Item> byIndex;

    LibraryListLayout(String route, long[] identities, int[] spans, int columns, boolean rtl, int featuredIndex) {
        if (columns < 1 || identities.length != spans.length) {
            throw new IllegalArgumentException("Invalid native library list spans");
        }
        group = route + "/rows";
        Map<Key, Slot> slots = new LinkedHashMap<>();
        Map<Integer, Item> indexed = new LinkedHashMap<>();
        List<Node> rows = new ArrayList<>();
        List<Key> up = new ArrayList<>();
        int line = 0;
        int spanIndex = 0;
        int firstLine = -1;
        for (int index = 0; index < identities.length; index++) {
            int span = spans[index];
            if (span < 1 || span > columns) throw new IllegalArgumentException("Invalid native library row layout");
            if (spanIndex + span > columns) {
                line++;
                spanIndex = 0;
            }
            long id = identities[index];
            if (id > 0) {
                String stable = (index == featuredIndex ? "featured:" : "media:") + id;
                Key key = new Key(group, stable);
                if (slots.put(key, new Slot(LIST, index)) != null) {
                    throw new IllegalArgumentException("Duplicate native library list identity");
                }
                indexed.put(index, new Item(index, id, key));
                int column = rtl ? columns - spanIndex - span : spanIndex;
                rows.add(new Node(key, "media", true, line, column));
                if (firstLine < 0) firstLine = line;
                if (line == firstLine) up.add(key);
            }
            spanIndex += span;
            if (spanIndex == columns) {
                line++;
                spanIndex = 0;
            }
        }
        this.slots = Collections.unmodifiableMap(slots);
        byIndex = Collections.unmodifiableMap(indexed);
        top = Collections.unmodifiableList(up);
        first = rows.isEmpty() ? null : rows.get(0).key;
        NavigationGraph.Builder builder = new NavigationGraph.Builder(route, route + "/content");
        if (first != null) {
            builder.group(group, columns == 1 ? NavigationGraph.Layout.VERTICAL : NavigationGraph.Layout.GRID,
                    rows, first).entryItem(first);
        }
        graph = builder.build();
    }
}
