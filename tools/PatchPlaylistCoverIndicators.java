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

/** Decorate the stock eager Cover pager indicator before its own clickable focus target. */
class PatchPlaylistCoverIndicators {
    private static final String PACKAGE = "Lcom/apple/android/music/collection/mediaapi/fragment/";
    private static final MethodKey ROW = MethodKey.parse(PACKAGE + "PlaylistEditCoverFragment;->u1(LX/c;Lz0/m;I)V");
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final MethodKey BRIDGE = MethodKey.parse("Ltv/applemusic/navigation/library/PlaylistCoverIndicators;"
            + "->modifier(" + OBJECT.repeat(4) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod row = dex.getDeclaredMethod(ROW);
            if (row == null || row.getRegistersCount() != 30 || row.getInstructionsIfMethodKey(BRIDGE::equals).hasNext()) {
                throw new IllegalStateException("Unexpected Cover indicator row");
            }
            anchor(row, 0xc4, Opcode.INVOKE_VIRTUAL, "LX/c;->o()I", 1);
            anchor(row, 0xca, Opcode.IF_GE, null, 8, 3);
            anchor(row, 0x124, Opcode.MOVE_RESULT_OBJECT, null, 18);
            anchor(row, 0x147, Opcode.INVOKE_DIRECT, PACKAGE + "g0;-><init>(ILOj/F;LX/c;)V", 9, 8, 5, 1);
            anchor(row, 0x14d, Opcode.MOVE_OBJECT_FROM16, null, 22, 9);
            DexInstruction click = anchor(row, 0x15c, Opcode.INVOKE_STATIC_RANGE,
                    "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;", 18, 19, 20, 21, 22, 23);
            // v4 is dead until the original clickable returns its modifier in this register.
            anchor(row, 0x15f, Opcode.MOVE_RESULT_OBJECT, null, 4);
            click.createPrevious(false, Opcode.MOVE_OBJECT_FROM16).setRegisters(new int[]{4, 18});
            DexInstruction bridge = click.createPrevious(false, Opcode.INVOKE_STATIC);
            bridge.setKey(BRIDGE);
            bridge.setRegisters(new int[]{0, 4, 9, 10});
            click.createPrevious(false, Opcode.MOVE_RESULT_OBJECT).setRegister(18);
            DexInstruction cast = click.createPrevious(false, Opcode.CHECK_CAST);
            cast.setRegister(18);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexInstruction anchor(DexMethod method, int pc, Opcode opcode, String target, int... registers) {
        for (var it = method.getInstructions(); it.hasNext();) {
            DexInstruction ins = it.next();
            if (ins.getAddress() == pc && ins.is(opcode) && Arrays.equals(ins.getRegisters(), registers)
                    && (target == null || MethodKey.parse(target).equals(ins.getKey()))) return ins;
        }
        throw new IllegalStateException("Unexpected Cover indicator instruction at " + Integer.toHexString(pc));
    }
}
