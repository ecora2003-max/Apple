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

/** Extends the verified New room heading modifier without rewriting the original click wrapper. */
class PatchNewEditorialHeading {
    private static final MethodKey HEADING = MethodKey.parse(
            "LRb/Z3;->a(LO0/i;Ljava/lang/String;LRb/V3;ZLpi/a;Lz0/m;II)V");
    private static final MethodKey CLICK = MethodKey.parse(
            "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;");
    private static final MethodKey WRAPPER = MethodKey.parse(
            "LN5/P;-><init>(Ljava/lang/Object;I)V");
    private static final MethodKey HOOK = MethodKey.parse("Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;"
            + "->heading(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod heading = dex.getDeclaredMethod(HEADING);
            if (heading == null || heading.getRegistersCount() != 45
                    || heading.getInstructionsIfMethodKey(HOOK::equals).hasNext()) {
                throw new IllegalStateException("Unexpected native heading contract");
            }
            check(at(heading, 0x196), Opcode.INVOKE_DIRECT, WRAPPER, 9, 0, 12);
            DexInstruction click = at(heading, 0x1ab);
            check(click, Opcode.INVOKE_STATIC_RANGE, CLICK, 29, 30, 31, 32, 33, 34, 35);
            DexInstruction copy = click.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
            copy.setRegisters(new int[]{12, 29});
            DexInstruction call = copy.createNext(Opcode.INVOKE_STATIC);
            call.setRegisters(new int[]{12, 0, 9, 3});
            call.setKey(HOOK);
            DexInstruction result = call.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(29);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(29);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Native New heading instruction missing at " + Integer.toHexString(pc));
    }

    private static void check(DexInstruction instruction, Opcode opcode, MethodKey method, int... registers) {
        if (!instruction.is(opcode) || !method.equals(instruction.getKeyAsMethod())
                || !Arrays.equals(registers, instruction.getRegisters())) {
            throw new IllegalStateException("Unexpected native New heading original call " + method);
        }
    }
}
