package tv.applemusic.navigation.player;

import java.util.ArrayList;
import java.util.List;

import tv.applemusic.navigation.NavigationGraph;

/** The original sleep timer options in native Epoxy model sequence. */
final class SleepTimerNavigation {
    static final String ROUTE = "sleep-timer";
    static final String SCOPE = "sleep-timer-dialog";
    static final String OPTIONS = "sleep-timer-options";

    static final class Option {
        final NavigationGraph.Key key;
        final boolean current;
        final boolean available;

        Option(String originalEnumName, boolean current, boolean available) {
            key = new NavigationGraph.Key(OPTIONS, originalEnumName);
            this.current = current;
            this.available = available;
        }
    }

    static NavigationGraph graph(List<Option> options) {
        List<NavigationGraph.Node> nodes = new ArrayList<>();
        NavigationGraph.Key preferred = null;
        for (Option option : options) {
            nodes.add(new NavigationGraph.Node(option.key, "sleep-timer-option", option.available));
            if (option.current && option.available) preferred = option.key;
        }
        return new NavigationGraph.Builder(ROUTE, SCOPE)
                .group(OPTIONS, NavigationGraph.Layout.VERTICAL, nodes, preferred)
                .build();
    }

    private SleepTimerNavigation() {}
}
