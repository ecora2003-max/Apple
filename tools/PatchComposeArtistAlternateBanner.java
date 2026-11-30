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

/** Extends the alternate Artist identity header to its optional original banner link. */
class PatchComposeArtistAlternateBanner {
    private static final String OWNER = "Ltv/applemusic/navigation/compose/ArtistContentOwner;->";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String BANNER = "Lla/A0;->c(LO0/i$a;Ljava/lang/String;Lnh/w;Lpi/a;Lz0/m;I)V";
    private static final String CLICK = "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod header = method(dex, "Lla/X0;->d(Lla/C0;LO0/i$a;Lz0/m;I)V", 34);
            DexInstruction call = anchor(header, 0x19f, Opcode.INVOKE_STATIC_RANGE, BANNER, 3, 4, 5, 6, 7, 8);
            bridge(call.createPrevious(false, Opcode.INVOKE_STATIC), "alternateHeaderBanner", "V", 0, 6);

            DexMethod banner = method(dex, BANNER, 29);
            DexInstruction clickable = anchor(banner, 0xb4, Opcode.INVOKE_STATIC_RANGE, CLICK, 4, 5, 6, 7, 8, 9);
            anchor(banner, 0xb7, Opcode.MOVE_RESULT_OBJECT, null, 5);
            DexInstruction laterModifier = anchor(banner, 0xb8, Opcode.MOVE_OBJECT_FROM16, null, 16, 4);

            // The stock return path also uses the undecorated modifier after the clickable result.
            laterModifier.createPrevious(false, Opcode.MOVE_OBJECT_FROM16).setRegisters(new int[]{4, 16});
            clickable.createPrevious(false, Opcode.MOVE_OBJECT_FROM16).setRegisters(new int[]{16, 4});
            DexInstruction decorate = bridge(clickable.createPrevious(false, Opcode.INVOKE_STATIC),
                    "decorateAlternateBanner", OBJECT, 4, 8, 1);
            DexInstruction result = decorate.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(4);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(4);
            cast.setKey(TypeKey.parse("LO0/i;"));

            dex.refreshFull();
            try (var output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String signature, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected Artist banner method: " + signature);
        }
        return method;
    }

    private static DexInstruction anchor(DexMethod method, int pc, Opcode opcode, String called, int... registers) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction item = instructions.next();
            if (item.getAddress() == pc && item.is(opcode) && Arrays.equals(registers, item.getRegisters())
                    && (called == null || MethodKey.parse(called).equals(item.getKeyAsMethod()))) return item;
        }
        throw new IllegalStateException("Unexpected Artist banner anchor: " + method.getKey() + " at " + Integer.toHexString(pc));
    }

    private static DexInstruction bridge(DexInstruction call, String name, String result, int... registers) {
        call.setRegisters(registers);
        call.setKey(MethodKey.parse(OWNER + name + "(" + OBJECT.repeat(registers.length) + ")" + result));
        return call;
    }
}
