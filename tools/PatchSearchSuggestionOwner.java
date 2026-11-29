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

/** Adds native search pager, cloud hint holder and normalized query lifecycle hooks. */
class PatchSearchSuggestionOwner {
    private static final String SEARCH = "Lcom/apple/android/music/search/fragments/viewpager/";
    private static final String PAGER = SEARCH + "SearchViewPagerFragment;";
    private static final String CLOUD = SEARCH + "a;";
    private static final String EDITOR = SEARCH + "SearchActivityBaseFragment;";
    private static final String CREATE = "->onViewCreated(Landroid/view/View;Landroid/os/Bundle;)V";
    private static final String DESTROY = "->onDestroyView()V";
    private static final String QUERY = "->r1(" + EDITOR + "Lcom/apple/android/music/search/e$a;)LLh/i;";
    private static final String OWNER = "Ltv/applemusic/navigation/search/SearchSuggestionOwner;";

    public static void main(String[] args) throws IOException {
        if (args.length != 2) throw new IllegalArgumentException("Usage: integrated-search-classes3.dex output.dex");
        try (DexFile dex = DexFile.read(Files.readAllBytes(Path.of(args[0])))) {
            check(at(get(dex, EDITOR + CREATE, 4), 0x8), Opcode.INVOKE_STATIC,
                    "Ltv/applemusic/navigation/search/SearchEditorOwner;->attach(Ljava/lang/Object;Landroid/view/View;)V",
                    1, 2);
            DexMethod pager = get(dex, PAGER + CREATE, 4);
            DexInstruction register = at(pager, 0x71);
            check(register, Opcode.INVOKE_VIRTUAL,
                    "Landroidx/viewpager2/widget/ViewPager2;->b(Landroidx/viewpager2/widget/ViewPager2$g;)V", 2, 3);
            addAfter(pager, register, 0x74, 0x6a, "attachPager(Ljava/lang/Object;)V", 1);

            DexMethod cloud = get(dex, CLOUD + CREATE, 10);
            DexInstruction assignment = at(cloud, 0xec);
            check(assignment, Opcode.INVOKE_VIRTUAL,
                    "Landroidx/recyclerview/widget/RecyclerView;->setAdapter(Landroidx/recyclerview/widget/RecyclerView$f;)V",
                    0, 4);
            addAfter(cloud, assignment, 0xef, -1,
                    "attachCloudHints(Ljava/lang/Object;Landroid/view/View;Ljava/lang/Object;)V", 7, 0, 8);

            DexMethod query = get(dex, EDITOR + QUERY, 25);
            DexInstruction term = at(query, 0x1a);
            check(term, Opcode.INVOKE_VIRTUAL,
                    "Lcom/apple/android/music/search/SearchViewModel;->setCurrentQueryTerm(Ljava/lang/String;)V", 3, 6);
            addAfter(query, term, 0x1d, 0x18, "queryChanged(Ljava/lang/Object;Ljava/lang/String;)V", 0, 6);

            prependDestroy(dex, PAGER, 5, "detachPager");
            prependDestroy(dex, CLOUD, 4, "detachCloudHints");
            dex.refreshFull();
            try (OutputStream output = Files.newOutputStream(Path.of(args[1]), StandardOpenOption.CREATE_NEW)) {
                dex.write(output);
            }
        }
    }

    private static DexMethod get(DexFile dex, String descriptor, int registers) {
        DexMethod method = dex.getDeclaredMethod(MethodKey.parse(descriptor));
        if (method == null || method.getRegistersCount() != registers) {
            throw new IllegalStateException("Pinned search pager method changed: " + descriptor);
        }
        return method;
    }

    private static DexInstruction at(DexMethod method, int pc) {
        for (Iterator<DexInstruction> it = method.getInstructions(); it.hasNext(); ) {
            DexInstruction instruction = it.next();
            if (instruction.getAddress() == pc) return instruction;
        }
        throw new IllegalStateException("Pinned native instruction missing: " + pc);
    }

    private static void check(DexInstruction instruction, Opcode opcode, String target, int... registers) {
        if (!instruction.is(opcode) || !MethodKey.parse(target).equals(instruction.getKeyAsMethod())
                || !Arrays.equals(registers, instruction.getRegisters())) {
            throw new IllegalStateException("Pinned original invoke changed: " + target);
        }
    }

    private static void addAfter(DexMethod method, DexInstruction call, int successorPc, int skipPc,
            String target, int... registers) {
        DexInstruction successor = at(method, successorPc);
        DexInstruction skip = skipPc < 0 ? null : at(method, skipPc);
        if (skip != null && (!skip.is(Opcode.IF_EQZ) || skip.getTargetAddress() != successorPc)) {
            throw new IllegalStateException("Original branch no longer skips the optional owner");
        }
        DexInstruction injected = call.createNext(Opcode.INVOKE_STATIC);
        injected.setRegisters(registers);
        injected.setKey(MethodKey.parse(OWNER + "->" + target));
        if (skip != null) skip.setTargetInstruction(successor);
    }

    private static void prependDestroy(DexFile dex, String descriptor, int registers, String callback)
            throws IOException {
        DexMethod method = get(dex, descriptor + DESTROY, registers);
        String source = method.toSmaliString();
        String locals = "    .locals " + (registers - 1);
        int insertion = source.indexOf(locals);
        if (insertion < 0) throw new IllegalStateException("Original search pager locals changed");
        insertion += locals.length();
        String changed = source.substring(0, insertion) + "\n    invoke-static {p0}, "
                + OWNER + "->" + callback + "(Ljava/lang/Object;)V\n" + source.substring(insertion);
        DexClass type = method.getDexClass();
        method.removeSelf();
        type.parseMethod(SmaliReader.of(changed)).clearDebug();
    }
}
