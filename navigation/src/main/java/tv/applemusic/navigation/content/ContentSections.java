package tv.applemusic.navigation.content;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;

/** Shared registration of ordered content groups, including title and shelf sections. */
public final class ContentSections {
    private ContentSections() {}

    public static final class Block {
        private final Layout layout;
        private final List<Node> children;
        private final Node titleAction;
        private final String shelfGroup;

        private Block(Layout layout, List<Node> children, Node titleAction, String shelfGroup) {
            this.layout = Objects.requireNonNull(layout);
            this.children = Collections.unmodifiableList(new ArrayList<>(children));
            this.titleAction = titleAction;
            this.shelfGroup = shelfGroup;
        }

        public static Block content(Layout layout, List<Node> children) {
            return new Block(layout, children, null, null);
        }

        /** A static title is part of the adapter's measured shelf, with no title node. */
        public static Block shelf(String scrollGroup, Node titleAction, Layout layout,
                                  List<Node> children) {
            if (layout != Layout.HORIZONTAL && layout != Layout.COLUMN_SHELF) {
                throw new IllegalArgumentException("A shelf must declare its horizontal layout");
            }
            return new Block(layout, children, titleAction, Objects.requireNonNull(scrollGroup));
        }
    }

    public enum Anchor { ENSURE_VISIBLE, ROW_BOTTOM, VISUAL_GROUP_BOTTOM, ARTWORK_CENTER }

    public enum Entry { FIRST, DEFAULT, REMEMBERED }

    /** Component measurement policy consumed by the real container adapter after focus. */
    public static final class Positioning {
        public final Anchor vertical;
        public final String visualGroup;
        public final boolean shelfLeading;
        public final Key enclosingRow;

        public Positioning(Anchor vertical, String visualGroup, boolean shelfLeading) {
            this(vertical, visualGroup, shelfLeading, null);
        }

        public Positioning(Anchor vertical, String visualGroup, boolean shelfLeading,
                            Key enclosingRow) {
            this.vertical = vertical;
            this.visualGroup = visualGroup;
            this.shelfLeading = shelfLeading;
            this.enclosingRow = enclosingRow;
        }

        public boolean sharesShelf(Positioning other) {
            return other != null && vertical == Anchor.VISUAL_GROUP_BOTTOM
                    && other.vertical == Anchor.VISUAL_GROUP_BOTTOM
                    && visualGroup.equals(other.visualGroup);
        }
    }

    /** Connects a section's outer edges and reserves its configured held directions. */
    public static void connect(Builder graph, Section section, Edge above, Edge below,
                               Edge heldUp, Edge heldDown) {
        if (above != null) {
            graph.boundary(section.firstGroup, Direction.UP, above);
        }
        if (below != null) {
            graph.boundary(section.lastGroup, Direction.DOWN, below);
        }
        held(graph, section.firstGroup, heldUp, heldDown);
        if (!section.firstGroup.equals(section.lastGroup)) {
            held(graph, section.lastGroup, heldUp, heldDown);
        }
    }

    public static Section block(Builder graph, Block block, Map<Key, Positioning> positions) {
        boolean shelf = block.shelfGroup != null;
        Anchor anchor = shelf ? Anchor.VISUAL_GROUP_BOTTOM : Anchor.ENSURE_VISIBLE;
        Section title = action(graph, block.titleAction, anchor, block.shelfGroup, positions);
        Section children = group(graph, block.layout, block.children, null,
                Entry.REMEMBERED, Entry.REMEMBERED,
                new Positioning(anchor, block.shelfGroup, shelf), positions);
        if (title == null) {
            return children;
        }
        if (children == null) {
            return title;
        }
        graph.boundary(title.lastGroup, Direction.DOWN, children.enterFromAbove);
        graph.boundary(children.firstGroup, Direction.UP, title.enterFromAbove);
        // Both outer entries land on a real card. The heading still owns the upper boundary.
        return new Section(children.first, title.firstGroup, children.lastGroup,
                children.enterFromAbove, children.enterFromBelow);
    }

    public static Section action(Builder graph, Node action, Anchor anchor, String visualGroup,
                                  Map<Key, Positioning> positions) {
        return action == null ? null : group(graph, Layout.EXPLICIT, Collections.singletonList(action),
                action.key, Entry.FIRST, Entry.FIRST,
                new Positioning(anchor, visualGroup, false), positions);
    }

    public static Section group(Builder graph, Layout layout, List<Node> nodes, Key defaultItem,
            Entry fromAbove, Entry fromBelow, Positioning positioning,
            Map<Key, Positioning> positions) {
        if (nodes.isEmpty()) {
            return null;
        }
        String name = nodes.get(0).key.group;
        graph.group(name, layout, nodes, defaultItem);
        Node first = firstAvailable(nodes);
        if (first == null) {
            return null;
        }
        for (Node node : nodes) {
            if (node.available) {
                positions.put(node.key, positioning);
            }
        }
        Key preferred = defaultItem == null ? first.key : defaultItem;
        return new Section(first.key, name, name, entry(fromAbove, first.key, preferred),
                entry(fromBelow, first.key, preferred));
    }

    private static Edge entry(Entry kind, Key first, Key preferred) {
        if (kind == Entry.REMEMBERED) {
            return Edge.enter(first.group);
        }
        return Edge.to(kind == Entry.DEFAULT ? preferred : first);
    }

    public static Node firstAvailable(List<Node> nodes) {
        for (Node node : nodes) {
            if (node.available) {
                return node;
            }
        }
        return null;
    }

    public static Node lastAvailable(List<Node> nodes) {
        for (int index = nodes.size() - 1; index >= 0; index--) {
            if (nodes.get(index).available) {
                return nodes.get(index);
            }
        }
        return null;
    }

    public static void add(List<Section> sections, Section section) {
        if (section != null) {
            sections.add(section);
        }
    }

    public static void held(Builder graph, String group, Edge up, Edge down) {
        if (up != null) {
            graph.held(group, Direction.UP, up);
        }
        if (down != null) {
            graph.held(group, Direction.DOWN, down);
        }
    }

    public static final class Section {
        public final Key first;
        public final String firstGroup;
        public final String lastGroup;
        public final Edge enterFromAbove;
        public final Edge enterFromBelow;

        private Section(Key first, String firstGroup, String lastGroup, Edge enterFromAbove,
                Edge enterFromBelow) {
            this.first = first;
            this.firstGroup = firstGroup;
            this.lastGroup = lastGroup;
            this.enterFromAbove = enterFromAbove;
            this.enterFromBelow = enterFromBelow;
        }
    }
}
