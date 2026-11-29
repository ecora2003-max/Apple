import com.reandroid.dex.ins.Opcode;
import com.reandroid.dex.key.FieldKey;
import com.reandroid.dex.key.Key;
import com.reandroid.dex.key.MethodKey;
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

/** Binds the actual expanded song pane without changing the preceding mini-player patch. */
class PatchPlayerPanelOwner {
    private static final String PREFIX = "Lcom/apple/android/music/player/fragment/";
    private static final String SONG = PREFIX + "PlayerSongViewFragment;";
    private static final String PARENT = PREFIX + "l;";
    private static final String MAIN = PREFIX + "PlayerMainFragment;";
    private static final String SHEET = PREFIX + "PlayerMainFragment$i;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/player/SongPanelOwner;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String HIDDEN = "->onHiddenChanged(Z)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, SONG + CREATE, 4);
            lifecycle(create, 5, PARENT + CREATE,
                    "attach(Ljava/lang/Object;Landroid/view/View;)V", "p0, p1", true, 1, 2, 3);
            DexMethod destroy = method(dex, SONG + DESTROY, 3);
            lifecycle(destroy, 0, PARENT + DESTROY,
                    "detach(Ljava/lang/Object;)V", "p0", false, 2);
            DexMethod hidden = method(dex, SONG + HIDDEN, 6);
            lifecycle(hidden, 0, PARENT + HIDDEN,
                    "hidden(Ljava/lang/Object;Z)V", "p0, p1", true, 4, 5);

            DexMethod sheet = method(dex, SHEET + "->b(Landroid/view/View;F)V", 7);
            DexInstruction owner = at(sheet, 3);
            String holderField = SHEET + "->h:" + MAIN;
            check(owner, Opcode.IGET_OBJECT, FieldKey.parse(holderField), 5, 4);
            insert(sheet, "    iget-object p1, p0, " + holderField, true,
                    "    invoke-static {p1}, " + BRIDGE + "->sheetChanged(Ljava/lang/Object;)V\n");
            DexMethod render = method(dex, "Lq8/u2;->l()V", 64);
            check(at(render, 0x525), Opcode.IGET_OBJECT, FieldKey.parse("Lq8/t2;->h0:Lq8/qb;"), 0, 1);
            check(at(render, 0x52c), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Landroidx/databinding/ViewDataBinding;->m()V"), 0);
            if (!at(render, 0x52f).is(Opcode.RETURN_VOID)) {
                throw new IllegalStateException("Unexpected native player renderer return");
            }
            insert(render, "    return-void", false,
                    "    invoke-static {v1}, " + BRIDGE + "->controlsRendered(Ljava/lang/Object;)V\n");

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void lifecycle(DexMethod method, int pc, String parent, String callback,
            String parameters, boolean after, int... registers) throws IOException {
        check(at(method, pc), Opcode.INVOKE_SUPER, MethodKey.parse(parent), registers);
        String nativeArgs = parent.endsWith(CREATE) ? "p0, p1, p2" : parameters;
        insert(method, "    invoke-super {" + nativeArgs + "}, " + parent, after,
                "    invoke-static {" + parameters + "}, " + BRIDGE + "->" + callback + "\n");
    }

    private static void insert(DexMethod method, String anchor, boolean after, String hook) throws IOException {
        String marker = anchor + "\n";
        String smali = method.toSmaliString();
        int position = smali.indexOf(marker);
        if (position < 0 || smali.indexOf(marker, position + marker.length()) >= 0) {
            throw new IllegalStateException("Unexpected song pane target body " + method.getKey());
        }
        if (after) position += marker.length();
        String rewritten = smali.substring(0, position) + hook + smali.substring(position);
        DexClass owner = method.getDexClass();
        method.removeSelf();
        // The original native catch ranges must relocate with the labels.
        owner.parseMethod(SmaliReader.of(rewritten)).clearDebug();
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected native song pane method " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native song pane instruction at " + pc);
    }

    private static void check(DexInstruction instruction, Opcode opcode, Key key, int... registers) {
        if (!instruction.is(opcode) || !key.equals(instruction.getKey())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected original song pane instruction " + instruction);
        }
    }
}
