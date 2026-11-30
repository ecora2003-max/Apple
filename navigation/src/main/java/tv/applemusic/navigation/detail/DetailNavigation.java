package tv.applemusic.navigation.detail;

import static tv.applemusic.navigation.content.ContentSections.action;
import static tv.applemusic.navigation.content.ContentSections.add;
import static tv.applemusic.navigation.content.ContentSections.block;
import static tv.applemusic.navigation.content.ContentSections.connect;
import static tv.applemusic.navigation.content.ContentSections.firstAvailable;
import static tv.applemusic.navigation.content.ContentSections.group;
import static tv.applemusic.navigation.content.ContentSections.held;
import static tv.applemusic.navigation.content.ContentSections.lastAvailable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Direction;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections.Anchor;
import tv.applemusic.navigation.content.ContentSections.Block;
import tv.applemusic.navigation.content.ContentSections.Entry;
import tv.applemusic.navigation.content.ContentSections.Positioning;
import tv.applemusic.navigation.content.ContentSections.Section;
import tv.applemusic.navigation.position.PositionPlanner;

/** Assembles navigation from a collection detail screen's bound layout roles. */
public final class DetailNavigation {
    private DetailNavigation() {}

    public static final class Header {
        public final Node artist;
        public final Node description;
        public final List<Node> actions;
        public final Key play;

        /** Minimum vertical correction for the focused header control in screen coordinates. */
        public static double scrollDelta(PositionPlanner.Span viewport, PositionPlanner.Span control) {
            double range = Math.max(Math.abs(control.leading - viewport.leading),
                    Math.abs(control.trailing - viewport.trailing));
            return PositionPlanner.ensureVisible(new PositionPlanner.AxisSnapshot(viewport, -range, range, 0), control);
        }

        /** Real artist and description actions each have their own logical group. */
        public Header(Node artist, Node description, List<Node> actions, Key play) {
            this.artist = artist;
            this.description = description;
            this.actions = Collections.unmodifiableList(new ArrayList<>(actions));
            this.play = play;
            if (play != null && this.actions.stream().noneMatch(node -> play.equals(node.key))) {
                throw new IllegalArgumentException("Play must belong to the header action row");
            }
        }
    }

    /** A paged legacy playlist supplies an end only before a separately verified following section. */
    public static int committedTrackEnd(boolean album, int lastTrack, int lastPlaceholder, int footer, int nextShelf) {
        if (lastTrack < 0 || lastPlaceholder > lastTrack || (!album && nextShelf <= lastTrack)) return -1;
        return footer > lastTrack ? footer : lastTrack;
    }

    /** Preserve the viewport for the two directed edges between the last track and its expansion row. */
    public static boolean keepTrackFooterPosition(Key source, Key target, Key lastTrack, Key fullAlbum) {
        if (source == null || target == null || lastTrack == null || fullAlbum == null) return false;
        return lastTrack.equals(source) && fullAlbum.equals(target) || fullAlbum.equals(source) && lastTrack.equals(target);
    }

    public static final class Track {
        public final Node row;
        public final Node options;

        /** Context actions use groups separate from the ordered track list. */
        public Track(Node row, Node options) {
            this.row = Objects.requireNonNull(row);
            this.options = options;
        }
    }

    /**
     * Registers the main detail groups in order. The optional zone edges must
     * reference real nodes or groups registered by the owner of the full route.
     */
    public static Map<Key, Positioning> register(Builder graph, Header header, List<Track> tracks,
            Node fullAlbum, List<Block> remaining, Edge top, Edge heldUp, Edge heldDown) {
        Map<Key, Positioning> positions = new LinkedHashMap<>();
        List<Section> sections = new ArrayList<>();
        Section artist = action(graph, header.artist, Anchor.ENSURE_VISIBLE, null, positions);
        Section description = action(graph, header.description, Anchor.ENSURE_VISIBLE, null, positions);
        add(sections, artist);
        add(sections, description);

        Node firstAction = firstAvailable(header.actions);
        Key preferredAction = firstAction == null ? null : firstAction.key;
        for (Node node : header.actions) {
            if (node.available && node.key.equals(header.play)) {
                preferredAction = node.key;
                if (artist != null) {
                    graph.edge(node.key, Direction.UP, artist.enterFromAbove);
                }
                break;
            }
        }
        Section actions = group(graph, Layout.HORIZONTAL, header.actions, preferredAction,
                Entry.DEFAULT, Entry.REMEMBERED,
                new Positioning(Anchor.ENSURE_VISIBLE, null, false), positions);
        add(sections, actions);

        List<Node> rows = new ArrayList<>();
        for (Track track : tracks) {
            rows.add(track.row);
        }
        Node lastTrack = lastAvailable(rows);
        Section trackSection = group(graph, Layout.VERTICAL, rows,
                lastTrack == null ? null : lastTrack.key, Entry.FIRST, Entry.REMEMBERED,
                new Positioning(Anchor.ROW_BOTTOM, null, false), positions);
        add(sections, trackSection);
        add(sections, action(graph, fullAlbum, Anchor.ENSURE_VISIBLE, null, positions));

        for (Block block : remaining) {
            add(sections, block(graph, block, positions));
        }

        for (int index = 0; index < sections.size(); index++) {
            Section section = sections.get(index);
            Edge above = index == 0 ? top : sections.get(index - 1).enterFromBelow;
            Edge below = index + 1 == sections.size() ? null : sections.get(index + 1).enterFromAbove;
            connect(graph, section, above, below, heldUp, heldDown);
            if (section == trackSection) {
                registerOptions(graph, tracks, above, below, heldUp, heldDown, positions);
            }
        }

        if (actions != null) {
            graph.entryItem(preferredAction);
        } else if (!sections.isEmpty()) {
            Key first = sections.get(0).first;
            if (positions.get(first).shelfLeading) graph.entryGroup(first.group);
            else graph.entryItem(first);
        }
        return Collections.unmodifiableMap(positions);
    }

    private static void registerOptions(Builder graph, List<Track> tracks, Edge before, Edge after,
            Edge heldUp, Edge heldDown, Map<Key, Positioning> positions) {
        List<Track> available = new ArrayList<>();
        Map<String, List<Node>> optionGroups = new LinkedHashMap<>();
        for (Track track : tracks) {
            if (track.row.available) {
                available.add(track);
                if (track.options != null) {
                    optionGroups.computeIfAbsent(track.options.key.group, key -> new ArrayList<>())
                            .add(track.options);
                }
            }
        }
        for (Map.Entry<String, List<Node>> group : optionGroups.entrySet()) {
            graph.group(group.getKey(), Layout.EXPLICIT, group.getValue(), null);
            held(graph, group.getKey(), heldUp, heldDown);
        }
        for (int index = 0; index < available.size(); index++) {
            Track track = available.get(index);
            if (track.options == null || !track.options.available) {
                continue;
            }
            Key row = track.row.key;
            Key options = track.options.key;
            graph.edge(row, Direction.RIGHT, Edge.to(options));
            graph.edge(options, Direction.LEFT, Edge.to(row));
            Edge above = index == 0 ? before : Edge.to(available.get(index - 1).row.key);
            Edge below = index + 1 == available.size() ? after : Edge.to(available.get(index + 1).row.key);
            if (above != null) {
                graph.edge(options, Direction.UP, above);
            }
            if (below != null) {
                graph.edge(options, Direction.DOWN, below);
            }
            positions.put(options, new Positioning(Anchor.ROW_BOTTOM, null, false, row));
        }
    }

}
