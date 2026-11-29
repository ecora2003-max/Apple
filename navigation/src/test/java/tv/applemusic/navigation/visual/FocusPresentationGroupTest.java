package tv.applemusic.navigation.visual;

import java.util.Objects;

public final class FocusPresentationGroupTest {
    public static void main(String[] args) {
        FocusPresentationGroup group = new FocusPresentationGroup();
        Item a = new Item("a", group);
        Item b = new Item("b", group);
        group.context(true, true, false);
        a.focused = true;
        group.onNativeFocusChanged(a.item, true);
        equal(FocusStyle.FOCUSED_SCALE, a.presentation.visualScale);
        equal(FocusStyle.DIMMED_BRIGHTNESS, b.presentation.contentBrightness);
        a.enabled = false;
        group.refreshItem(a.item);
        equal(1.0, b.presentation.contentBrightness);
        a.enabled = true;
        group.refreshItem(a.item);
        equal(FocusStyle.DIMMED_BRIGHTNESS, b.presentation.contentBrightness);
        a.focused = false;
        b.focused = true;
        group.onNativeFocusChanged(b.item, true);
        group.onNativeFocusChanged(a.item, false); // late loss from previous component
        equal(FocusStyle.FOCUSED_SCALE, b.presentation.visualScale);
        equal(FocusStyle.DIMMED_BRIGHTNESS, a.presentation.contentBrightness);

        group.unbind(b.item);
        b.binding.detach(b.item);
        group.onNativeFocusChanged(b.item, true); // disposed callback
        equal(1.0, a.presentation.contentBrightness);

        a.focused = true;
        group.onNativeFocusChanged(a.item, true);
        group.context(false, true, false);
        equal(1.0, a.presentation.visualScale);
        equal(1.0, a.presentation.contentBrightness);
        // Some frameworks retain real focus across temporary disabled state.
        a.focused = false;
        group.onNativeFocusChanged(a.item, false);
        Item c = new Item("c", group);
        group.context(true, true, false);
        a.enabled = false;
        a.focused = true;
        group.onNativeFocusChanged(a.item, true);
        equal(1.0, c.presentation.contentBrightness);
        a.enabled = true;
        group.refreshItem(a.item);
        equal(FocusStyle.DIMMED_BRIGHTNESS, c.presentation.contentBrightness);
        System.out.println("FocusPresentationGroupTest: 5 native-state group model scenarios passed");
    }

    private static final class Item implements NativeFocusBinding.Component {
        final NativeFocusBinding binding = new NativeFocusBinding(this);
        final NativeFocusBinding.Item item;
        FocusStyle.Presentation presentation;
        boolean focused;
        boolean enabled = true;

        Item(String id, FocusPresentationGroup group) {
            item = binding.bind("route", "scope", "shelf", id, FocusStyle.Role.MEDIA);
            group.bind(item, (peer, active, tv, reduced) -> binding.present(item, peer, active, tv, reduced));
        }

        @Override public FocusStyle.State readNativeState(NativeFocusBinding.Item item) {
            return new FocusStyle.State(true, enabled, true, focused, false, false, false, false, false);
        }
        @Override public void present(FocusStyle.Presentation value) { presentation = value; }
        @Override public void clearPresentation() { presentation = null; }
    }

    private static void equal(Object expected, Object actual) {
        if (!Objects.equals(expected, actual)) throw new AssertionError(expected + " != " + actual);
    }
}
