package tv.applemusic.navigation.content;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.content.EpoxyFocusRealization.Step;

public final class EpoxyFocusRealizationTest {
    private static final Key CARD = new Key("home/recommendation/row", "card-1");

    public static void main(String[] args) {
        realizesNestedTargetInDeclaredOrder();
        acceptsAlreadyAttachedExactControl();
        ignoresReboundAndUnlaidOutChildren();
        System.out.println("3 Epoxy focus realization scenarios passed");
    }

    private static void realizesNestedTargetInDeclaredOrder() {
        EpoxyFocusRealization request = new EpoxyFocusRealization(CARD, 32, 5);
        assert request.observe(CARD, 32, 5, false, false, false, false) == Step.JUMP_ROW;
        assert request.observe(CARD, 32, 5, false, false, false, false) == Step.WAIT;
        assert request.observe(CARD, 32, 5, true, false, false, false) == Step.WAIT;
        assert request.observe(CARD, 32, 5, true, true, false, false) == Step.JUMP_CARD;
        assert request.observe(CARD, 32, 5, true, true, false, false) == Step.WAIT;
        assert request.observe(CARD, 32, 5, true, true, true, true) == Step.READY;
        assert request.observe(CARD, 32, 5, true, true, true, true) == Step.WAIT;
    }

    private static void acceptsAlreadyAttachedExactControl() {
        EpoxyFocusRealization request = new EpoxyFocusRealization(CARD, 32, -1);
        assert request.observe(CARD, 32, -1, true, false, false, true) == Step.READY;
    }

    private static void ignoresReboundAndUnlaidOutChildren() {
        EpoxyFocusRealization unlaid = new EpoxyFocusRealization(CARD, 32, 5);
        assert unlaid.observe(CARD, 32, 5, true, true, true, false) == Step.WAIT;
        assert unlaid.observe(CARD, 32, 5, true, true, false, true) == Step.JUMP_CARD;
        assert unlaid.observe(CARD, 32, 5, true, true, false, true) == Step.WAIT;
        assert unlaid.observe(CARD, 31, 5, true, true, true, true) == Step.INVALIDATED;
        assert unlaid.observe(CARD, 32, 5, true, true, true, true) == Step.WAIT;
        EpoxyFocusRealization other = new EpoxyFocusRealization(CARD, 32, 5);
        assert other.observe(new Key(CARD.group, "card-2"), 32, 5, true, true, true, true) == Step.INVALIDATED;
    }
}
