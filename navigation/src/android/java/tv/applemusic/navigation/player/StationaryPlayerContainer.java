package tv.applemusic.navigation.player;

import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;
import tv.applemusic.navigation.RegisteredComponentAdapter;

/** Fully inflated native player controls have no index materialization or scroll motion. */
final class StationaryPlayerContainer implements RegisteredComponentAdapter.Container {
    @Override
    public void materialize(int index, FocusController.Request request, Consumer<Boolean> ready) {
        ready.accept(false);
    }

    @Override
    public void cancel(FocusController.Request request) {}

    @Override
    public void position(RegisteredComponentAdapter.Control control, FocusController.Request request,
            Consumer<RegisteredComponentAdapter.Plan> ready) {
        ready.accept(new RegisteredComponentAdapter.Plan(null, null, false));
    }

    @Override
    public int offset() {
        return 0;
    }
}
