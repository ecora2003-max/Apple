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
import java.util.Arrays;
import java.util.Iterator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Installs the pinned editor and recent-list owners on the phase-2 SearchLanding DEX. */
class PatchSearchEditorOwner {
    private static final String EDITOR =
            "Lcom/apple/android/music/search/fragments/viewpager/SearchActivityBaseFragment;";
    private static final String LAYOUT = EDITOR.replace(";", "$a;");
    private static final String RECENT = "Lcom/apple/android/music/search2/RecentlySearchedFragment;";
    private static final String OVERVIEW =
            "Lcom/apple/android/music/search/fragments/activityfragment/SearchLandingFragment;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String CHANGE = "->onLayoutChange(Landroid/view/View;IIIIIIII)V";
    private static final String BRIDGE = "Ltv/applemusic/navigation/search/SearchEditorOwner;";
    private static final String ICONIFY = "Landroidx/appcompat/widget/SearchView;->setIconified(Z)V";
    private static final String CONTROLLER =
            "Lcom/airbnb/epoxy/EpoxyRecyclerView;->setController(Lcom/airbnb/epoxy/r;)V";
    private static final String AUTO_COMPLETE = "Landroidx/appcompat/widget/SearchView$SearchAutoComplete;";
    private static final String BACK = "->onKeyPreIme(ILandroid/view/KeyEvent;)Z";
    private static final String IME_VISIBILITY = AUTO_COMPLETE + "->setImeVisibility(Z)V";

    public static void main(String[] args) throws Exception {
        if (args.length == 3 && "--back".equals(args[0])) {
            patchBack(Path.of(args[1]), Path.of(args[2]));
            return;
        }
        if (args.length != 2 && args.length != 4) {
            throw new IllegalArgumentException("Usage: phase2-classes3.dex output3.dex [phase2-classes.dex output1.dex]"
                    + " or --back phase2-classes.dex output1.dex");
        }
        patchEditor(Path.of(args[0]), Path.of(args[1]));
        if (args.length == 4) patchBack(Path.of(args[2]), Path.of(args[3]));
    }

    private static void patchEditor(Path input, Path result) throws Exception {
        try (DexFile dex = DexFile.read(Files.readAllBytes(input))) {
            check(at(method(dex, OVERVIEW + CREATE, 8), 0x49), Opcode.INVOKE_STATIC,
                    "Ltv/applemusic/navigation/search/SearchLandingOwner;->attach(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V",
                    5, 6, 7);

            DexMethod create = method(dex, EDITOR + CREATE, 4);
            DexInstruction superCreate = at(create, 0x5);
            check(superCreate, Opcode.INVOKE_SUPER,
                    "Lcom/apple/android/music/common/BaseActivityFragment;" + CREATE, 1, 2, 3);
            hook(superCreate.createNext(Opcode.INVOKE_STATIC),
                    "attach(Ljava/lang/Object;Landroid/view/View;)V", 1, 2);

            DexMethod recent = method(dex, RECENT + CREATE, 12);
            DexInstruction assign = at(recent, 0xc9);
            check(assign, Opcode.INVOKE_VIRTUAL, CONTROLLER, 11, 9);
            DexInstruction skip = at(recent, 0xc7);
            DexInstruction successor = at(recent, 0xcc);
            if (!skip.is(Opcode.IF_EQZ) || skip.getTargetAddress() != 0xcc) {
                throw new IllegalStateException("Unexpected recent controller null branch");
            }
            hook(assign.createNext(Opcode.INVOKE_STATIC),
                    "attachRecent(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V", 3, 11, 9);
            skip.setTargetInstruction(successor);

            prefix(dex, EDITOR + DESTROY, 5, "detach(Ljava/lang/Object;)V");
            prefix(dex, RECENT + DESTROY, 4, "detachRecent(Ljava/lang/Object;)V");

            DexMethod layout = method(dex, LAYOUT + CHANGE, 10);
            check(at(layout, 0x2d), Opcode.INVOKE_VIRTUAL, ICONIFY, 1, 2);
            String smali = layout.toSmaliString();
            Matcher original = Pattern.compile("(?m)^    invoke-virtual [^\n]*" + Pattern.quote(ICONIFY) + "$")
                    .matcher(smali);
            if (!original.find()) throw new IllegalStateException("Missing automatic IME invoke");
            int start = original.start();
            int end = original.end();
            if (original.find()) throw new IllegalStateException("Ambiguous automatic IME invoke");
            rewrite(layout, smali.substring(0, start)
                    + "    invoke-static {p0, p1}, " + BRIDGE + "->openAutomatically(Ljava/lang/Object;Landroid/view/View;)V"
                    + smali.substring(end));
            write(dex, result);
        }
    }

    private static void patchBack(Path input, Path result) throws IOException {
        try (DexFile dex = DexFile.read(Files.readAllBytes(input))) {
            DexMethod back = method(dex, AUTO_COMPLETE + BACK, 5);
            check(at(back, 0x3b), Opcode.INVOKE_VIRTUAL, IME_VISIBILITY, 2, 3);
            check(at(back, 0x3f), Opcode.INVOKE_SUPER, "Landroid/view/View;" + BACK, 2, 3, 4);
            String smali = back.toSmaliString();
            smali = addNearCall(smali, "invoke-virtual", IME_VISIBILITY, false,
                    "    invoke-static {p0}, " + BRIDGE + "->afterNativeImeBack(Landroid/view/View;)V\n");
            smali = addNearCall(smali, "invoke-super", "Landroid/view/View;" + BACK, true,
                    "    :tv_original_super\n");
            int marker = smali.indexOf("    .locals 2");
            if (marker < 0) throw new IllegalStateException("Missing native Back locals");
            int end = marker + "    .locals 2".length();
            rewrite(back, smali.substring(0, end)
                    + "\n    invoke-static {p0, p1, p2}, " + BRIDGE
                    + "->dispatchClosedImeBack(Landroid/view/View;ILandroid/view/KeyEvent;)Z\n"
                    + "    move-result v0\n"
                    + "    if-nez v0, :tv_original_super\n"
                    + smali.substring(end));
            write(dex, result);
        }
    }

    private static String addNearCall(String text, String opcode, String method, boolean before, String insert) {
        Matcher call = Pattern.compile("(?m)^    " + opcode + " [^\n]*"
                + Pattern.quote(method) + "\n").matcher(text);
        if (!call.find()) throw new IllegalStateException("Missing original invoke " + method);
        int pc = before ? call.start() : call.end();
        if (call.find()) throw new IllegalStateException("Ambiguous original invoke " + method);
        return text.substring(0, pc) + insert + text.substring(pc);
    }

    private static void write(DexFile dex, Path path) throws IOException {
        dex.refreshFull();
        try (OutputStream output = Files.newOutputStream(path, StandardOpenOption.CREATE_NEW)) {
            dex.write(output);
        }
    }

    private static DexMethod method(DexFile dex, String key, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(key));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Unexpected native method contract " + key);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int address) {
        Iterator<DexInstruction> instructions = method.getInstructions();
        while (instructions.hasNext()) {
            DexInstruction instruction = instructions.next();
            if (instruction.getAddress() == address) return instruction;
        }
        throw new IllegalStateException("Missing original DEX PC " + address);
    }

    private static void check(DexInstruction call, Opcode opcode, String target, int... registers) {
        if (!call.is(opcode) || !MethodKey.parse(target).equals(call.getKeyAsMethod())
                || !Arrays.equals(call.getRegisters(), registers)) {
            throw new IllegalStateException("Native call changed: " + target);
        }
    }

    private static void hook(DexInstruction instruction, String method, int... registers) {
        instruction.setRegisters(registers);
        instruction.setKey(MethodKey.parse(BRIDGE + "->" + method));
    }

    private static void prefix(DexFile dex, String method, int registers, String callback) throws IOException {
        DexMethod target = method(dex, method, registers);
        String smali = target.toSmaliString();
        String locals = "    .locals " + (registers - 1);
        int index = smali.indexOf(locals);
        if (index < 0) throw new IllegalStateException("Missing original method locals " + method);
        int end = index + locals.length();
        rewrite(target, smali.substring(0, end) + "\n    invoke-static {p0}, " + BRIDGE + "->" + callback + "\n"
                + smali.substring(end));
    }

    private static void rewrite(DexMethod method, String text) throws IOException {
        DexClass owner = method.getDexClass();
        method.removeSelf();
        owner.parseMethod(SmaliReader.of(text)).clearDebug();
    }
}
