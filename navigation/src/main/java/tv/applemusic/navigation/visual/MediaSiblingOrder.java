package tv.applemusic.navigation.visual;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;

/** Original drawing slots of media siblings. Other children retain their own slots. */
public final class MediaSiblingOrder {
    private final Object focused;
    private final Set<Object> peers = Collections.newSetFromMap(new IdentityHashMap<>());
    private Object[] ordered;

    public MediaSiblingOrder(Object focused) { this.focused = focused; }

    public Object focusedChild() { return focused; }

    public void addPeer(Object peer) { if (peer != focused) peers.add(peer); }

    public boolean same(MediaSiblingOrder other) {
        return other != null && focused == other.focused && peers.equals(other.peers);
    }

    public Object[] order(Object[] original, int count) {
        if (original == null || count < 2 || count > original.length) return original;
        int selected = -1;
        int lastPeer = -1;
        for (int i = 0; i < count; i++) {
            if (original[i] == focused) selected = i;
            else if (peers.contains(original[i])) lastPeer = i;
        }
        if (selected < 0 || lastPeer <= selected) return original;
        if (ordered == null || ordered.length != count) ordered = new Object[count];
        System.arraycopy(original, 0, ordered, 0, count);
        int slot = selected;
        for (int i = selected + 1; i <= lastPeer; i++) {
            if (peers.contains(original[i])) {
                ordered[slot] = original[i];
                slot = i;
            }
        }
        ordered[slot] = focused;
        return ordered;
    }
}
