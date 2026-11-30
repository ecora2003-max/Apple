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

/** Attach to the real Radio station clickable, retaining its stock click and long-click delegates. */
class PatchRadioStationMedia {
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final MethodKey ROW = MethodKey.parse("Loa/e;->a(LO0/i;ILjava/util/List;LW8/d;"
            + "ZLjava/lang/String;Lpi/q;Lpi/p;ZLz0/m;I)V");
    private static final MethodKey CLICK = MethodKey.parse("LK/S;->d(LO0/i;LQ/k;Lw0/G3;ZLpi/a;Lpi/a;I)LO0/i;");
    private static final MethodKey BRIDGE = MethodKey.parse("Ltv/applemusic/navigation/feed/RadioStationMedia;"
            + "->decorate(" + OBJECT.repeat(3) + ")" + OBJECT);

    private static DexInstruction at(DexMethod row, int pc, Opcode<?> opcode, Key key, int... registers) {
        for (var it = row.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc && instruction.is(opcode)
                    && Arrays.equals(instruction.getRegisters(), registers)
                    && (key == null || key.equals(instruction.getKey()))) return instruction;
        }
        throw new IllegalStateException("Unrecognized Radio station instruction at " + Integer.toHexString(pc));
    }

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input classes3.dex, new output");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod row = dex.getDeclaredMethod(ROW);
            if (row == null || row.getRegistersCount() != 65 || row.getInstructionsIfMethodKey(BRIDGE::equals).hasNext()) {
                throw new IllegalStateException("Missing or already patched Radio station renderer");
            }
            at(row, 0x225, Opcode.MOVE_OBJECT_FROM16, null, 30, 0);
            at(row, 0x227, Opcode.CHECK_CAST, TypeKey.parse("Lpi/a;"), 30);
            at(row, 0x229, Opcode.INVOKE_INTERFACE, MethodKey.parse("Lz0/m;->J()V"), 11);
            DexInstruction click = at(row, 0x232, Opcode.INVOKE_STATIC_RANGE, CLICK, 25, 26, 27, 28, 29, 30, 31);
            at(row, 0x235, Opcode.MOVE_RESULT_OBJECT, null, 19);
            at(row, 0x236, Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Lcom/apple/android/music/mediaapi/models/MediaEntity;->getTitle()Ljava/lang/String;"), 14);
            at(row, 0x239, Opcode.MOVE_RESULT_OBJECT, null, 4);
            // v0 is the object just copied to v30. v4 is dead until its stock overwrite at 0x239.
            DexInstruction move = click.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
            move.setRegisters(new int[]{4, 25});
            DexInstruction call = move.createNext(false, Opcode.INVOKE_STATIC);
            call.setKey(BRIDGE);
            call.setRegisters(new int[]{4, 0, 11});
            DexInstruction result = call.createNext(false, Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(25);
            DexInstruction cast = result.createNext(false, Opcode.CHECK_CAST);
            cast.setRegister(25);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }
}
