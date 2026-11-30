import com.reandroid.dex.ins.Ins21t;
import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Allows one matching Library requester to take ownership of its focus-gain scroll. */
class PatchLibraryFocusScroll {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: primary.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            String signature = "LK/i0$d;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
            if (method == null || method.getRegistersCount() != 6) throw new IllegalStateException(signature);
            method.getDefinition().getOrCreateCodeItem();
            at(method, 0x25, Opcode.CONST_4, null, 4);
            at(method, 0x26, Opcode.IF_EQZ, null, 5);
            DexInstruction scope = at(method, 0x28, Opcode.INVOKE_VIRTUAL, "LO0/i$c;->f2()LOj/F;", 3);
            at(method, 0x2b, Opcode.MOVE_RESULT_OBJECT, null, 0);
            at(method, 0x2c, Opcode.NEW_INSTANCE, "LK/j0;", 1);
            at(method, 0x2e, Opcode.INVOKE_DIRECT, "LK/j0;-><init>(LK/i0;Lkotlin/coroutines/Continuation;)V", 1,3,4);
            at(method, 0x32, Opcode.INVOKE_STATIC, "LOj/g;->c(LOj/F;Lfi/f;LOj/H;Lpi/p;I)LOj/J0;", 0,4,4,1,2);
            DexInstruction pin = at(method, 0x35, Opcode.NEW_INSTANCE, "Lkotlin/jvm/internal/F;", 0);
            DexInstruction guard = scope.createPrevious(false, Opcode.INVOKE_STATIC);
            guard.setKey(MethodKey.parse("Ltv/applemusic/navigation/library/LibraryFocusScroll;->owns(Ljava/lang/Object;)Z"));
            guard.setRegister(3);
            guard.createNext(Opcode.MOVE_RESULT).setRegister(0); // Dead on both paths: scope result or new pin holder.
            Ins21t skip = Opcode.IF_NEZ.newInstance();
            skip.setRegister(0, 0);
            skip.setTargetInstruction(pin.getIns());
            scope.getIns().getInstructionList().add(false, scope.getIndex(), skip);
            dex.refreshFull();
            try (OutputStream out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int pc, Opcode opcode, String key, int... registers) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() != pc) continue;
            if (instruction.is(opcode) && Arrays.equals(instruction.getRegisters(), registers)
                    && (key == null || key.equals(String.valueOf(instruction.getKey())))) return instruction;
            break;
        }
        throw new IllegalStateException("Unexpected focus-gain instruction at " + Integer.toHexString(pc));
    }
}
