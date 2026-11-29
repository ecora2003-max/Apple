import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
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

/** Bind only the original ListPreferenceFragment producer and its real selectable rows. */
class PatchPreferenceOptionOwner {
    private static final String PRODUCER = "Lcom/apple/android/music/settings2/fragment/ListPreferenceFragment$a;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/settings/PreferenceOptionOwner;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final MethodKey MODEL = MethodKey.parse(BRIDGE + "->model(" + OBJECT + OBJECT + ")V");
    private static final MethodKey DECORATE = MethodKey.parse(BRIDGE + "->decorate(" + OBJECT.repeat(5) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod producer = method(dex, PRODUCER + "->invoke(" + OBJECT.repeat(3) + ")" + OBJECT, 9, MODEL);
            DexInstruction list = at(producer, 0xc1);
            check(list, Opcode.IGET_OBJECT, FieldKey.parse(PRODUCER + "->a:Ljava/util/List;"), 5, 5);
            check(at(producer, 0xc3), Opcode.INVOKE_STATIC,
                    MethodKey.parse("LRb/z2;->a(Ljava/util/List;Ljava/io/Serializable;Lpi/l;Lz0/m;I)V"), 5,8,3,7,0);
            before(list, MODEL, 5,3);
            DexMethod rows = method(dex, "LRb/z2;->a(Ljava/util/List;Ljava/io/Serializable;Lpi/l;Lz0/m;I)V", 53, DECORATE);
            DexInstruction clickable = at(rows, 0x136);
            check(clickable, Opcode.INVOKE_STATIC, MethodKey.parse("LZ/c;->b(LO0/i;ZLw1/l;Lpi/a;)LO0/i;"),
                    13,10,15,12);
            DexInstruction hook = before(clickable, DECORATE, 13,9,12,11,2);
            DexInstruction move = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            move.setRegister(13);
            DexInstruction cast = move.createNext(Opcode.CHECK_CAST);
            cast.setRegister(13);
            cast.setKey(TypeKey.parse("LO0/i;"));
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String signature, int registers, MethodKey hook) {
        DexMethod result = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (result == null || result.getRegistersCount() != registers
                || result.getInstructionsIfMethodKey(hook::equals).hasNext())
            throw new IllegalStateException("Unexpected preference method " + signature);
        return result;
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing preference anchor " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || !key.equals(instruction.getKey())) throw new IllegalStateException("Native preference contract shifted");
    }

    private static DexInstruction before(DexInstruction anchor, MethodKey target, int... registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(target);
        hook.setRegisters(registers);
        return hook;
    }
}
