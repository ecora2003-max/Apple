package tv.applemusic.navigation.compose;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import tv.applemusic.navigation.NavigationGraph;

/** Ordered focus targets of the shared native toolbar. */
public final class ComposeTabRow {
    public static final String ROUTE = "shared-top-native";
    public static final String SCOPE = "shared-tab-row";
    public static final String GROUP = "native-top";
    public static final String MENU = "menu";
    public static final String LEADING = "side:leading";
    public static final String LIBRARY_REFRESH = "side:library:refresh";
    public static final String NEW_PLAYLIST = "side:library:new-playlist";
    public static final String LIBRARY_EDIT_DONE = "side:library:edit-done";
    public static final String OVERFLOW = "side:overflow";
    private final NavigationGraph graph;

    public ComposeTabRow(List<String> nativeOrder, Set<String> enabled, String activeTab) {
        Objects.requireNonNull(nativeOrder);
        Objects.requireNonNull(enabled);
        Set<String> ids = new HashSet<>(nativeOrder);
        if (!isTab(activeTab) || ids.size() != nativeOrder.size()
                || !ids.containsAll(enabled) || !enabled.contains(activeTab)) {
            throw new IllegalArgumentException("Invalid native top-row snapshot");
        }
        List<NavigationGraph.Node> nodes = new ArrayList<>();
        for (String id : nativeOrder) {
            nodes.add(new NavigationGraph.Node(key(id), isTab(id) ? "TAB" : "TOP_ACTION", enabled.contains(id)));
        }
        graph = new NavigationGraph.Builder(ROUTE, SCOPE)
                .group(GROUP, NavigationGraph.Layout.HORIZONTAL, nodes, key(activeTab))
                .boundary(GROUP, NavigationGraph.Direction.LEFT, NavigationGraph.Edge.stop())
                .boundary(GROUP, NavigationGraph.Direction.RIGHT, NavigationGraph.Edge.stop())
                .entryItem(key(activeTab))
                .build();
    }

    public static List<String> order(boolean leading, List<String> center, List<String> trailing,
            boolean overflow) {
        return order(leadingActions(false, leading), center, trailing, overflow);
    }

    /** Back keeps its established place immediately before the native menu. */
    public static List<String> leadingActions(boolean refresh, boolean back) {
        List<String> actions = new ArrayList<>();
        if (refresh) actions.add(LIBRARY_REFRESH);
        if (back) actions.add(LEADING);
        return actions;
    }

    public static List<String> order(List<String> leading, List<String> center, List<String> trailing,
            boolean overflow) {
        List<String> result = new ArrayList<>(leading);
        result.addAll(center);
        result.addAll(trailing);
        if (overflow) result.add(OVERFLOW);
        return result;
    }

    /** Uses measured geometry only to arrange the already ordered native side controls. */
    public static Map<String, Double> sideCenters(double windowLeft, double windowRight,
            double rowLeft, double rowRight, double gap, double diameter, String leading, List<String> trailing) {
        return sideCentersForActions(windowLeft, windowRight, rowLeft, rowRight, gap, diameter,
                leading == null ? Collections.emptyList() : Collections.singletonList(leading), trailing);
    }

    public static Map<String, Double> sideCentersForActions(double windowLeft, double windowRight,
            double rowLeft, double rowRight, double gap, double diameter, List<String> leading,
            List<String> trailing) {
        if (!Double.isFinite(diameter) || diameter <= 0) return Collections.emptyMap();
        Map<String, Double> widths = new LinkedHashMap<>();
        for (String id : leading) widths.put(id, diameter);
        for (String id : trailing) widths.put(id, diameter);
        return sideCentersForActions(windowLeft, windowRight, rowLeft, rowRight, gap, widths, leading, trailing);
    }

    public static Map<String, Double> sideCenters(double windowLeft, double windowRight,
            double rowLeft, double rowRight, double gap, Map<String, Double> widths,
            String leading, List<String> trailing) {
        return sideCentersForActions(windowLeft, windowRight, rowLeft, rowRight, gap, widths,
                leading == null ? Collections.emptyList() : Collections.singletonList(leading), trailing);
    }

    /** Leading IDs are ordered left-to-right; place nearest to the row first on each side. */
    public static Map<String, Double> sideCentersForActions(double windowLeft, double windowRight,
            double rowLeft, double rowRight, double gap, Map<String, Double> widths,
            List<String> leading, List<String> trailing) {
        Map<String, Double> measured = mountedSideCenters(windowLeft, windowRight, rowLeft, rowRight, gap,
                widths, leading, trailing);
        return measured.size() == leading.size() + trailing.size() ? measured : Collections.emptyMap();
    }

    /** A not-yet-placed peer blocks only the farther targets on its own side. */
    static Map<String, Double> mountedSideCenters(double windowLeft, double windowRight,
            double rowLeft, double rowRight, double gap, Map<String, Double> widths,
            List<String> leading, List<String> trailing) {
        if (!Double.isFinite(windowLeft) || !Double.isFinite(windowRight) || !Double.isFinite(rowLeft)
                || !Double.isFinite(rowRight) || !Double.isFinite(gap) || gap < 0 || rowRight <= rowLeft
                || rowLeft < windowLeft || rowRight > windowRight) return Collections.emptyMap();
        Map<String, Double> positions = new LinkedHashMap<>();
        double edge = rowLeft;
        for (int i = leading.size() - 1; i >= 0; i--) {
            String id = leading.get(i);
            Double width = widths.get(id);
            if (width == null || !Double.isFinite(width) || width <= 0 || edge - gap - width < windowLeft
                    || positions.containsKey(id)) break;
            edge -= gap + width;
            positions.put(id, edge + width / 2);
        }
        edge = rowRight;
        for (String id : trailing) {
            Double width = widths.get(id);
            if (width == null || !Double.isFinite(width) || width <= 0 || edge + gap + width > windowRight
                    || positions.containsKey(id)) break;
            edge += gap;
            positions.put(id, edge + width / 2);
            edge += width;
        }
        return positions;
    }

    public static boolean isTab(String id) { return id != null && id.startsWith("tab:"); }
    public NavigationGraph graph() { return graph; }
    public static NavigationGraph.Key key(String id) { return new NavigationGraph.Key(GROUP, id); }
}
