#include <jni.h>

#if !defined(__arm__) || __ARM_ARCH != 7
#error The probe must really be compiled for ARMv7
#endif

JNIEXPORT jint JNICALL Java_tv_applemusic_checks_armv7_ArmProbe_runArmCode(
        JNIEnv *env, jclass klass) {
    return 137;
}
