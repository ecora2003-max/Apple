package tv.applemusic.navigation.settings;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Models the original LazyColumn slots. Noninteractive rows still occupy an index. */
public final class SettingsListOrder {
    public static final String UNBOUND_ACTION = "";

    private SettingsListOrder() {}

    public static final class Row {
        public final String identity;
        public final int index, precedingBarriers;
        Row(String identity, int index, int precedingBarriers) {
            this.identity = identity;
            this.index = index;
            this.precedingBarriers = precedingBarriers;
        }
    }

    public static List<Row> actions(boolean title, boolean leading, List<? extends Slot> sections) {
        Map<String, Integer> occurrences = new HashMap<>();
        for (Slot section : sections) {
            for (String role : section.roles) if (role != null) occurrences.merge(role, 1, Integer::sum);
        }
        int index = (title ? 1 : 0) + (leading ? 1 : 0);
        List<Row> order = new ArrayList<>();
        int barriers = 0;
        for (Slot section : sections) {
            if (section.group) index++; // Native section header, even with a null title.
            for (String role : section.roles) {
                if (role != null) {
                    if (UNBOUND_ACTION.equals(role) || occurrences.get(role) != 1) barriers++;
                    else order.add(new Row(role, index, barriers));
                }
                index++;
            }
            if (section.group) index += section.footer ? 2 : 1; // optional footnote and mandatory gap
        }
        return Collections.unmodifiableList(order);
    }

    public static final class Slot {
        final boolean group, footer;
        final List<String> roles;
        public Slot(boolean group, boolean footer, Collection<String> roles) {
            this.group = group;
            this.footer = footer;
            this.roles = new ArrayList<>(roles);
        }
    }
}
