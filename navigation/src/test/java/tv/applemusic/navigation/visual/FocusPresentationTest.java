package tv.applemusic.navigation.visual;

import tv.applemusic.navigation.visual.FocusStyle.Highlight;
import tv.applemusic.navigation.visual.FocusStyle.Presentation;
import tv.applemusic.navigation.visual.FocusStyle.Role;
import tv.applemusic.navigation.visual.FocusStyle.State;
import tv.applemusic.navigation.visual.NativeFocusBinding.Item;

/** Exercises the presentation contract on simulated native components. */
public final class FocusPresentationTest {
    private static final State IDLE = state(false, false, false, false);
    private static final State FOCUSED = state(true, false, false, false);

    private FocusPresentationTest() {}

    public static void main(String[] args) {
        focusesThroughEachRole();
        dimsOnlyTheAffectedNativeGroup();
        keepsOriginalStateWhileFocusMoves();
        ignoresOldComponentBindingsAfterReuse();
        showsBubbleFromNativeTabState();
        retargetsBubbleFromItsCurrentFrame();
        System.out.println("Focus presentation fixtures passed");
    }

    private static void focusesThroughEachRole() {
        for (Role role : Role.values()) {
            FakeComponent component = new FakeComponent(FOCUSED);
            Item item = component.bind("group", role.toString(), role);
            Presentation style = component.update(item, null);
            if (role == Role.PRIMARY_FILLED || role == Role.MEDIA) {
                equal(Highlight.NONE, style.highlight);
                equal(FocusStyle.FOCUSED_SCALE, style.visualScale);
            } else if (role == Role.STATIC || role == Role.PLACEHOLDER) {
                equal(Highlight.NONE, style.highlight);
                equal(1.0, style.visualScale);
            } else {
                equal(role == Role.TAB ? Highlight.TAB_BUBBLE : Highlight.NATIVE_GRAY_FILL,
                        style.highlight);
                equal(1.0, style.visualScale);
            }
        }
    }

    private static void dimsOnlyTheAffectedNativeGroup() {
        FakeComponent focusedMedia = new FakeComponent(FOCUSED);
        Item media = focusedMedia.bind("shelf", "card", Role.MEDIA);
        FakeComponent playingMedia = new FakeComponent(state(false, true, true, false));
        Item sibling = playingMedia.bind("shelf", "playing-card", Role.MEDIA);
        Presentation dimmed = playingMedia.update(sibling, media);
        equal(FocusStyle.DIMMED_BRIGHTNESS, dimmed.contentBrightness);
        equal(true, dimmed.nativeState.active);
        equal(true, dimmed.nativeState.selected);

        FakeComponent title = new FakeComponent(IDLE);
        Item heading = title.bind("shelf", "heading", Role.LINK);
        equal(1.0, title.update(heading, media).contentBrightness);

        FakeComponent differentScope = new FakeComponent(IDLE);
        Item modal = differentScope.binding.bind("album", "modal", "shelf", "entry", Role.MEDIA);
        equal(1.0, differentScope.update(modal, media).contentBrightness);

        FakeComponent primary = new FakeComponent(FOCUSED);
        Item play = primary.bind("actions", "play", Role.PRIMARY_FILLED);
        FakeComponent mediumAction = new FakeComponent(IDLE);
        Item shuffle = mediumAction.bind("actions", "shuffle", Role.ACTION);
        equal(FocusStyle.DIMMED_BRIGHTNESS, mediumAction.update(shuffle, play).contentBrightness);
        equal(1.0, playingMedia.update(sibling, play).contentBrightness);

        focusedMedia.state = IDLE;
        equal(1.0, playingMedia.update(sibling, media).contentBrightness);
    }

    private static void keepsOriginalStateWhileFocusMoves() {
        FakeComponent action = new FakeComponent(new State(true, true, true, true, true, false,
                true, true, false));
        Item download = action.bind("toolbar", "cancel-download", Role.TOP_ACTION);
        Presentation style = action.update(download, null);
        equal(Highlight.NATIVE_GRAY_FILL, style.highlight);
        equal(action.state, style.nativeState);
        equal(true, style.nativeState.busy);
        equal(true, style.nativeState.pressed);
        equal(true, style.nativeState.active);
        equal(false, style.blueTabSelection);

        action.state = new State(true, false, true, true, false, true, true, true, false);
        style = action.update(download, null);
        equal(Highlight.NONE, style.highlight);
        equal(action.state, style.nativeState);

        FakeComponent seek = new FakeComponent(FOCUSED);
        Item range = seek.bind("controls", "seek", Role.RANGE);
        equal(false, seek.update(range, null).rangeEditing);
        seek.state = state(true, false, false, true);
        equal(true, seek.update(range, null).rangeEditing);
        seek.binding.present(range, null, false, true, true);
        equal(Highlight.NONE, seek.presentation.highlight);
        equal(false, seek.presentation.rangeEditing);
        equal(0, seek.presentation.fillDurationMs);
        equal(0, seek.presentation.scaleDurationMs);
    }

    private static void ignoresOldComponentBindingsAfterReuse() {
        FakeComponent recycled = new FakeComponent(FOCUSED);
        Item old = recycled.bind("shelf", "old-card", Role.MEDIA);
        equal(FocusStyle.FOCUSED_SCALE, recycled.update(old, null).visualScale);

        recycled.state = IDLE;
        Item next = recycled.bind("shelf", "new-card", Role.MEDIA);
        equal(1, recycled.resetCount);
        equal(null, recycled.presentation);
        equal(false, recycled.binding.present(old, null, true, true, false));
        recycled.binding.detach(old);
        equal(1, recycled.resetCount);
        equal(1.0, recycled.update(next, null).visualScale);

        FakeComponent sibling = new FakeComponent(IDLE);
        Item peer = sibling.bind("shelf", "other-card", Role.MEDIA);
        equal(1.0, sibling.update(peer, old).contentBrightness);

        recycled.binding.detach(next);
        equal(2, recycled.resetCount);
        equal(null, recycled.presentation);
        equal(false, recycled.binding.present(next, null, true, true, false));
    }

    private static void showsBubbleFromNativeTabState() {
        FakeComponent selected = new FakeComponent(state(false, true, false, false));
        Item library = selected.bind("upper", "library", Role.TAB);
        FakeComponent focused = new FakeComponent(FOCUSED);
        Item search = focused.bind("upper", "search", Role.TAB);
        FakeComponent back = new FakeComponent(FOCUSED);
        Item backItem = back.bind("upper", "back", Role.TOP_ACTION);

        equal(true, selected.update(library, null).blueTabSelection);
        equal(false, focused.update(search, null).blueTabSelection);
        TopTabBubble.Target bubble = TopTabBubble.resolve(library, search, true, true, false);
        equal(search, bubble.tab);
        equal(TopTabBubble.Emphasis.FOCUSED, bubble.emphasis);
        equal(TopTabBubble.DURATION_MS, bubble.durationMs);

        focused.state = IDLE;
        bubble = TopTabBubble.resolve(library, backItem, true, true, false);
        equal(null, bubble.tab);
        equal(TopTabBubble.Emphasis.HIDDEN, bubble.emphasis);
        bubble = TopTabBubble.resolve(library, null, true, true, false);
        equal(null, bubble.tab);
        equal(TopTabBubble.Emphasis.HIDDEN, bubble.emphasis);
        equal(Highlight.NATIVE_GRAY_FILL, back.update(backItem, null).highlight);

        bubble = TopTabBubble.resolve(library, search, false, true, true);
        equal(library, bubble.tab);
        equal(TopTabBubble.Emphasis.RESTING, bubble.emphasis);
        equal(0, bubble.durationMs);

        bubble = TopTabBubble.resolve(library, search, true, false, false);
        equal(null, bubble.tab);
        equal(TopTabBubble.Emphasis.HIDDEN, bubble.emphasis);
        selected.binding.present(library, null, true, false, false);
        equal(true, selected.presentation.blueTabSelection);

        selected.binding.detach(library);
        bubble = TopTabBubble.resolve(library, search, true, true, false);
        equal(null, bubble.tab);
        equal(TopTabBubble.Emphasis.HIDDEN, bubble.emphasis);
    }

    private static void retargetsBubbleFromItsCurrentFrame() {
        TopTabBubble.Frame origin = new TopTabBubble.Frame(0, 52, 12, 32, 0.25);
        TopTabBubble.Frame toward = new TopTabBubble.Frame(122, 100, 8, 40, 0.75);
        TopTabBubble.Frame midway = origin.interpolate(toward, 0.5);
        equal(61.0, midway.x);
        equal(76.0, midway.width);
        equal(10.0, midway.top);
        equal(36.0, midway.height);
        equal(0.5, midway.opacity);

        TopTabBubble.Frame result = midway.interpolate(origin, 0.5);
        equal(30.5, result.x);
        equal(64.0, result.width);
        equal(11.0, result.top);
        equal(34.0, result.height);
        equal(0.375, result.opacity);
        equal(origin, midway.interpolate(origin, 1));
    }

    private static State state(boolean focused, boolean selected, boolean active, boolean editing) {
        return new State(true, true, true, focused, false, selected, active, false, editing);
    }

    private static void equal(Object expected, Object actual) {
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError("Expected " + expected + ", got " + actual);
        }
    }

    private static final class FakeComponent implements NativeFocusBinding.Component {
        private final NativeFocusBinding binding = new NativeFocusBinding(this);
        private State state;
        private Presentation presentation;
        private int resetCount;

        private FakeComponent(State state) {
            this.state = state;
        }

        private Item bind(String group, String itemId, Role role) {
            return binding.bind("album", "main", group, itemId, role);
        }

        private Presentation update(Item item, Item focusedPeer) {
            binding.present(item, focusedPeer, true, true, false);
            return presentation;
        }

        @Override
        public State readNativeState(Item item) {
            return state;
        }

        @Override
        public void present(Presentation presentation) {
            this.presentation = presentation;
        }

        @Override
        public void clearPresentation() {
            presentation = null;
            resetCount++;
        }
    }
}
