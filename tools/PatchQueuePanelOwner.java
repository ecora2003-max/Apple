import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
import com.reandroid.dex.key.Key;
import com.reandroid.dex.key.MethodKey;
import com.reandroid.dex.key.TypeKey;
import com.reandroid.dex.model.DexClass;
import com.reandroid.dex.model.DexFile;
import com.reandroid.dex.model.DexInstruction;
import com.reandroid.dex.model.DexMethod;
import com.reandroid.dex.smali.SmaliReader;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Iterator;

/** Binds the actual original queue owner and its RecyclerView row-model dispatch. */
class PatchQueuePanelOwner {
    private static final String PREFIX = "Lcom/apple/android/music/player/fragment/";
    private static final String QUEUE = PREFIX + "NewPlayerQueueViewFragment;";
    private static final String PARENT = PREFIX + "d;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/player/QueuePanelOwner;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String HIDDEN = "->onHiddenChanged(Z)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            lifecycle(method(dex, QUEUE + CREATE, 5), 5, PARENT + CREATE, "p0, p1, p2",
                    "attach(Ljava/lang/Object;Landroid/view/View;)V", "p0, p1", true, 2, 3, 4);
            lifecycle(method(dex, QUEUE + DESTROY, 2), 0, PREFIX + "l;" + DESTROY, "p0",
                    "detach(Ljava/lang/Object;)V", "p0", false, 1);
            lifecycle(method(dex, QUEUE + HIDDEN, 5), 0, PARENT + HIDDEN, "p0, p1",
                    "hidden(Ljava/lang/Object;Z)V", "p0, p1", true, 3, 4);
            DexMethod slide = method(dex, QUEUE + "->onBottomSheetSlide(F)V", 4);
            String active = QUEUE + "->y0:Z";
            check(at(slide, 0), Opcode.IGET_BOOLEAN, FieldKey.parse(active), 3, 2);
            insert(slide, "    iget-boolean p1, p0, " + active, false,
                    "sheetChanged(Ljava/lang/Object;)V", "p0");

            DexMethod row = method(dex, "Lea/a;->l(Landroidx/recyclerview/widget/RecyclerView$D;I)V", 21);
            check(at(row, 8), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Landroidx/recyclerview/widget/v;->w(I)Ljava/lang/Object;"), 0, 2);
            check(at(row, 0xc), Opcode.CHECK_CAST, TypeKey.create("Lfa/a;"), 2);
            insert(row, "    check-cast v2, Lfa/a;", true,
                    "rowBound(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V", "v0, v1, v2");

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void lifecycle(DexMethod method, int pc, String parent, String originalParameters,
            String callback, String parameters, boolean after, int... registers) throws IOException {
        check(at(method, pc), Opcode.INVOKE_SUPER, MethodKey.parse(parent), registers);
        insert(method, "    invoke-super {" + originalParameters + "}, " + parent, after, callback, parameters);
    }

    private static void insert(DexMethod method, String anchor, boolean after, String callback,
            String args) throws IOException {
        String marker = anchor + "\n";
        String smali = method.toSmaliString();
        int position = smali.indexOf(marker);
        if (position < 0 || smali.indexOf(marker, position + marker.length()) >= 0) {
            throw new IllegalStateException("Unexpected queue target body " + method.getKey());
        }
        if (after) position += marker.length();
        String hook = "    invoke-static {" + args + "}, " + BRIDGE + "->" + callback + "\n";
        String rewritten = smali.substring(0, position) + hook + smali.substring(position);
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(rewritten)).clearDebug();
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected native queue method " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native queue instruction at " + pc);
    }

    private static void check(DexInstruction instruction, Opcode opcode, Key key, int... registers) {
        if (!instruction.is(opcode) || !key.equals(instruction.getKey())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected original queue instruction " + instruction);
        }
    }
}
