package tv.applemusic.navigation.player;

import java.util.List;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationGraph.Direction;

public final class SleepTimerNavigationTest {
    public static void main(String[] args) {
        entersFirstAvailableWithoutChangingSelection();
        retainsStableOptionsWhenModelChanges();
        System.out.println("SleepTimerNavigationTest passed (2 scenarios)");
    }

    private static void entersFirstAvailableWithoutChangingSelection() {
        SleepTimerNavigation.Option off = option("OFF", false);
        SleepTimerNavigation.Option fifteen = option("FIFTEEN_MINUTES", true);
        SleepTimerNavigation.Option hour = option("ONE_HOUR", false);
        SleepTimerNavigation.Option disabled = new SleepTimerNavigation.Option("UNAVAILABLE", false, false);
        NavigationGraph graph = SleepTimerNavigation.graph(List.of(disabled, off, fifteen, hour));
        assert graph.entry(group -> null).key.equals(off.key);
        assert graph.move(fifteen.key, Direction.DOWN, false, group -> null).node.key.equals(hour.key);
        assert graph.move(fifteen.key, Direction.LEFT, false, group -> null) == null;
        assert fifteen.current && !hour.current;
    }

    private static void retainsStableOptionsWhenModelChanges() {
        SleepTimerNavigation.Option off = option("OFF", false);
        SleepTimerNavigation.Option container = option("END_OF_CONTAINER", true);
        SleepTimerNavigation.Option hour = option("ONE_HOUR", false);
        NavigationGraph original = SleepTimerNavigation.graph(List.of(off, container, hour));
        NavigationGraph updated = SleepTimerNavigation.graph(List.of(off, hour));
        assert updated.restore(original.cursor(hour.key), group -> null).key.equals(hour.key);
        assert updated.restore(original.cursor(container.key), group -> null).key.equals(hour.key);
    }

    private static SleepTimerNavigation.Option option(String name, boolean selected) {
        return new SleepTimerNavigation.Option(name, selected, true);
    }
}
