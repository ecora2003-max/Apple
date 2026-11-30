package tv.applemusic.navigation.compose;

import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import tv.applemusic.navigation.visual.MediaSiblingOrder;

/** Local drawing branches shared by original placed media cards, bounded by their own native list/pager. */
public final class ComposeMediaStack {
    // The original AndroidComposeView draw and the owners both run on the main thread.
    private static final Map<Object, ComposeMediaStack> ACTIVE = new IdentityHashMap<>();
    private final Map<Object, MediaSiblingOrder> orders = new IdentityHashMap<>();
    private Api api;
    private BooleanSupplier valid;
    private View host;
    private Object focusedCoordinates, containerState, containerNode;
    private boolean paged;

    public static Object[] drawOrder(Object[] original, int count, Object coordinator) {
        ComposeMediaStack stack = ACTIVE.get(coordinator);
        if (stack == null || !stack.host.hasWindowFocus() || stack.host.isInTouchMode() || !stack.valid.getAsBoolean()) {
            return original;
        }
        MediaSiblingOrder order = stack.orders.get(coordinator);
        try {
            if (order != null && stack.api.boundary(stack.containerState, stack.paged) == stack.containerNode
                    && stack.api.ownsBranch(stack.focusedCoordinates, order.focusedChild(), coordinator, stack.containerNode)) {
                return order.order(original, count);
            }
        } catch (ReflectiveOperationException stale) {
            // Replaced or unplaced native nodes keep their own draw order until their owner republishes.
        }
        return original;
    }

    public void update(View view, Object state, boolean pager, Object coordinates,
            List<Object> peers, BooleanSupplier stillFocused) {
        if (coordinates == null || state == null || peers.isEmpty() || !view.hasWindowFocus()
                || view.isInTouchMode() || !stillFocused.getAsBoolean()) {
            clear();
            return;
        }
        try {
            if (api == null) api = new Api(coordinates.getClass().getClassLoader());
            Object boundary = api.boundary(state, pager);
            List<Object> path = api.path(coordinates, boundary);
            Map<Object, MediaSiblingOrder> next = new IdentityHashMap<>();
            for (Object peer : peers) {
                if (path.isEmpty()) break;
                List<Object> other = api.path(peer, boundary);
                int i = path.size() - 1, j = other.size() - 1;
                while (i >= 0 && j >= 0 && path.get(i) == other.get(j)) { i--; j--; }
                if (i < 0 || j < 0 || i + 1 >= path.size()) continue;
                Object coordinator = api.inner.get(api.delegates.get(path.get(i + 1)));
                Object selected = path.get(i);
                next.computeIfAbsent(coordinator, unused -> new MediaSiblingOrder(selected)).addPeer(other.get(j));
            }
            host = view;
            focusedCoordinates = coordinates;
            containerState = state;
            containerNode = boundary;
            paged = pager;
            valid = stillFocused;
            boolean changed = orders.entrySet().removeIf(entry -> {
                if (entry.getValue().same(next.get(entry.getKey())) && ACTIVE.get(entry.getKey()) == this) return false;
                ACTIVE.remove(entry.getKey(), this);
                invalidate(entry.getKey());
                return true;
            });
            for (Map.Entry<Object, MediaSiblingOrder> entry : next.entrySet()) {
                if (orders.containsKey(entry.getKey())) continue;
                orders.put(entry.getKey(), entry.getValue());
                ACTIVE.put(entry.getKey(), this);
                invalidate(entry.getKey());
                changed = true;
            }
            if (changed) view.invalidate();
        } catch (ReflectiveOperationException | RuntimeException unavailable) {
            clear();
        }
    }

    private void invalidate(Object coordinator) {
        try {
            // LayoutNode.invalidateLayer() dirties the recording that draws these siblings.
            api.invalidate.invoke(api.layoutNode.get(coordinator));
        } catch (ReflectiveOperationException stale) {
            // The removed layer is no longer available to this scope.
        }
    }

    public void clear() {
        if (!orders.isEmpty()) {
            for (Object coordinator : orders.keySet()) {
                ACTIVE.remove(coordinator, this);
                invalidate(coordinator);
            }
            orders.clear();
            if (host != null) host.invalidate();
        }
        host = null;
        valid = null;
        focusedCoordinates = null;
        containerState = null;
        containerNode = null;
    }

    private static final class Api {
        final Class<?> coordinator, lazy, pager;
        final Field layoutNode, delegates, inner, lazyNode, pagerNode;
        final Method attached, parent, invalidate, value;

        Api(ClassLoader loader) throws ReflectiveOperationException {
            coordinator = loader.loadClass("o1.b0");
            Class<?> node = loader.loadClass("o1.C");
            layoutNode = coordinator.getField("M");
            delegates = node.getField("i0");
            inner = loader.loadClass("o1.Z").getField("c");
            attached = loader.loadClass("m1.A").getMethod("b");
            parent = node.getMethod("H");
            invalidate = node.getMethod("N");
            lazy = loader.loadClass("U.P");
            pager = loader.loadClass("X.S");
            lazyNode = lazy.getField("k");
            pagerNode = pager.getField("z");
            value = loader.loadClass("z0.A1").getMethod("getValue");
        }

        Object boundary(Object state, boolean paged) throws ReflectiveOperationException {
            if (paged) return pager.isInstance(state) ? value.invoke(pagerNode.get(state)) : null;
            return lazy.isInstance(state) ? lazyNode.get(state) : null;
        }

        boolean ownsBranch(Object coordinates, Object child, Object coordinator, Object boundary)
                throws ReflectiveOperationException {
            if (!(boolean) attached.invoke(coordinates)) return false;
            Object node = layoutNode.get(coordinates);
            Object expectedParent = layoutNode.get(coordinator);
            boolean found = false;
            while (node != null && node != boundary) {
                Object ancestor = parent.invoke(node);
                if (node == child && ancestor == expectedParent) found = true;
                node = ancestor;
            }
            return found && node == boundary;
        }

        List<Object> path(Object coordinates, Object boundary) throws ReflectiveOperationException {
            List<Object> nodes = new ArrayList<>();
            if (boundary == null || !coordinator.isInstance(coordinates) || !(boolean) attached.invoke(coordinates)) return nodes;
            Object node = layoutNode.get(coordinates);
            while (node != null && node != boundary) {
                nodes.add(node);
                node = parent.invoke(node);
            }
            if (node == boundary && !nodes.isEmpty()) nodes.add(boundary);
            else nodes.clear();
            return nodes;
        }
    }
}
