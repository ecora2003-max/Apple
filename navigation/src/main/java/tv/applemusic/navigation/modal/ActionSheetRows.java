package tv.applemusic.navigation.modal;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.RegisteredComponentAdapter;

/** Ordered commands from the pinned native list, with the real Recycler adapter indices. */
final class ActionSheetRows {
    static final String GROUP = "action-sheet-rows";

    static final class Row {
        final Object command;
        final NavigationGraph.Key key;
        final boolean enabled;

        Row(Enum<?> command, boolean enabled) {
            this(command, command.name(), enabled);
        }

        Row(Object command, String nativeId, boolean enabled) {
            this.command = Objects.requireNonNull(command);
            key = new NavigationGraph.Key(GROUP, nativeId);
            this.enabled = enabled;
        }
    }

    private final List<Row> rows;
    final int firstCommandIndex;
    private final Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots;

    ActionSheetRows(List<Row> rows) { this(rows, 0); }

    ActionSheetRows(List<Row> rows, int firstCommandIndex) {
        if (firstCommandIndex < 0 || firstCommandIndex > 1) throw new IllegalArgumentException("Native header count");
        this.firstCommandIndex = firstCommandIndex;
        this.rows = Collections.unmodifiableList(new ArrayList<>(rows));
        Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> byKey = new LinkedHashMap<>();
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            if (byKey.put(row.key, new RegisteredComponentAdapter.Slot(GROUP, firstCommandIndex + index)) != null) {
                throw new IllegalArgumentException("Ambiguous native action identity");
            }
        }
        slots = Collections.unmodifiableMap(byKey);
    }

    NavigationGraph graph(String route, String scope) {
        List<NavigationGraph.Node> nodes = new ArrayList<>();
        for (Row row : rows) {
            nodes.add(new NavigationGraph.Node(row.key, "action", row.enabled));
        }
        return new NavigationGraph.Builder(route, scope)
                .group(GROUP, NavigationGraph.Layout.VERTICAL, nodes, null)
                .entryGroup(GROUP)
                .build();
    }

    Row at(int index) {
        int command = index - firstCommandIndex;
        return command < 0 || command >= rows.size() ? null : rows.get(command);
    }

    Map<NavigationGraph.Key, RegisteredComponentAdapter.Slot> slots() { return slots; }

    boolean matches(ActionSheetRows next) {
        if (firstCommandIndex != next.firstCommandIndex || next.rows.size() != rows.size()) return false;
        for (int index = 0; index < rows.size(); index++) {
            Row row = rows.get(index);
            Row other = next.rows.get(index);
            if (row.command != other.command || row.enabled != other.enabled) return false;
        }
        return true;
    }
}
