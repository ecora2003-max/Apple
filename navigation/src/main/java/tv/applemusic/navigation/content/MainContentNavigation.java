package tv.applemusic.navigation.content;

import static tv.applemusic.navigation.content.ContentSections.action;
import static tv.applemusic.navigation.content.ContentSections.add;
import static tv.applemusic.navigation.content.ContentSections.block;
import static tv.applemusic.navigation.content.ContentSections.connect;
import static tv.applemusic.navigation.content.ContentSections.group;
import static tv.applemusic.navigation.content.ContentSections.lastAvailable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

import tv.applemusic.navigation.NavigationGraph.Builder;
import tv.applemusic.navigation.NavigationGraph.Edge;
import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationGraph.Layout;
import tv.applemusic.navigation.NavigationGraph.Node;
import tv.applemusic.navigation.content.ContentSections.Anchor;
import tv.applemusic.navigation.content.ContentSections.Block;
import tv.applemusic.navigation.content.ContentSections.Entry;
import tv.applemusic.navigation.content.ContentSections.Positioning;
import tv.applemusic.navigation.content.ContentSections.Section;

/** Registers native model groups for the Library, Home, New and Radio content zones. */
public final class MainContentNavigation {
    private MainContentNavigation() {}

    public static final class Assembly {
        /** Use this on the shared toolbar and miniplayer to return to the saved Main state. */
        public final Edge restoreContent;
        public final Map<Key, Positioning> positions;

        private Assembly(Edge restoreContent, Map<Key, Positioning> positions) {
            this.restoreContent = restoreContent;
            this.positions = Collections.unmodifiableMap(positions);
        }
    }

    /**
     * Categories and artwork come from their native ordered models. The optional
     * search or filter header is a real focusable action above both groups.
     */
    public static Assembly registerLibrary(Builder graph, String mainZone, Node searchHeader,
            List<Node> categories, List<Node> artwork, Key activeTab, Edge player) {
        Map<Key, Positioning> positions = new LinkedHashMap<>();
        Section header = action(graph, searchHeader, Anchor.ENSURE_VISIBLE, null, positions);
        Section categoryList = group(graph, Layout.VERTICAL, categories, null,
                Entry.REMEMBERED, Entry.REMEMBERED,
                new Positioning(Anchor.ENSURE_VISIBLE, null, false), positions);
        Section grid = group(graph, Layout.GRID, artwork, null, Entry.REMEMBERED, Entry.REMEMBERED,
                new Positioning(Anchor.ARTWORK_CENTER, null, false), positions);

        List<Section> sections = new ArrayList<>();
        add(sections, header);
        add(sections, categoryList);
        add(sections, grid);
        Node lastCategory = lastAvailable(categories);
        Edge resetLibrary = lastCategory == null ? null : Edge.toStart(lastCategory.key);
        return assemble(graph, mainZone, sections, header, activeTab, player, positions,
                section -> section == grid ? resetLibrary : null);
    }

    /**
     * Feed sections arrive in the order supplied by the bound model. A shelf's
     * clickable title is an independent node within its shared visual group.
     */
    public static Assembly registerFeed(Builder graph, String mainZone, Node fixedHeader,
            List<Block> blocks, Key activeTab, Edge player) {
        Map<Key, Positioning> positions = new LinkedHashMap<>();
        Section header = action(graph, fixedHeader, Anchor.ENSURE_VISIBLE, null, positions);
        List<Section> sections = new ArrayList<>();
        add(sections, header);
        for (Block block : blocks) {
            add(sections, block(graph, block, positions));
        }
        return assemble(graph, mainZone, sections, header, activeTab, player, positions,
                section -> null);
    }

    private static Assembly assemble(Builder graph, String mainZone, List<Section> sections,
            Section fixedHeader, Key activeTab, Edge player, Map<Key, Positioning> positions,
            Function<Section, Edge> specialUp) {
        if (sections.isEmpty()) {
            if (activeTab != null) {
                graph.entryItem(activeTab);
            }
            return new Assembly(Edge.stop(), positions);
        }

        Edge top = activeTab == null ? null : Edge.to(activeTab);
        Edge heldUp = fixedHeader == null ? top : fixedHeader.enterFromAbove;
        List<String> groups = new ArrayList<>();
        for (int index = 0; index < sections.size(); index++) {
            Section section = sections.get(index);
            Edge above = specialUp.apply(section);
            if (above == null) {
                above = index == 0 ? top : sections.get(index - 1).enterFromBelow;
            }
            Edge below = index + 1 < sections.size() ? sections.get(index + 1).enterFromAbove : null;
            connect(graph, section, above, below, section == fixedHeader ? null : heldUp, player);
            groups.add(section.firstGroup);
            if (!section.firstGroup.equals(section.lastGroup)) {
                groups.add(section.lastGroup);
            }
        }

        String firstGroup = sections.get(0).first.group;
        graph.entryGroup(firstGroup);
        graph.rememberZone(mainZone, groups);
        return new Assembly(Edge.returnTo(mainZone, firstGroup), positions);
    }
}
