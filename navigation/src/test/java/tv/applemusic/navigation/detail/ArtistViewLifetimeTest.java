package tv.applemusic.navigation.detail;

public final class ArtistViewLifetimeTest {
    public static void main(String[] args) {
        Fixture page = new Fixture();
        page.attach();
        page.life.detach();
        assert !page.input && !page.life.closed() && page.releases == 0;
        page.attach();
        page.attach();
        assert page.input && page.resumes == 2 && page.suspends == 1;
        page.life.destroy();
        page.life.destroy();
        page.attach();
        assert !page.input && page.life.closed() && page.suspends == 2 && page.releases == 1;

        Fixture awaitingAttach = new Fixture();
        awaitingAttach.life.destroy();
        awaitingAttach.attach();
        assert !awaitingAttach.input && awaitingAttach.resumes == 0 && awaitingAttach.releases == 1;

        for (int mismatch = 0; mismatch < 5; mismatch++) {
            Fixture original = new Fixture();
            original.attach();
            original.life.detach();
            Object[] other = original.identities.clone();
            other[mismatch] = new Object();
            original.life.attach(other[0], other[1], other[2], other[3], other[4]);
            assert original.life.closed() && !original.input && original.releases == 1 && original.resumes == 1;
        }

        Fixture oldView = new Fixture();
        oldView.attach();
        oldView.life.detach();
        oldView.life.destroy();
        Fixture replacement = new Fixture();
        replacement.attach();
        oldView.attach();
        assert !oldView.input && replacement.input;
        System.out.println("Artist view reattach, release on destroy, new root and foreign owner rejection passed");
    }

    private static final class Fixture {
        final Object[] identities = {new Object(), new Object(), new Object(), new Object(), new Object()};
        int resumes, suspends, releases;
        boolean input;
        final ArtistViewLifetime life = new ArtistViewLifetime(identities[0], identities[1], identities[2],
                identities[3], identities[4],
                () -> { assert !input; input = true; resumes++; },
                () -> { assert input; input = false; suspends++; },
                () -> { assert !input; releases++; });

        void attach() { life.attach(identities[0], identities[1], identities[2], identities[3], identities[4]); }
    }
}
