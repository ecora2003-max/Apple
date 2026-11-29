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

/** Hooks the original static lyrics view's active fragment lifetime. */
class PatchStaticLyricsReadingOwner {
    private static final String FRAGMENT = "Lcom/apple/android/music/lyrics/StaticLyricsFragment;";
    private static final String OWNER = "Ltv/applemusic/navigation/special/StaticLyricsReadingOwner;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: input2.dex output2.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod resume = require(dex, "onResume", "resume", 4);
            check(at(resume, 0), Opcode.INVOKE_SUPER,
                    MethodKey.parse("Lcom/apple/android/music/common/BaseActivityFragment;->onResume()V"), 3);
            DexInstruction resumeAnchor = at(resume, 3);
            check(resumeAnchor, Opcode.IGET_OBJECT,
                    FieldKey.parse(FRAGMENT + "->j:Lcom/apple/android/music/ttml/javanative/model/SongInfo$SongInfoPtr;"),
                    0, 3);
            add(resumeAnchor, "resume", 3);

            DexMethod pause = require(dex, "onPause", "pause", 5);
            DexInstruction pauseAnchor = at(pause, 0);
            check(pauseAnchor, Opcode.INVOKE_SUPER, MethodKey.parse("Landroidx/fragment/app/n;->onPause()V"), 4);
            add(pauseAnchor, "pause", 4);

            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod require(DexFile dex, String methodName, String hook, int registers) {
        MethodKey key = MethodKey.parse(FRAGMENT + "->" + methodName + "()V");
        DexMethod method = dex.getDeclaredMethod(key);
        if (method == null || method.getRegistersCount() != registers
                || method.getInstructionsIfMethodKey(hook(hook)::equals).hasNext()) {
            throw new IllegalStateException("Unexpected native static lyrics lifecycle: " + key);
        }
        return method;
    }

    private static MethodKey hook(String name) {
        return MethodKey.parse(OWNER + "->" + name + "(Ljava/lang/Object;)V");
    }

    private static void add(DexInstruction anchor, String name, int fragment) {
        DexInstruction instruction = anchor.createPrevious(false, Opcode.INVOKE_STATIC);
        instruction.setKey(hook(name));
        instruction.setRegisters(new int[] {fragment});
    }

    private static DexInstruction at(DexMethod method, int address) {
        for (Iterator<DexInstruction> iterator = method.getInstructions(); iterator.hasNext();) {
            DexInstruction instruction = iterator.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing native static lyrics lifecycle instruction");
    }

    private static void check(DexInstruction instruction, Opcode opcode, Object key, int... registers) {
        if (!instruction.is(opcode) || !Arrays.equals(instruction.getRegisters(), registers)
                || !key.equals(instruction.getKey())) {
            throw new IllegalStateException("Original static lyrics lifecycle changed");
        }
    }
}
