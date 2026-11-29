package tv.applemusic.navigation.settings;

import tv.applemusic.navigation.NavigationGraph;

import static tv.applemusic.navigation.NavigationGraph.Direction.DOWN;
import static tv.applemusic.navigation.NavigationGraph.Direction.LEFT;
import static tv.applemusic.navigation.NavigationGraph.Direction.UP;
import static tv.applemusic.navigation.settings.GiftCardFocusLayout.CLOSE;
import static tv.applemusic.navigation.settings.GiftCardFocusLayout.EDITOR;
import static tv.applemusic.navigation.settings.GiftCardFocusLayout.REDEEM;

public final class GiftCardFocusLayoutTest {
    public static void main(String[] args) {
        NavigationGraph blank = GiftCardFocusLayout.graph(false);
        assert blank.entry(group -> null).key.equals(EDITOR);
        assert blank.move(EDITOR, UP, false, group -> null).node.key.equals(CLOSE);
        assert blank.move(EDITOR, DOWN, false, group -> null) == null;
        assert blank.available(REDEEM) == null;

        NavigationGraph enabled = GiftCardFocusLayout.graph(true);
        assert enabled.move(EDITOR, DOWN, false, group -> null).node.key.equals(REDEEM);
        assert enabled.move(REDEEM, UP, false, group -> null).node.key.equals(EDITOR);
        assert enabled.move(EDITOR, LEFT, false, group -> null) == null;
        System.out.println("GiftCardFocusLayoutTest passed (native layout and validation availability)");
    }
}
