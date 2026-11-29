import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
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

/** Binds the genuine SelectPlaylistFragment lifecycle without replacing its controller. */
class PatchSelectPlaylistOwner {
    private static final String FRAGMENT =
            "Lcom/apple/android/music/collection/mediaapi/fragment/SelectPlaylistFragment;";
    private static final String BASE = "Lcom/apple/android/music/common/BaseActivityFragment;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/library/SelectPlaylistOwner;";
    private static final String CREATED = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROYED = "->onDestroyView()V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: in-classes2.dex out-classes2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod created = method(dex, FRAGMENT + CREATED, 6);
            check(at(created, 5), Opcode.INVOKE_SUPER, MethodKey.parse(BASE + CREATED), 3,4,5);
            DexInstruction next = at(created, 8);
            check(next, Opcode.IGET_OBJECT, FieldKey.parse(FRAGMENT
                    + "->g:Lcom/apple/android/music/collection/mediaapi/fragment/Z1;"), 4,3);
            hook(next, "created(Ljava/lang/Object;Landroid/view/View;)V", 3,4);

            DexInstruction destroy = at(method(dex, FRAGMENT + DESTROYED, 3), 0);
            check(destroy, Opcode.INVOKE_SUPER, MethodKey.parse(BASE + DESTROYED), 2);
            hook(destroy, "detach(Ljava/lang/Object;)V", 2);

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]),
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String descriptor, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(descriptor));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected playlist picker register contract: " + descriptor);
        }
        method.getDefinition().getOrCreateCodeItem();
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing playlist picker anchor at " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        int[] actual = instruction.getRegisters();
        if (!instruction.is(opcode)
                || !Arrays.equals(actual == null ? new int[0] : actual, registers)
                || (key != null && !key.equals(instruction.getKey()))) {
            throw new IllegalStateException("Unexpected native playlist picker opcode at " + instruction.getAddress());
        }
    }

    private static void hook(DexInstruction instruction, String descriptor, int... registers) {
        DexInstruction result = instruction.createPrevious(false, Opcode.INVOKE_STATIC);
        result.setRegisters(registers);
        result.setKey(MethodKey.parse(BRIDGE + "->" + descriptor));
    }
}
