import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Bind the adapters to the original playback settings model producers. */
class PatchPlaybackSettingsOwners {
    private static final String SETTINGS = "Lcom/apple/android/music/settings2/";
    private static final String PAGE = "->PageContent(Lz0/m;I)V";
    private static final String BRIDGE = "Ltv/applemusic/navigation/settings/";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final TypeKey LIST = TypeKey.parse("Ljava/util/List;");
    private static final MethodKey COLUMN = MethodKey.parse(
            "LRb/m2;->a(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V");
    private static final MethodKey OPTIONS = MethodKey.parse("LRb/z2;->a(Ljava/util/List;Ljava/io/Serializable;Lpi/l;Lz0/m;I)V");
    private static final MethodKey MODEL = MethodKey.parse(BRIDGE + "SettingsListOwner;->model(" + OBJECT.repeat(2) + ")V");
    private static final MethodKey AUDIO = MethodKey.parse(
            BRIDGE + "PreferenceOptionOwner;->audioQualityModel(" + OBJECT.repeat(4) + ")V");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            list(dex, "AudioQualitySettings", "(Lpi/a;Lpi/a;Lpi/a;)", 0x59, new int[] {3,0,4,5},
                    0x61, 0, 0x87);
            list(dex, "CellularDataSettings", "(Lcom/apple/android/music/settings2/model/CellularDataSettingsViewModel$b;)",
                    0x4e, new int[] {2,1}, 0x55, 3, 0x76);
            list(dex, "NotificationsSettings", "(Lpi/a;)", 0x46, new int[] {3,0}, 0x4e, 0, 0x74);
            motion(dex);
            audioOptions(dex);
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void list(DexFile dex, String name, String parameters, int producerPc, int[] producerRegisters,
            int listPc, int listRegister, int rendererPc) {
        String fragment = SETTINGS + "fragment/" + name + "Fragment;";
        MethodKey producer = MethodKey.parse(SETTINGS + "model/" + name + "ViewModel;->getPreferenceItems"
                + parameters + LIST);
        DexMethod page = method(dex, fragment + PAGE, 15, MODEL);
        check(at(page, producerPc), Opcode.INVOKE_VIRTUAL, producer, producerRegisters);
        check(at(page, listPc), Opcode.CHECK_CAST, LIST, listRegister);
        DexInstruction renderer = at(page, rendererPc);
        check(renderer, Opcode.INVOKE_STATIC_RANGE, COLUMN, 0,1,2,3,4,5,6,7,8,9,10,11);
        before(renderer, MODEL, 12, 0);
    }

    private static void motion(DexFile dex) {
        String fragment = SETTINGS + "fragment/MotionSettingsFragment;";
        DexMethod page = method(dex, fragment + PAGE, 16, MODEL);
        DexInstruction receiver = at(page, 0x06);
        check(receiver, Opcode.IGET_OBJECT, FieldKey.parse(fragment + "->a:Landroidx/lifecycle/e0;"), 13,13);
        check(at(page, 0x1c), Opcode.INVOKE_VIRTUAL,
                MethodKey.parse(SETTINGS + "model/MotionSettingsViewModel;->getPreferenceItems()" + LIST), 0);
        check(at(page, 0x1f), Opcode.MOVE_RESULT_OBJECT, null, 1);
        check(at(page, 0x41), Opcode.INVOKE_STATIC_RANGE, COLUMN, 1,2,3,4,5,6,7,8,9,10,11,12);
        DexInstruction modelReady = at(page, 0x20);
        check(modelReady, Opcode.INVOKE_INTERFACE, MethodKey.parse("Lz0/A1;->getValue()Ljava/lang/Object;"), 15);
        // The original immediately overwrites its receiver and only uses v12 for flags at 0x3e.
        DexInstruction copy = receiver.createPrevious(false, Opcode.MOVE_OBJECT);
        copy.setRegisters(new int[] {12, 13});
        before(modelReady, MODEL, 12, 1);
    }

    private static void audioOptions(DexFile dex) {
        String base = SETTINGS + "fragment/AudioQualityOptionsSettingsFragment";
        String producer = base + "$b;";
        DexMethod options = method(dex, producer + "->invoke(" + OBJECT.repeat(3) + ")" + OBJECT, 9, AUDIO);
        String state = SETTINGS + "model/AudioQualityOptionsViewModel$b;";
        check(at(options, 0x96), Opcode.IGET_OBJECT, FieldKey.parse(state + "->a:" + LIST), 8,8);
        check(at(options, 0x9e), Opcode.IGET_OBJECT,
                FieldKey.parse(state + "->b:Lcom/apple/android/music/playback/model/AudioQuality;"), 6,6);
        check(at(options, 0xa6), Opcode.IGET_OBJECT, FieldKey.parse(producer + "->a:" + base + ";"), 5,5);
        check(at(options, 0xba), Opcode.INVOKE_DIRECT,
                MethodKey.parse("LU5/z;-><init>(Ljava/lang/Object;I)V"), 2,5,1);
        DexInstruction renderer = at(options, 0xc5);
        check(renderer, Opcode.INVOKE_STATIC, OPTIONS, 8,6,2,7,0);
        before(renderer, AUDIO, 5,8,2,6);
    }

    private static DexMethod method(DexFile dex, String signature, int registers, MethodKey hook) {
        DexMethod result = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (result == null || result.getRegistersCount() != registers
                || result.getInstructionsIfMethodKey(hook::equals).hasNext())
            throw new IllegalStateException("Unexpected settings method " + signature);
        return result;
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing settings anchor " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey()))
            throw new IllegalStateException("Native settings contract shifted at " + instruction.getAddress());
    }

    private static void before(DexInstruction anchor, MethodKey key, int... registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(key);
        hook.setRegisters(registers);
    }
}
