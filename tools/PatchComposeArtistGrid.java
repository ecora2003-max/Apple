import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;

/** Adds the Artist grouped native grid after the Compose Artist shelf stage. */
class PatchComposeArtistGrid {
    private static final String OWNER = "Ltv/applemusic/navigation/compose/ArtistContentOwner;->";
    private static final String OBJECT = "Ljava/lang/Object;";

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: input2.dex input3.dex output2.dex output3.dex");
        try (DexFile models = DexFile.read(Files.readAllBytes(Path.of(args[0])));
                DexFile controls = DexFile.read(Files.readAllBytes(Path.of(args[1])))) {
            DexInstruction impression = anchor(models, "Lla/z;->invoke(" + OBJECT + ")" + OBJECT,
                    44, 0x63d, "LU/H;->f(LU/H;Ljava/lang/String;Lpi/q;I)V", 1, 0, 4, 5);
            // Keep the original alignment padding of the sparse-switch payload.
            bridge(impression, "decorativeInterval(" + OBJECT.repeat(2) + ")V", 1, 4).createNext(Opcode.NOP);

            DexInstruction grid = anchor(controls,
                    "LRb/S3;->a(LU/H;LO0/i;LO0/i;Ljava/lang/String;Ljava/util/List;Ljava/lang/String;LQb/C;IFLpi/a;Lpi/q;Lpi/p;I)V",
                    29, 0xb7, "LU/H;->c(LU/H;ILpi/l;LH0/h;I)V", 0, 14, 15, 2, 13);
            bridge(grid, "declareGrid(" + OBJECT.repeat(3) + "I)V", 0, 15, 1, 14);
            write(models, args[2]);
            write(controls, args[3]);
        }
    }

    private static DexInstruction anchor(DexFile dex, String signature, int count, int pc, String called, int... registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != count) {
            throw new IllegalStateException("Unexpected Artist grid method: " + signature);
        }
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc && instruction.is(Opcode.INVOKE_STATIC)
                    && MethodKey.parse(called).equals(instruction.getKeyAsMethod())
                    && Arrays.equals(registers, instruction.getRegisters())) return instruction;
        }
        throw new IllegalStateException("Unexpected Artist grid anchor: " + signature + " at " + Integer.toHexString(pc));
    }

    private static DexInstruction bridge(DexInstruction stock, String method, int... registers) {
        DexInstruction call = stock.createPrevious(false, Opcode.INVOKE_STATIC);
        call.setRegisters(registers);
        call.setKey(MethodKey.parse(OWNER + method));
        return call;
    }

    private static void write(DexFile dex, String destination) throws Exception {
        dex.refreshFull();
        try (var output = Files.newOutputStream(Path.of(destination), StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }
}
