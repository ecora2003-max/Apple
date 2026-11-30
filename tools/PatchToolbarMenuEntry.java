import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HexFormat;

/** Adds a requester binding before the existing Material menu row's clickable. */
class PatchToolbarMenuEntry {
    private static final String SOURCE = "de8811fb0ebb596783fd21bc1b3e4db5208b3d8219d3b2934a93180770681bb1";
    private static final MethodKey ROW = MethodKey.parse(
            "Lw0/l2;->b(LH0/h;Lpi/a;LO0/i$a;LH0/h;ZLw0/d2;LS/K0;Lz0/m;I)V");
    private static final MethodKey CLICK = MethodKey.parse(
            "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;");
    private static final String OBJ = "Ljava/lang/Object;";
    private static final MethodKey HOOK = MethodKey.parse(
            "Ltv/applemusic/navigation/compose/ToolbarMenuEntry;->decorate(" + OBJ.repeat(3) + "Z)" + OBJ);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input.dex output.dex");
        byte[] input = Files.readAllBytes(Path.of(args[0]));
        if (!SOURCE.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input)))) {
            throw new IllegalArgumentException("Unrecognized toolbar menu input");
        }
        try (DexFile dex = DexFile.read(input)) {
            DexMethod method = dex.getDeclaredMethod(ROW);
            if (method == null || method.getRegistersCount() != 25 || method.getInstructionsIfMethodKey(HOOK::equals).hasNext()) {
                throw new IllegalStateException("Unexpected original menu renderer");
            }
            at(method, 0xd1, Opcode.MOVE_OBJECT_FROM16, 5, 18);
            DexInstruction clickable = at(method, 0xd3, Opcode.INVOKE_STATIC_RANGE, 5, 6, 7, 8, 9, 10, 11);
            if (!CLICK.equals(clickable.getKeyAsMethod())) throw new IllegalStateException("Native clickable changed");
            at(method, 0xd6, Opcode.MOVE_RESULT_OBJECT, 6);
            DexInstruction hook = clickable.createPrevious(false, Opcode.INVOKE_STATIC);
            hook.setRegisters(new int[]{5, 10, 12, 8});
            hook.setKey(HOOK);
            DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(5);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(5);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int address, Opcode opcode, int... registers) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address && instruction.is(opcode)
                    && Arrays.equals(registers, instruction.getRegisters())) return instruction;
        }
        throw new IllegalStateException("Unexpected toolbar menu instruction at " + address);
    }
}
