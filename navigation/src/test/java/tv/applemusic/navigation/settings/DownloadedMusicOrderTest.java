package tv.applemusic.navigation.settings;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class DownloadedMusicOrderTest {
    public static void main(String[] args) {
        String first = "downloaded-music:native-container";
        String second = "downloaded-music:native-title";
        List<SettingsListOrder.Row> browse = SettingsListOrder.actions(true, false,
                Arrays.asList(section(first), section((String) null)));
        assert browse.size() == 1;
        assert browse.get(0).identity.equals(first) && browse.get(0).index == 2;

        List<SettingsListOrder.Row> edit = SettingsListOrder.actions(true, false,
                Arrays.asList(section(first), section(second)));
        assert edit.size() == 2;
        assert edit.get(0).identity.equals(browse.get(0).identity);
        assert edit.get(1).identity.equals(second) && edit.get(1).index == 5;

        List<SettingsListOrder.Row> afterRemoval = SettingsListOrder.actions(true, false,
                Collections.singletonList(section(second)));
        assert afterRemoval.get(0).identity.equals(edit.get(1).identity);
        assert afterRemoval.get(0).index == 2;
        assert SettingsListOrder.actions(true, false, Collections.emptyList()).isEmpty();
        System.out.println("DownloadedMusicOrderTest: browse, edit and removal model passed");
    }

    private static SettingsListOrder.Slot section(String identity) {
        return new SettingsListOrder.Slot(true, false, Collections.singletonList(identity));
    }
}
