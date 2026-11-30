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

/** Decorate the complete-album action at its actual clickable, below the opaque Column. */
class PatchAlbumFooterFocus {
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String MOD = "LO0/i;";
    private static final MethodKey ROW = MethodKey.parse("Lu7/f;->a(LO0/i;LRb/C5;Lpi/a;Lz0/m;I)V");
    private static final MethodKey CLICK = MethodKey.parse("LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;");
    private static final MethodKey BRIDGE = MethodKey.parse("Ltv/applemusic/navigation/compose/AlbumComposeOwner;"
            + "->fullAlbumClick(" + OBJECT.repeat(4) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input classes2.dex, new output");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod row = dex.getDeclaredMethod(ROW);
            if (row == null || row.getRegistersCount() != 39 || row.getInstructionsIfMethodKey(BRIDGE::equals).hasNext())
                throw new IllegalStateException("Unexpected or already patched album footer");
            row.getDefinition().getOrCreateCodeItem();
            anchor(row, 0x7b, Opcode.INVOKE_STATIC, MethodKey.parse("LK/v;->b(LO0/i;JLV0/g0;)LO0/i;"), 4,9,10,5);
            anchor(row, 0xfe, Opcode.INVOKE_STATIC, MethodKey.parse("LS/W0;->e(LO0/i;F)LO0/i;"), 4,2);
            anchor(row, 0x101, Opcode.MOVE_RESULT_OBJECT, null, 2);
            DexInstruction click = anchor(row, 0x109, Opcode.INVOKE_STATIC_RANGE, CLICK, 2,3,4,5,6,7);
            DexInstruction result = anchor(row, 0x10c, Opcode.MOVE_RESULT_OBJECT, null, 2);
            anchor(row, 0x126, Opcode.CONST_4, null, 15);
            // v15 held a completed divider argument. Its next stock use overwrites it at 0x126.
            click.createPrevious(false, Opcode.MOVE_OBJECT).setRegisters(new int[]{15, 2});
            DexInstruction call = result.createNext(false, Opcode.INVOKE_STATIC);
            call.setKey(BRIDGE);
            call.setRegisters(new int[]{2,15,1,6});
            DexInstruction decorated = call.createNext(false, Opcode.MOVE_RESULT_OBJECT);
            decorated.setRegister(2);
            DexInstruction cast = decorated.createNext(false, Opcode.CHECK_CAST);
            cast.setRegister(2);
            cast.setKey(TypeKey.parse(MOD));
            dex.refreshFull();
            try (var out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) { dex.write(out); }
        }
    }

    private static DexInstruction anchor(DexMethod row, int pc, Opcode opcode, MethodKey key, int... regs) {
        for (var it = row.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc && instruction.is(opcode) && Arrays.equals(regs, instruction.getRegisters())
                    && (key == null || key.equals(instruction.getKey()))) return instruction;
        }
        throw new IllegalStateException("Unexpected album footer callsite at " + Integer.toHexString(pc));
    }
}
