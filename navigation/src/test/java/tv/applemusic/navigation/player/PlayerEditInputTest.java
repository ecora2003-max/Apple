package tv.applemusic.navigation.player;

import tv.applemusic.navigation.input.InputRouter;
import tv.applemusic.navigation.input.InputRouter.Gesture;
import tv.applemusic.navigation.input.InputRouter.Key;
import tv.applemusic.navigation.input.InputRouter.Phase;
import tv.applemusic.navigation.input.InputRouter.Policy;
import tv.applemusic.navigation.mode.NativeEditMode;

public final class PlayerEditInputTest {
    public static void main(String[] args) {
        NativeEditMode edit = new NativeEditMode();
        FakeEdit binding = new FakeEdit();
        int[] normal = {0};
        InputRouter.Target navigation = new InputRouter.Target() {
            @Override public Policy policy(Key key) {
                if (key.isDirection()) return Policy.REPEAT;
                return key == Key.OK ? Policy.PRESS : Policy.DELEGATE;
            }

            @Override public void onInput(Key key, Gesture gesture, int repeats, long held) {
                normal[0]++;
                if (key == Key.OK) assert edit.begin(binding, NativeEditMode.Rules.reorder(120));
            }
        };
        InputRouter router = new InputRouter();
        router.setContext(new InputRouter.Context(
                new InputRouter.Scope(navigation, new PlayerEditInput(navigation, edit)), null));

        assert router.handle(Key.RIGHT, Phase.DOWN, 0);
        assert router.handle(Key.RIGHT, Phase.UP, 1);
        assert normal[0] == 1 && binding.index == 1;
        assert !router.handle(Key.BACK, Phase.DOWN, 2);
        assert router.handle(Key.OK, Phase.DOWN, 3);
        assert router.handle(Key.OK, Phase.UP, 4);
        assert normal[0] == 2 && edit.isActive();
        assert router.handle(Key.DOWN, Phase.DOWN, 5);
        assert binding.index == 2 && normal[0] == 2;
        assert router.handle(Key.BACK, Phase.DOWN, 6);
        assert router.handle(Key.BACK, Phase.UP, 7);
        assert !edit.isActive() && binding.index == 1;
        assert router.handle(Key.DOWN, Phase.REPEAT, 200);
        assert router.handle(Key.DOWN, Phase.UP, 201);
        assert binding.index == 1 && normal[0] == 2;
        assert router.handle(Key.DOWN, Phase.DOWN, 202);
        assert router.handle(Key.DOWN, Phase.UP, 203);
        assert normal[0] == 3;
        System.out.println("PlayerEditInputTest passed.");
    }

    private static final class FakeEdit implements NativeEditMode.Binding {
        private long index = 1;

        @Override public NativeEditMode.Semantics semantics() {
            return NativeEditMode.Semantics.NATIVE_PREVIEW;
        }

        @Override public NativeEditMode.Snapshot snapshot() {
            return new NativeEditMode.Snapshot("queue", "track:1", 1, index, 0, 2);
        }

        @Override public NativeEditMode.Snapshot begin(NativeEditMode.Snapshot expected) { return snapshot(); }

        @Override public NativeEditMode.Snapshot change(NativeEditMode.Snapshot expected, long target) {
            index = target;
            return snapshot();
        }

        @Override public boolean rollbackPreview(NativeEditMode.Snapshot expected) {
            index = 1;
            return true;
        }

        @Override public void end(NativeEditMode.Exit reason) {}
    }
}
