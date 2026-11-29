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

/** The category edit bridge runs after the earlier read-only Library hooks, without replacing them. */
class PatchLibraryCategoryEditorOwner {
    private static final String LIB = "Lcom/apple/android/music/library3/";
    private static final String FRAGMENT = LIB + "LibraryComposeContentFragment;";
    private static final String STATE = "Lcom/apple/android/music/library/model/";
    private static final String O = "Ljava/lang/Object;";
    private static final String EARLIER = "Ltv/applemusic/navigation/library/LibraryContentOwner;";
    private static final String EDITOR = "Ltv/applemusic/navigation/library/LibraryCategoryEditorOwner;";
    private static final String CLICK = "LK/S;->c(LO0/i;ZLjava/lang/String;Lw1/l;Lpi/a;I)LO0/i;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: prepatched-classes2.dex output-classes2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod grid = method(dex, FRAGMENT + "->w1(Lz0/m;I)V", 42);
            checkCall(grid, 0x53b, Opcode.INVOKE_STATIC,
                    EARLIER + "->grid(" + O + O + O + O + ")" + O, 3,4,11,12);
            DexInstruction render = checkCall(grid, 0x541, Opcode.INVOKE_STATIC_RANGE,
                    "LV/h;->a(LV/b$a;LO0/i;LV/Y;LS/K0;LS/d$m;LS/d$e;LO/C;ZLK/V0;Lpi/l;Lz0/m;II)V",
                    2,3,4,5,6,7,8,9,10,11,12,13,14);
            hook(render, "grid(" + O + O + O + ")V", 11,4,12);

            DexMethod model = method(dex, LIB + "f;->invoke(" + O + ")" + O, 24);
            checkCall(model, 0x2ce, Opcode.INVOKE_STATIC, EARLIER + "->model(" + O + O + ")V", 1,6);
            DexInstruction end = at(model, 0x2d1);
            check(end, Opcode.RETURN_OBJECT, 0);
            hook(end, "model(" + O + O + ")V", 1,6);

            DexMethod row = method(dex, LIB + "n0;->f(LDk/q;" + STATE
                    + "LibrarySections;" + STATE + "LibraryState;Lpi/a;Lz0/m;I)V", 81);
            checkCall(row, 0x163, Opcode.INVOKE_STATIC,
                    EARLIER + "->category(" + O + O + O + ")" + O, 5,9,11);
            DexInstruction click = checkCall(row, 0x169, Opcode.INVOKE_STATIC_RANGE,
                    CLICK, 22,23,24,25,26,27);
            click.createPrevious(false, Opcode.MOVE_OBJECT_FROM16).setRegisters(new int[]{5,22});
            DexInstruction toggle = hook(click, "toggle(" + O + O + O + ")" + O, 5,9,11);
            DexInstruction result = toggle.createNext(Opcode.MOVE_RESULT_OBJECT);
            result.setRegister(22);
            DexInstruction cast = result.createNext(Opcode.CHECK_CAST);
            cast.setRegister(22);
            cast.setKey(TypeKey.parse("LO0/i;"));

            DexMethod visibility = method(dex, FRAGMENT + "->onHiddenChanged(Z)V", 2);
            checkCall(visibility, 3, Opcode.INVOKE_STATIC, EARLIER + "->hidden(" + O + "Z)V", 0,1);
            DexInstruction pending = at(visibility, 6);
            check(pending, Opcode.IF_NEZ, 1);
            hook(pending, "hidden(" + O + "Z)V", 0,1);

            DexMethod destroyed = method(dex, FRAGMENT + "->onDestroyView()V", 5);
            checkCall(destroyed, 0, Opcode.INVOKE_STATIC, EARLIER + "->detach(" + O + ")V", 4);
            DexInstruction destroy = checkCall(destroyed, 3, Opcode.INVOKE_SUPER,
                    "Lcom/apple/android/music/common/BaseActivityFragment;->onDestroyView()V", 4);
            hook(destroy, "detach(" + O + ")V", 4);

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]),
                    StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Category edit method register contract changed: " + key);
        }
        method.getDefinition().getOrCreateCodeItem();
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction item = instructions.next();
            if (item.getAddress() == pc) return item;
        }
        throw new IllegalStateException("Missing category editor anchor at " + Integer.toHexString(pc));
    }

    private static void check(DexInstruction instruction, Opcode opcode, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Category editor native anchor changed at " + instruction.getAddress());
        }
    }

    private static DexInstruction checkCall(DexMethod method, int pc, Opcode opcode, String descriptor, int... registers) {
        DexInstruction instruction = at(method, pc);
        check(instruction, opcode, registers);
        if (!MethodKey.parse(descriptor).equals(instruction.getKeyAsMethod())) {
            throw new IllegalStateException("Category editor pinned call changed: " + descriptor);
        }
        return instruction;
    }

    private static DexInstruction hook(DexInstruction instruction, String signature, int... registers) {
        DexInstruction result = instruction.createPrevious(false, Opcode.INVOKE_STATIC);
        result.setRegisters(registers);
        result.setKey(MethodKey.parse(EDITOR + "->" + signature));
        return result;
    }
}
