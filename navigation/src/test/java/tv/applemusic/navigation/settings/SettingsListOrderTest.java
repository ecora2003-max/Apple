package tv.applemusic.navigation.settings;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class SettingsListOrderTest {
    public static void main(String[] args) {
        List<SettingsListOrder.Row> actions = SettingsListOrder.actions(true, true, Arrays.asList(
                new SettingsListOrder.Slot(true, true, Arrays.asList("first", null, "second")),
                new SettingsListOrder.Slot(false, false, Collections.singletonList("third")),
                new SettingsListOrder.Slot(true, false, Collections.singletonList("fourth"))));
        assert actions.size() == 4;
        assertAction(actions, 0, "first", 3, 0);
        assertAction(actions, 1, "second", 5, 0);
        assertAction(actions, 2, "third", 8, 0);
        assertAction(actions, 3, "fourth", 10, 0);

        List<SettingsListOrder.Row> crossfade = SettingsListOrder.actions(true, false,
                Collections.singletonList(new SettingsListOrder.Slot(true, false,
                        Arrays.asList("off", "manual", SettingsListOrder.UNBOUND_ACTION, "automatic"))));
        assert crossfade.size() == 3;
        assertAction(crossfade, 1, "manual", 3, 0);
        assertAction(crossfade, 2, "automatic", 5, 1);

        List<SettingsListOrder.Row> boundRange = SettingsListOrder.actions(true, false,
                Collections.singletonList(new SettingsListOrder.Slot(true, false,
                        Arrays.asList("off", "manual", "duration", "automatic"))));
        assert boundRange.size() == 4;
        assertAction(boundRange, 2, "duration", 4, 0);
        assertAction(boundRange, 3, "automatic", 5, 0);

        List<SettingsListOrder.Row> duplicate = SettingsListOrder.actions(false, false,
                Collections.singletonList(new SettingsListOrder.Slot(true, false,
                        Arrays.asList("similar", "unambiguous", "similar", "last"))));
        assert duplicate.size() == 2;
        assertAction(duplicate, 0, "unambiguous", 2, 1);
        assertAction(duplicate, 1, "last", 4, 2);
        System.out.println("SettingsListOrderTest passed (4 native order scenarios)");
    }

    private static void assertAction(List<SettingsListOrder.Row> rows, int ordinal, String key, int index, int barriers) {
        SettingsListOrder.Row action = rows.get(ordinal);
        assert action.identity.equals(key);
        assert action.index == index;
        assert action.precedingBarriers == barriers;
    }
}
