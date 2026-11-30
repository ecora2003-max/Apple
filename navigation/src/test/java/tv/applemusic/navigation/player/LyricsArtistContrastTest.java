package tv.applemusic.navigation.player;

public final class LyricsArtistContrastTest {
    public static void main(String[] args) {
        LyricsArtistContrast contrast = new LyricsArtistContrast(.45f, .94f);
        assert contrast.update(.45f, false) == .45f;
        assert contrast.update(.45f, true) == .94f;
        assert contrast.update(.94f, true) == .94f;
        assert contrast.update(.94f, false) == .45f;
        assert contrast.update(.45f, true) == .94f;
        assert contrast.update(.82f, false) == .82f : "Unbind may not undo a later native write";
        assert contrast.update(.6f, true) == .6f : "Native transition already in progress";
        assert contrast.update(.45f, true) == .45f : "Do not acquire a partially completed native transition";
        assert contrast.update(.45f, false) == .45f;
        assert contrast.update(.45f, true) == .94f;
        assert contrast.update(.8f, true) == .8f;
        assert contrast.update(.94f, false) == .94f : "A superseded focus decoration cannot reclaim alpha";
        assert new LyricsArtistContrast(0f, .94f).update(0f, true) == 0f;
        assert new LyricsArtistContrast(.45f, .4f).update(.45f, true) == .45f;
        System.out.println("Lyrics artist native contrast passed.");
    }
}
