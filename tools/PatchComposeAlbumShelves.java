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

class PatchComposeAlbumShelves {
    private static final String OWNER = "Ltv/applemusic/navigation/compose/AlbumComposeOwner;->";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String STOCK_CLICK = "LK/S;->d(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;";

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: input2.dex input3.dex output2.dex output3.dex");
        try (DexFile models = DexFile.read(Files.readAllBytes(Path.of(args[0])));
                DexFile controls = DexFile.read(Files.readAllBytes(Path.of(args[1])))) {
            DexInstruction related = anchor(models, "Ly7/p;->invoke(" + OBJECT + ")" + OBJECT, 23, 0xc6,
                    Opcode.INVOKE_INTERFACE, "Lpi/l;->invoke(" + OBJECT + ")" + OBJECT, 0, 1);
            update(related.createPrevious(false, Opcode.INVOKE_STATIC), "declareRelated", "V", 0, 1);
            DexInstruction card = anchor(models,
                    "Lr7/e;->a(LO0/i;ILjava/util/List;LW8/d;ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V", 46, 0x16a,
                    Opcode.INVOKE_STATIC_RANGE, STOCK_CLICK, 8, 9, 10, 11, 12, 13, 14);
            decorate(card, 8, "relatedCard", 8, 13, 7);

            DexInstruction pager = anchor(controls,
                    "LRb/K4;->a(LO0/i;Ljava/lang/String;LRb/V3;Ljava/util/List;LW8/c;IZZZLjava/lang/String;LQb/C;Lpi/a;Lpi/q;Lpi/p;ZLz0/m;III)V",
                    50, 0x3e5, Opcode.INVOKE_DIRECT_RANGE,
                    "LRb/I4;-><init>(FLX/c;LRb/J4;FLO/x1;Ljava/util/List;ILjava/lang/String;Lpi/q;Lpi/p;ZF)V",
                    0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
            update(pager.createNext(Opcode.INVOKE_STATIC), "relatedPager", "V", 0);
            // This anchor follows the already verified New editorial heading decoration.
            DexInstruction heading = anchor(controls,
                    "LRb/Z3;->a(LO0/i;Ljava/lang/String;LRb/V3;ZLpi/a;Lz0/m;II)V", 45, 0x1b3,
                    Opcode.INVOKE_STATIC_RANGE, "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;",
                    29, 30, 31, 32, 33, 34, 35);
            DexInstruction modifier = heading.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
            modifier.setRegisters(new int[]{12, 29});
            decorateAfter(update(modifier.createNext(Opcode.INVOKE_STATIC), "relatedHeading", OBJECT, 12, 0, 9, 3), 29);
            write(models, args[2]);
            write(controls, args[3]);
        }
    }

    private static DexInstruction anchor(DexFile dex, String methodKey, int count, int pc, Opcode opcode,
            String called, int... registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(methodKey));
        if (method == null || method.getRegistersCount() != count) {
            throw new IllegalStateException("Unexpected album shelf renderer: " + methodKey);
        }
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc && instruction.is(opcode)
                    && MethodKey.parse(called).equals(instruction.getKeyAsMethod())
                    && Arrays.equals(registers, instruction.getRegisters())) return instruction;
        }
        throw new IllegalStateException("Unexpected album shelf anchor: " + methodKey + " at " + Integer.toHexString(pc));
    }

    private static void decorate(DexInstruction anchor, int result, String name, int... args) {
        decorateAfter(update(anchor.createPrevious(false, Opcode.INVOKE_STATIC), name, OBJECT, args), result);
    }

    private static void decorateAfter(DexInstruction call, int register) {
        DexInstruction result = call.createNext(Opcode.MOVE_RESULT_OBJECT);
        result.setRegister(register);
        DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
        cast.setRegister(register);
        cast.setKey(TypeKey.parse("LO0/i;"));
    }

    private static DexInstruction update(DexInstruction call, String name, String result, int... args) {
        call.setRegisters(args);
        call.setKey(MethodKey.parse(OWNER + name + "(" + OBJECT.repeat(args.length) + ")" + result));
        return call;
    }

    private static void write(DexFile dex, String destination) throws Exception {
        dex.refreshFull();
        try (var output = Files.newOutputStream(Path.of(destination), StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }
}
