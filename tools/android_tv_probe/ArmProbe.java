package tv.applemusic.checks.armv7;

import android.app.Activity;
import android.app.Instrumentation;
import android.os.Bundle;

public final class ArmProbe extends Instrumentation {
    private static native int runArmCode();

    @Override
    public void onCreate(Bundle args) {
        super.onCreate(args);
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        try {
            System.loadLibrary("tv_arm_probe");
            int value = runArmCode();
            result.putString("armv7", Integer.toString(value));
            finish(value == 137 ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
        } catch (LinkageError e) {
            result.putString("armv7_error", e.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
