import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
import com.reandroid.dex.key.Key;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Installs the bottom player owner into the preceding classes2.dex from the pinned 1614 app. */
class PatchMiniPlayerOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/player/fragment/PlayerMainFragment;";
    private static final String CALLBACK = FRAGMENT.replace(";", "$i;");
    private static final String BRIDGE = "Ltv/applemusic/navigation/player/MiniPlayerOwner;";
    private static final String ROOT = "Landroidx/databinding/ViewDataBinding;->d:Landroid/view/View;";
    private static final String BINDING = FRAGMENT + "->d:Lq8/Z4;";
    private static final String BEHAVIOR =
            FRAGMENT + "->c:Lcom/google/android/material/bottomsheet/BottomSheetBehavior;";
    private static final String CREATE =
            "->onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;";
    private static final String DESTROY = "->onDestroyView()V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, FRAGMENT + CREATE, 10);
            DexInstruction observe = at(create, 0x1a1);
            check(observe, Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Landroidx/lifecycle/H;->observe(Landroidx/lifecycle/C;Landroidx/lifecycle/K;)V"), 7, 8, 9);
            check(at(create, 0x1a4), Opcode.IGET_OBJECT, FieldKey.parse(BINDING), 6, 6);
            check(at(create, 0x1a6), Opcode.IGET_OBJECT, FieldKey.parse(ROOT), 6, 6);
            check(at(create, 0x1a8), Opcode.RETURN_OBJECT, null, 6);
            DexInstruction skip = at(create, 0x190);
            if (!skip.is(Opcode.IF_EQZ) || skip.getTargetAddress() != 0x1a4) {
                throw new IllegalStateException("Changed original player inflate branch");
            }
            DexInstruction getSheet = fieldAfter(observe, BEHAVIOR, 0, 6);
            DexInstruction getBinding = fieldAfter(getSheet, BINDING, 1, 6);
            DexInstruction getRoot = fieldAfter(getBinding, ROOT, 1, 1);
            invokeAfter(getRoot, "attach(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V", 6, 1, 0);
            skip.setTargetInstruction(getSheet);
            create.clearDebug();

            DexMethod render = method(dex, "Lq8/a5;->l()V", 26);
            check(at(render, 0x162), Opcode.IGET_OBJECT, FieldKey.parse("Lq8/Z4;->a0:Lq8/W9;"), 0, 1);
            DexInstruction nativeRender = at(render, 0x164);
            check(nativeRender, Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Landroidx/databinding/ViewDataBinding;->m()V"), 0);
            check(at(render, 0x167), Opcode.RETURN_VOID, null);
            // The renderer has a catch-all below its return. Reparse its labeled try regions
            // so both the handler target and the trailing monitor-exit range relocate.
            insertBefore(render, "    return-void", "    iget-object v0, v1, " + ROOT
                    + "\n    invoke-static {v0}, " + BRIDGE + "->rendered(Landroid/view/View;)V\n");

            DexMethod state = method(dex, CALLBACK + "->c(Landroid/view/View;I)V", 13);
            DexInstruction readFragment = at(state, 0);
            check(readFragment, Opcode.IGET_OBJECT, FieldKey.parse(CALLBACK + "->h:" + FRAGMENT), 0, 10);
            invokeAfter(readFragment, "stateChanged(Ljava/lang/Object;)V", 0);
            state.clearDebug();

            DexMethod destroy = method(dex, FRAGMENT + DESTROY, 4);
            check(at(destroy, 0), Opcode.INVOKE_SUPER, MethodKey.parse(
                    "Lcom/apple/android/music/common/fragment/a;" + DESTROY), 3);
            insertBefore(destroy, "    invoke-super {p0}, Lcom/apple/android/music/common/fragment/a;" + DESTROY,
                    "    invoke-static {p0}, " + BRIDGE + "->detach(Ljava/lang/Object;)V\n");

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void insertBefore(DexMethod method, String marker, String insertion) throws Exception {
        String smali = method.toSmaliString();
        int start = smali.indexOf(marker);
        if (start < 0 || smali.indexOf(marker, start + marker.length()) >= 0) {
            throw new IllegalStateException("Ambiguous player hook insertion " + method.getKey());
        }
        String rewritten = smali.substring(0, start) + insertion + smali.substring(start);
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(rewritten)).clearDebug();
    }

    private static DexInstruction fieldAfter(DexInstruction previous, String field, int... registers) {
        DexInstruction instruction = previous.createNext(Opcode.IGET_OBJECT);
        instruction.setRegisters(registers);
        instruction.setKey(FieldKey.parse(field));
        return instruction;
    }

    private static void invokeAfter(DexInstruction previous, String signature, int... registers) {
        DexInstruction instruction = previous.createNext(Opcode.INVOKE_STATIC);
        instruction.setRegisters(registers);
        instruction.setKey(MethodKey.parse(BRIDGE + "->" + signature));
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected player method contract " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing player instruction at " + Integer.toHexString(address));
    }

    private static void check(DexInstruction instruction, Opcode opcode, Key key, int... registers) {
        int[] actual = instruction.getRegisters();
        if (!instruction.is(opcode) || (key != null && !key.equals(instruction.getKey()))
                || !Arrays.equals(actual == null ? new int[0] : actual, registers)) {
            throw new IllegalStateException("Unexpected player instruction " + instruction);
        }
    }
}
