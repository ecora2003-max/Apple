package tv.applemusic.navigation.feed;

import java.util.Map;

import tv.applemusic.navigation.NavigationGraph.Key;
import tv.applemusic.navigation.NavigationHistory.Frame;
import tv.applemusic.navigation.feed.EditorialShelfOrder.Section;

/** Native page anchor within one confirmed single-card editorial pager. */
final class EditorialPagerPosition {
    final int index;
    final float fraction;

    private EditorialPagerPosition(int index, float fraction) {
        this.index = index;
        this.fraction = fraction;
    }

    static void capture(Section section, int index, float fraction, Map<String, Integer> offsets) {
        if (index < 0 || index >= section.cards.size() || !validFraction(fraction)) return;
        Key key = section.cards.get(index);
        offsets.put(key.group, index);
        offsets.put(fractionKey(key), Float.floatToIntBits(fraction));
    }

    static EditorialPagerPosition restore(Section section, Frame frame, Key target) {
        if (frame == null || frame.focus == null || !target.equals(frame.focus.key)) return null;
        if (!target.equals(section.heading)) {
            return savedCard(section, frame, section.cards.indexOf(target));
        }
        Integer previousIndex = frame.scrollOffsets.get(section.cards.get(0).group);
        if (previousIndex == null) return null;
        EditorialPagerPosition saved = savedCard(section, frame, previousIndex);
        if (saved != null) return saved;
        // The heading survived a reorder. Resolve its former visible page by stable card identity.
        for (int i = 0; i < section.cards.size(); i++) {
            saved = savedCard(section, frame, i);
            if (saved != null) return saved;
        }
        return null;
    }

    private static EditorialPagerPosition savedCard(Section section, Frame frame, int index) {
        if (index < 0 || index >= section.cards.size()) return null;
        Integer bits = frame.scrollOffsets.get(fractionKey(section.cards.get(index)));
        if (bits == null) return null;
        float fraction = Float.intBitsToFloat(bits);
        return validFraction(fraction) ? new EditorialPagerPosition(index, fraction) : null;
    }

    private static boolean validFraction(float fraction) {
        return fraction >= -0.5f && fraction <= 0.5f;
    }

    private static String fractionKey(Key card) {
        // Frame offsets are string keyed. Delimit the variable-length group before the native item ID.
        return "new:pager-fraction:" + card.group.length() + ":" + card.group + card.item;
    }
}
