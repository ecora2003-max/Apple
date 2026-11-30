import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Relocate the existing layout offset to the original Box enclosing blur and clickable. */
class PatchTopSideSurfacePlacement {
    private static final MethodKey BUTTON = MethodKey.parse(
            "LAa/C;->e(LO0/i;LS/I0;Lpi/a;LV0/z;LH0/h;Lz0/m;II)V");
    private static final MethodKey PLACE = MethodKey.parse("Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;"
            + "->placeSide(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final MethodKey MATERIALIZE = MethodKey.parse("LO0/h;->c(LO0/i;Lz0/m;)LO0/i;");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(BUTTON);
            if (method == null || method.getRegistersCount() != 40) {
                throw new IllegalStateException("Unrecognized side action renderer");
            }
            DexInstruction materialize = at(method, 0x9e);
            check(materialize, Opcode.INVOKE_STATIC, 5, 13);
            check(at(method, 0xa1), Opcode.MOVE_RESULT_OBJECT, 11);
            DexInstruction place = at(method, 0x207), result = at(method, 0x20a), cast = at(method, 0x20b);
            check(place, Opcode.INVOKE_STATIC, 4, 9, 13);
            check(result, Opcode.MOVE_RESULT_OBJECT, 4);
            check(cast, Opcode.CHECK_CAST, 4);
            if (!PLACE.equals(place.getKey()) || !MATERIALIZE.equals(materialize.getKey())
                    || !"LO0/i;".equals(String.valueOf(cast.getKey()))) {
                throw new IllegalStateException("Wrong placement, modifier or Box materialization");
            }
            // v5 remains the untouched empty modifier used by the subsequent native child branches.
            // v11 is first defined by this materialize call's result, and is free for its input.
            place.setRegisters(new int[]{5, 9, 13});
            result.setRegisters(new int[]{11});
            cast.setRegisters(new int[]{11});
            materialize.setRegisters(new int[]{11, 13});
            for (DexInstruction instruction : new DexInstruction[]{place, result, cast}) {
                instruction.moveTo(materialize.getIndex());
            }
            dex.refreshFull();
            try (OutputStream out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing pinned native PC: " + pc);
    }

    private static void check(DexInstruction instruction, Opcode<?> opcode, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Native side button changed at " + instruction.getAddress());
        }
    }
}
