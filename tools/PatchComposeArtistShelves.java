import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Binds Artist swiping shelves after the shared Album and New DEX stages. */
class PatchComposeArtistShelves {
    private static final String OWNER = "Ltv/applemusic/navigation/compose/ArtistContentOwner;->";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String ITEM = "LU/H;->f(LU/H;Ljava/lang/String;Lpi/q;I)V";
    private static final String CLICK = "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;";

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: input2.dex input3.dex output2.dex output3.dex");
        try (DexFile models = DexFile.read(Files.readAllBytes(Path.of(args[0])));
                DexFile controls = DexFile.read(Files.readAllBytes(Path.of(args[1])))) {
            DexMethod declare = method(models, "Lla/z;->invoke(" + OBJECT + ")" + OBJECT, 44);
            // Keep the original alignment padding of the sparse-switch payload.
            markDecoration(declare, 0x6f1, 3, 1, 0, 3, 2).createNext(Opcode.NOP);
            DexInstruction shelf = anchor(declare, 0x584, Opcode.INVOKE_STATIC, ITEM, 1, 2, 5, 8);
            bridge(shelf.createPrevious(false, Opcode.INVOKE_STATIC), "declarePagerShelf", "V", 1, 2, 3);
            markDecoration(declare, 0x3d4, 4, 1, 2, 4, 8);
            markDecoration(declare, 0x36f, 3, 1, 6, 3, 9);
            markDecoration(declare, 0xab, 6, 1, 4, 6, 3);

            DexInstruction pager = anchor(method(controls,
                    "LRb/K4;->a(LO0/i;Ljava/lang/String;LRb/V3;Ljava/util/List;LW8/c;IZZZLjava/lang/String;LQb/C;Lpi/a;Lpi/q;Lpi/p;ZLz0/m;III)V", 50),
                    0x3e8, Opcode.INVOKE_STATIC,
                    "Ltv/applemusic/navigation/compose/AlbumComposeOwner;->relatedPager(" + OBJECT + ")V", 0);
            bridge(pager.createNext(Opcode.INVOKE_STATIC), "shelfPager", "V", 0);

            DexInstruction heading = anchor(method(controls,
                    "LRb/Z3;->a(LO0/i;Ljava/lang/String;LRb/V3;ZLpi/a;Lz0/m;II)V", 45),
                    0x1bb, Opcode.INVOKE_STATIC_RANGE, CLICK, 29, 30, 31, 32, 33, 34, 35);
            DexInstruction move = heading.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
            move.setRegisters(new int[]{12, 29});
            result(bridge(move.createNext(Opcode.INVOKE_STATIC), "shelfHeading", OBJECT, 12, 0, 9, 3), 29);
            write(models, args[2]);
            write(controls, args[3]);
        }
    }

    private static DexInstruction markDecoration(DexMethod method, int pc, int wrapper, int... registers) {
        DexInstruction call = anchor(method, pc, Opcode.INVOKE_STATIC, ITEM, registers);
        return bridge(call.createPrevious(false, Opcode.INVOKE_STATIC), "decorativeInterval", "V", 1, wrapper);
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected Artist shelf method: " + key);
        }
        return method;
    }

    private static DexInstruction anchor(DexMethod method, int pc, Opcode opcode, String called, int... registers) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc && instruction.is(opcode)
                    && MethodKey.parse(called).equals(instruction.getKeyAsMethod())
                    && Arrays.equals(registers, instruction.getRegisters())) return instruction;
        }
        throw new IllegalStateException("Unexpected Artist shelf anchor: " + method.getKey() + " at " + Integer.toHexString(pc));
    }

    private static DexInstruction bridge(DexInstruction instruction, String method, String result, int... registers) {
        instruction.setRegisters(registers);
        instruction.setKey(MethodKey.parse(OWNER + method + "(" + OBJECT.repeat(registers.length) + ")" + result));
        return instruction;
    }

    private static void result(DexInstruction call, int register) {
        DexInstruction result = call.createNext(Opcode.MOVE_RESULT_OBJECT);
        result.setRegister(register);
        DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
        cast.setRegister(register);
        cast.setKey(TypeKey.parse("LO0/i;"));
    }

    private static void write(DexFile dex, String destination) throws Exception {
        dex.refreshFull();
        try (var output = Files.newOutputStream(Path.of(destination), StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }
}
