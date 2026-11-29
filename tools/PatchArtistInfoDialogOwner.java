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

/** Binds the actual Artist Info dialog Close callback through the original toolbar renderer. */
class PatchArtistInfoDialogOwner {
    private static final String OWNER = "Ltv/applemusic/navigation/compose/ArtistInfoDialogOwner;->";
    private static final String DIALOG = "Lcom/apple/android/music/profiles2/ArtistInfoFragment$b;"
            + "->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;";
    private static final String DISMISS = "LAa/C;->c(LO0/i;LS/I0;Lb1/d;Lpi/a;Lz0/m;I)V";
    private static final String BUTTON = "LAa/C;->e(LO0/i;LS/I0;Lpi/a;LV0/z;LH0/h;Lz0/m;II)V";
    private static final String THREE = "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)";
    private static final MethodKey TAG = MethodKey.parse(OWNER + "tag" + THREE + "V");
    private static final MethodKey WRAP = MethodKey.parse(OWNER + "wrap(Ljava/lang/Object;Ljava/lang/Object;)V");
    private static final MethodKey DECORATE = MethodKey.parse(OWNER + "decorate" + THREE + "Ljava/lang/Object;");

    public static void main(String[] args) throws Exception {
        if (args.length != 4) throw new IllegalArgumentException("Usage: input2.dex output2.dex input3.dex output3.dex");
        try (DexFile second = DexFile.read(Files.readAllBytes(Path.of(args[0])));
             DexFile third = DexFile.read(Files.readAllBytes(Path.of(args[2])))) {
            DexInstruction content = call(second, DIALOG, 10, 0x68, Opcode.INVOKE_STATIC_RANGE,
                    "Lla/r1;->d(Lla/Y0;Lla/a;ZLpi/a;Lpi/a;Lz0/m;I)V", 0,1,2,3,4,5,6);
            before(content, TAG, 8,4,5);
            call(third, DISMISS, 23, 0x8a, Opcode.INVOKE_DIRECT,
                    "LAa/u;-><init>(Ljava/lang/Object;ILjava/lang/Object;)V", 7,5,6,1);
            DexInstruction original = call(third, DISMISS, 23, 0xa3, Opcode.INVOKE_VIRTUAL_RANGE,
                    "LAa/C;->f(LO0/i;LS/I0;Ljava/lang/String;Lb1/d;LV0/z;Lpi/a;Lz0/m;II)V", 6,7,8,9,10,11,12,13,14,15);
            before(original, WRAP, 5,12);
            call(third, BUTTON, 40, 0x26f, Opcode.INVOKE_STATIC,
                    "Ltv/applemusic/navigation/compose/PinnedTopComposeOwner;->decorateSide" + THREE + "Ljava/lang/Object;",
                    4,9,13);
            DexInstruction clickable = call(third, BUTTON, 40, 0x275, Opcode.INVOKE_STATIC_RANGE,
                    "LK/S;->b(LO0/i;LQ/k;LK/F0;ZLw1/l;Lpi/a;I)LO0/i;", 4,5,6,7,8,9,10);
            DexInstruction hook = before(clickable, DECORATE, 4,9,13);
            DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(4);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(4);
            cast.setKey(TypeKey.parse("LO0/i;"));
            write(second, Path.of(args[1]));
            write(third, Path.of(args[3]));
        }
    }

    private static DexInstruction call(DexFile dex, String owner, int registers, int address,
            Opcode opcode, String reference, int... expected) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(owner));
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(key -> key.equals(TAG) || key.equals(WRAP) || key.equals(DECORATE)).hasNext()) {
            throw new IllegalStateException("Unexpected Artist Info native method: " + owner);
        }
        MethodKey callee = MethodKey.parse(reference);
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext();) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == address && instruction.is(opcode)
                    && callee.equals(instruction.getKeyAsMethod()) && Arrays.equals(instruction.getRegisters(), expected)) {
                return instruction;
            }
        }
        throw new IllegalStateException("Unexpected Artist Info native call at " + owner + " + " + address);
    }

    private static DexInstruction before(DexInstruction anchor, MethodKey key, int... registers) {
        DexInstruction hook = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setKey(key);
        hook.setRegisters(registers);
        return hook;
    }

    private static void write(DexFile dex, Path target) throws Exception {
        dex.refreshFull();
        try (OutputStream stream = Files.newOutputStream(target, StandardOpenOption.CREATE_NEW)) {
            dex.write(stream);
        }
    }
}
