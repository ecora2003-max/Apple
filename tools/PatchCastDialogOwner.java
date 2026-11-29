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

/** Binds the exact native connected Cast dialog and its original volume listener. */
class PatchCastDialogOwner {
    private static final String CAST =
            "Lcom/apple/android/music/player/mediarouter/cast/CastControllerDialogFragment;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/player/CastDialogOwner;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String SET = "Landroid/widget/SeekBar;->setOnSeekBarChangeListener("
            + "Landroid/widget/SeekBar$OnSeekBarChangeListener;)V";
    private static final String ATTACH = "->attach(Ljava/lang/Object;Landroid/widget/SeekBar;"
            + "Landroid/widget/SeekBar$OnSeekBarChangeListener;)V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, CAST + CREATE, 5);
            check(at(create, 0x7a), Opcode.INVOKE_DIRECT, MethodKey.parse(
                    CAST.replace(";", "$onViewCreated$6;") + "-><init>(" + CAST + ")V"), 4, 2);
            check(at(create, 0x7d), Opcode.INVOKE_VIRTUAL, MethodKey.parse(SET), 3, 4);
            for (int pc : new int[]{0x72, 0x76}) {
                DexInstruction skip = at(create, pc);
                if (!skip.is(Opcode.IF_EQZ) || skip.getTargetAddress() != 0x80) {
                    throw new IllegalStateException("Original Cast volume availability changed");
                }
            }
            insert(create, "    invoke-virtual {p1, p2}, " + SET + "\n", true,
                    "    invoke-static {p0, p1, p2}, " + BRIDGE + ATTACH + "\n");

            DexMethod destroy = method(dex, CAST + DESTROY, 4);
            String session = CAST + "->castSession:Lde/e;";
            check(at(destroy, 0), Opcode.IGET_OBJECT, FieldKey.parse(session), 0, 3);
            insert(destroy, "    iget-object v0, p0, " + session + "\n", false,
                    "    invoke-static {p0}, " + BRIDGE + "->detach(Ljava/lang/Object;)V\n");

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void insert(DexMethod method, String marker, boolean after, String hook) throws IOException {
        String smali = method.toSmaliString();
        int position = smali.indexOf(marker);
        if (position < 0 || smali.indexOf(marker, position + marker.length()) >= 0) {
            throw new IllegalStateException("Unexpected Cast owner body " + method.getKey());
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
            throw new IllegalStateException("Unexpected native Cast owner method " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native Cast instruction at " + pc);
    }

    private static void check(DexInstruction instruction, Opcode opcode, Key key, int... registers) {
        if (!instruction.is(opcode) || !key.equals(instruction.getKey())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected original Cast instruction " + instruction);
        }
    }
}
