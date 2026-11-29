import com.reandroid.dex.ins.Opcode;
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

/** Hook the actual EditorialElement CTA column and its native menu-button renderer. */
class PatchRadioFeaturedOwner {
    private static final String BRIDGE = "Ltv/applemusic/navigation/feed/RadioFeaturedOwner;";
    private static final MethodKey TAG = MethodKey.parse(BRIDGE + "->tag(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey DECORATE = MethodKey.parse(BRIDGE
            + "->decorate(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final String MODEL = "Loa/u;->invoke(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String BUTTON = "LUb/F;->a(LO0/i$a;Ljava/lang/String;ZLpi/a;Lz0/m;I)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input3.dex output3.dex");
        try (DexFile third = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexInstruction model = require(third, MODEL, 23, 0x142, BUTTON, new int[]{2,3,4,5,6,7}, TAG);
            before(model, TAG, new int[]{0,5});
            DexInstruction button = require(third, BUTTON, 39, 0x8c,
                    "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;",
                    new int[]{11,12,13,14,15,16}, DECORATE);
            DexInstruction hook = before(button, DECORATE, new int[]{11,4,15,9});
            DexInstruction move = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            move.setRegister(11);
            DexInstruction cast = move.createNext(Opcode.CHECK_CAST);
            cast.setRegister(11);
            cast.setKey(TypeKey.parse("LO0/i;"));
            third.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                third.write(output);
            }
        }
    }

    private static DexInstruction before(DexInstruction anchor, MethodKey target, int[] registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(target);
        hook.setRegisters(registers);
        return hook;
    }

    private static DexInstruction require(DexFile dex, String owner, int registers, int pc,
            String target, int[] operands, MethodKey hook) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(owner));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(hook::equals).hasNext()) {
            throw new IllegalStateException("Unexpected native Radio featuring method: " + owner);
        }
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction call = it.next();
            if (call.getAddress() == pc && call.is(Opcode.INVOKE_STATIC_RANGE)
                    && MethodKey.parse(target).equals(call.getKeyAsMethod())
                    && Arrays.equals(operands, call.getRegisters())) return call;
        }
        throw new IllegalStateException("Missing native featured callback: " + target);
    }
}
