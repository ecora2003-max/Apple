import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.Key;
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

/** Hook the actual New EditorialElement producer, one-card pager and artwork clickable. */
class PatchNewEditorialOwner {
    private static final String BRIDGE = "Ltv/applemusic/navigation/feed/NewEditorialShelfOwner;";
    private static final String INVOKE = "(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final MethodKey MODEL = MethodKey.parse(BRIDGE + "->model(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey PAGER = MethodKey.parse(BRIDGE + "->pager(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey DECORATE = MethodKey.parse(BRIDGE
            + "->decorate(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final String ARTWORK = "LO9/e;->a(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: input2.dex output2.dex input3.dex output3.dex");
        try (DexFile second = DexFile.read(Files.readAllBytes(Path.of(args[0])));
                DexFile third = DexFile.read(Files.readAllBytes(Path.of(args[2])))) {
            DexInstruction model = require(second, "LO9/n;->invoke" + INVOKE, 23, 0xfb,
                    Opcode.NEW_INSTANCE, TypeKey.parse("LO9/m;"), new int[]{13}, MODEL);
            install(model.createPrevious(false, Opcode.INVOKE_STATIC), MODEL, 0, 12);

            DexInstruction pager = require(third, "LRb/I4;->invoke" + INVOKE, 27, 0x59,
                    Opcode.NEW_INSTANCE, TypeKey.parse("LRb/H4;"), new int[]{15}, PAGER);
            install(pager.createPrevious(false, Opcode.INVOKE_STATIC), PAGER, 0, 14);

            DexInstruction artwork = require(second, ARTWORK, 54, 0x1be, Opcode.INVOKE_STATIC_RANGE,
                    MethodKey.parse("LK/S;->d(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;"),
                    new int[]{19,20,21,22,23,24,25}, DECORATE);
            DexInstruction copy = artwork.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
            copy.setRegisters(new int[]{1,19});
            DexInstruction call = copy.createNext(Opcode.INVOKE_STATIC);
            install(call, DECORATE, 1, 5, 10);
            DexInstruction result = call.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(19);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(19);
            cast.setKey(TypeKey.parse("LO0/i;"));
            write(second, args[1]);
            write(third, args[3]);
        }
    }

    private static void install(DexInstruction call, MethodKey hook, int... registers) {
        call.setKey(hook);
        call.setRegisters(registers);
    }

    private static DexInstruction require(DexFile dex, String owner, int registers, int pc,
            Opcode opcode, Key key, int[] operands, MethodKey hook) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(owner));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(hook::equals).hasNext()) {
            throw new IllegalStateException("Unexpected native New EditorialElement method " + owner);
        }
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc && instruction.is(opcode) && key.equals(instruction.getKey())
                    && Arrays.equals(operands, instruction.getRegisters())) return instruction;
        }
        throw new IllegalStateException("Missing native New EditorialElement instruction " + owner);
    }

    private static void write(DexFile dex, String path) throws Exception {
        dex.refreshFull();
        try (OutputStream output = Files.newOutputStream(Path.of(path), StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }
}
