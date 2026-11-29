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
import java.util.List;

class PatchVideoTrackOptions {
    private static final String PLAYER = "Lcom/apple/android/music/player2/";
    private static final String RENDERER = PLAYER + "m0;->a(ZJJLz0/m;I)V";
    private static final String BUTTON = PLAYER + "G;->a(LO0/i;I" + PLAYER
            + "H$a;Lpi/a;ZLjava/lang/String;Lz0/m;II)V";
    private static final String OWNER = "Ltv/applemusic/navigation/compose/PinnedVideoComposeOwner;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String BUTTON_CALL = "    invoke-static/range {v7 .. v15}, " + BUTTON + "\n";
    private static final int[] REGISTERS = {7, 8, 9, 10, 11, 12, 13, 14, 15};

    private record Action(int pc, String callback, boolean enabledArgument) {}

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod method = dex.getDeclaredMethod(MethodKey.parse(RENDERER));
            if (method == null || method.getRegistersCount() != 31) {
                throw new IllegalStateException("Unexpected track action renderer");
            }
            List<Action> actions = List.of(new Action(0x153, "trackOptions", true),
                    new Action(0x1c7, "audioLanguages", false), new Action(0x230, "subtitles", false));
            for (Action action : actions) verifyCall(method, action.pc());
            String smali = method.toSmaliString();
            StringBuilder updated = new StringBuilder();
            int cursor = 0;
            for (Action action : actions) {
                int position = smali.indexOf(BUTTON_CALL, cursor);
                if (position < 0) throw new IllegalStateException("Missing video track action at " + action.pc());
                updated.append(smali, cursor, position)
                        .append("    invoke-static {v7, v10, v13")
                        .append(action.enabledArgument() ? ", v11" : "")
                        .append("}, ").append(OWNER).append("->").append(action.callback()).append('(')
                        .append(OBJECT.repeat(3)).append(action.enabledArgument() ? "Z" : "")
                        .append(')').append(OBJECT)
                        .append("\n    move-result-object v7\n    check-cast v7, LO0/i;\n");
                cursor = position;
                updated.append(BUTTON_CALL);
                cursor += BUTTON_CALL.length();
            }
            if (smali.indexOf(BUTTON_CALL, cursor) >= 0) throw new IllegalStateException("Additional track action");
            updated.append(smali, cursor, smali.length());
            DexClass owner = method.getDexClass();
            method.removeSelf();
            owner.parseMethod(SmaliReader.of(updated.toString())).clearDebug();
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static void verifyCall(DexMethod method, int pc) {
        var instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() != pc) continue;
            if (instruction.is(Opcode.INVOKE_STATIC_RANGE) && BUTTON.equals(instruction.getKey().toString())
                    && Arrays.equals(REGISTERS, instruction.getRegisters())) return;
            break;
        }
        throw new IllegalStateException("Unexpected original track action at " + pc);
    }
}
