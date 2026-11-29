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

/** Add the confirmed slider binding before the original Material slider is composed. */
class PatchCrossfadeDurationOwner {
    private static final String RENDERER =
            "LRb/g3;->a(LO0/i;ILvi/f;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;ZLpi/l;Lz0/m;I)V";
    private static final MethodKey ORIGINAL = MethodKey.parse(
            "Lw0/C4;->a(FLpi/l;LO0/i;ZLpi/a;Lw0/s4;LQ/k;ILH0/h;LH0/h;Lvi/b;Lz0/m;III)V");
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final MethodKey DECORATE = MethodKey.parse(
            "Ltv/applemusic/navigation/settings/SettingsListOwner;->decorateSlider(" + OBJECT.repeat(3) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse(RENDERER));
            if (method == null || method.getRegistersCount() != 72
                    || method.getInstructionsIfMethodKey(DECORATE::equals).hasNext()) {
                throw new IllegalStateException("Unexpected Crossfade slider renderer");
            }
            DexInstruction anchor = at(method, 0x3f6);
            DexInstruction call = at(method, 0x401);
            if (!anchor.is(Opcode.CONST_16) || anchor.getRegister() != 18
                    || !call.is(Opcode.INVOKE_STATIC_RANGE) || !ORIGINAL.equals(call.getKey())
                    || !Arrays.equals(call.getRegisters(), new int[] {4,5,6,7,8,9,10,11,12,13,14,15,16,17,18})) {
                throw new IllegalStateException("Native Crossfade slider contract shifted");
            }
            for (int address : new int[] {0x3be, 0x3c3}) {
                DexInstruction originalCallback = at(method, address);
                if (!originalCallback.is(Opcode.MOVE_OBJECT_FROM16)
                        || !Arrays.equals(originalCallback.getRegisters(), new int[] {3,69})) {
                    throw new IllegalStateException("Native Crossfade callback register shifted");
                }
            }
            DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setKey(DECORATE);
            hook.setRegisters(new int[] {6,3,15});
            DexInstruction move = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            move.setRegister(6);
            DexInstruction cast = move.createNext(Opcode.CHECK_CAST);
            cast.setRegister(6);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing native Crossfade slider anchor");
    }
}
