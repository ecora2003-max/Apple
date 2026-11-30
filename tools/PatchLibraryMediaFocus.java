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

/** Move U22 Library presentation off the shared empty Modifier and onto the stock item. */
class PatchLibraryMediaFocus {
    private static final String LIB = "Lcom/apple/android/music/library3/";
    private static final String PIN = LIB + "librarypin/LibraryPinKt;";
    private static final String MODEL = "Lcom/apple/android/music/mediaapi/models/MediaEntity;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/library/LibraryContentOwner;->";
    private static final String MODIFIER = "LO0/i;";
    private static final String CLICK = "LK/S;->e(LO0/i;Lpi/a;Lpi/a;)LO0/i;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: U22-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod recent = method(dex, LIB + "n0;->k(" + MODEL
                    + "ILcom/apple/android/music/library2/LibraryViewModel;LS/t;LBa/c;Lz0/m;I)V", 48);
            DexInstruction before = ins(recent, 0x223, Opcode.INVOKE_STATIC, hook("recent", 3), 0,6,15);
            DexInstruction firstResult = ins(recent, 0x226, Opcode.MOVE_RESULT_OBJECT, null, 0);
            DexInstruction cast = ins(recent, 0x227, Opcode.CHECK_CAST, MODIFIER, 0);
            DexInstruction click = ins(recent, 0x229, Opcode.INVOKE_STATIC, CLICK, 0,6,4);
            DexInstruction lastResult = ins(recent, 0x22c, Opcode.MOVE_RESULT_OBJECT, null, 2);
            // v0 stays Modifier.Companion for artwork/layout/title siblings. v2 is the stock Column modifier.
            before.setKey(MethodKey.parse(CLICK));
            before.setRegisters(new int[]{0,6,4});
            firstResult.setRegister(2);
            click.setKey(MethodKey.parse(hook("recentCard", 4)));
            click.setRegisters(new int[]{2,6,4,15});
            cast.removeSelf();
            DexInstruction finalCast = lastResult.createNext(false, Opcode.CHECK_CAST);
            finalCast.setRegister(2);
            finalCast.setKey(TypeKey.parse(MODIFIER));

            DexMethod pin = method(dex, PIN + "->b(LDk/q;" + MODEL + "Lpi/a;Lpi/a;Lpi/a;ZLpi/l;Lz0/m;I)V", 56);
            ins(pin, 0x1d0, Opcode.INVOKE_STATIC, hook("pin", 3), 13,8,15);
            DexInstruction pinResult = ins(pin, 0x1d3, Opcode.MOVE_RESULT_OBJECT, null, 13);
            DexInstruction pinCast = ins(pin, 0x1d4, Opcode.CHECK_CAST, MODIFIER, 13);
            DexInstruction pointer = ins(pin, 0x1d6, Opcode.INVOKE_STATIC, "Li1/N;->b(LO0/i;Ljava/lang/Object;"
                    + "Landroidx/compose/ui/input/pointer/PointerInputEventHandler;)LO0/i;", 13,0,2);
            ins(pin, 0x1d9, Opcode.MOVE_RESULT_OBJECT, null, 1);
            pinResult.setRegister(1);
            pinCast.setRegister(1);
            pointer.setRegisters(new int[]{1,0,2});

            DexMethod wrapper = method(dex, LIB + "o;->invoke(" + OBJECT.repeat(4) + ")" + OBJECT, 15);
            ins(wrapper, 0x7d, Opcode.INVOKE_STATIC, "LS/F0;->h(LO0/i;FFI)LO0/i;", 1,14,3,9);
            DexInstruction padding = ins(wrapper, 0x80, Opcode.MOVE_RESULT_OBJECT, null, 14);
            ins(wrapper, 0xa5, Opcode.MOVE_OBJECT, null, 3,14);
            ins(wrapper, 0xa6, Opcode.INVOKE_STATIC_RANGE, "LDk/Z;->a(LV/t;LDk/d0;Ljava/lang/String;"
                    + "LO0/i;ZLO0/i;LH0/h;Lz0/m;II)V", 0,1,2,3,4,5,6,7,8,9);
            DexInstruction stack = padding.createNext(false, Opcode.INVOKE_STATIC);
            stack.setKey(MethodKey.parse(hook("pinStack", 3)));
            stack.setRegisters(new int[]{14,10,2});
            DexInstruction result = stack.createNext(false, Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(14);
            DexInstruction pinStackCast = result.createNext(false, Opcode.CHECK_CAST);
            pinStackCast.setRegister(14);
            pinStackCast.setKey(TypeKey.parse(MODIFIER));

            dex.refreshFull();
            try (var out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }

    private static String hook(String name, int arity) {
        return BRIDGE + name + "(" + OBJECT.repeat(arity) + ")" + OBJECT;
    }

    private static DexMethod method(DexFile dex, String signature, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected U22 Library method: " + signature);
        }
        method.getDefinition().getOrCreateCodeItem();
        return method;
    }

    private static DexInstruction ins(DexMethod method, int pc, Opcode opcode, String target, int... registers) {
        for (var it = method.getInstructions(); it.hasNext();) {
            DexInstruction ins = it.next();
            if (ins.getAddress() == pc && ins.is(opcode) && Arrays.equals(ins.getRegisters(), registers)
                    && (target == null || (opcode == Opcode.CHECK_CAST ? TypeKey.parse(target)
                            : MethodKey.parse(target)).equals(ins.getKey()))) return ins;
        }
        throw new IllegalStateException("Unexpected U22 Library instruction at " + Integer.toHexString(pc));
    }
}
