import com.reandroid.dex.ins.Opcode;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;

/** Adds hooks only at the pinned fullscreen video Compose owner, state and render sites. */
class PatchVideoPanelOwner {
    private static final String PACKAGE = "Lcom/apple/android/music/player2/";
    private static final String ACTIVITY = PACKAGE + "FullScreenVideoActivity;";
    private static final String MODEL = PACKAGE + "FullScreenVideoViewModel;";
    private static final String BRIDGE = "Ltv/applemusic/navigation/compose/PinnedVideoComposeOwner;";
    private static final String OBJECT = "Ljava/lang/Object;";
    private static final String COMPOSE = "->invoke(" + OBJECT + OBJECT + ")" + OBJECT;
    private static final String SKIP = PACKAGE + "B0;->a(LO0/i;ZLpi/a;" + PACKAGE + "H$a;ZLz0/m;II)V";
    private static final String PLAY = PACKAGE + "B;->a(LO0/i;Z" + PACKAGE + "H$a;Lpi/a;ZLz0/m;I)V";
    private static final String EXIT = PACKAGE + "J;->a(IJLO0/i;Lpi/a;Lz0/m;)V";
    private static final String MUTE = PACKAGE + "v0;->a(IJLO0/i;Lpi/a;Lz0/m;)V";
    private static final String SET_CONTENT = "Landroidx/compose/ui/platform/ComposeView;->setContent(Lpi/p;)V";
    private static final String STATE_VALUE = "Lz0/p0;->setValue(Ljava/lang/Object;)V";
    private static final String SUPER_DESTROY = "Lk/d;->onDestroy()V";

    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Usage: preceding-classes2.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            DexMethod create = method(dex, ACTIVITY + "->onCreate(Landroid/os/Bundle;)V", 10);
            check(at(create, 0x3a), Opcode.INVOKE_VIRTUAL, SET_CONTENT, 4, 5);
            patch(create, List.of(new Edit("invoke-virtual {v4, v5}, " + SET_CONTENT,
                    "    invoke-static {p0, v4}, " + BRIDGE + "->attach(Landroid/app/Activity;Landroid/view/View;)V\n")));

            DexMethod destroy = method(dex, ACTIVITY + "->onDestroy()V", 3);
            check(at(destroy, 0), Opcode.INVOKE_SUPER, SUPER_DESTROY, 2);
            patch(destroy, List.of(new Edit("invoke-super {p0}, " + SUPER_DESTROY,
                    "    invoke-static {p0}, " + BRIDGE + "->detach(Landroid/app/Activity;)V\n")));

            patchState(dex, "setArePlayerControlsVisibleState", "arePlayerControlsVisibleState$delegate");
            patchState(dex, "setShowBottomSheet", "showBottomSheet$delegate");
            patchControls(dex, "U", 0);
            patchControls(dex, "W", 7);

            dex.refreshFull();
            try (OutputStream out = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(out);
            }
        }
    }

    private static void patchState(DexFile dex, String name, String field) throws IOException {
        DexMethod setter = method(dex, MODEL + "->" + name + "(Z)V", 2);
        String key = MODEL + "->" + field + ":Lz0/p0;";
        DexInstruction first = at(setter, 0);
        if (!first.is(Opcode.IGET_OBJECT) || !key.equals(first.getKey().toString())
                || !Arrays.equals(first.getRegisters(), new int[]{0, 0})) {
            throw new IllegalStateException("Unexpected Video state binding " + first);
        }
        check(at(setter, 6), Opcode.INVOKE_INTERFACE, STATE_VALUE, 0, 1);
        patch(setter, List.of(new Edit("iget-object p0, p0, " + key,
                "    invoke-static {p0}, " + BRIDGE + "->stateChanged(" + OBJECT + ")V\n")));
    }

    private static void patchControls(DexFile dex, String owner, int shift) throws IOException {
        DexMethod renderer = method(dex, PACKAGE + owner + ";" + COMPOSE, 23);
        check(at(renderer, 0x93 + shift), Opcode.INVOKE_STATIC_RANGE, SKIP, 1, 2, 3, 4, 5, 6, 7, 8);
        check(at(renderer, 0x102 + shift), Opcode.INVOKE_STATIC_RANGE, PLAY, 1, 2, 3, 4, 5, 6, 7);
        check(at(renderer, 0x15c + shift), Opcode.INVOKE_STATIC_RANGE, SKIP, 1, 2, 3, 4, 5, 6, 7, 8);
        check(at(renderer, 0x1b7 + shift), Opcode.INVOKE_STATIC_RANGE, EXIT, 1, 2, 3, 4, 5, 6);
        check(at(renderer, 0x215 + shift), Opcode.INVOKE_STATIC_RANGE, MUTE, 0, 1, 2, 3, 4, 5);
        patch(renderer, List.of(
                modifier("v1 .. v8", SKIP, "backward", 1, "v1, v3, v6", false),
                modifier("v1 .. v7", PLAY, "playPause", 1, "v1, v4, v6, v5", true),
                modifier("v1 .. v8", SKIP, "forward", 1, "v1, v3, v6", false),
                modifier("v1 .. v6", EXIT, "exit", 4, "v4, v5, v6", false),
                modifier("v0 .. v5", MUTE, "mute", 3, "v3, v4, v5", false)));
    }

    private static Edit modifier(String originalRegisters, String target, String method,
            int modifierRegister, String registers, boolean enabled) {
        String register = "v" + modifierRegister;
        String signature = "(" + OBJECT + OBJECT + OBJECT + (enabled ? "Z" : "") + ")" + OBJECT;
        return new Edit("invoke-static/range {" + originalRegisters + "}, " + target,
                "    invoke-static {" + registers + "}, " + BRIDGE + "->" + method + signature
                        + "\n    move-result-object " + register + "\n    check-cast " + register + ", LO0/i;\n");
    }

    private record Edit(String anchor, String code) {}

    private static void patch(DexMethod method, List<Edit> edits) throws IOException {
        String smali = method.toSmaliString();
        List<Integer> points = new ArrayList<>();
        int start = 0;
        for (Edit edit : edits) {
            String marker = "    " + edit.anchor() + "\n";
            int position = smali.indexOf(marker, start);
            if (position < 0) throw new IllegalStateException("Unexpected Video anchor " + method.getKey());
            points.add(position);
            start = position + marker.length();
        }
        StringBuilder rewritten = new StringBuilder(smali);
        for (ListIterator<Edit> it = edits.listIterator(edits.size()); it.hasPrevious();) {
            int index = it.previousIndex();
            rewritten.insert(points.get(index), it.previous().code());
        }
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(rewritten.toString())).clearDebug();
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected Video method " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Missing Video instruction at " + pc);
    }

    private static void check(DexInstruction instruction, Opcode opcode, String key, int... registers) {
        if (!instruction.is(opcode) || !MethodKey.parse(key).equals(instruction.getKey())
                || !Arrays.equals(instruction.getRegisters(), registers)) {
            throw new IllegalStateException("Unexpected Video native call " + instruction);
        }
    }
}
