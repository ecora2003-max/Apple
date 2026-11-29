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

/** Preserve the original Compose dialog and its action layout; connect the TV focus entry. */
class PatchAudioQualityConfirmationOwner {
    private static final String OWNER = "Ltv/applemusic/navigation/settings/AudioQualityConfirmationOwner;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final MethodKey OPEN = MethodKey.parse(OWNER + "->opening(Landroid/app/Dialog;)V");
    private static final MethodKey DECORATE = MethodKey.parse(OWNER + "->decorate(" + OBJECT.repeat(3) + ")" + OBJECT);

    public static void main(String[] args) throws Exception {
        if (args.length != 3 || !args[0].equals("window") && !args[0].equals("button"))
            throw new IllegalArgumentException("Usage: {window|button} input.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[1])))) {
            if (args[0].equals("window")) patchWindow(dex);
            else patchButton(dex);
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[2]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void patchWindow(DexFile dex) {
        DexMethod lifecycle = method(dex, "LS1/j;->a(Lpi/a;LS1/G;LH0/h;Lz0/m;I)V", 21, OPEN);
        check(at(lifecycle, 0x95), Opcode.INVOKE_DIRECT_RANGE,
                MethodKey.parse("LS1/I;-><init>(Lpi/a;LS1/G;Landroid/view/View;LO1/n;LO1/c;Ljava/util/UUID;)V"),
                0,1,2,3,4,5,6);
        DexInstruction create = at(lifecycle, 0xb1);
        check(create, Opcode.INVOKE_VIRTUAL, MethodKey.parse("Lp1/a;->c()V"), 3);
        check(at(lifecycle, 0xc9), Opcode.INVOKE_DIRECT,
                MethodKey.parse("LS1/b;-><init>(Ljava/lang/Object;I)V"), 3,14,0);
        // Compose can create dialog content before its DisposableEffect calls Dialog.show().
        before(create, OPEN, 0);
    }

    private static void patchButton(DexFile dex) {
        DexMethod renderer = method(dex, "LZb/b;->a(Ljava/lang/String;Lpi/a;LO0/i;JLz1/X;Lz0/m;II)V", 23, DECORATE);
        check(at(renderer, 0xdd), Opcode.MOVE_OBJECT, null, 2,15);
        DexInstruction component = at(renderer, 0xde);
        check(component, Opcode.INVOKE_STATIC_RANGE,
                MethodKey.parse("Lw0/N;->c(Lpi/a;LO0/i;ZLV0/g0;Lw0/D;LS/K0;Lpi/q;Lz0/m;II)V"),
                2,3,4,5,6,7,8,9,10,11);
        DexInstruction hook = before(component, DECORATE, 3,2,9);
        DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
        result.setRegister(3);
        DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
        cast.setKey(TypeKey.parse("LO0/i;"));
        cast.setRegister(3);
    }

    private static DexMethod method(DexFile dex, String signature, int registers, MethodKey hook) {
        DexMethod result = dex.getDeclaredMethod(MethodKey.parse(signature));
        if (result == null || result.getRegistersCount() != registers
                || result.getInstructionsIfMethodKey(hook::equals).hasNext())
            throw new IllegalStateException("Unexpected native audio quality warning contract " + signature);
        return result;
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing warning anchor " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || key != null && !key.equals(instruction.getKey()))
            throw new IllegalStateException("Native audio quality warning layout shifted");
    }

    private static DexInstruction before(DexInstruction anchor, MethodKey key, int... registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setRegisters(registers);
        hook.setKey(key);
        return hook;
    }
}
