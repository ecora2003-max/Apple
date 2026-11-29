import com.reandroid.dex.ins.Opcode;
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

/** Bind the original Settings/Crossfade LazyColumn and its native row modifiers. */
class PatchSettingsListOwner {
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String OWNER = "Ltv/applemusic/navigation/settings/SettingsListOwner;";
    private static final String PAGE = "Lcom/apple/android/music/settings2/fragment/";
    private static final String COLUMN = "LRb/m2;->a(Ljava/util/List;Lja/E0;LO0/i;LO2/e;Ljava/lang/String;FLjava/util/List;LH0/h;LH0/h;Lz0/m;II)V";
    private static final String ROW = "LRb/r2;->a(Lcom/apple/android/music/settings2/model/b$b;LO2/e;Lja/E0;LO0/i;Lz0/m;II)V";
    private static final MethodKey MODEL = MethodKey.parse(OWNER + "->model(" + OBJECT.repeat(2) + ")V");
    private static final MethodKey BIND = MethodKey.parse(OWNER + "->bind(" + OBJECT.repeat(3) + ")V");
    private static final MethodKey DECORATE = MethodKey.parse(OWNER + "->decorate(" + OBJECT.repeat(3) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod main = method(dex, PAGE + "SettingsFragment;->PageContent(Lz0/m;I)V", 47, MODEL);
            DexInstruction columnCall = at(main, 0x183);
            check(columnCall, Opcode.INVOKE_STATIC_RANGE, MethodKey.parse(COLUMN), 1,2,3,4,5,6,7,8,9,10,11,12);
            before(columnCall, MODEL, 0, 1);
            DexMethod crossfade = method(dex, PAGE + "CrossfadeSettingsFragment;->PageContent(Lz0/m;I)V", 16, MODEL);
            DexInstruction entry = at(crossfade, 0);
            check(entry, Opcode.CONST, null, 15);
            DexInstruction originalDefaults = at(crossfade, 0x5b);
            check(originalDefaults, Opcode.CONST_16, null, 12);
            entry.createPrevious(false, Opcode.MOVE_OBJECT).setRegisters(new int[] {12, 13});
            before(originalDefaults, MODEL, 12, 1);

            DexMethod column = method(dex, COLUMN, 36, BIND);
            DexInstruction nativeBuilder = at(column, 0x1a3);
            check(nativeBuilder, Opcode.CHECK_CAST, TypeKey.parse("Lpi/l;"), 20);
            before(nativeBuilder, BIND, 3, 13, 9);

            DexMethod row = method(dex, ROW, 26, DECORATE);
            DexInstruction variant = at(row, 0x95);
            check(variant, Opcode.INSTANCE_OF, TypeKey.parse("Lcom/apple/android/music/settings2/model/b$b$i;"), 10,1);
            DexInstruction hook = before(variant, DECORATE, 7,1,12);
            DexInstruction move = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            move.setRegister(7);
            DexInstruction cast = move.createNext(Opcode.CHECK_CAST);
            cast.setRegister(7);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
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

    private static DexInstruction before(DexInstruction anchor, MethodKey target, int... registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(target);
        hook.setRegisters(registers);
        return hook;
    }
}
