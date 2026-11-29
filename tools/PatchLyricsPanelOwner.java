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

/** Binds the synchronized lyrics pane and gates only passive native line positioning. */
class PatchLyricsPanelOwner {
    private static final String PREFIX = "Lcom/apple/android/music/player/fragment/";
    private static final String LYRICS = PREFIX + "PlayerLyricsViewFragment;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/player/LyricsPanelOwner;";
    private static final String CREATE =
            "->onCreateView(Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;)Landroid/view/View;";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String HIDDEN = "->onHiddenChanged(Z)V";
    private static final String BINDING = LYRICS + "->l0:Lq8/X4;";
    private static final String ROOT = "Landroidx/databinding/ViewDataBinding;->d:Landroid/view/View;";
    private static final String NATIVE_FOLLOW = "Landroidx/recyclerview/widget/LinearLayoutManager;->u1(II)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, LYRICS + CREATE, 22);
            check(at(create, 0x377), Opcode.INVOKE_VIRTUAL,
                    MethodKey.parse("Landroidx/lifecycle/H;->observe(Landroidx/lifecycle/C;Landroidx/lifecycle/K;)V"),
                    1, 2, 3);
            check(at(create, 0x37a), Opcode.IGET_OBJECT, FieldKey.parse(BINDING), 0, 0);
            check(at(create, 0x37c), Opcode.IGET_OBJECT, FieldKey.parse(ROOT), 0, 0);
            check(at(create, 0x37e), Opcode.RETURN_OBJECT, null, 0);
            insert(create, "    iget-object v0, v0, " + BINDING + "\n\n    .line 893",
                    false, "    iget-object v1, v0, " + BINDING + "\n"
                            + "    iget-object v1, v1, " + ROOT + "\n"
                            + invoke("attach(Ljava/lang/Object;Landroid/view/View;)V", "v0, v1"));

            DexMethod destroy = method(dex, LYRICS + DESTROY, 4);
            String destroySuper = PREFIX + "l;" + DESTROY;
            check(at(destroy, 0), Opcode.INVOKE_SUPER, MethodKey.parse(destroySuper), 3);
            insert(destroy, "    invoke-super {p0}, " + destroySuper, false,
                    invoke("detach(Ljava/lang/Object;)V", "p0"));

            DexMethod hidden = method(dex, LYRICS + HIDDEN, 6);
            String hideSuper = PREFIX + "d;" + HIDDEN;
            check(at(hidden, 0), Opcode.INVOKE_SUPER, MethodKey.parse(hideSuper), 4, 5);
            insert(hidden, "    invoke-super {p0, p1}, " + hideSuper + "\n", true,
                    invoke("hidden(Ljava/lang/Object;Z)V", "p0, p1"));

            DexMethod slide = method(dex, LYRICS + "->onBottomSheetSlide(F)V", 3);
            check(at(slide, 7), Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Landroidx/fragment/app/n;->getActivity()Landroidx/fragment/app/s;"), 1);
            insert(slide, "    const v0, 0x3e99999a", false, invoke("sheetChanged(Ljava/lang/Object;)V", "p0"));

            DexMethod following = method(dex, PREFIX + "K;->b(II)V", 10);
            check(at(following, 0x71), Opcode.INVOKE_VIRTUAL, MethodKey.parse(NATIVE_FOLLOW), 0, 8, 9);
            check(at(following, 0x74), Opcode.IGET_BOOLEAN, FieldKey.parse(LYRICS + "->T0:Z"), 9, 7);
            check(at(following, 0x80), Opcode.INVOKE_VIRTUAL, MethodKey.parse(
                    "Lcom/apple/android/music/player/viewmodel/PlayerLyricsViewModel;->setCurrentHighlightedLine(I)V"), 7, 8);
            insert(following, "    invoke-virtual {v0, p1, p2}, " + NATIVE_FOLLOW, false,
                    invoke("followsPlayback(Ljava/lang/Object;)Z", "p0")
                            + "    move-result v6\n"
                            + "    if-eqz v6, :cond_74\n");

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static String invoke(String method, String arguments) {
        return "    invoke-static {" + arguments + "}, " + BRIDGE + "->" + method + "\n";
    }

    private static void insert(DexMethod method, String marker, boolean after, String hook) throws IOException {
        String smali = method.toSmaliString();
        int position = smali.indexOf(marker);
        if (position < 0 || smali.indexOf(marker, position + marker.length()) >= 0) {
            throw new IllegalStateException("Unexpected lyrics target body " + method.getKey());
        }
        if (after) position += marker.length();
        String rewritten = smali.substring(0, position) + hook + smali.substring(position);
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(rewritten)).clearDebug();
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected native lyrics method " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native lyrics instruction at " + pc);
    }

    private static void check(DexInstruction instruction, Opcode opcode, Key key, int... registers) {
        if (!instruction.is(opcode) || (key != null && !key.equals(instruction.getKey()))
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected original lyrics instruction " + instruction);
        }
    }
}
