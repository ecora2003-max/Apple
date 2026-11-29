package tv.applemusic.navigation.host;

import java.lang.reflect.Method;
import java.util.Objects;
import java.util.function.Consumer;

import tv.applemusic.navigation.FocusController;

/**
 * Direct binding to the verified Compose FocusRequester API T0.A.a(T0.A):boolean.
 * The owner must supply the exact object attached to its real focus modifier
 * and forward the actual onFocusChanged event, not a selection flag.
 */
public final class PinnedComposeRequester implements NativeComposeControl.Requester {
    private final Object requester;
    private final Method requestFocus;
    private FocusController.Request pending;
    private Consumer<Boolean> completion;
    private boolean accepted;
    private boolean observed;

    public PinnedComposeRequester(Object nativeRequester) {
        requester = Objects.requireNonNull(nativeRequester);
        try {
            Class<?> type = Class.forName("T0.A", false, requester.getClass().getClassLoader());
            if (!type.isInstance(requester)) throw new IllegalArgumentException("Not native FocusRequester");
            requestFocus = type.getMethod("a", type);
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Pinned Compose FocusRequester unavailable", error);
        }
    }

    @Override public void request(FocusController.Request request, Consumer<Boolean> result) {
        pending = request;
        completion = result;
        accepted = observed = false;
        try {
            boolean successful = Boolean.TRUE.equals(requestFocus.invoke(null, requester));
            if (pending != request) return;
            accepted = successful;
            if (!accepted || observed) finish(accepted);
        } catch (ReflectiveOperationException error) {
            if (pending == request) finish(false);
        }
    }

    @Override public void nativeFocusChanged(boolean focused) {
        if (pending != null && !pending.isCancelled()) {
            observed = focused;
            if (observed && accepted) finish(true);
        }
    }

    @Override public void cancel(FocusController.Request request) {
        if (pending == request) clear();
    }

    private void finish(boolean value) {
        Consumer<Boolean> result = completion;
        clear();
        result.accept(value);
    }

    private void clear() {
        pending = null;
        completion = null;
        accepted = observed = false;
    }
}
