package tv.applemusic.navigation.library;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;

public final class MediaFocusInteractionsTest {
    public interface Source {
        boolean a(Object event);
        Object b(Object event, Object continuation);
        Object c();
    }

    private static final class Focus { }
    private static final class Unfocus { }

    private static final class Recording implements Source {
        final List<Object> events = new ArrayList<>();
        final Object flow = new Object();
        final Object suspended = new Object();
        final RuntimeException failure = new IllegalStateException();
        Object resume;

        public boolean a(Object event) {
            if (event == failure) throw failure;
            events.add(event);
            return false;
        }
        public Object b(Object event, Object continuation) {
            events.add(event);
            resume = continuation;
            return suspended;
        }
        public Object c() { return flow; }
    }

    public static void main(String[] args) throws Exception {
        Recording nativeSource = new Recording();
        Object unit = new Object();
        MediaFocusInteractions filter = new MediaFocusInteractions(nativeSource, Focus.class, Unfocus.class, unit,
                Source.class.getMethod("a", Object.class), Source.class.getMethod("b", Object.class, Object.class));
        Source source = (Source) Proxy.newProxyInstance(Source.class.getClassLoader(), new Class<?>[]{Source.class}, filter);
        assert source.c() == nativeSource.flow;
        Object continuation = new Object();
        for (Object interaction : new Object[]{new Focus(), new Unfocus()}) {
            assert source.a(interaction);
            assert source.b(interaction, continuation) == unit;
        }
        assert nativeSource.events.isEmpty();
        Object press = new Object(), release = new Object();
        assert !source.a(press);
        assert source.b(release, continuation) == nativeSource.suspended;
        assert nativeSource.resume == continuation;
        assert nativeSource.events.size() == 2 && nativeSource.events.get(0) == press && nativeSource.events.get(1) == release;
        try {
            source.a(nativeSource.failure);
            throw new AssertionError("Expected unchanged source error");
        } catch (RuntimeException error) {
            assert error == nativeSource.failure;
        }
        System.out.println("Library private indication events, native flow and suspension verified");
    }
}
