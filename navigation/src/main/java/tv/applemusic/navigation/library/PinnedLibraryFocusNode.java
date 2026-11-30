package tv.applemusic.navigation.library;

import java.lang.reflect.Field;

/** Matches only the first focusable in a Library item's own requester modifier chain. */
final class PinnedLibraryFocusNode {
    private final Field vector, size, elements, owner, attached, next, kind, clickableFocus;
    private final Class<?> requesterNode, clickable;

    PinnedLibraryFocusNode(Class<?> node, Class<?> collection, Class<?> requester,
            Class<?> requesterNode, Class<?> clickable) throws ReflectiveOperationException {
        this.requesterNode = requesterNode;
        this.clickable = clickable;
        vector = requester.getField("a");
        size = collection.getField("c");
        elements = collection.getField("a");
        owner = requesterNode.getField("L");
        attached = node.getField("H");
        next = node.getField("f");
        kind = node.getField("c");
        clickableFocus = clickable.getField("Z");
    }

    boolean matches(Object requester, Object gaining) throws ReflectiveOperationException {
        Object nodes = vector.get(requester);
        if (size.getInt(nodes) != 1 || gaining == null || !attached.getBoolean(gaining)) return false;
        Object binding = ((Object[]) elements.get(nodes))[0];
        if (!requesterNode.isInstance(binding) || owner.get(binding) != requester
                || !attached.getBoolean(binding)) return false;
        // T0.A.a descends through this exact modifier chain. These three Library renderers attach
        // their own focusable here. An intervening target, nested layout or missing slot is foreign.
        for (Object node = next.get(binding); node != null; node = next.get(node)) {
            if (!attached.getBoolean(node)) return false;
            if ((kind.getInt(node) & 1024) != 0) {
                return node == gaining || clickable.isInstance(node) && clickableFocus.get(node) == gaining;
            }
        }
        return false;
    }
}
