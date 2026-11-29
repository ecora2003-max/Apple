import com.reandroid.dex.ins.Opcode;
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
import java.util.stream.IntStream;

/** Adds the live Material slider to the verified fullscreen Video focus owner. */
class PatchVideoSeekOwner {
    private static final MethodKey RENDERER = MethodKey.parse(
            "Lcom/apple/android/music/player2/b0;->invoke(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;");
    private static final String SLIDER =
            "Lw0/C4;->a(FLpi/l;LO0/i;ZLpi/a;Lw0/s4;LQ/k;ILH0/h;LH0/h;Lvi/b;Lz0/m;III)V";
    private static final String BRIDGE = "Ltv/applemusic/navigation/compose/PinnedVideoComposeOwner;->progress"
            + "(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod render = dex.getDeclaredMethod(RENDERER);
            if (render == null || render.getRegistersCount() != 25) {
                throw new IllegalStateException("Unexpected original video slider method");
            }
            DexInstruction call = at(render, 0x11a);
            if (!call.is(Opcode.INVOKE_STATIC_RANGE) || !MethodKey.parse(SLIDER).equals(call.getKey())
                    || !Arrays.equals(call.getRegisters(), IntStream.rangeClosed(0, 14).toArray())) {
                throw new IllegalStateException("Unexpected original video slider call " + call);
            }
            String marker = "    invoke-static/range {v0 .. v14}, " + SLIDER + "\n";
            String smali = render.toSmaliString();
            int start = smali.indexOf(marker);
            if (start < 0 || smali.indexOf(marker, start + marker.length()) >= 0) {
                throw new IllegalStateException("Unexpected native slider call count");
            }
            String hook = "    invoke-static {v2, v1, v4, v11, v3}, " + BRIDGE
                    + "\n    move-result-object v2\n    check-cast v2, LO0/i;\n";
            DexClass owner = render.getDexClass();
            render.removeSelf();
            owner.parseMethod(SmaliReader.of(smali.substring(0, start) + hook + smali.substring(start))).clearDebug();
            dex.refreshFull();
            try (OutputStream out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing native slider call");
    }
}
