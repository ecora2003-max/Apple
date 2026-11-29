package tv.applemusic.navigation.compose;

import java.util.Arrays;
import java.util.HashSet;

import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.input.InputRouter;

public final class ComposeTabRowTest {
    public static void main(String[] args) {
        // Native menu plus arbitrary model order; disabled nodes are not directional targets.
        ComposeTabRow row = new ComposeTabRow(Arrays.asList("menu", "tab:HOME", "tab:NEW", "tab:RADIO"),
                new HashSet<>(Arrays.asList("menu", "tab:HOME", "tab:RADIO")), "tab:HOME");
        check(row.graph().move(ComposeTabRow.key("tab:HOME"), NavigationGraph.Direction.RIGHT, false,
                group -> null).node.key.equals(ComposeTabRow.key("tab:RADIO")));
        check(row.graph().move(ComposeTabRow.key("tab:HOME"), NavigationGraph.Direction.LEFT, false,
                group -> null).node.key.equals(ComposeTabRow.key("menu")));
        check(row.owns(InputRouter.Key.OK, ComposeTabRow.key("tab:HOME")));
        check(row.owns(InputRouter.Key.RIGHT, ComposeTabRow.key("tab:HOME")));
        check(!row.owns(InputRouter.Key.RIGHT, ComposeTabRow.key("tab:RADIO")));
        check(!row.owns(InputRouter.Key.LEFT, ComposeTabRow.key("menu")));
        check(!row.owns(InputRouter.Key.DOWN, ComposeTabRow.key("tab:HOME")));
        check(!row.owns(InputRouter.Key.UP, ComposeTabRow.key("tab:HOME")));
        check(!row.owns(InputRouter.Key.OK, ComposeTabRow.key("tab:NEW")));
        System.out.println("Compose top row: 9 assertions passed");
    }

    private static void check(boolean value) {
        if (!value) throw new AssertionError("Native Compose tab row");
    }
}
