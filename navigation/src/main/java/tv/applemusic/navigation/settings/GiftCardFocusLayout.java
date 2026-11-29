package tv.applemusic.navigation.settings;

import java.util.Arrays;

import tv.applemusic.navigation.NavigationGraph;

/** Native dialog order: top close, code field, and the conditional redeem button. */
public final class GiftCardFocusLayout {
    public static final String GROUP = "gift-card";
    public static final NavigationGraph.Key CLOSE = new NavigationGraph.Key(GROUP, "close");
    public static final NavigationGraph.Key EDITOR = new NavigationGraph.Key(GROUP, "editor");
    public static final NavigationGraph.Key REDEEM = new NavigationGraph.Key(GROUP, "redeem");

    private GiftCardFocusLayout() {}

    public static NavigationGraph graph(boolean available) {
        return new NavigationGraph.Builder(GROUP, GROUP)
                .group(GROUP, NavigationGraph.Layout.VERTICAL, Arrays.asList(
                        new NavigationGraph.Node(CLOSE, "ACTION", true),
                        new NavigationGraph.Node(EDITOR, "TEXT_FIELD", true),
                        new NavigationGraph.Node(REDEEM, "PRIMARY_FILLED", available)), EDITOR)
                .entryItem(EDITOR).build();
    }
}
