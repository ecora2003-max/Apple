import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexFile;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Adds Library bindings to the pinned 1614 classes2, following the other verified prepatches. */
class PatchLibraryContentOwner {
    private static final String PREFIX = "Lcom/apple/android/music/library3/";
    private static final String FRAGMENT = PREFIX + "LibraryComposeContentFragment;";
    private static final String PIN = PREFIX + "librarypin/LibraryPinKt;";
    private static final String MEDIA = "Lcom/apple/android/music/mediaapi/models/MediaEntity;";
    private static final String MODEL_STATE = "Lcom/apple/android/music/library/model/";
    private static final String BRIDGE = "Ltv/applemusic/navigation/library/LibraryContentOwner;";
    private static final String O = "Ljava/lang/Object;";
    private static final String M = "LO0/i;";
    private static final String ARTWORK = "Lw0/V;->a(LO0/i;LV0/g0;Lw0/P;Lw0/S;LK/K;LH0/h;Lz0/m;II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: in-classes2.dex out-classes2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexInstruction grid = anchor(dex, FRAGMENT + "->w1(Lz0/m;I)V", 42, 0x53b);
            check(grid, Opcode.INVOKE_STATIC_RANGE,
                    "LV/h;->a(LV/b$a;LO0/i;LV/Y;LS/K0;LS/d$m;LS/d$e;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V",
                    2,3,4,5,6,7,8,9,10,11,12,13,14);
            decorate(grid, "grid(" + O + O + O + O + ")" + O, 3, 3,4,11,12);

            DexMethod builder = method(dex, PREFIX + "f;->invoke(" + O + ")" + O, 24);
            DexInstruction interval = at(builder, 0x2c7);
            check(interval, Opcode.INVOKE_INTERFACE_RANGE,
                    "LV/K;->b(ILpi/l;Lpi/p;Lpi/l;LH0/h;)V", 6,7,8,9,10,11);
            DexInstruction model = at(builder, 0x2cc);
            check(model, Opcode.RETURN_OBJECT, null, 0);
            moveBefore(model, 1, 22);
            hook(model, "model(" + O + O + ")V", 1,6);

            DexInstruction category = anchor(dex, PREFIX + "n0;->f(LDk/q;" + MODEL_STATE
                    + "LibrarySections;" + MODEL_STATE + "LibraryState;Lpi/a;Lz0/m;I)V", 81, 0x161);
            check(category, Opcode.INVOKE_STATIC_RANGE,
                    "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;", 22,23,24,25,26,27);
            moveBefore(category, 5, 22); // v5 is overwritten immediately by the native click modifier result.
            decorate(category, "category(" + O + O + O + ")" + O, 22, 5,9,11);

            DexMethod recent = method(dex, PREFIX + "n0;->k(" + MEDIA
                    + "ILcom/apple/android/music/library2/LibraryViewModel;LS/t;LBa/c;Lz0/m;I)V", 48);
            // Insert in descending native-PC order, so addressing stays pinned.
            DexInstruction recentArt = at(recent, 0x302);
            check(recentArt, Opcode.INVOKE_STATIC_RANGE, ARTWORK, 11,12,13,14,15,16,17,18,19);
            moveBefore(recentArt, 2, 45); // Original v2 was copied into native modifier v11.
            decorate(recentArt, "recentArtwork(" + O + O + O + ")" + O, 11, 11,1,2);
            DexInstruction recentClick = at(recent, 0x223);
            check(recentClick, Opcode.INVOKE_STATIC, "LK/S;->e(LO0/i;Lpi/a;Lpi/a;)LO0/i;", 0,6,4);
            decorate(recentClick, "recent(" + O + O + O + ")" + O, 0, 0,6,15);

            DexInstruction pinArt = anchor(dex, PIN + "->a(" + MEDIA + "Lz0/m;I)V", 22, 0x1d9);
            check(pinArt, Opcode.INVOKE_STATIC_RANGE, ARTWORK, 9,10,11,12,13,14,15,16,17);
            decorate(pinArt, "pinArtwork(" + O + O + ")" + O, 9, 9,3);
            DexInstruction pin = anchor(dex, PIN + "->b(LDk/q;" + MEDIA
                    + "Lpi/a;Lpi/a;Lpi/a;ZLpi/l;Lz0/m;I)V", 56, 0x1d0);
            check(pin, Opcode.INVOKE_STATIC, "Li1/N;->b(LO0/i;Ljava/lang/Object;"
                    + "Landroidx/compose/ui/input/pointer/PointerInputEventHandler;)LO0/i;", 13,0,2);
            check(at(method(dex, PIN + "->b(LDk/q;" + MEDIA
                            + "Lpi/a;Lpi/a;Lpi/a;ZLpi/l;Lz0/m;I)V", 56), 0x1c4),
                    Opcode.INVOKE_DIRECT, PREFIX + "librarypin/LibraryPinKt$c;-><init>(Lpi/a;Lpi/a;)V", 2,9,8);
            decorate(pin, "pin(" + O + O + O + ")" + O, 13, 13,8,15);

            DexInstruction hide = anchor(dex, FRAGMENT + "->onHiddenChanged(Z)V", 2, 3);
            check(hide, Opcode.IF_NEZ, null, 1);
            hook(hide, "hidden(" + O + "Z)V", 0,1);
            DexInstruction detach = anchor(dex, FRAGMENT + "->onDestroyView()V", 5, 0);
            check(detach, Opcode.INVOKE_SUPER,
                    "Lcom/apple/android/music/common/BaseActivityFragment;->onDestroyView()V", 4);
            hook(detach, "detach(" + O + ")V", 4);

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
            throw new IllegalStateException("Unexpected Library registers for " + descriptor);
        }
        // The compiler shares identical code_item entries across different fragments.
        method.getDefinition().getOrCreateCodeItem();
        return method;
    }

    private static DexInstruction anchor(DexFile dex, String descriptor, int registers, int address) {
        return at(method(dex, descriptor, registers), address);
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing Library anchor at " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, String descriptor, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || (descriptor != null && !MethodKey.parse(descriptor).equals(instruction.getKeyAsMethod()))) {
            throw new IllegalStateException("Unexpected Library opcode at " + instruction.getAddress()
                    + " for " + descriptor);
        }
    }

    private static void moveBefore(DexInstruction instruction, int destination, int source) {
        instruction.createPrevious(false, Opcode.MOVE_OBJECT_FROM16).setRegisters(new int[]{destination, source});
    }

    private static DexInstruction hook(DexInstruction instruction, String descriptor, int... registers) {
        DexInstruction hook = instruction.createPrevious(false, Opcode.INVOKE_STATIC);
        hook.setRegisters(registers);
        hook.setKey(MethodKey.parse(BRIDGE + "->" + descriptor));
        return hook;
    }

    private static void decorate(DexInstruction instruction, String descriptor, int resultRegister, int... registers) {
        DexInstruction hook = hook(instruction, descriptor, registers);
        DexInstruction result = hook.createNext(Opcode.MOVE_RESULT_OBJECT);
        result.setRegister(resultRegister);
        DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
        cast.setRegister(resultRegister);
        cast.setKey(TypeKey.parse(M));
    }
}
