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
import java.util.stream.IntStream;

/** Binds the alternate Artist identity header without changing its native buttons. */
class PatchComposeArtistAlternateHeader {
    private static final String OWNER = "Ltv/applemusic/navigation/compose/ArtistContentOwner;->";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String ICON_BUTTON = "Lla/A0;->a(Lpi/a;ILjava/lang/String;JJFLO0/i;ZLz0/m;II)V";
    private static final String NATIVE_BUTTON = "Lw0/N;->a(Lpi/a;LO0/i;ZLV0/g0;Lw0/D;Lw0/H;LK/K;LS/K0;LQ/k;Lpi/q;Lz0/m;II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod row = method(dex, "Lla/X0;->a(JLla/C0;Lz0/m;I)V", 31);
            tag(anchor(row, 0x1bd, ICON_BUTTON), 13);
            tagWithParameter(anchor(row, 0x153, ICON_BUTTON));
            tagWithParameter(anchor(row, 0xfe, ICON_BUTTON));

            DexInstruction nativeButton = anchor(method(dex, ICON_BUTTON, 34), 0x14c, NATIVE_BUTTON);
            DexInstruction decorate = nativeButton.createPrevious(false, Opcode.INVOKE_STATIC);
            decorate.setRegisters(new int[]{1, 0, 10, 2});
            decorate.setKey(MethodKey.parse(OWNER + "decorate(" + OBJECT.repeat(3) + "Z)" + OBJECT));
            DexInstruction result = decorate.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(1);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(1);
            cast.setKey(TypeKey.parse("LO0/i;"));

            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String signature, int count) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != count) {
            throw new IllegalStateException("Unexpected alternate Artist renderer: " + signature);
        }
        return method;
    }

    private static DexInstruction anchor(DexMethod method, int pc, String called) {
        int[] args = IntStream.rangeClosed(0, 12).toArray();
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc && instruction.is(Opcode.INVOKE_STATIC_RANGE)
                    && MethodKey.parse(called).equals(instruction.getKeyAsMethod())
                    && Arrays.equals(args, instruction.getRegisters())) return instruction;
        }
        throw new IllegalStateException("Unexpected alternate Artist anchor: " + method.getKey() + " at " + Integer.toHexString(pc));
    }

    private static void tagWithParameter(DexInstruction stock) {
        // The initial icon modifier is null in both original calls. Reuse its register and restore it.
        DexInstruction model = stock.createPrevious(false, Opcode.MOVE_OBJECT_FROM16);
        model.setRegisters(new int[]{8, 28});
        tag(stock, 8).createNext(Opcode.CONST_4).setRegister(8);
    }

    private static DexInstruction tag(DexInstruction stock, int model) {
        DexInstruction call = stock.createPrevious(false, Opcode.INVOKE_STATIC);
        call.setRegisters(new int[]{model, 0, 1});
        call.setKey(MethodKey.parse(OWNER + "alternateHeaderButton(" + OBJECT.repeat(2) + "I)V"));
        return call;
    }
}
