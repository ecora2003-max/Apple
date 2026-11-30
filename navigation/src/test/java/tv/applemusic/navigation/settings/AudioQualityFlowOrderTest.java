package tv.applemusic.navigation.settings;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static tv.applemusic.navigation.input.InputRouter.Key.*;
import static tv.applemusic.navigation.settings.AudioQualityFlowOrder.Role.*;

public final class AudioQualityFlowOrderTest {
    public static void main(String[] args) {
        List<?> sameLine = Collections.singletonList(Arrays.asList("index-0", "index-1"));
        AudioQualityFlowOrder ltr = AudioQualityFlowOrder.from(CANCEL, ACCEPT, sameLine, false);
        require(ltr.destination(CANCEL, RIGHT) == ACCEPT && ltr.destination(ACCEPT, LEFT) == CANCEL, "LTR native line");
        require(ltr.destination(CANCEL, UP) == null && ltr.destination(ACCEPT, OK) == null, "no invented edges/actions");
        AudioQualityFlowOrder rtl = AudioQualityFlowOrder.from(CANCEL, ACCEPT, sameLine, true);
        require(rtl.destination(CANCEL, LEFT) == ACCEPT && rtl.destination(ACCEPT, RIGHT) == CANCEL, "RTL native line");
        List<?> wrapped = Arrays.asList(Collections.singletonList("index-1"), Collections.singletonList("index-0"));
        AudioQualityFlowOrder stacked = AudioQualityFlowOrder.from(CANCEL, ACCEPT, wrapped, true);
        require(stacked.destination(CANCEL, UP) == ACCEPT && stacked.destination(ACCEPT, DOWN) == CANCEL, "reverse native wrap");
        require(stacked.destination(CANCEL, LEFT) == null && stacked.destination(ACCEPT, UP) == null, "wrap boundaries");
        require(AudioQualityFlowOrder.from(CANCEL, CANCEL, wrapped, false) == null, "duplicate role unusable");
        require(AudioQualityFlowOrder.from(CANCEL, ACCEPT, Collections.emptyList(), false) == null, "missing native model");
        System.out.println("Audio quality confirmation FlowRow order passed (LTR, RTL, wrapping, invalid layout).");
    }

    private static void require(boolean condition, String name) {
        if (!condition) throw new AssertionError(name);
    }
}
