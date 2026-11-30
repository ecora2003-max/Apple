package tv.applemusic.navigation.modal;

import java.util.Arrays;
import java.util.Collections;
import java.util.function.Consumer;

import tv.applemusic.navigation.BoundNavigationSession;
import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.NavigationGraph;
import tv.applemusic.navigation.NavigationHistory;
import tv.applemusic.navigation.input.InputRouter;

public final class ActionSheetRowsTest {
    private enum Command { REPORT, EDIT, SORT, SHARE }

    public static void main(String[] args) {
        ordersByNativeModelAndSkipsDisabledRows();
        mediaHeaderAndDisabledActionAreSkippedOnOpen();
        tracksCommandIdentityAcrossPositionChanges();
        restoresBySurvivingCommandWhenOriginDisappears();
        leavesBackToNativeDialogAndActivatesOncePerPress();
        rejectsAmbiguousCommandsAndDoesNotInventAnEmptyEntry();
        delegatesWhenNoEnabledTargetRemains();
        System.out.println("ActionSheetRowsTest: 7 native modal model scenarios passed");
    }

    private static void ordersByNativeModelAndSkipsDisabledRows() {
        ActionSheetRows rows = rows(row(Command.SHARE, false), row(Command.SORT, true),
                row(Command.EDIT, false), row(Command.REPORT, true));
        NavigationGraph graph = rows.graph("sheet", "dialog");
        NavigationGraph.Node first = graph.entry(group -> null);
        assert first.key.equals(key(Command.SORT));
        assert rows.slots().get(first.key).index == 1;
        assert graph.move(first.key, NavigationGraph.Direction.DOWN, false, group -> null).node.key
                .equals(key(Command.REPORT));
        assert graph.move(first.key, NavigationGraph.Direction.LEFT, false, group -> null) == null;
        assert graph.move(first.key, NavigationGraph.Direction.RIGHT, false, group -> null) == null;
    }

    private static void mediaHeaderAndDisabledActionAreSkippedOnOpen() {
        ActionSheetRows sheet = new ActionSheetRows(Arrays.asList(row(Command.REPORT, false),
                row(Command.EDIT, true), row(Command.SORT, true)), 1);
        assert sheet.at(0) == null && sheet.at(1).command == Command.REPORT;
        assert sheet.slots().get(key(Command.EDIT)).index == 2;
        assert !sheet.matches(rows(row(Command.REPORT, false), row(Command.EDIT, true), row(Command.SORT, true)));
        Fixture fixture = new Fixture();
        BoundNavigationSession session = new BoundNavigationSession();
        session.suspend();
        BoundNavigationSession.Scope scope = session.enter(sheet.graph("sheet", "dialog"), fixture, null, null, null);
        session.resume();
        assert session.focus().confirmedFocus().equals(key(Command.EDIT));
        assert fixture.activations == 0;
        session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10);
        session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.UP, 40);
        assert session.focus().confirmedFocus().equals(key(Command.SORT));
        session.update(scope, sheet.graph("sheet", "dialog"));
        assert session.focus().confirmedFocus().equals(key(Command.SORT));
        assert fixture.activations == 0;
    }

    private static void tracksCommandIdentityAcrossPositionChanges() {
        ActionSheetRows initial = rows(row(Command.EDIT, true), row(Command.REPORT, true));
        ActionSheetRows reordered = rows(row(Command.REPORT, true), row(Command.EDIT, true));
        assert !initial.matches(reordered);
        assert !initial.matches(rows(row(Command.EDIT, false), row(Command.REPORT, true)));
        assert initial.matches(rows(row(Command.EDIT, true), row(Command.REPORT, true)));
        assert initial.slots().get(key(Command.EDIT)).index == 0;
        assert reordered.slots().get(key(Command.EDIT)).index == 1;
        NavigationGraph oldGraph = initial.graph("sheet", "dialog");
        NavigationGraph nextGraph = reordered.graph("sheet", "dialog");
        assert nextGraph.restore(oldGraph.cursor(key(Command.EDIT)), ignored -> null).key
                .equals(key(Command.EDIT));
    }

    private static void restoresBySurvivingCommandWhenOriginDisappears() {
        NavigationGraph original = rows(row(Command.EDIT, true), row(Command.SORT, true),
                row(Command.REPORT, true), row(Command.SHARE, true)).graph("sheet", "dialog");
        NavigationGraph current = rows(row(Command.EDIT, true), row(Command.SHARE, true))
                .graph("sheet", "dialog");
        NavigationHistory.Frame origin = new NavigationHistory.Frame(original, null,
                key(Command.SORT), Collections.emptyMap());
        assert origin.matches(current);
        assert !origin.matches(rows(row(Command.EDIT, true)).graph("other", "dialog"));
        assert current.restore(origin.focus, group -> null).key.equals(key(Command.SHARE));
    }

    private static void leavesBackToNativeDialogAndActivatesOncePerPress() {
        NavigationGraph graph = rows(row(Command.EDIT, true), row(Command.SORT, true)).graph("sheet", "dialog");
        Fixture fixture = new Fixture();
        BoundNavigationSession session = new BoundNavigationSession();
        session.enter(graph, fixture, null, null, null);
        assert session.focus().confirmedFocus().equals(key(Command.EDIT));
        assert fixture.activations == 0;
        assert !session.router().handle(InputRouter.Key.BACK, InputRouter.Phase.DOWN, 20);
        assert !session.router().handle(InputRouter.Key.BACK, InputRouter.Phase.UP, 30);
        assert session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 40);
        assert fixture.activations == 1;
        assert session.router().handle(InputRouter.Key.OK, InputRouter.Phase.REPEAT, 70);
        assert session.router().handle(InputRouter.Key.OK, InputRouter.Phase.UP, 90);
        assert fixture.activations == 1;
        session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 110);
        session.suspend();
        assert session.router().handle(InputRouter.Key.OK, InputRouter.Phase.REPEAT, 115);
        assert session.router().handle(InputRouter.Key.OK, InputRouter.Phase.UP, 120);
        assert fixture.activations == 2;
    }

    private static void rejectsAmbiguousCommandsAndDoesNotInventAnEmptyEntry() {
        boolean rejected = false;
        try { rows(row(Command.EDIT, true), row(Command.EDIT, false)); }
        catch (IllegalArgumentException expected) { rejected = true; }
        assert rejected;
        assert rows().graph("sheet", "dialog").entry(group -> null) == null;
        assert rows(row(Command.EDIT, false)).graph("sheet", "dialog").entry(group -> null) == null;
    }

    private static void delegatesWhenNoEnabledTargetRemains() {
        BoundNavigationSession session = new BoundNavigationSession();
        NavigationGraph disabled = rows(row(Command.EDIT, false)).graph("sheet", "dialog");
        Fixture fixture = new Fixture();
        BoundNavigationSession.Scope scope = session.enter(disabled, fixture, null, null, null);
        assert session.focus().logicalFocus() == null;
        assert !session.router().handle(InputRouter.Key.DOWN, InputRouter.Phase.DOWN, 10);
        assert !session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 20);
        session.update(scope, rows(row(Command.EDIT, true)).graph("sheet", "dialog"));
        assert session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 30);
        session.update(scope, disabled);
        assert session.router().handle(InputRouter.Key.OK, InputRouter.Phase.UP, 40);
        assert !session.router().handle(InputRouter.Key.OK, InputRouter.Phase.DOWN, 50);
        assert fixture.activations == 1;
    }

    private static final class Fixture implements FocusController.Adapter {
        int activations;
        @Override public FocusController.FocusResult tryFocus(FocusController.Request request) {
            return FocusController.FocusResult.CONFIRMED;
        }

        @Override public void materialize(FocusController.Request request, Consumer<Boolean> ready) {
            throw new AssertionError("Fixture target is synchronous");
        }

        @Override public void position(FocusController.Request request) {}
        @Override public void cancel(FocusController.Request request) {}
        @Override public void targetUnavailable(FocusController.Request request) {}

        @Override public boolean activate(NavigationGraph.Node node) {
            activations++;
            return true;
        }
    }

    private static ActionSheetRows rows(ActionSheetRows.Row... rows) {
        return new ActionSheetRows(Arrays.asList(rows));
    }

    private static ActionSheetRows.Row row(Command command, boolean enabled) {
        return new ActionSheetRows.Row(command, enabled);
    }

    private static NavigationGraph.Key key(Command command) {
        return new NavigationGraph.Key(ActionSheetRows.GROUP, command.name());
    }
}
