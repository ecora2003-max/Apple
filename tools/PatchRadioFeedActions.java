import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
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

/** Reports the original Radio success renderer, native interval indices, and finished count. */
class PatchRadioFeedActions {
    private static final String RADIO = "Lcom/apple/android/music/radio3/";
    private static final String PAGE = RADIO + "f;->a(" + RADIO + "g;Lpi/a;Lpi/p;Lpi/q;Lpi/q;Lpi/a;LYb/g;Lz0/m;I)V";
    private static final String LAYOUT = "Loa/o;->invoke(Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String OWNER = "Ltv/applemusic/navigation/feed/RadioFeedActions;";
    private static final String OBJ = "Ljava/lang/Object;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod page = method(dex, PAGE, 30);
            DexInstruction column = at(page, 0x2b4, Opcode.INVOKE_STATIC_RANGE,
                    MethodKey.parse("LU/d;->a(LO0/i;LU/P;LS/K0;LS/d$m;LO0/e$a;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V"),
                    1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12);
            hook(column, "page", 9, 2, 10);
            DexMethod layout = method(dex, LAYOUT, 33);
            DexInstruction start = at(layout, 0xb, Opcode.IGET_OBJECT,
                    FieldKey.parse("Loa/o;->a:" + RADIO + "g;"), 2, 0);
            DexInstruction slot = at(layout, 0x1b7, Opcode.NEW_INSTANCE, TypeKey.parse("LH0/h;"), 2);
            at(layout, 0x1b4, Opcode.INVOKE_DIRECT_RANGE, MethodKey.parse(
                    "Loa/u;-><init>(Lcom/apple/android/music/mediaapi/models/EditorialElement;LO0/i;Ljava/util/List;ILpi/q;)V"),
                    12, 13, 14, 15, 16, 17);
            DexInstruction finish = at(layout, 0x1fc, Opcode.RETURN_OBJECT, null, 0);
            hook(start, "start", 0, 1);
            hook(slot, "column", 1, 12);
            hook(finish, "finish", 1);
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String owner, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(owner));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(key -> key.toString().startsWith(OWNER)).hasNext()) {
            throw new IllegalStateException("Unexpected native Radio method " + owner);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc, Opcode opcode, Key key, int... registers) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() != pc) continue;
            if (instruction.is(opcode) && (key == null || key.equals(instruction.getKey()))
                    && Arrays.equals(instruction.getRegisters(), registers)) return instruction;
            break;
        }
        throw new IllegalStateException("Missing Radio native interval anchor at " + Integer.toHexString(pc));
    }

    private static void hook(DexInstruction anchor, String name, int... registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(MethodKey.parse(OWNER + "->" + name + "(" + OBJ.repeat(registers.length) + ")V"));
        hook.setRegisters(registers);
    }
}
